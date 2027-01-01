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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.Base64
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

    private val _cloudChannelUpdated = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    val cloudChannelUpdated: SharedFlow<Long> = _cloudChannelUpdated.asSharedFlow()

    private val cachedCloudChannelIds = ConcurrentHashMap<String, Long>()

    private val fileProgressListeners = ConcurrentHashMap<Int, (Long, Long, String?) -> Unit>()
    private val fileUploadProgressListeners = ConcurrentHashMap<Int, (Long, Long, Boolean) -> Unit>()
    private val activeUploadFileIds = ConcurrentHashMap<String, Int>()
    private val pendingUploads = ConcurrentHashMap<Long, CompletableDeferred<TdApi.Message>>()
    private val chatTitleCache = ConcurrentHashMap<Long, Pair<String, Boolean>>()
    private val searchCandidateChannels = ConcurrentHashMap<String, List<Long>>()
    private val searchChannelOffsets = ConcurrentHashMap<String, Long>()
    private val searchNoiseWords = setOf(
        "mp3", "m4a", "mp4", "flac", "audio", "video", "song", "songs",
        "music", "official", "lyrics", "lyric", "hd", "4k", "full", "download"
    )

    private val audioDocumentExtensions = setOf("mp3", "m4a", "flac", "wav", "ogg", "opus", "aac", "wma")
    private val videoDocumentExtensions = setOf("mp4", "mkv", "mov", "webm", "avi", "m4v", "3gp")

    @Volatile
    private var backgroundPrefetchLowered: Boolean = false

    fun setBackgroundPrefetchPriority(lowered: Boolean) {
        backgroundPrefetchLowered = lowered
    }

    const val CLOUD_CHANNEL_NAME = "TeleTube Cloud"

    fun isBuildConfigured(): Boolean =
        BuildConfig.TELEGRAM_API_ID > 0 && BuildConfig.TELEGRAM_API_HASH.isNotBlank()

    fun initializeAsync(context: Context) {
        val ctx = context.applicationContext
        scope.launch {
            initialize(ctx)
        }
    }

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
                val total = file.expectedSize.coerceAtLeast(file.size)
                val localPath = file.local.path.takeIf { file.local.isDownloadingCompleted && it.isNotBlank() }
                fileProgressListeners[file.id]?.invoke(
                    file.local.downloadedSize,
                    total,
                    localPath
                )
                fileUploadProgressListeners[file.id]?.invoke(
                    file.remote.uploadedSize,
                    total,
                    file.remote.isUploadingCompleted
                )
            }
            is TdApi.UpdateMessageSendSucceeded -> {
                pendingUploads.remove(obj.oldMessageId)?.complete(obj.message)
                val cloudChatId = cachedCloudChannelIds[accountId]
                if (cloudChatId != null && obj.message.chatId == cloudChatId) {
                    parseCloudChannelMediaRecord(accountId, cloudChatId, obj.message)?.let { rec ->
                        prefs?.upsertTelegramIndexRecord(rec)
                        _cloudChannelUpdated.tryEmit(cloudChatId)
                    }
                }
            }
            is TdApi.UpdateMessageSendFailed -> {
                val deferred = pendingUploads.remove(obj.oldMessageId)
                deferred?.completeExceptionally(
                    IllegalStateException(obj.error.message.ifBlank { "Telegram upload failed." })
                )
            }
            is TdApi.UpdateNewMessage -> {
                val cloudChatId = cachedCloudChannelIds[accountId]
                if (cloudChatId != null && obj.message.chatId == cloudChatId && obj.message.sendingState == null) {
                    parseCloudChannelMediaRecord(accountId, cloudChatId, obj.message)?.let { rec ->
                        prefs?.upsertTelegramIndexRecord(rec)
                        _cloudChannelUpdated.tryEmit(cloudChatId)
                    }
                }
            }
            is TdApi.UpdateDeleteMessages -> {
                if (obj.isPermanent && !obj.fromCache && obj.messageIds.isNotEmpty()) {
                    val cloudChatId = cachedCloudChannelIds[accountId]
                    if (cloudChatId != null && obj.chatId == cloudChatId) {
                        val removed = prefs?.removeCloudMessagesByIds(
                            accountId = accountId,
                            chatId = cloudChatId,
                            messageIds = obj.messageIds.toSet()
                        ) ?: 0
                        if (removed > 0) {
                            _cloudChannelUpdated.tryEmit(cloudChatId)
                        }
                    }
                }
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

                        // Reduce MTProto ACK latency for faster uploads & streaming
                        sendAsyncOn(accountId, TdApi.SetOption("use_quick_ack", TdApi.OptionValueBoolean(true)))

                        // Enter app immediately — preload chats & cloud channel in parallel in background
                        scope.launch { preloadChats(accountId) }
                        scope.launch { ensureCloudChannel(accountId) }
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
        coroutineScope {
            val mainDef = async {
                runCatching {
                    withTimeoutOrNull(4_000L) {
                        sendOn<TdApi.Ok>(
                            accountId,
                            TdApi.LoadChats().apply {
                                this.chatList = TdApi.ChatListMain()
                                this.limit = 100
                            }
                        )
                    }
                }
            }
            val archiveDef = async {
                runCatching {
                    withTimeoutOrNull(3_000L) {
                        sendOn<TdApi.Ok>(
                            accountId,
                            TdApi.LoadChats().apply {
                                this.chatList = TdApi.ChatListArchive()
                                this.limit = 100
                            }
                        )
                    }
                }
            }
            mainDef.await()
            archiveDef.await()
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
     * Expanded 3-Tier Unified Telegram Media Search with Document Media & Load More:
     * 1. Preloads Main + Archive chats (100 each) so joined/archived channels are always searchable.
     * 2. Searches Saved Messages, joined, and archived chats with Audio, Video & Document filters.
     * 3. Resolves direct @username / t.me/ links, searches server chats (SearchChatsOnServer),
     *    and scans up to 12 public channels on page 1 (expanding deeper + older offsets on Load More).
     */
    suspend fun searchAllSources(
        query: String,
        filter: TelegramMediaFilter = TelegramMediaFilter.ALL,
        limitPerSource: Int = 30,
        page: Int = 1,
        existingResults: List<TelegramMediaResult> = emptyList()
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

        val searchKey = "$accountId:${trimmed.lowercase()}"
        if (page <= 1) {
            searchCandidateChannels.remove(searchKey)
            searchChannelOffsets.keys.removeAll { it.startsWith("$searchKey:") }
        }

        val filters = when (filter) {
            TelegramMediaFilter.AUDIO -> listOf(
                TdApi.SearchMessagesFilterAudio(),
                TdApi.SearchMessagesFilterDocument()
            )
            TelegramMediaFilter.VIDEO -> listOf(
                TdApi.SearchMessagesFilterVideo(),
                TdApi.SearchMessagesFilterDocument()
            )
            TelegramMediaFilter.ALL -> listOf(
                TdApi.SearchMessagesFilterAudio(),
                TdApi.SearchMessagesFilterVideo(),
                TdApi.SearchMessagesFilterDocument()
            )
        }

        val existingKeys = prefs?.getTelegramIndex()
            ?.map { "${it.chatId}:${it.messageId}" }
            ?.toSet()
            .orEmpty()

        val errors = mutableListOf<String>()
        val results = existingResults.toMutableList()
        var foundMoreAvailable = false
        val scannedPublicChannelIds = linkedSetOf<Long>()

        // Tier 1: Ensure main + archive chat lists are populated (parallel, fast timeout)
        preloadChats(accountId)

        // Tier 2: Search Main, Archive & Global accessible chats in bounded parallel
        val joinedLimit = 50
        val searchSem = Semaphore(6)
        if (page <= 1) {
            val listsToSearch = listOf<TdApi.ChatList?>(
                TdApi.ChatListMain(),
                TdApi.ChatListArchive(),
                null
            )
            val tier2Pairs = listsToSearch.flatMap { scope -> filters.map { f -> scope to f } }
            val tier2Results = coroutineScope {
                tier2Pairs.map { (chatListScope, tdFilter) ->
                    async {
                        searchSem.withPermit {
                            runCatching {
                                withTimeoutOrNull(6_500L) {
                                    sendOn<TdApi.FoundMessages>(
                                        accountId,
                                        TdApi.SearchMessages().apply {
                                            this.chatList = chatListScope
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
                        }
                    }
                }.awaitAll()
            }
            tier2Results.forEach { res ->
                res.onSuccess { found ->
                    if (found != null && found.messages.size >= joinedLimit) {
                        foundMoreAvailable = true
                    }
                    found?.messages?.forEach { msg ->
                        mapMessageToMediaResult(
                            accountId = accountId,
                            msg = msg,
                            existingKeys = existingKeys,
                            isPublicChannel = false,
                            mediaFilter = filter
                        )?.let { results += it }
                    }
                }.onFailure { err ->
                    val msg = humanizeTdError(err.message)
                    if (!errors.contains(msg)) errors += msg
                }
            }
        }

        // Tier 3: Direct @username/t.me/ lookup + Server Chats + Public Channel Discovery (parallel)
        if (trimmed.length >= 2) {
            val allCandidateIds = searchCandidateChannels[searchKey]?.toMutableList() ?: mutableListOf()

            if (page <= 1 || allCandidateIds.isEmpty()) {
                val collected = linkedSetOf<Long>()
                val directUsername = extractTelegramUsername(trimmed)
                val effectiveQuery = directUsername ?: trimmed
                val cleanedWords = effectiveQuery
                    .split(Regex("\\s+"))
                    .map { it.trim() }
                    .filter { it.length >= 3 && it.lowercase() !in searchNoiseWords }
                val discoveryQueries = buildList {
                    add(effectiveQuery)
                    val stripped = cleanedWords.joinToString(" ")
                    if (stripped.length >= 2 && !stripped.equals(effectiveQuery, ignoreCase = true)) {
                        add(stripped)
                    }
                    if (cleanedWords.size >= 2) {
                        add(cleanedWords.take(2).joinToString(" "))
                    }
                    cleanedWords.firstOrNull()?.let { first ->
                        if (!first.equals(effectiveQuery, ignoreCase = true)) add(first)
                    }
                    cleanedWords.lastOrNull()?.let { last ->
                        if (!last.equals(effectiveQuery, ignoreCase = true)) add(last)
                    }
                }.distinct().take(4)

                coroutineScope {
                    val directDef = async {
                        if (!directUsername.isNullOrBlank()) {
                            runCatching {
                                withTimeoutOrNull(6_000L) {
                                    sendOn<TdApi.Chat>(accountId, TdApi.SearchPublicChat(directUsername))
                                }
                            }.getOrNull()?.id
                        } else null
                    }
                    val serverDef = async {
                        runCatching {
                            withTimeoutOrNull(5_500L) {
                                sendOn<TdApi.Chats>(
                                    accountId,
                                    TdApi.SearchChatsOnServer().apply {
                                        this.query = discoveryQueries.firstOrNull() ?: effectiveQuery
                                        this.limit = 30
                                    }
                                )
                            }
                        }.getOrNull()?.chatIds?.toList().orEmpty()
                    }
                    val publicDefs = discoveryQueries.map { dq ->
                        async {
                            runCatching {
                                withTimeoutOrNull(6_000L) {
                                    sendOn<TdApi.Chats>(
                                        accountId,
                                        TdApi.SearchPublicChats().apply {
                                            this.query = dq
                                        }
                                    )
                                }
                            }
                        }
                    }

                    directDef.await()?.let { collected += it }
                    collected += serverDef.await()
                    publicDefs.awaitAll().forEach { publicRes ->
                        publicRes.onSuccess { chats ->
                            collected += chats?.chatIds?.toList().orEmpty()
                        }.onFailure { err ->
                            val msg = humanizeTdError(err.message)
                            if (!errors.contains(msg)) errors += msg
                        }
                    }
                }

                allCandidateIds.clear()
                allCandidateIds += collected
                searchCandidateChannels[searchKey] = allCandidateIds.toList()
            }

            val directUsername = extractTelegramUsername(trimmed)
            val perPageChannelLimit = if (page <= 1) 20 else 30
            val channelsToScan = allCandidateIds.take(perPageChannelLimit)
            if (allCandidateIds.size > perPageChannelLimit) {
                foundMoreAvailable = true
            }

            val channelMsgLimit = if (page <= 1) 24 else 30
            val channelFallbackLimit = if (page <= 1) 14 else 20
            val cleanedTokens = (directUsername ?: trimmed).lowercase()
                .split(Regex("\\s+"))
                .filter { it.length >= 2 && it !in searchNoiseWords }

            val scannedBatches = coroutineScope {
                channelsToScan.map { chatId ->
                    async {
                        searchSem.withPermit {
                            val info = resolveChatInfo(accountId, chatId)
                            val channelTitleLower = info.first.lowercase()
                            val channelMatchesQuery = cleanedTokens.isNotEmpty() &&
                                cleanedTokens.any { channelTitleLower.contains(it) }

                            // Scan Audio, Video, and Document filters in parallel inside each public channel/supergroup
                            val filterResults = coroutineScope {
                                filters.map { tdFilter ->
                                    async {
                                        val filterKey = "$searchKey:$chatId:${tdFilter.javaClass.simpleName}"
                                        val cursorId = if (page <= 1) 0L else (searchChannelOffsets[filterKey] ?: 0L)
                                        val channelQuery = if (!directUsername.isNullOrBlank()) "" else trimmed

                                        val foundChat = runCatching {
                                            withTimeoutOrNull(5_500L) {
                                                sendOn<TdApi.FoundChatMessages>(
                                                    accountId,
                                                    TdApi.SearchChatMessages().apply {
                                                        this.chatId = chatId
                                                        this.query = channelQuery
                                                        this.fromMessageId = cursorId
                                                        this.offset = 0
                                                        this.limit = if (!directUsername.isNullOrBlank()) 40 else channelMsgLimit
                                                        this.filter = tdFilter
                                                    }
                                                )
                                            }
                                        }.getOrNull()

                                        var moreHere = false
                                        val isDirectTarget = !directUsername.isNullOrBlank() && chatId == allCandidateIds.firstOrNull()
                                        val messages = if (foundChat != null && foundChat.messages.isNotEmpty()) {
                                            if (foundChat.nextFromMessageId != 0L) {
                                                searchChannelOffsets[filterKey] = foundChat.nextFromMessageId
                                                moreHere = true
                                            }
                                            foundChat.messages
                                        } else if (page <= 1 && (channelMatchesQuery || !directUsername.isNullOrBlank())) {
                                            val fallback = runCatching {
                                                withTimeoutOrNull(4_500L) {
                                                    sendOn<TdApi.FoundChatMessages>(
                                                        accountId,
                                                        TdApi.SearchChatMessages().apply {
                                                            this.chatId = chatId
                                                            this.query = ""
                                                            this.fromMessageId = 0L
                                                            this.offset = 0
                                                            this.limit = if (isDirectTarget) 40 else channelFallbackLimit
                                                            this.filter = tdFilter
                                                        }
                                                    )
                                                }
                                            }.getOrNull()
                                            if (fallback != null && fallback.nextFromMessageId != 0L) {
                                                searchChannelOffsets[filterKey] = fallback.nextFromMessageId
                                                moreHere = true
                                            }
                                            fallback?.messages ?: emptyArray()
                                        } else {
                                            emptyArray()
                                        }

                                        val historyMessages = if (isDirectTarget && messages.isEmpty() && tdFilter is TdApi.SearchMessagesFilterAudio) {
                                            runCatching {
                                                withTimeoutOrNull(5_500L) {
                                                    sendOn<TdApi.Messages>(
                                                        accountId,
                                                        TdApi.GetChatHistory().apply {
                                                            this.chatId = chatId
                                                            this.fromMessageId = 0L
                                                            this.offset = 0
                                                            this.limit = 60
                                                            this.onlyLocal = false
                                                        }
                                                    )
                                                }
                                            }.getOrNull()?.messages ?: emptyArray()
                                        } else {
                                            emptyArray()
                                        }

                                        val combinedMsgs = (messages.toList() + historyMessages.toList())
                                            .distinctBy { it.id }

                                        val mapped = combinedMsgs.mapNotNull { msg ->
                                            mapMessageToMediaResult(
                                                accountId = accountId,
                                                msg = msg,
                                                existingKeys = existingKeys,
                                                isPublicChannel = info.second,
                                                mediaFilter = filter
                                            )
                                        }
                                        mapped to moreHere
                                    }
                                }.awaitAll()
                            }

                            synchronized(scannedPublicChannelIds) {
                                scannedPublicChannelIds += chatId
                            }
                            val combined = filterResults.flatMap { it.first }
                            val anyMore = filterResults.any { it.second }
                            combined to anyMore
                        }
                    }
                }.awaitAll()
            }

            scannedBatches.forEach { (batch, more) ->
                results += batch
                if (more) foundMoreAvailable = true
            }
        }

        val queryLower = trimmed.lowercase()
        val tokens = queryLower.split(Regex("\\s+")).filter { it.length >= 2 && it !in searchNoiseWords }
        val deduped = results
            .distinctBy { "${it.chatId}:${it.messageId}" }
            .sortedWith(
                compareByDescending<TelegramMediaResult> { r ->
                    scoreTelegramResult(r, queryLower, tokens)
                }.thenByDescending { it.dateEpochSeconds }
            )

        val totalChannelsScanned = scannedPublicChannelIds.size
        val statusNote = buildString {
            append(
                if (deduped.isEmpty()) "No matching audio/video in Telegram"
                else "${deduped.size} match${if (deduped.size == 1) "" else "es"} found"
            )
            if (totalChannelsScanned > 0) {
                append(" · $totalChannelsScanned channel${if (totalChannelsScanned == 1) "" else "s"} scanned")
            }
            append(" · Audio, Video & Files")
        }

        TelegramSearchState(
            isLoading = false,
            isLoadingMore = false,
            chatsLoaded = chatsLoadedAccounts[accountId] == true,
            publicChannelsScanned = totalChannelsScanned,
            hasMore = foundMoreAvailable,
            currentPage = page,
            statusNote = statusNote,
            errorMessage = errors.firstOrNull()?.takeIf { deduped.isEmpty() },
            results = deduped
        )
    }

    private fun scoreTelegramResult(
        r: TelegramMediaResult,
        queryLower: String,
        tokens: List<String>
    ): Int {
        val title = r.title.lowercase()
        val artist = r.performerOrChannel.lowercase()
        val file = r.fileName.lowercase()
        var score = 0
        if (title == queryLower) score += 140
        else if (title.startsWith(queryLower)) score += 90
        else if (title.contains(queryLower)) score += 65
        if (artist.contains(queryLower)) score += 35
        if (file.contains(queryLower)) score += 20
        tokens.forEach { tok ->
            if (title.contains(tok)) score += 22
            if (artist.contains(tok)) score += 12
        }
        if (r.isInSavedMessages) score += 28
        if (!r.isDocumentMedia) score += 10
        return score
    }

    private fun extractTelegramUsername(raw: String): String? {
        val cleaned = raw.trim().substringBefore('?').substringBefore('#')
        val regex = Regex(
            """(?:https?://)?(?:t\.me|telegram\.me|telegram\.dog)/(?:s/)?([A-Za-z0-9_]{4,})(?:/\d+)?/?$""",
            RegexOption.IGNORE_CASE
        )
        regex.find(cleaned)?.groupValues?.getOrNull(1)?.let { handle ->
            val lower = handle.lowercase()
            if (lower != "c" && lower != "joinchat" && lower != "addstickers" && lower != "proxy") {
                return handle
            }
        }
        if (cleaned.startsWith("@") && !cleaned.contains(" ")) {
            val handle = cleaned.removePrefix("@").trim()
            if (handle.matches(Regex("[A-Za-z0-9_]{4,}"))) return handle
        }
        return null
    }

    private fun classifyDocumentMedia(fileName: String, mimeType: String): Pair<Boolean, Boolean> {
        val mime = mimeType.lowercase()
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val isAudio = mime.startsWith("audio/") || ext in audioDocumentExtensions
        val isVideo = mime.startsWith("video/") || ext in videoDocumentExtensions
        return (isAudio || isVideo) to isVideo
    }

    private fun encodeMiniThumb(mini: TdApi.Minithumbnail?): String? {
        val bytes = mini?.data ?: return null
        if (bytes.isEmpty()) return null
        return runCatching { Base64.getEncoder().encodeToString(bytes) }.getOrNull()
    }

    private fun extractThumbInfo(thumb: TdApi.Thumbnail?): Pair<Int?, String?> {
        val file = thumb?.file ?: return null to null
        val localPath = file.local?.path?.takeIf { file.local.isDownloadingCompleted && it.isNotBlank() }
        return file.id.takeIf { it > 0 } to localPath
    }

    suspend fun downloadThumbnail(fileId: Int): String? = withContext(Dispatchers.IO) {
        if (fileId <= 0) return@withContext null
        val accountId = activeAccountId
        runCatching {
            withTimeoutOrNull(4_500L) {
                val res = sendOn<TdApi.File>(accountId, TdApi.DownloadFile(fileId, 8, 0L, 0L, true))
                res.local?.path?.takeIf { res.local.isDownloadingCompleted && it.isNotBlank() }
            }
        }.getOrNull()
    }

    suspend fun deleteCloudMessage(chatId: Long, messageId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val accountId = activeAccountId
        runCatching {
            require(accountAuthStates[accountId] is TelegramAuthState.Ready) {
                "Sign in to Telegram to delete cloud messages."
            }
            sendOn<TdApi.Ok>(
                accountId,
                TdApi.DeleteMessages().apply {
                    this.chatId = chatId
                    this.messageIds = longArrayOf(messageId)
                    this.revoke = true
                }
            )
            Unit
        }
    }

    private suspend fun mapMessageToMediaResult(
        accountId: String,
        msg: TdApi.Message,
        existingKeys: Set<String>,
        isPublicChannel: Boolean,
        mediaFilter: TelegramMediaFilter = TelegramMediaFilter.ALL
    ): TelegramMediaResult? {
        val (chatTitle, isChannel) = resolveChatInfo(accountId, msg.chatId)
        val myUid = accountUserIds[accountId] ?: 0L
        val isSaved = myUid != 0L && msg.chatId == myUid
        return when (val content = msg.content) {
            is TdApi.MessageAudio -> {
                if (mediaFilter == TelegramMediaFilter.VIDEO) return null
                val audio = content.audio
                val title = audio.title.ifBlank { audio.fileName.substringBeforeLast('.') }
                val fileName = audio.fileName.ifBlank { "$title.mp3" }
                val ext = fileName.substringAfterLast('.', "mp3").lowercase()
                val (thumbId, thumbPath) = extractThumbInfo(audio.albumCoverThumbnail)
                val miniB64 = encodeMiniThumb(audio.albumCoverMinithumbnail)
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
                    isDocumentMedia = false,
                    alreadyInLibrary = existingKeys.contains("${msg.chatId}:${msg.id}"),
                    thumbnailFileId = thumbId,
                    thumbnailLocalPath = thumbPath,
                    miniThumbnailBase64 = miniB64
                )
            }
            is TdApi.MessageVideo -> {
                if (mediaFilter == TelegramMediaFilter.AUDIO) return null
                val video = content.video
                val caption = content.caption.text.lineSequence().firstOrNull()?.take(80).orEmpty()
                val fileName = video.fileName.ifBlank {
                    (caption.ifBlank { "video_${msg.id}" }) + ".mp4"
                }
                val title = fileName.substringBeforeLast('.')
                val ext = fileName.substringAfterLast('.', "mp4").lowercase()
                val (thumbId, thumbPath) = extractThumbInfo(video.thumbnail)
                val miniB64 = encodeMiniThumb(video.minithumbnail)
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
                    isDocumentMedia = false,
                    alreadyInLibrary = existingKeys.contains("${msg.chatId}:${msg.id}"),
                    thumbnailFileId = thumbId,
                    thumbnailLocalPath = thumbPath,
                    miniThumbnailBase64 = miniB64
                )
            }
            is TdApi.MessageDocument -> {
                val doc = content.document
                val caption = content.caption.text.lineSequence().firstOrNull()?.take(80).orEmpty()
                val rawFileName = doc.fileName.ifBlank { caption }
                val mime = doc.mimeType.orEmpty()
                val (isMedia, isVideo) = classifyDocumentMedia(rawFileName, mime)
                if (!isMedia) return null
                if (mediaFilter == TelegramMediaFilter.AUDIO && isVideo) return null
                if (mediaFilter == TelegramMediaFilter.VIDEO && !isVideo) return null

                val fileName = rawFileName.ifBlank { "file_${msg.id}.${if (isVideo) "mp4" else "mp3"}" }
                val title = fileName.substringBeforeLast('.').ifBlank { fileName }
                val ext = fileName.substringAfterLast('.', if (isVideo) "mp4" else "mp3").lowercase()
                val (thumbId, thumbPath) = extractThumbInfo(doc.thumbnail)
                val miniB64 = encodeMiniThumb(doc.minithumbnail)
                TelegramMediaResult(
                    id = "tg_${msg.chatId}_${msg.id}",
                    chatId = msg.chatId,
                    chatTitle = if (isSaved) "Saved Messages" else chatTitle,
                    messageId = msg.id,
                    fileId = doc.document.id,
                    remoteFileId = doc.document.remote.id,
                    title = title,
                    performerOrChannel = if (isSaved) "Saved Messages" else chatTitle,
                    fileName = fileName,
                    extension = ext,
                    mimeType = mime.ifBlank { if (isVideo) "video/mp4" else "audio/mpeg" },
                    isVideo = isVideo,
                    durationSeconds = null,
                    sizeBytes = doc.document.size.coerceAtLeast(doc.document.expectedSize),
                    dateEpochSeconds = msg.date.toLong(),
                    isInSavedMessages = isSaved,
                    isPublicChannel = isPublicChannel || (isChannel && !isSaved),
                    isDocumentMedia = true,
                    alreadyInLibrary = existingKeys.contains("${msg.chatId}:${msg.id}"),
                    thumbnailFileId = thumbId,
                    thumbnailLocalPath = thumbPath,
                    miniThumbnailBase64 = miniB64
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

    suspend fun findBestTelegramMatch(
        artist: String,
        title: String,
        targetDurationSec: Long?
    ): TelegramMediaResult? = withContext(Dispatchers.IO) {
        val accountId = activeAccountId
        if (accountAuthStates[accountId] !is TelegramAuthState.Ready) return@withContext null
        val query = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ").trim()
        if (query.length < 3) return@withContext null

        val state = runCatching {
            withTimeoutOrNull(4_500L) {
                searchAllSources(
                    query = query,
                    filter = TelegramMediaFilter.AUDIO,
                    limitPerSource = 12,
                    page = 1
                )
            }
        }.getOrNull() ?: return@withContext null

        val titleLower = title.trim().lowercase()
        val artistLower = artist.trim().lowercase()

        state.results
            .filter { !it.isVideo }
            .mapNotNull { candidate ->
                val ct = candidate.title.lowercase()
                val cp = candidate.performerOrChannel.lowercase()
                val exactTitle = ct == titleLower || ct.contains(titleLower)
                val artistHit = artistLower.isBlank() || cp.contains(artistLower) || ct.contains(artistLower)
                if (!exactTitle || !artistHit) return@mapNotNull null

                var durScore = 20
                if (targetDurationSec != null && targetDurationSec > 0L && candidate.durationSeconds != null && candidate.durationSeconds > 0L) {
                    val diff = kotlin.math.abs(candidate.durationSeconds - targetDurationSec)
                    if (diff > 18L) return@mapNotNull null
                    durScore = when {
                        diff <= 3L -> 60
                        diff <= 8L -> 40
                        else -> 15
                    }
                }
                val savedBonus = if (candidate.isInSavedMessages) 25 else 0
                val audioTypeBonus = if (!candidate.isDocumentMedia) 15 else 5
                candidate to (durScore + savedBonus + audioTypeBonus)
            }
            .maxByOrNull { it.second }
            ?.first
    }

    suspend fun downloadFileToPath(
        fileId: Int,
        destinationFile: File,
        onCopying: (copiedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val accountId = activeAccountId
        runCatching {
            val done = CompletableDeferred<String>()
            var lastReported = -1L
            val report: (Long, Long) -> Unit = { dl, total ->
                val clamped = if (total > 0L) dl.coerceIn(0L, total) else dl.coerceAtLeast(0L)
                if (clamped != lastReported || (total > 0L && clamped >= total)) {
                    lastReported = clamped
                    onProgress(clamped, total)
                }
            }
            fileProgressListeners[fileId] = { downloaded, total, completedPath ->
                report(downloaded, total)
                if (!completedPath.isNullOrBlank() && !done.isCompleted) {
                    done.complete(completedPath)
                }
            }
            var pollJob: kotlinx.coroutines.Job? = null
            try {
                val initial = sendOn<TdApi.File>(accountId, TdApi.DownloadFile(fileId, 32, 0L, 0L, false))
                val initialTotal = initial.expectedSize.coerceAtLeast(initial.size)
                if (initial.local.downloadedSize > 0L || initialTotal > 0L) {
                    report(initial.local.downloadedSize, initialTotal)
                }

                val readyPath = if (initial.local.isDownloadingCompleted && initial.local.path.isNotBlank()) {
                    report(initialTotal.coerceAtLeast(initial.local.downloadedSize), initialTotal)
                    initial.local.path
                } else {
                    // Fallback GetFile poller ensures real-time progress even if TDLib coalesces UpdateFile ticks
                    pollJob = scope.launch {
                        while (!done.isCompleted) {
                            kotlinx.coroutines.delay(250L)
                            if (done.isCompleted) break
                            val polled = runCatching { sendOn<TdApi.File>(accountId, TdApi.GetFile(fileId)) }.getOrNull()
                                ?: continue
                            val total = polled.expectedSize.coerceAtLeast(polled.size)
                            report(polled.local.downloadedSize, total)
                            if (polled.local.isDownloadingCompleted && polled.local.path.isNotBlank() && !done.isCompleted) {
                                done.complete(polled.local.path)
                            }
                        }
                    }
                    done.await()
                }
                pollJob?.cancel()

                val source = File(readyPath)
                destinationFile.parentFile?.mkdirs()
                val sourceTotal = source.length().coerceAtLeast(1L)
                onCopying(0L, sourceTotal)
                var copied = 0L
                var lastCopyEmit = 0L
                val buffer = ByteArray(256 * 1024)
                source.inputStream().use { inp ->
                    destinationFile.outputStream().use { out ->
                        while (true) {
                            val read = inp.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            copied += read
                            val now = System.currentTimeMillis()
                            if (now - lastCopyEmit >= 120L || copied >= sourceTotal) {
                                lastCopyEmit = now
                                onCopying(copied, sourceTotal)
                            }
                        }
                    }
                }
                destinationFile
            } finally {
                pollJob?.cancel()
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
        val priority = if (backgroundPrefetchLowered) 1 else 16
        val file = sendOn<TdApi.File>(accountId, TdApi.DownloadFile(fileId, priority, offset, length.toLong(), true))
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
                cachedCloudChannelIds[accountId] = existing.id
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
                cachedCloudChannelIds[accountId] = chat.id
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
            cachedCloudChannelIds[accountId] = created.id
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
        cachedCloudChannelIds[accountId] = savedChat.id
        if (accountId == activeAccountId) _cloudChannel.value = fallbackInfo
        fallbackInfo
    }

    /**
     * Fetches media messages from the TeleTube Cloud channel (including files uploaded
     * outside this app via Telegram mobile/desktop), verifies any missing cached messages
     * against the server, and merges cleanly so messages deleted in Telegram disappear immediately.
     */
    suspend fun syncCloudChannelHistory(
        maxMessages: Int = 500
    ): Result<Int> = withContext(Dispatchers.IO) {
        val accountId = activeAccountId
        runCatching {
            if (accountAuthStates[accountId] !is TelegramAuthState.Ready) {
                return@runCatching 0
            }
            val target = ensureCloudChannel(accountId) ?: return@runCatching 0
            val collected = mutableListOf<TelegramIndexRecord>()
            val seenIds = HashSet<Long>()
            var fromMessageId = 0L
            var fetchedCount = 0
            var reachedEnd = false
            var scanFailed = false

            while (fetchedCount < maxMessages) {
                val batch = withTimeoutOrNull(8_000L) {
                    runCatching {
                        sendOn<TdApi.Messages>(
                            accountId,
                            TdApi.GetChatHistory().apply {
                                this.chatId = target.chatId
                                this.fromMessageId = fromMessageId
                                this.offset = 0
                                this.limit = 100
                                this.onlyLocal = false
                            }
                        )
                    }.getOrNull()
                }
                if (batch == null) {
                    scanFailed = true
                    break
                }

                val msgs = batch.messages.orEmpty()
                if (msgs.isEmpty()) {
                    reachedEnd = true
                    break
                }
                var progressed = false
                for (msg in msgs) {
                    if (msg.id > 0L && seenIds.add(msg.id)) {
                        progressed = true
                        fetchedCount++
                        if (msg.sendingState == null) {
                            parseCloudChannelMediaRecord(accountId, target.chatId, msg)?.let { collected += it }
                        }
                    }
                }
                val oldestId = msgs.minOfOrNull { it.id } ?: 0L
                if (!progressed || oldestId <= 0L || oldestId == fromMessageId) {
                    reachedEnd = true
                    break
                }
                fromMessageId = oldestId
            }

            // Verify any cached Cloud records missing from the scan against Telegram server directly
            // so deleted chat messages are never kept behind when paging limits or local cache interfere.
            val existingForChat = prefs?.getCloudChannelRecords(accountId, target.chatId).orEmpty()
            val confirmedDeletedIds = HashSet<Long>()
            if (!scanFailed) {
                val missingFromScan = existingForChat.filter { it.messageId > 0L && it.messageId !in seenIds }
                if (reachedEnd && fetchedCount < maxMessages) {
                    missingFromScan.forEach { confirmedDeletedIds += it.messageId }
                } else {
                    missingFromScan.take(50).forEach { candidate ->
                        val check = runCatching {
                            withTimeoutOrNull(3_000L) {
                                sendOn<TdApi.Message>(
                                    accountId,
                                    TdApi.GetMessage(target.chatId, candidate.messageId)
                                )
                            }
                        }
                        val verifiedMsg = check.getOrNull()
                        if (check.isFailure) {
                            // GetMessage throws 404 / "Message not found" when deleted from Telegram chat
                            confirmedDeletedIds += candidate.messageId
                        } else if (verifiedMsg != null && verifiedMsg.sendingState == null) {
                            parseCloudChannelMediaRecord(accountId, target.chatId, verifiedMsg)?.let { collected += it }
                            seenIds += verifiedMsg.id
                        }
                    }
                }
            }

            val pruneMissing = !scanFailed && (reachedEnd || fetchedCount < maxMessages)
            val totalSynced = prefs?.mergeCloudChannelRecords(
                accountId = accountId,
                chatId = target.chatId,
                remoteRecords = collected,
                pruneMissing = pruneMissing,
                confirmedDeletedMessageIds = confirmedDeletedIds
            ) ?: collected.size
            totalSynced
        }
    }

    private fun parseCloudChannelMediaRecord(
        accountId: String,
        chatId: Long,
        msg: TdApi.Message
    ): TelegramIndexRecord? {
        val mediaExts = setOf("mp3", "m4a", "flac", "opus", "ogg", "wav", "aac", "mp4", "mkv", "webm", "mov")
        val extracted = when (val c = msg.content) {
            is TdApi.MessageAudio -> {
                val fileName = c.audio.fileName.ifBlank {
                    val base = c.audio.title.ifBlank { "audio_${msg.id}" }
                    "$base.mp3"
                }
                val ext = fileName.substringAfterLast('.', "mp3").lowercase().ifBlank { "mp3" }
                val localPath = c.audio.audio.local.path.takeIf { c.audio.audio.local.isDownloadingCompleted && it.isNotBlank() }
                CloudParsedMedia(
                    fileName = fileName,
                    extension = ext,
                    sizeBytes = c.audio.audio.size.coerceAtLeast(c.audio.audio.expectedSize),
                    mimeType = c.audio.mimeType.ifBlank { "audio/mpeg" },
                    fileId = c.audio.audio.id,
                    remoteFileId = c.audio.audio.remote.id,
                    durationSec = c.audio.duration.toLong().takeIf { it > 0L },
                    cachedPath = localPath
                )
            }
            is TdApi.MessageVideo -> {
                val fileName = c.video.fileName.ifBlank { "video_${msg.id}.mp4" }
                val ext = fileName.substringAfterLast('.', "mp4").lowercase().ifBlank { "mp4" }
                val localPath = c.video.video.local.path.takeIf { c.video.video.local.isDownloadingCompleted && it.isNotBlank() }
                CloudParsedMedia(
                    fileName = fileName,
                    extension = ext,
                    sizeBytes = c.video.video.size.coerceAtLeast(c.video.video.expectedSize),
                    mimeType = c.video.mimeType.ifBlank { "video/mp4" },
                    fileId = c.video.video.id,
                    remoteFileId = c.video.video.remote.id,
                    durationSec = c.video.duration.toLong().takeIf { it > 0L },
                    cachedPath = localPath
                )
            }
            is TdApi.MessageDocument -> {
                val rawName = c.document.fileName.ifBlank { return null }
                val ext = rawName.substringAfterLast('.', "").lowercase()
                val mime = c.document.mimeType.lowercase()
                if (ext !in mediaExts && !mime.startsWith("audio/") && !mime.startsWith("video/")) {
                    return null
                }
                val localPath = c.document.document.local.path.takeIf { c.document.document.local.isDownloadingCompleted && it.isNotBlank() }
                CloudParsedMedia(
                    fileName = rawName,
                    extension = ext.ifBlank { if (mime.startsWith("video/")) "mp4" else "mp3" },
                    sizeBytes = c.document.document.size.coerceAtLeast(c.document.document.expectedSize),
                    mimeType = c.document.mimeType.ifBlank { "application/octet-stream" },
                    fileId = c.document.document.id,
                    remoteFileId = c.document.document.remote.id,
                    durationSec = null,
                    cachedPath = localPath
                )
            }
            else -> null
        } ?: return null

        return TelegramIndexRecord(
            id = "tg_${chatId}_${msg.id}",
            fileName = extracted.fileName,
            extension = extracted.extension,
            sizeBytes = extracted.sizeBytes,
            mimeType = extracted.mimeType,
            fileId = extracted.fileId,
            remoteFileId = extracted.remoteFileId,
            messageId = msg.id,
            chatId = chatId,
            uploadedAt = (msg.date.toLong() * 1000L).takeIf { it > 0L } ?: System.currentTimeMillis(),
            verified = extracted.remoteFileId.isNotBlank() || extracted.sizeBytes > 0L,
            durationSeconds = extracted.durationSec,
            cachedLocalPath = extracted.cachedPath,
            accountId = accountId
        )
    }

    private data class CloudParsedMedia(
        val fileName: String,
        val extension: String,
        val sizeBytes: Long,
        val mimeType: String,
        val fileId: Int,
        val remoteFileId: String,
        val durationSec: Long?,
        val cachedPath: String?
    )

    /**
     * Syncs YouTube, web, OR Telegram search downloads to the private TeleTube Cloud channel.
     * For Telegram search media, attempts an instant server-side copy (sendCopy = true) without
     * wasting mobile data; falls back to uploading localFile if forwarding is restricted.
     */
    fun cancelActiveUpload(trackingKey: String) {
        val fileId = activeUploadFileIds.remove(trackingKey) ?: return
        fileUploadProgressListeners.remove(fileId)
        sendAsyncOn(activeAccountId, TdApi.CancelPreliminaryUploadFile(fileId))
    }

    suspend fun copyOrUploadToCloudChannel(
        localFile: File?,
        fileName: String,
        isVideo: Boolean,
        sizeBytes: Long,
        sourceChatId: Long? = null,
        sourceMessageId: Long? = null,
        folderId: String? = null,
        trackingKey: String? = null,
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
                    _cloudChannelUpdated.tryEmit(target.chatId)
                    return@runCatching rec to target
                }
            }

            // Standard path (YouTube/web or protected Telegram channel): high-priority upload with live byte progress
            require(localFile != null && localFile.exists() && localFile.length() > 0L) {
                "Local file is missing or empty for cloud upload."
            }
            val uploaded = uploadLocalFileToChat(
                accountId = accountId,
                targetChatId = target.chatId,
                localFile = localFile,
                isVideo = isVideo,
                folderId = folderId,
                trackingKey = trackingKey,
                onProgress = onProgress
            )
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
        trackingKey: String?,
        onProgress: (Long, Long) -> Unit
    ): TelegramIndexRecord {
        val totalLen = localFile.length().coerceAtLeast(1L)
        val localInput = TdApi.InputFileLocal(localFile.absolutePath)
        val caption = TdApi.FormattedText("TeleTube · ${localFile.nameWithoutExtension}", emptyArray())

        // Use TDLib PreliminaryUploadFile at max priority (32) for faster multi-part upload + real byte progress
        val fileType: TdApi.FileType = if (isVideo) TdApi.FileTypeVideo() else TdApi.FileTypeAudio()
        val prelimFile = runCatching {
            sendOn<TdApi.File>(
                accountId,
                TdApi.PreliminaryUploadFile(localInput, fileType, 32)
            )
        }.getOrNull()

        var lastUploadedReported = -1L
        val reportUpload: (Long, Long) -> Unit = { up, tot ->
            val effectiveTotal = tot.coerceAtLeast(totalLen)
            val clamped = up.coerceIn(0L, effectiveTotal)
            if (clamped != lastUploadedReported || clamped >= effectiveTotal) {
                lastUploadedReported = clamped
                onProgress(clamped, effectiveTotal)
            }
        }

        val inputFile: TdApi.InputFile = if (prelimFile != null && prelimFile.id > 0) {
            trackingKey?.let { activeUploadFileIds[it] = prelimFile.id }
            val uploadDone = CompletableDeferred<Unit>()
            fileUploadProgressListeners[prelimFile.id] = { uploaded, total, isDone ->
                reportUpload(uploaded, total)
                if (isDone && !uploadDone.isCompleted) {
                    uploadDone.complete(Unit)
                }
            }
            var pollJob: kotlinx.coroutines.Job? = null
            try {
                val initTotal = prelimFile.expectedSize.coerceAtLeast(prelimFile.size).coerceAtLeast(totalLen)
                if (prelimFile.remote.uploadedSize > 0L) {
                    reportUpload(prelimFile.remote.uploadedSize, initTotal)
                }
                if (prelimFile.remote.isUploadingCompleted) {
                    reportUpload(totalLen, totalLen)
                } else {
                    // Fallback GetFile poller guarantees smooth live MB/s updates and prevents stalling at 100% Verifying
                    var lastProgressAt = System.currentTimeMillis()
                    var highestUploaded = prelimFile.remote.uploadedSize
                    pollJob = scope.launch {
                        while (!uploadDone.isCompleted) {
                            delay(250L)
                            if (uploadDone.isCompleted) break
                            val polled = runCatching { sendOn<TdApi.File>(accountId, TdApi.GetFile(prelimFile.id)) }.getOrNull()
                            if (polled != null) {
                                val polledTotal = polled.expectedSize.coerceAtLeast(polled.size).coerceAtLeast(totalLen)
                                if (polled.remote.uploadedSize > highestUploaded) {
                                    highestUploaded = polled.remote.uploadedSize
                                    lastProgressAt = System.currentTimeMillis()
                                }
                                reportUpload(polled.remote.uploadedSize, polledTotal)
                                if (polled.remote.isUploadingCompleted && !uploadDone.isCompleted) {
                                    uploadDone.complete(Unit)
                                    break
                                }
                            }
                            val idleMs = System.currentTimeMillis() - lastProgressAt
                            if (highestUploaded >= totalLen && idleMs >= 3_000L && !uploadDone.isCompleted) {
                                // Upload bytes reached 100% and stayed idle — proceed straight to SendMessage
                                uploadDone.complete(Unit)
                                break
                            }
                        }
                    }
                    withTimeoutOrNull(90_000L) { uploadDone.await() }
                }
            } finally {
                pollJob?.cancel()
                fileUploadProgressListeners.remove(prelimFile.id)
                trackingKey?.let { activeUploadFileIds.remove(it) }
            }
            TdApi.InputFileId(prelimFile.id)
        } else {
            localInput
        }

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

        val fallbackFileId = when (val c = sent.content) {
            is TdApi.MessageVideo -> c.video.video.id
            is TdApi.MessageAudio -> c.audio.audio.id
            else -> 0
        }
        val deferred = CompletableDeferred<TdApi.Message>()
        pendingUploads[sent.id] = deferred

        var fallbackPollJob: kotlinx.coroutines.Job? = null
        if (prelimFile == null && fallbackFileId > 0) {
            trackingKey?.let { activeUploadFileIds[it] = fallbackFileId }
            fileUploadProgressListeners[fallbackFileId] = { uploaded, total, _ ->
                reportUpload(uploaded, total)
            }
            if (sent.sendingState != null) {
                fallbackPollJob = scope.launch {
                    while (!deferred.isCompleted) {
                        delay(250L)
                        if (deferred.isCompleted) break
                        val polled = runCatching { sendOn<TdApi.File>(accountId, TdApi.GetFile(fallbackFileId)) }.getOrNull()
                            ?: continue
                        val polledTotal = polled.expectedSize.coerceAtLeast(polled.size).coerceAtLeast(totalLen)
                        reportUpload(polled.remote.uploadedSize, polledTotal)
                    }
                }
            }
        }

        val finalized = try {
            if (sent.sendingState == null) {
                sent
            } else {
                // Fast bounded server-ack wait with active GetMessage polling so uploads never stall in Verifying
                var acked: TdApi.Message? = null
                val deadlineMs = System.currentTimeMillis() + 12_000L
                while (System.currentTimeMillis() < deadlineMs && !deferred.isCompleted) {
                    val waitChunk = withTimeoutOrNull(750L) { deferred.await() }
                    if (waitChunk != null) {
                        acked = waitChunk
                        break
                    }
                    val fetched = runCatching {
                        sendOn<TdApi.Message>(accountId, TdApi.GetMessage(targetChatId, sent.id))
                    }.getOrNull()
                    if (fetched != null && fetched.sendingState == null) {
                        acked = fetched
                        break
                    }
                    acked = fetched ?: acked
                }
                acked ?: if (deferred.isCompleted) runCatching { deferred.getCompleted() }.getOrNull() ?: sent else sent
            }
        } finally {
            pendingUploads.remove(sent.id)
            fallbackPollJob?.cancel()
            if (prelimFile == null && fallbackFileId > 0) {
                fileUploadProgressListeners.remove(fallbackFileId)
                trackingKey?.let { activeUploadFileIds.remove(it) }
            }
        }

        val record = buildRecordFromMessage(
            accountId = accountId,
            chatId = targetChatId,
            finalized = finalized,
            fallbackFileName = localFile.name,
            localLength = localFile.length(),
            folderId = folderId
        )
        onProgress(totalLen, totalLen)
        prefs?.upsertTelegramIndexRecord(record)
        _cloudChannelUpdated.tryEmit(targetChatId)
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
            is TdApi.MessageDocument -> UploadMeta(
                c.document.document.id,
                c.document.document.remote.id,
                c.document.document.size.coerceAtLeast(c.document.document.expectedSize),
                c.document.mimeType.ifBlank { "application/octet-stream" },
                null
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
