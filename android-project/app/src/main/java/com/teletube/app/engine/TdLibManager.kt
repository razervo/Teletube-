package com.teletube.app.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.teletube.app.BuildConfig
import com.teletube.app.data.TeleTubePreferences
import com.teletube.app.model.TelegramAccountRecord
import com.teletube.app.model.TelegramAuthState
import com.teletube.app.model.TelegramCloudChannelInfo
import com.teletube.app.model.TelegramIndexRecord
import com.teletube.app.model.TelegramMediaFilter
import com.teletube.app.model.TelegramMediaResult
import com.teletube.app.model.TelegramSearchState
import com.teletube.app.model.TelegramUserProfile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Multi-account TDLib (MTProto) client for TeleTube:
 * - Supports multiple isolated Telegram sessions (unique DB/files/key per account) with OTP login.
 * - Preloads joined chats once after login and discovers public Telegram channels matching the query.
 * - Surfaces transparent search status & error notices instead of silently returning empty lists.
 * - Streams files via partial byte downloads and uploads up to 2 GB directly to Saved Messages.
 */
object TdLibManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var prefs: TeleTubePreferences? = null

    private val clients = ConcurrentHashMap<String, Client>()
    private val accountAuthStates = ConcurrentHashMap<String, TelegramAuthState>()
    private val accountUserIds = ConcurrentHashMap<String, Long>()
    private val chatsLoadedAccounts = ConcurrentHashMap<String, Boolean>()

    @Volatile
    private var activeAccountId: String = TeleTubePreferences.DEFAULT_ACCOUNT_ID

    @Volatile
    private var pendingAddAccountId: String? = null

    private val _authState = MutableStateFlow<TelegramAuthState>(TelegramAuthState.Initializing)
    val authState: StateFlow<TelegramAuthState> = _authState.asStateFlow()

    private val _accounts = MutableStateFlow<List<TelegramAccountRecord>>(emptyList())
    val accounts: StateFlow<List<TelegramAccountRecord>> = _accounts.asStateFlow()

    private val _activeAccountIdFlow = MutableStateFlow(TeleTubePreferences.DEFAULT_ACCOUNT_ID)
    val activeAccountIdFlow: StateFlow<String> = _activeAccountIdFlow.asStateFlow()

    private val _isAddingAccount = MutableStateFlow(false)
    val isAddingAccount: StateFlow<Boolean> = _isAddingAccount.asStateFlow()

    private val _cloudChannel = MutableStateFlow<TelegramCloudChannelInfo?>(null)
    val cloudChannel: StateFlow<TelegramCloudChannelInfo?> = _cloudChannel.asStateFlow()

    private val fileProgressListeners = ConcurrentHashMap<Int, (Long, Long, String?) -> Unit>()
    private val pendingUploads = ConcurrentHashMap<Long, CompletableDeferred<TdApi.Message>>()
    private val chatTitleCache = ConcurrentHashMap<Long, Pair<String, Boolean>>()

    const val CLOUD_CHANNEL_NAME = "TeleTube Cloud"

    fun isBuildConfigured(): Boolean =
        BuildConfig.TELEGRAM_API_ID > 0 && BuildConfig.TELEGRAM_API_HASH.isNotBlank()

    fun initialize(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
            prefs = TeleTubePreferences(context.applicationContext)
            activeAccountId = prefs?.getActiveAccountId() ?: TeleTubePreferences.DEFAULT_ACCOUNT_ID
            _activeAccountIdFlow.value = activeAccountId
            _accounts.value = prefs?.getAccounts().orEmpty()
        }

        if (!isBuildConfigured()) {
            _authState.value = TelegramAuthState.UnconfiguredBuild
            return
        }

        ensureClient(activeAccountId)
        // Warm any additional saved accounts lazily only when switched to, keeping RAM calm.
    }

    private fun currentFocusedAccountId(): String = pendingAddAccountId ?: activeAccountId

    private fun dbDirFor(ctx: Context, accountId: String): File =
        if (accountId == TeleTubePreferences.DEFAULT_ACCOUNT_ID) {
            File(ctx.filesDir, "tdlib_db")
        } else {
            File(ctx.filesDir, "tdlib_accounts/$accountId/db")
        }.apply { mkdirs() }

    private fun filesDirFor(ctx: Context, accountId: String): File =
        if (accountId == TeleTubePreferences.DEFAULT_ACCOUNT_ID) {
            File(ctx.cacheDir, "tdlib_files")
        } else {
            File(ctx.cacheDir, "tdlib_accounts/$accountId/files")
        }.apply { mkdirs() }

    private fun ensureClient(accountId: String): Client? {
        val ctx = appContext ?: return null
        if (!isBuildConfigured()) {
            _authState.value = TelegramAuthState.UnconfiguredBuild
            return null
        }
        clients[accountId]?.let { existing ->
            accountAuthStates[accountId]?.let { state ->
                if (accountId == currentFocusedAccountId()) _authState.value = state
            }
            return existing
        }

        accountAuthStates[accountId] = TelegramAuthState.Initializing
        if (accountId == currentFocusedAccountId()) {
            _authState.value = TelegramAuthState.Initializing
        }

        val created = Client.create(
            { obj -> handleUpdate(accountId, obj) },
            { err ->
                val errState = TelegramAuthState.Error(
                    err.message ?: "Unexpected Telegram client error."
                )
                accountAuthStates[accountId] = errState
                if (accountId == currentFocusedAccountId()) _authState.value = errState
            },
            { _ -> }
        )
        clients[accountId] = created
        return created
    }

    fun startAddAccount() {
        val newId = "acc_${UUID.randomUUID().toString().take(8)}"
        pendingAddAccountId = newId
        _isAddingAccount.value = true
        ensureClient(newId)
    }

    fun cancelAddAccount() {
        val pending = pendingAddAccountId ?: return
        pendingAddAccountId = null
        _isAddingAccount.value = false
        if (accountAuthStates[pending] !is TelegramAuthState.Ready) {
            clients.remove(pending)?.send(TdApi.Close()) { }
            accountAuthStates.remove(pending)
            appContext?.let { ctx ->
                dbDirFor(ctx, pending).deleteRecursively()
                filesDirFor(ctx, pending).deleteRecursively()
            }
            prefs?.removeTdLibDbKey(pending)
        }
        _authState.value = accountAuthStates[activeAccountId] ?: TelegramAuthState.WaitPhoneNumber
    }

    fun switchAccount(accountId: String) {
        if (accountId == activeAccountId && !_isAddingAccount.value) return
        pendingAddAccountId = null
        _isAddingAccount.value = false
        activeAccountId = accountId
        _activeAccountIdFlow.value = accountId
        prefs?.setActiveAccountId(accountId)
        chatTitleCache.clear()
        _cloudChannel.value = null
        val cachedState = accountAuthStates[accountId]
        if (cachedState != null) {
            _authState.value = cachedState
            if (cachedState is TelegramAuthState.Ready) {
                scope.launch { ensureCloudChannel(accountId) }
            }
        } else {
            ensureClient(accountId)
        }
    }

    private fun handleUpdate(accountId: String, obj: TdApi.Object) {
        when (obj) {
            is TdApi.UpdateAuthorizationState -> handleAuthState(accountId, obj.authorizationState)
            is TdApi.UpdateFile -> {
                if (accountId != activeAccountId) return
                val file = obj.file
                val localPath = file.local.path.takeIf { file.local.isDownloadingCompleted && it.isNotBlank() }
                fileProgressListeners[file.id]?.invoke(
                    file.local.downloadedSize,
                    file.expectedSize.coerceAtLeast(file.size),
                    localPath
                )
            }
            is TdApi.UpdateMessageSendSucceeded -> {
                pendingUploads.remove(obj.oldMessageId)?.complete(obj.message)
            }
            is TdApi.UpdateMessageSendFailed -> {
                val deferred = pendingUploads.remove(obj.oldMessageId)
                deferred?.completeExceptionally(
                    IllegalStateException(obj.error.message.ifBlank { "Telegram upload failed." })
                )
            }
        }
    }

    private fun emitAuthState(accountId: String, state: TelegramAuthState) {
        accountAuthStates[accountId] = state
        if (accountId == currentFocusedAccountId()) {
            _authState.value = state
        }
    }

    private fun handleAuthState(accountId: String, state: TdApi.AuthorizationState) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                val ctx = appContext ?: return
                val dbDir = dbDirFor(ctx, accountId)
                val filesDir = filesDirFor(ctx, accountId)
                val dbKey = prefs?.getOrCreateTdLibDbKey(accountId) ?: ByteArray(32)
                sendAsyncOn(
                    accountId,
                    TdApi.SetTdlibParameters().apply {
                        useTestDc = false
                        databaseDirectory = dbDir.absolutePath
                        filesDirectory = filesDir.absolutePath
                        databaseEncryptionKey = dbKey
                        useFileDatabase = true
                        useChatInfoDatabase = true
                        useMessageDatabase = true
                        useSecretChats = false
                        apiId = BuildConfig.TELEGRAM_API_ID
                        apiHash = BuildConfig.TELEGRAM_API_HASH
                        systemLanguageCode = "en"
                        deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                        systemVersion = Build.VERSION.RELEASE ?: "Android"
                        applicationVersion = BuildConfig.VERSION_NAME
                    }
                )
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                emitAuthState(accountId, TelegramAuthState.WaitPhoneNumber)
            }
            is TdApi.AuthorizationStateWaitCode -> {
                val info = state.codeInfo
                val codeLength = when (val type = info.type) {
                    is TdApi.AuthenticationCodeTypeTelegramMessage -> type.length
                    is TdApi.AuthenticationCodeTypeSms -> type.length
                    else -> 5
                }
                emitAuthState(
                    accountId,
                    TelegramAuthState.WaitCode(
                        maskedPhone = maskPhone(info.phoneNumber),
                        codeLength = codeLength,
                        resendTimeoutSec = info.timeout.coerceAtLeast(30)
                    )
                )
            }
            is TdApi.AuthorizationStateWaitPassword -> {
                emitAuthState(
                    accountId,
                    TelegramAuthState.WaitPassword(passwordHint = state.passwordHint.orEmpty())
                )
            }
            is TdApi.AuthorizationStateReady -> {
                scope.launch {
                    val me = runCatching { sendOn<TdApi.User>(accountId, TdApi.GetMe()) }.getOrNull()
                    if (me != null) {
                        accountUserIds[accountId] = me.id
                        val fullName = listOf(me.firstName, me.lastName)
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                            .ifBlank { "Telegram User" }
                        val username = me.usernames?.activeUsernames?.firstOrNull()
                        val masked = maskPhone(me.phoneNumber)

                        val record = TelegramAccountRecord(
                            accountId = accountId,
                            userId = me.id,
                            displayName = fullName,
                            username = username,
                            maskedPhone = masked
                        )
                        prefs?.upsertAccount(record)
                        _accounts.value = prefs?.getAccounts().orEmpty()

                        if (pendingAddAccountId == accountId) {
                            pendingAddAccountId = null
                            _isAddingAccount.value = false
                            activeAccountId = accountId
                            _activeAccountIdFlow.value = accountId
                            prefs?.setActiveAccountId(accountId)
                            chatTitleCache.clear()
                        }

                        val readyState = TelegramAuthState.Ready(
                            TelegramUserProfile(
                                userId = me.id,
                                displayName = fullName,
                                username = username,
                                maskedPhone = masked
                            )
                        )
                        emitAuthState(accountId, readyState)

                        // Preload chats and ensure the private TeleTube Cloud channel is ready
                        preloadChats(accountId)
                        ensureCloudChannel(accountId)
                    }
                }
            }
            is TdApi.AuthorizationStateClosing,
            is TdApi.AuthorizationStateLoggingOut -> {
                emitAuthState(accountId, TelegramAuthState.Initializing)
            }
            is TdApi.AuthorizationStateClosed -> {
                clients.remove(accountId)
                accountUserIds.remove(accountId)
                chatsLoadedAccounts.remove(accountId)
                accountAuthStates.remove(accountId)
                if (accountId == currentFocusedAccountId()) {
                    emitAuthState(
                        accountId,
                        if (isBuildConfigured()) TelegramAuthState.WaitPhoneNumber else TelegramAuthState.UnconfiguredBuild
                    )
                }
            }
            else -> Unit
        }
    }

    private suspend fun preloadChats(accountId: String) {
        if (chatsLoadedAccounts[accountId] == true) return
        runCatching {
            withTimeoutOrNull(6_000L) {
                sendOn<TdApi.Ok>(
                    accountId,
                    TdApi.LoadChats().apply {
                        this.chatList = TdApi.ChatListMain()
                        this.limit = 50
                    }
                )
            }
        }
        chatsLoadedAccounts[accountId] = true
    }

    suspend fun submitPhoneNumber(phone: String): Result<Unit> = runCatching {
        val targetId = currentFocusedAccountId()
        val cleaned = phone.trim()
        require(cleaned.length >= 7) { "Enter a valid phone number with country code (e.g. +1...)." }
        val settings = TdApi.PhoneNumberAuthenticationSettings()
        sendOn<TdApi.Ok>(targetId, TdApi.SetAuthenticationPhoneNumber(cleaned, settings))
        Unit
    }.onFailure { err ->
        val targetId = currentFocusedAccountId()
        emitAuthState(
            targetId,
            TelegramAuthState.Error(
                message = humanizeTdError(err.message),
                fallbackState = TelegramAuthState.WaitPhoneNumber
            )
        )
    }

    suspend fun submitOtpCode(code: String): Result<Unit> = runCatching {
        val targetId = currentFocusedAccountId()
        val cleaned = code.trim()
        require(cleaned.length >= 4) { "Enter the verification code sent by Telegram." }
        sendOn<TdApi.Ok>(targetId, TdApi.CheckAuthenticationCode(cleaned))
        Unit
    }.onFailure { err ->
        val targetId = currentFocusedAccountId()
        val current = accountAuthStates[targetId]
        emitAuthState(
            targetId,
            TelegramAuthState.Error(
                message = humanizeTdError(err.message),
                fallbackState = current as? TelegramAuthState.WaitCode ?: TelegramAuthState.WaitPhoneNumber
            )
        )
    }

    suspend fun resendCode(): Result<Unit> = runCatching {
        val targetId = currentFocusedAccountId()
        sendOn<TdApi.Ok>(targetId, TdApi.ResendAuthenticationCode())
        Unit
    }

    suspend fun submitTwoFactorPassword(password: String): Result<Unit> = runCatching {
        val targetId = currentFocusedAccountId()
        require(password.isNotEmpty()) { "Enter your Telegram cloud password." }
        sendOn<TdApi.Ok>(targetId, TdApi.CheckAuthenticationPassword(password))
        Unit
    }.onFailure { err ->
        val targetId = currentFocusedAccountId()
        emitAuthState(
            targetId,
            TelegramAuthState.Error(
                message = humanizeTdError(err.message),
                fallbackState = accountAuthStates[targetId] as? TelegramAuthState.WaitPassword
            )
        )
    }

    fun editPhoneNumber() {
        val targetId = currentFocusedAccountId()
        emitAuthState(targetId, TelegramAuthState.WaitPhoneNumber)
    }

    suspend fun logOut(accountId: String = activeAccountId): Result<Unit> = runCatching {
        val target = clients[accountId]
        if (target != null) {
            runCatching { sendOn<TdApi.Ok>(accountId, TdApi.LogOut()) }
        }
        clients.remove(accountId)
        accountUserIds.remove(accountId)
        chatsLoadedAccounts.remove(accountId)
        accountAuthStates.remove(accountId)
        prefs?.removeAccount(accountId)
        prefs?.removeTdLibDbKey(accountId)
        appContext?.let { ctx ->
            dbDirFor(ctx, accountId).deleteRecursively()
            filesDirFor(ctx, accountId).deleteRecursively()
        }
        val remaining = prefs?.getAccounts().orEmpty()
        _accounts.value = remaining
        if (accountId == activeAccountId) {
            val next = remaining.firstOrNull()
            if (next != null) {
                switchAccount(next.accountId)
            } else {
                activeAccountId = TeleTubePreferences.DEFAULT_ACCOUNT_ID
                _activeAccountIdFlow.value = activeAccountId
                _cloudChannel.value = null
                prefs?.setActiveAccountId(activeAccountId)
                _authState.value = TelegramAuthState.WaitPhoneNumber
                ensureClient(activeAccountId)
            }
        }
        Unit
    }

    /**
     * 3-Tier Unified Telegram Media Search:
     * 1. Preloads joined chats via LoadChats so chats & joined channels are always searchable.
     * 2. Searches Saved Messages & joined chats/channels via SearchMessages.
     * 3. Discovers public Telegram channels via SearchPublicChats and scans their audio/video files
     *    via SearchChatMessages. Surfaces real status & error messages transparently.
     */
    suspend fun searchAllSources(
        query: String,
        filter: TelegramMediaFilter = TelegramMediaFilter.ALL,
        limitPerSource: Int = 15
    ): TelegramSearchState = withContext(Dispatchers.IO) {
        val accountId = activeAccountId
        val ready = accountAuthStates[accountId] is TelegramAuthState.Ready
        if (!ready) {
            return@withContext TelegramSearchState(
                isLoading = false,
                errorMessage = "Sign in to Telegram to search Saved Messages and channels."
            )
        }

        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext TelegramSearchState()

        val filters = when (filter) {
            TelegramMediaFilter.AUDIO -> listOf(TdApi.SearchMessagesFilterAudio())
            TelegramMediaFilter.VIDEO -> listOf(TdApi.SearchMessagesFilterVideo())
            TelegramMediaFilter.ALL -> listOf(
                TdApi.SearchMessagesFilterAudio(),
                TdApi.SearchMessagesFilterVideo()
            )
        }

        val existingKeys = prefs?.getTelegramIndex()
            ?.map { "${it.chatId}:${it.messageId}" }
            ?.toSet()
            .orEmpty()

        val errors = mutableListOf<String>()
        val results = mutableListOf<TelegramMediaResult>()
        var publicChannelsScanned = 0

        // Tier 1: Ensure main chat list is populated
        preloadChats(accountId)

        // Tier 2: Joined chats, joined channels & Saved Messages
        val joinedLimit = (limitPerSource / filters.size).coerceAtLeast(8)
        for (tdFilter in filters) {
            val resMain = runCatching {
                withTimeoutOrNull(8_000L) {
                    sendOn<TdApi.FoundMessages>(
                        accountId,
                        TdApi.SearchMessages().apply {
                            this.chatList = TdApi.ChatListMain()
                            this.query = trimmed
                            this.offset = ""
                            this.limit = joinedLimit
                            this.filter = tdFilter
                            this.minDate = 0
                            this.maxDate = 0
                        }
                    )
                }
            }
            resMain.onSuccess { found ->
                found?.messages?.forEach { msg ->
                    mapMessageToMediaResult(accountId, msg, existingKeys, isPublicChannel = false)?.let { results += it }
                }
            }.onFailure { err ->
                errors += humanizeTdError(err.message)
            }

            // Global search across all accessible chats
            val resAll = runCatching {
                withTimeoutOrNull(8_000L) {
                    sendOn<TdApi.FoundMessages>(
                        accountId,
                        TdApi.SearchMessages().apply {
                            this.chatList = null
                            this.query = trimmed
                            this.offset = ""
                            this.limit = joinedLimit
                            this.filter = tdFilter
                            this.minDate = 0
                            this.maxDate = 0
                        }
                    )
                }
            }
            resAll.onSuccess { found ->
                found?.messages?.forEach { msg ->
                    mapMessageToMediaResult(accountId, msg, existingKeys, isPublicChannel = false)?.let { results += it }
                }
            }.onFailure { err ->
                val msg = humanizeTdError(err.message)
                if (!errors.contains(msg)) errors += msg
            }
        }

        // Tier 3: Public Channel Discovery (SearchPublicChats -> SearchChatMessages inside channels)
        if (trimmed.length >= 2) {
            val publicChatsRes = runCatching {
                withTimeoutOrNull(8_000L) {
                    sendOn<TdApi.Chats>(
                        accountId,
                        TdApi.SearchPublicChats().apply {
                            this.query = trimmed
                        }
                    )
                }
            }
            publicChatsRes.onSuccess { chats ->
                val candidateIds = chats?.chatIds?.take(5).orEmpty()
                for (chatId in candidateIds) {
                    val info = resolveChatInfo(accountId, chatId)
                    if (!info.second) continue // focus on public channels / supergroups
                    publicChannelsScanned++
                    for (tdFilter in filters) {
                        val foundChat = runCatching {
                            withTimeoutOrNull(6_000L) {
                                sendOn<TdApi.FoundChatMessages>(
                                    accountId,
                                    TdApi.SearchChatMessages().apply {
                                        this.chatId = chatId
                                        this.query = trimmed
                                        this.fromMessageId = 0L
                                        this.offset = 0
                                        this.limit = 8
                                        this.filter = tdFilter
                                    }
                                )
                            }
                        }.getOrNull()

                        val messages = if (foundChat != null && foundChat.messages.isNotEmpty()) {
                            foundChat.messages
                        } else {
                            // If the channel title matched the query, show its latest audio/video items too
                            runCatching {
                                withTimeoutOrNull(6_000L) {
                                    sendOn<TdApi.FoundChatMessages>(
                                        accountId,
                                        TdApi.SearchChatMessages().apply {
                                            this.chatId = chatId
                                            this.query = ""
                                            this.fromMessageId = 0L
                                            this.offset = 0
                                            this.limit = 5
                                            this.filter = tdFilter
                                        }
                                    )
                                }
                            }.getOrNull()?.messages ?: emptyArray()
                        }

                        messages.forEach { msg ->
                            mapMessageToMediaResult(accountId, msg, existingKeys, isPublicChannel = true)?.let { results += it }
                        }
                    }
                }
            }.onFailure { err ->
                val msg = humanizeTdError(err.message)
                if (!errors.contains(msg)) errors += msg
            }
        }

        val deduped = results
            .distinctBy { "${it.chatId}:${it.messageId}" }
            .sortedWith(
                compareByDescending<TelegramMediaResult> { it.isInSavedMessages }
                    .thenByDescending { it.dateEpochSeconds }
            )

        val statusNote = buildString {
            append(
                if (deduped.isEmpty()) "No matching audio/video in Telegram"
                else "${deduped.size} file${if (deduped.size == 1) "" else "s"} found"
            )
            if (publicChannelsScanned > 0) {
                append(" · $publicChannelsScanned public channel${if (publicChannelsScanned == 1) "" else "s"} scanned")
            }
        }

        TelegramSearchState(
            isLoading = false,
            chatsLoaded = chatsLoadedAccounts[accountId] == true,
            publicChannelsScanned = publicChannelsScanned,
            statusNote = statusNote,
            errorMessage = errors.firstOrNull()?.takeIf { deduped.isEmpty() },
            results = deduped
        )
    }

    private suspend fun mapMessageToMediaResult(
        accountId: String,
        msg: TdApi.Message,
        existingKeys: Set<String>,
        isPublicChannel: Boolean
    ): TelegramMediaResult? {
        val (chatTitle, isChannel) = resolveChatInfo(accountId, msg.chatId)
        val myUid = accountUserIds[accountId] ?: 0L
        val isSaved = myUid != 0L && msg.chatId == myUid
        return when (val content = msg.content) {
            is TdApi.MessageAudio -> {
                val audio = content.audio
                val title = audio.title.ifBlank { audio.fileName.substringBeforeLast('.') }
                val fileName = audio.fileName.ifBlank { "$title.mp3" }
                val ext = fileName.substringAfterLast('.', "mp3").lowercase()
                TelegramMediaResult(
                    id = "tg_${msg.chatId}_${msg.id}",
                    chatId = msg.chatId,
                    chatTitle = if (isSaved) "Saved Messages" else chatTitle,
                    messageId = msg.id,
                    fileId = audio.audio.id,
                    remoteFileId = audio.audio.remote.id,
                    title = title,
                    performerOrChannel = audio.performer.ifBlank { chatTitle },
                    fileName = fileName,
                    extension = ext,
                    mimeType = audio.mimeType.ifBlank { "audio/mpeg" },
                    isVideo = false,
                    durationSeconds = audio.duration.toLong().takeIf { it > 0 },
                    sizeBytes = audio.audio.size.coerceAtLeast(audio.audio.expectedSize),
                    dateEpochSeconds = msg.date.toLong(),
                    isInSavedMessages = isSaved,
                    isPublicChannel = isPublicChannel || (isChannel && !isSaved),
                    alreadyInLibrary = existingKeys.contains("${msg.chatId}:${msg.id}")
                )
            }
            is TdApi.MessageVideo -> {
                val video = content.video
                val caption = content.caption.text.lineSequence().firstOrNull()?.take(80).orEmpty()
                val fileName = video.fileName.ifBlank {
                    (caption.ifBlank { "video_${msg.id}" }) + ".mp4"
                }
                val title = fileName.substringBeforeLast('.')
                val ext = fileName.substringAfterLast('.', "mp4").lowercase()
                TelegramMediaResult(
                    id = "tg_${msg.chatId}_${msg.id}",
                    chatId = msg.chatId,
                    chatTitle = if (isSaved) "Saved Messages" else chatTitle,
                    messageId = msg.id,
                    fileId = video.video.id,
                    remoteFileId = video.video.remote.id,
                    title = title,
                    performerOrChannel = if (isSaved) "Saved Messages" else chatTitle,
                    fileName = fileName,
                    extension = ext,
                    mimeType = video.mimeType.ifBlank { "video/mp4" },
                    isVideo = true,
                    durationSeconds = video.duration.toLong().takeIf { it > 0 },
                    sizeBytes = video.video.size.coerceAtLeast(video.video.expectedSize),
                    dateEpochSeconds = msg.date.toLong(),
                    isInSavedMessages = isSaved,
                    isPublicChannel = isPublicChannel || (isChannel && !isSaved),
                    alreadyInLibrary = existingKeys.contains("${msg.chatId}:${msg.id}")
                )
            }
            else -> null
        }
    }

    private suspend fun resolveChatInfo(accountId: String, chatId: Long): Pair<String, Boolean> {
        chatTitleCache[chatId]?.let { return it }
        return runCatching {
            val chat = sendOn<TdApi.Chat>(accountId, TdApi.GetChat(chatId))
            val isChannel = chat.type is TdApi.ChatTypeSupergroup && (chat.type as TdApi.ChatTypeSupergroup).isChannel
            (chat.title to isChannel).also { chatTitleCache[chatId] = it }
        }.getOrDefault("Telegram" to false)
    }

    suspend fun downloadFileToPath(
        fileId: Int,
        destinationFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val accountId = activeAccountId
        runCatching {
            val done = CompletableDeferred<String>()
            fileProgressListeners[fileId] = { downloaded, total, completedPath ->
                onProgress(downloaded, total)
                if (!completedPath.isNullOrBlank() && !done.isCompleted) {
                    done.complete(completedPath)
                }
            }
            try {
                val initial = sendOn<TdApi.File>(accountId, TdApi.DownloadFile(fileId, 32, 0L, 0L, false))
                val readyPath = if (initial.local.isDownloadingCompleted && initial.local.path.isNotBlank()) {
                    initial.local.path
                } else {
                    done.await()
                }
                val source = File(readyPath)
                destinationFile.parentFile?.mkdirs()
                source.copyTo(destinationFile, overwrite = true)
                destinationFile
            } finally {
                fileProgressListeners.remove(fileId)
            }
        }
    }

    fun cancelDownload(fileId: Int) {
        sendAsyncOn(activeAccountId, TdApi.CancelDownloadFile(fileId, false))
        fileProgressListeners.remove(fileId)
    }

    suspend fun readStreamChunk(fileId: Int, offset: Long, length: Int): ByteArray {
        val accountId = activeAccountId
        val file = sendOn<TdApi.File>(accountId, TdApi.DownloadFile(fileId, 16, offset, length.toLong(), true))
        val part = sendOn<TdApi.Data>(accountId, TdApi.ReadFilePart(file.id, offset, length.toLong()))
        return part.data
    }

    suspend fun getFileTotalSize(fileId: Int): Long = runCatching {
        val file = sendOn<TdApi.File>(activeAccountId, TdApi.GetFile(fileId))
        file.size.coerceAtLeast(file.expectedSize)
    }.getOrDefault(0L)

    /**
     * Finds or creates the user's private "TeleTube Cloud" channel for automatic backups.
     * Falls back cleanly to Saved Messages only if Telegram refuses channel creation.
     */
    suspend fun ensureCloudChannel(
        accountId: String = activeAccountId,
        forceRefresh: Boolean = false
    ): TelegramCloudChannelInfo? = withContext(Dispatchers.IO) {
        val myUserId = accountUserIds[accountId] ?: return@withContext null
        val savedId = if (forceRefresh) 0L else (prefs?.getCloudChannelId(accountId) ?: 0L)

        // 1. Validate previously stored cloud channel still exists
        if (savedId != 0L) {
            val existing = runCatching { sendOn<TdApi.Chat>(accountId, TdApi.GetChat(savedId)) }.getOrNull()
            if (existing != null) {
                val info = TelegramCloudChannelInfo(
                    chatId = existing.id,
                    title = existing.title.ifBlank { CLOUD_CHANNEL_NAME },
                    isFallbackSavedMessages = existing.id == myUserId
                )
                if (accountId == activeAccountId) _cloudChannel.value = info
                return@withContext info
            }
        }

        // 2. Search existing user chats for a private "TeleTube Cloud" channel we already created
        preloadChats(accountId)
        val foundExisting = runCatching {
            sendOn<TdApi.Chats>(
                accountId,
                TdApi.SearchChats().apply {
                    this.query = CLOUD_CHANNEL_NAME
                    this.limit = 10
                }
            )
        }.getOrNull()?.chatIds?.toList().orEmpty()

        for (cid in foundExisting) {
            val chat = runCatching { sendOn<TdApi.Chat>(accountId, TdApi.GetChat(cid)) }.getOrNull() ?: continue
            val isChannel = chat.type is TdApi.ChatTypeSupergroup && (chat.type as TdApi.ChatTypeSupergroup).isChannel
            if (isChannel && chat.title.equals(CLOUD_CHANNEL_NAME, ignoreCase = true)) {
                prefs?.setCloudChannel(accountId, chat.id, chat.title)
                val info = TelegramCloudChannelInfo(chatId = chat.id, title = chat.title, isFallbackSavedMessages = false)
                if (accountId == activeAccountId) _cloudChannel.value = info
                return@withContext info
            }
        }

        // 3. Create a brand new private channel (no username -> completely private to this account)
        val created = runCatching {
            sendOn<TdApi.Chat>(
                accountId,
                TdApi.CreateNewSupergroupChat().apply {
                    this.title = CLOUD_CHANNEL_NAME
                    this.isChannel = true
                    this.description = "Private TeleTube cloud library for synced YouTube, web, and Telegram media."
                }
            )
        }.getOrNull()

        if (created != null) {
            prefs?.setCloudChannel(accountId, created.id, created.title)
            val info = TelegramCloudChannelInfo(
                chatId = created.id,
                title = created.title.ifBlank { CLOUD_CHANNEL_NAME },
                isFallbackSavedMessages = false
            )
            if (accountId == activeAccountId) _cloudChannel.value = info
            return@withContext info
        }

        // 4. Safe fallback to Saved Messages if account reached channel limit
        val savedChat = runCatching { sendOn<TdApi.Chat>(accountId, TdApi.CreatePrivateChat(myUserId, false)) }.getOrNull()
            ?: return@withContext null
        val fallbackInfo = TelegramCloudChannelInfo(
            chatId = savedChat.id,
            title = "Saved Messages",
            isFallbackSavedMessages = true
        )
        if (accountId == activeAccountId) _cloudChannel.value = fallbackInfo
        fallbackInfo
    }

    /**
     * Syncs YouTube, web, OR Telegram search downloads to the private TeleTube Cloud channel.
     * For Telegram search media, attempts an instant server-side copy (sendCopy = true) without
     * wasting mobile data; falls back to uploading localFile if forwarding is restricted.
     */
    suspend fun copyOrUploadToCloudChannel(
        localFile: File?,
        fileName: String,
        isVideo: Boolean,
        sizeBytes: Long,
        sourceChatId: Long? = null,
        sourceMessageId: Long? = null,
        folderId: String? = null,
        onProgress: (uploadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Result<Pair<TelegramIndexRecord, TelegramCloudChannelInfo>> = withContext(Dispatchers.IO) {
        val accountId = activeAccountId
        runCatching {
            require(accountAuthStates[accountId] is TelegramAuthState.Ready) {
                "Sign in to Telegram first to sync files to $CLOUD_CHANNEL_NAME."
            }
            val target = ensureCloudChannel(accountId)
                ?: error("Unable to open or create your $CLOUD_CHANNEL_NAME channel.")

            // Skip duplicate copy if the file already came directly from TeleTube Cloud
            if (sourceChatId != null && sourceMessageId != null && sourceChatId == target.chatId) {
                val ext = fileName.substringAfterLast('.', if (isVideo) "mp4" else "mp3").lowercase()
                val alreadyRecord = TelegramIndexRecord(
                    id = "tg_${target.chatId}_$sourceMessageId",
                    fileName = fileName,
                    extension = ext,
                    sizeBytes = sizeBytes,
                    mimeType = if (isVideo) "video/mp4" else "audio/mpeg",
                    fileId = 0,
                    remoteFileId = "",
                    messageId = sourceMessageId,
                    chatId = target.chatId,
                    uploadedAt = System.currentTimeMillis(),
                    verified = true,
                    folderId = folderId,
                    accountId = accountId
                )
                return@runCatching alreadyRecord to target
            }

            // Fast path: instant server-side copy without forward header for Telegram search media
            if (sourceChatId != null && sourceMessageId != null && sourceMessageId != 0L) {
                val copied = runCatching {
                    sendOn<TdApi.Messages>(
                        accountId,
                        TdApi.ForwardMessages().apply {
                            this.chatId = target.chatId
                            this.fromChatId = sourceChatId
                            this.messageIds = longArrayOf(sourceMessageId)
                            this.sendCopy = true
                            this.removeCaption = false
                        }
                    )
                }.getOrNull()?.messages?.firstOrNull()

                if (copied != null && copied.id > 0L) {
                    val rec = buildRecordFromMessage(accountId, target.chatId, copied, fileName, sizeBytes, folderId)
                    prefs?.upsertTelegramIndexRecord(rec)
                    onProgress(sizeBytes.coerceAtLeast(1L), sizeBytes.coerceAtLeast(1L))
                    return@runCatching rec to target
                }
            }

            // Standard path (YouTube/web or protected Telegram channel): upload local file
            require(localFile != null && localFile.exists() && localFile.length() > 0L) {
                "Local file is missing or empty for cloud upload."
            }
            val uploaded = uploadLocalFileToChat(accountId, target.chatId, localFile, isVideo, folderId, onProgress)
            uploaded to target
        }
    }

    suspend fun uploadToSavedMessages(
        localFile: File,
        isVideo: Boolean,
        folderId: String? = null,
        onProgress: (uploadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Result<TelegramIndexRecord> =
        copyOrUploadToCloudChannel(
            localFile = localFile,
            fileName = localFile.name,
            isVideo = isVideo,
            sizeBytes = localFile.length(),
            folderId = folderId,
            onProgress = onProgress
        ).map { it.first }

    private suspend fun uploadLocalFileToChat(
        accountId: String,
        targetChatId: Long,
        localFile: File,
        isVideo: Boolean,
        folderId: String?,
        onProgress: (Long, Long) -> Unit
    ): TelegramIndexRecord {
        val inputFile = TdApi.InputFileLocal(localFile.absolutePath)
        val caption = TdApi.FormattedText("TeleTube · ${localFile.nameWithoutExtension}", emptyArray())

        val content = if (isVideo) {
            TdApi.InputMessageVideo().apply {
                this.video = TdApi.InputVideo().apply {
                    this.video = inputFile
                    this.supportsStreaming = true
                }
                this.caption = caption
                this.hasSpoiler = false
            }
        } else {
            TdApi.InputMessageAudio().apply {
                this.audio = TdApi.InputAudio().apply {
                    this.audio = inputFile
                    this.title = localFile.nameWithoutExtension
                    this.performer = ""
                }
                this.caption = caption
            }
        }

        val sent = sendOn<TdApi.Message>(
            accountId,
            TdApi.SendMessage().apply {
                this.chatId = targetChatId
                this.inputMessageContent = content
            }
        )
        onProgress(localFile.length() / 2, localFile.length())

        val deferred = CompletableDeferred<TdApi.Message>()
        pendingUploads[sent.id] = deferred
        val finalized = if (sent.sendingState == null) sent else deferred.await()

        val record = buildRecordFromMessage(
            accountId = accountId,
            chatId = targetChatId,
            finalized = finalized,
            fallbackFileName = localFile.name,
            localLength = localFile.length(),
            folderId = folderId
        )
        onProgress(localFile.length(), localFile.length())
        prefs?.upsertTelegramIndexRecord(record)
        return record
    }

    private fun buildRecordFromMessage(
        accountId: String,
        chatId: Long,
        finalized: TdApi.Message,
        fallbackFileName: String,
        localLength: Long,
        folderId: String?
    ): TelegramIndexRecord {
        val (tgFileId, remoteId, reportedSize, mimeType, durationSec) = when (val c = finalized.content) {
            is TdApi.MessageVideo -> UploadMeta(
                c.video.video.id,
                c.video.video.remote.id,
                c.video.video.size.coerceAtLeast(c.video.video.expectedSize),
                c.video.mimeType.ifBlank { "video/mp4" },
                c.video.duration.toLong().takeIf { it > 0 }
            )
            is TdApi.MessageAudio -> UploadMeta(
                c.audio.audio.id,
                c.audio.audio.remote.id,
                c.audio.audio.size.coerceAtLeast(c.audio.audio.expectedSize),
                c.audio.mimeType.ifBlank { "audio/mpeg" },
                c.audio.duration.toLong().takeIf { it > 0 }
            )
            else -> UploadMeta(0, "", localLength, "application/octet-stream", null)
        }

        val minExpected = (localLength * 0.98).toLong()
        val verified = finalized.id > 0L &&
            (remoteId.isNotBlank() || reportedSize > 0L) &&
            (localLength == 0L || reportedSize == 0L || reportedSize >= minExpected)

        return TelegramIndexRecord(
            id = "tg_${chatId}_${finalized.id}",
            fileName = fallbackFileName,
            extension = fallbackFileName.substringAfterLast('.', "mp3").lowercase(),
            sizeBytes = localLength.coerceAtLeast(reportedSize),
            mimeType = mimeType,
            fileId = tgFileId,
            remoteFileId = remoteId,
            messageId = finalized.id,
            chatId = chatId,
            uploadedAt = System.currentTimeMillis(),
            verified = verified,
            durationSeconds = durationSec,
            folderId = folderId,
            accountId = accountId
        )
    }

    /**
     * Opens the exact post (or the private TeleTube Cloud channel) inside the Telegram app.
     */
    fun openTelegramMessage(context: Context, chatId: Long, messageId: Long = 0L): Boolean {
        val rawStr = chatId.toString()
        val isPrivateChannel = rawStr.startsWith("-100")
        val targetUris = if (isPrivateChannel) {
            val rawChannelId = rawStr.removePrefix("-100")
            val serverPostId = when {
                messageId <= 0L -> 1L
                messageId >= (1L shl 20) -> messageId shr 20
                else -> messageId
            }
            listOf(
                Uri.parse("tg://privatepost?channel=$rawChannelId&post=$serverPostId"),
                Uri.parse("https://t.me/c/$rawChannelId/$serverPostId")
            )
        } else {
            listOf(
                Uri.parse("tg://resolve?domain=telegram"),
                Uri.parse("https://web.telegram.org/k/")
            )
        }

        for (uri in targetUris) {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(intent) }.isSuccess) {
                return true
            }
        }
        return false
    }

    private data class UploadMeta(
        val fileId: Int,
        val remoteId: String,
        val reportedSize: Long,
        val mimeType: String,
        val durationSec: Long?
    )

    private fun sendAsyncOn(accountId: String, function: TdApi.Function<*>) {
        clients[accountId]?.send(function) { }
    }

    private suspend inline fun <reified T : TdApi.Object> sendOn(
        accountId: String,
        function: TdApi.Function<T>
    ): T = suspendCancellableCoroutine { cont ->
        val active = clients[accountId] ?: run {
            cont.resumeWithException(IllegalStateException("Telegram client is not initialized."))
            return@suspendCancellableCoroutine
        }
        active.send(function) { result ->
            if (!cont.isActive) return@send
            when (result) {
                is T -> cont.resume(result)
                is TdApi.Error -> cont.resumeWithException(
                    IllegalStateException(result.message.ifBlank { "Telegram error ${result.code}" })
                )
                else -> cont.resumeWithException(
                    IllegalStateException("Unexpected response from Telegram.")
                )
            }
        }
    }

    private fun maskPhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        if (digits.length < 4) return raw
        val tail = digits.takeLast(3)
        return "+${"*".repeat((digits.length - 3).coerceAtLeast(3))}$tail"
    }

    private fun humanizeTdError(raw: String?): String {
        val msg = raw.orEmpty()
        return when {
            msg.contains("PHONE_NUMBER_INVALID", true) -> "That phone number looks invalid. Include your country code (e.g. +1)."
            msg.contains("PHONE_CODE_INVALID", true) -> "Wrong verification code. Please check Telegram and try again."
            msg.contains("PHONE_CODE_EXPIRED", true) -> "That code expired. Tap Resend code to get a new one."
            msg.contains("PASSWORD_HASH_INVALID", true) -> "Incorrect 2FA cloud password."
            msg.contains("FLOOD_WAIT", true) -> "Telegram rate limit reached. Wait a moment and retry."
            msg.isBlank() -> "Telegram request failed. Check your connection and try again."
            else -> msg
        }
    }
}
