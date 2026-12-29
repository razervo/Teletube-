package com.teletube.app.engine

import android.content.Context
import android.os.Build
import com.teletube.app.BuildConfig
import com.teletube.app.data.TeleTubePreferences
import com.teletube.app.model.TelegramAuthState
import com.teletube.app.model.TelegramIndexRecord
import com.teletube.app.model.TelegramMediaFilter
import com.teletube.app.model.TelegramMediaResult
import com.teletube.app.model.TelegramSearchScope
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
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * TDLib (MTProto) client for TeleTube:
 * - Zero Bot API setup: users sign in exclusively with Phone Number + OTP (+ optional 2FA password).
 * - Uses developer-level TELEGRAM_API_ID / TELEGRAM_API_HASH injected at build time.
 * - Searches MP3/Audio and Video across Saved Messages, personal chats/channels, and global Telegram.
 * - Streams files via partial byte downloads and uploads up to 2 GB directly to Saved Messages.
 */
object TdLibManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var client: Client? = null

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var prefs: TeleTubePreferences? = null

    @Volatile
    private var myUserId: Long = 0L

    private val _authState = MutableStateFlow<TelegramAuthState>(TelegramAuthState.Initializing)
    val authState: StateFlow<TelegramAuthState> = _authState.asStateFlow()

    private val fileProgressListeners = ConcurrentHashMap<Int, (Long, Long, String?) -> Unit>()
    private val pendingUploads = ConcurrentHashMap<Long, CompletableDeferred<TdApi.Message>>()
    private val chatTitleCache = ConcurrentHashMap<Long, String>()

    fun isBuildConfigured(): Boolean =
        BuildConfig.TELEGRAM_API_ID > 0 && BuildConfig.TELEGRAM_API_HASH.isNotBlank()

    fun initialize(context: Context) {
        if (client != null) return
        appContext = context.applicationContext
        prefs = TeleTubePreferences(context.applicationContext)

        if (!isBuildConfigured()) {
            _authState.value = TelegramAuthState.UnconfiguredBuild
            return
        }

        client = Client.create(
            { obj -> handleUpdate(obj) },
            { err ->
                _authState.value = TelegramAuthState.Error(
                    err.message ?: "Unexpected Telegram client error."
                )
            },
            { _ -> }
        )
    }

    private fun handleUpdate(obj: TdApi.Object) {
        when (obj) {
            is TdApi.UpdateAuthorizationState -> handleAuthState(obj.authorizationState)
            is TdApi.UpdateFile -> {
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

    private fun handleAuthState(state: TdApi.AuthorizationState) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                val ctx = appContext ?: return
                val dbDir = File(ctx.filesDir, "tdlib_db").apply { mkdirs() }
                val filesDir = File(ctx.cacheDir, "tdlib_files").apply { mkdirs() }
                val dbKey = prefs?.getOrCreateTdLibDbKey() ?: ByteArray(32)
                sendAsync(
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
                _authState.value = TelegramAuthState.WaitPhoneNumber
            }
            is TdApi.AuthorizationStateWaitCode -> {
                val info = state.codeInfo
                val codeLength = when (val type = info.type) {
                    is TdApi.AuthenticationCodeTypeTelegramMessage -> type.length
                    is TdApi.AuthenticationCodeTypeSms -> type.length
                    else -> 5
                }
                _authState.value = TelegramAuthState.WaitCode(
                    maskedPhone = maskPhone(info.phoneNumber),
                    codeLength = codeLength,
                    resendTimeoutSec = info.timeout.coerceAtLeast(30)
                )
            }
            is TdApi.AuthorizationStateWaitPassword -> {
                _authState.value = TelegramAuthState.WaitPassword(
                    passwordHint = state.passwordHint.orEmpty()
                )
            }
            is TdApi.AuthorizationStateReady -> {
                scope.launch {
                    val me = runCatching { send<TdApi.User>(TdApi.GetMe()) }.getOrNull()
                    if (me != null) {
                        myUserId = me.id
                        val fullName = listOf(me.firstName, me.lastName)
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                            .ifBlank { "Telegram User" }
                        val username = me.usernames?.activeUsernames?.firstOrNull()
                        _authState.value = TelegramAuthState.Ready(
                            TelegramUserProfile(
                                userId = me.id,
                                displayName = fullName,
                                username = username,
                                maskedPhone = maskPhone(me.phoneNumber)
                            )
                        )
                    }
                }
            }
            is TdApi.AuthorizationStateClosing,
            is TdApi.AuthorizationStateLoggingOut -> {
                _authState.value = TelegramAuthState.Initializing
            }
            is TdApi.AuthorizationStateClosed -> {
                client = null
                myUserId = 0L
                _authState.value = if (isBuildConfigured()) {
                    TelegramAuthState.WaitPhoneNumber
                } else {
                    TelegramAuthState.UnconfiguredBuild
                }
            }
            else -> Unit
        }
    }

    suspend fun submitPhoneNumber(phone: String): Result<Unit> = runCatching {
        val cleaned = phone.trim()
        require(cleaned.length >= 7) { "Enter a valid phone number with country code (e.g. +1...)." }
        val settings = TdApi.PhoneNumberAuthenticationSettings()
        send<TdApi.Ok>(TdApi.SetAuthenticationPhoneNumber(cleaned, settings))
        Unit
    }.onFailure { err ->
        _authState.value = TelegramAuthState.Error(
            message = humanizeTdError(err.message),
            fallbackState = TelegramAuthState.WaitPhoneNumber
        )
    }

    suspend fun submitOtpCode(code: String): Result<Unit> = runCatching {
        val cleaned = code.trim()
        require(cleaned.length >= 4) { "Enter the verification code sent by Telegram." }
        send<TdApi.Ok>(TdApi.CheckAuthenticationCode(cleaned))
        Unit
    }.onFailure { err ->
        val current = _authState.value
        _authState.value = TelegramAuthState.Error(
            message = humanizeTdError(err.message),
            fallbackState = current as? TelegramAuthState.WaitCode ?: TelegramAuthState.WaitPhoneNumber
        )
    }

    suspend fun resendCode(): Result<Unit> = runCatching {
        send<TdApi.Ok>(TdApi.ResendAuthenticationCode())
        Unit
    }

    suspend fun submitTwoFactorPassword(password: String): Result<Unit> = runCatching {
        require(password.isNotEmpty()) { "Enter your Telegram cloud password." }
        send<TdApi.Ok>(TdApi.CheckAuthenticationPassword(password))
        Unit
    }.onFailure { err ->
        _authState.value = TelegramAuthState.Error(
            message = humanizeTdError(err.message),
            fallbackState = _authState.value as? TelegramAuthState.WaitPassword
        )
    }

    fun editPhoneNumber() {
        _authState.value = TelegramAuthState.WaitPhoneNumber
    }

    suspend fun logOut(): Result<Unit> = runCatching {
        send<TdApi.Ok>(TdApi.LogOut())
        myUserId = 0L
    }

    /**
     * Search MP3/audio and Video files across Saved Messages, joined chats/channels,
     * or global public Telegram messages.
     */
    suspend fun searchMedia(
        query: String,
        filter: TelegramMediaFilter,
        scopeMode: TelegramSearchScope,
        limit: Int = 30
    ): Result<List<TelegramMediaResult>> = withContext(Dispatchers.IO) {
        runCatching {
            require(_authState.value is TelegramAuthState.Ready) {
                "Sign in with your Telegram phone number to search MP3 and video files."
            }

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

            val results = mutableListOf<TelegramMediaResult>()
            val perFilterLimit = (limit / filters.size).coerceAtLeast(15)

            for (tdFilter in filters) {
                val messages = if (scopeMode == TelegramSearchScope.MY_CHATS_AND_SAVED) {
                    val found = send<TdApi.FoundMessages>(
                        TdApi.SearchMessages().apply {
                            this.chatList = TdApi.ChatListMain()
                            this.query = query.trim()
                            this.offset = ""
                            this.limit = perFilterLimit
                            this.filter = tdFilter
                            this.minDate = 0
                            this.maxDate = 0
                        }
                    )
                    found.messages.toList()
                } else {
                    val found = send<TdApi.FoundMessages>(
                        TdApi.SearchMessages().apply {
                            this.chatList = null
                            this.query = query.trim()
                            this.offset = ""
                            this.limit = perFilterLimit
                            this.filter = tdFilter
                            this.minDate = 0
                            this.maxDate = 0
                        }
                    )
                    found.messages.toList()
                }

                for (msg in messages) {
                    mapMessageToMediaResult(msg, existingKeys)?.let { results += it }
                }
            }

            results.distinctBy { "${it.chatId}:${it.messageId}" }
                .sortedByDescending { it.dateEpochSeconds }
        }
    }

    private suspend fun mapMessageToMediaResult(
        msg: TdApi.Message,
        existingKeys: Set<String>
    ): TelegramMediaResult? {
        val chatTitle = resolveChatTitle(msg.chatId)
        val isSaved = myUserId != 0L && msg.chatId == myUserId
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
                    alreadyInLibrary = existingKeys.contains("${msg.chatId}:${msg.id}")
                )
            }
            else -> null
        }
    }

    private suspend fun resolveChatTitle(chatId: Long): String {
        chatTitleCache[chatId]?.let { return it }
        return runCatching {
            val chat = send<TdApi.Chat>(TdApi.GetChat(chatId))
            chat.title.also { chatTitleCache[chatId] = it }
        }.getOrDefault("Telegram")
    }

    /**
     * Download a Telegram media file in full (up to 2 GB via TDLib) with live progress callback.
     */
    suspend fun downloadFileToPath(
        fileId: Int,
        destinationFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val done = CompletableDeferred<String>()
            fileProgressListeners[fileId] = { downloaded, total, completedPath ->
                onProgress(downloaded, total)
                if (!completedPath.isNullOrBlank() && !done.isCompleted) {
                    done.complete(completedPath)
                }
            }
            try {
                val initial = send<TdApi.File>(TdApi.DownloadFile(fileId, 32, 0L, 0L, false))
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
        sendAsync(TdApi.CancelDownloadFile(fileId, false))
        fileProgressListeners.remove(fileId)
    }

    /**
     * Read a byte range for Media3 streaming DataSource (downloads chunk on demand via TDLib).
     */
    suspend fun readStreamChunk(fileId: Int, offset: Long, length: Int): ByteArray {
        val file = send<TdApi.File>(TdApi.DownloadFile(fileId, 16, offset, length.toLong(), true))
        val part = send<TdApi.Data>(TdApi.ReadFilePart(file.id, offset, length.toLong()))
        return part.data
    }

    suspend fun getFileTotalSize(fileId: Int): Long = runCatching {
        val file = send<TdApi.File>(TdApi.GetFile(fileId))
        file.size.coerceAtLeast(file.expectedSize)
    }.getOrDefault(0L)

    /**
     * Upload a local audio/video file straight to the user's private Saved Messages (up to 2 GB).
     * Verifies completion via UpdateMessageSendSucceeded and remote file size match.
     */
    suspend fun uploadToSavedMessages(
        localFile: File,
        isVideo: Boolean,
        folderId: String? = null,
        onProgress: (uploadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Result<TelegramIndexRecord> = withContext(Dispatchers.IO) {
        runCatching {
            require(_authState.value is TelegramAuthState.Ready && myUserId != 0L) {
                "Sign in to Telegram first to sync files to Saved Messages."
            }
            require(localFile.exists() && localFile.length() > 0L) {
                "Local file is missing or empty."
            }

            val savedChat = send<TdApi.Chat>(TdApi.CreatePrivateChat(myUserId, false))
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

            val sent = send<TdApi.Message>(
                TdApi.SendMessage().apply {
                    chatId = savedChat.id
                    inputMessageContent = content
                }
            )
            onProgress(localFile.length() / 2, localFile.length())

            val deferred = CompletableDeferred<TdApi.Message>()
            pendingUploads[sent.id] = deferred
            val finalized = if (sent.sendingState == null) sent else deferred.await()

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
                else -> error("Unexpected Telegram message content after upload.")
            }

            val minExpected = (localFile.length() * 0.98).toLong()
            val verified = finalized.id > 0L &&
                remoteId.isNotBlank() &&
                (reportedSize == 0L || reportedSize >= minExpected)

            onProgress(localFile.length(), localFile.length())

            val record = TelegramIndexRecord(
                id = "tg_${savedChat.id}_${finalized.id}",
                fileName = localFile.name,
                extension = localFile.extension.lowercase(),
                sizeBytes = localFile.length(),
                mimeType = mimeType,
                fileId = tgFileId,
                remoteFileId = remoteId,
                messageId = finalized.id,
                chatId = savedChat.id,
                uploadedAt = System.currentTimeMillis(),
                verified = verified,
                durationSeconds = durationSec,
                folderId = folderId
            )
            prefs?.upsertTelegramIndexRecord(record)
            record
        }
    }

    private data class UploadMeta(
        val fileId: Int,
        val remoteId: String,
        val reportedSize: Long,
        val mimeType: String,
        val durationSec: Long?
    )

    private fun sendAsync(function: TdApi.Function<*>) {
        client?.send(function) { }
    }

    private suspend inline fun <reified T : TdApi.Object> send(function: TdApi.Function<T>): T =
        suspendCancellableCoroutine { cont ->
            val active = client ?: run {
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
            msg.contains("FLOOD_WAIT", true) -> "Too many attempts. Please wait a moment and try again."
            msg.isBlank() -> "Telegram request failed. Check your connection and try again."
            else -> msg
        }
    }
}
