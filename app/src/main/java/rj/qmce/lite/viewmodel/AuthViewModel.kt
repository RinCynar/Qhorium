package rj.qmce.lite.viewmodel

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import rj.qmce.lite.util.QmceLog
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tencent.qphone.base.remote.SimpleAccount
import com.tencent.qqnt.account.wtlogin.QrWtLoginExtObserver
import com.tencent.qqnt.account.wtlogin.api.IWtLoginService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import mqq.app.AppRuntime
import mqq.app.MobileQQ
import oicq.wlogin_sdk.tools.ErrMsg
import rj.qmce.lite.BuildConfig
import rj.qmce.lite.R
import rj.qmce.lite.QmceApplication
import rj.qmce.lite.data.LoginPrefs
import rj.qmce.lite.kernel.KernelBridge
import rj.qmce.lite.notify.QmceNotifyLifecycle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.tencent.qphone.base.util.BaseApplication

class AuthViewModel : ViewModel() {

    companion object {
        private const val TAG = "QMCE"
        private const val LOGIN_APP_ID = 537282233
        private const val SERVICE_INIT_TIMEOUT_MS = 18_000L
        private const val FETCH_TIMEOUT_MS = 12_000L
        private const val CALLBACK_TIMEOUT_MS = 35_000L
        /** Explicit type=3 failures may retry once (2 total sends). Pure watchdog timeout does not. */
        private const val MAX_TICKET_ATTEMPTS = 2
        private const val TICKET_RETRY_DELAY_MS = 1_500L
        private const val MAX_QR_FETCH_ATTEMPTS = 3
        private const val QR_FETCH_RETRY_DELAY_MS = 1_000L
    }

    sealed interface LoginUiState {
        data object Idle : LoginUiState
        data object Preparing : LoginUiState
        data object RequestingQr : LoginUiState
        data object QrReady : LoginUiState
        /** Phone scanned QR; waiting for confirmation on phone (ret=53). */
        data object WaitingPhoneConfirm : LoginUiState
        data object ExchangingTicket : LoginUiState
        data object Binding : LoginUiState
        /** Ticket exchanged and bound; user must accept agreements before enter. */
        data object AwaitingAgreement : LoginUiState
        data class Error(val message: String) : LoginUiState
        data object Expired : LoginUiState
    }

    private data class LoginServices(
        val runtime: AppRuntime,
        val wtService: IWtLoginService,
    )

    private val _qrBitmap = MutableStateFlow<Bitmap?>(null)
    val qrBitmap: StateFlow<Bitmap?> = _qrBitmap

    private val _statusText = MutableStateFlow(text(R.string.login_status_uninitialized))
    val statusText: StateFlow<String> = _statusText

    private val _qrRemainingSec = MutableStateFlow(0L)
    val qrRemainingSec: StateFlow<Long> = _qrRemainingSec

    private val _loginUiState = MutableStateFlow<LoginUiState>(LoginUiState.Idle)
    val loginUiState: StateFlow<LoginUiState> = _loginUiState

    private val _logText = MutableStateFlow("")
    val logText: StateFlow<String> = _logText

    private val _scannedAccount = MutableStateFlow<String?>(null)
    val scannedAccount: StateFlow<String?> = _scannedAccount

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy

    private val _loginResult = MutableSharedFlow<Pair<String, SimpleAccount>>()
    val loginResult: SharedFlow<Pair<String, SimpleAccount>> = _loginResult

    private val serviceInitMutex = Mutex()
    private var appRuntime: AppRuntime? = null
    private var wtService: IWtLoginService? = null
    private var loginObserver: QrWtLoginExtObserver? = null
    private var observerRuntime: AppRuntime? = null
    private var buildTime = 0L
    private var expireTimeSec = 0L
    private var queryTimeSec = 5L
    private var remainingSec = 0L
    private var pollJob: Job? = null
    private var callbackWatchdogJob: Job? = null
    private var ticketRetryJob: Job? = null
    private var ticketAccount: String? = null
    private var ticketAttempt = 0
    private var requestGeneration = 0L
    private var agreementsAccepted = false

    fun initWtService() {
        viewModelScope.launch {
            val services = awaitLoginServices()
            if (services != null) {
                if (_loginUiState.value == LoginUiState.Idle) {
                    _statusText.value = text(R.string.login_status_ready)
                }
                appendLog("runtime ready=${services.runtime}, service=${services.wtService.javaClass.name}")
            } else if (_loginUiState.value == LoginUiState.Idle) {
                _statusText.value = text(R.string.login_service_not_ready)
            }
        }
    }

    fun fetchQrCode() {
        val generation = beginRequest()
        viewModelScope.launch {
            setState(LoginUiState.Preparing, text(R.string.login_status_preparing), busy = true)
            var services: LoginServices? = null
            for (attempt in 1..MAX_QR_FETCH_ATTEMPTS) {
                if (!isCurrent(generation)) return@launch
                if (attempt > 1) {
                    appendLog("fetchQr retry attempt=$attempt")
                    delay(QR_FETCH_RETRY_DELAY_MS)
                }
                services = awaitLoginServices()
                if (services != null) break
                if (attempt == MAX_QR_FETCH_ATTEMPTS) {
                    failRequest(
                        generation,
                        text(R.string.login_service_init_timeout),
                        detail = "awaitLoginServices timed out after ${SERVICE_INIT_TIMEOUT_MS}ms",
                    )
                    return@launch
                }
            }
            val readyServices = services ?: return@launch

            setState(LoginUiState.RequestingQr, text(R.string.login_status_requesting_qr), busy = true)
            val observer = makeObserver(generation)
            loginObserver = observer
            val registered = runCatching {
                readyServices.runtime.registObserver(observer)
                observerRuntime = readyServices.runtime
            }
                .onFailure {
                    QmceLog.e(TAG, "auth: registObserver failed gen=$generation", it)
                    appendLog(text(R.string.login_observer_register_failed, it.message.orEmpty()))
                }
                .isSuccess
            if (!registered || !isCurrent(generation)) {
                if (isCurrent(generation)) {
                    failRequest(
                        generation,
                        text(R.string.login_service_init_failed),
                        detail = "registObserver failed gen=$generation",
                    )
                }
                return@launch
            }

            for (attempt in 1..MAX_QR_FETCH_ATTEMPTS) {
                if (!isCurrent(generation)) return@launch
                if (attempt > 1) {
                    appendLog("fetchQr retry attempt=$attempt")
                    delay(QR_FETCH_RETRY_DELAY_MS)
                }
                val fetchResult = withTimeoutOrNull(FETCH_TIMEOUT_MS) {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            readyServices.wtService.fetchCodeSigVerifyLogin(LOGIN_APP_ID, null)
                        }
                    }
                }
                if (!isCurrent(generation)) return@launch
                when {
                    fetchResult == null -> {
                        if (attempt < MAX_QR_FETCH_ATTEMPTS) continue
                        failRequest(
                            generation,
                            text(R.string.login_qr_request_timeout),
                            detail = "fetchCodeSigVerifyLogin timed out after ${FETCH_TIMEOUT_MS}ms appId=$LOGIN_APP_ID",
                        )
                    }
                    fetchResult.isFailure -> {
                        if (attempt < MAX_QR_FETCH_ATTEMPTS) continue
                        failRequest(
                            generation,
                            text(R.string.login_qr_request_exception, fetchResult.exceptionOrNull()?.message ?: text(R.string.login_fetch_qr_error_unknown)),
                            detail = "fetchCodeSigVerifyLogin threw",
                            throwable = fetchResult.exceptionOrNull(),
                        )
                    }
                    fetchResult.getOrThrow() != 0 -> {
                        if (attempt < MAX_QR_FETCH_ATTEMPTS) continue
                        failRequest(
                            generation,
                            text(R.string.login_qr_request_failed, fetchResult.getOrThrow()),
                            detail = "fetchCodeSigVerifyLogin ret=${fetchResult.getOrThrow()} appId=$LOGIN_APP_ID",
                        )
                    }
                    else -> {
                        appendLog("fetch=${fetchResult.getOrThrow()}")
                        armCallbackWatchdog(generation, text(R.string.login_qr_callback_timeout))
                        return@launch
                    }
                }
            }
        }
    }

    fun reset() {
        invalidateRequest(clearQr = true)
        _logText.value = ""
        _scannedAccount.value = null
        agreementsAccepted = false
        pendingLoginResult = null
        buildTime = 0L
        expireTimeSec = 0L
        remainingSec = 0L
        _qrRemainingSec.value = 0L
        _statusText.value = if (wtService != null) text(R.string.login_status_ready) else text(R.string.login_status_uninitialized)
        _loginUiState.value = LoginUiState.Idle
        _isBusy.value = false
    }

    /** User accepted agreements; emit login result to enter main UI (same process). */
    fun confirmLogin() {
        agreementsAccepted = true
        val pending = pendingLoginResult
        if (pending != null) {
            viewModelScope.launch {
                if (!KernelBridge.areCoreServicesReady()) {
                    setState(
                        LoginUiState.Error(text(R.string.login_session_not_ready)),
                        text(R.string.login_session_not_ready),
                        busy = false,
                    )
                    return@launch
                }
                setState(LoginUiState.Binding, text(R.string.login_status_binding), busy = true)
                _loginResult.emit(pending)
                pendingLoginResult = null
            }
        } else {
            setState(LoginUiState.WaitingPhoneConfirm, text(R.string.login_waiting_phone_confirm_accepted), busy = false)
        }
    }

    private var pendingLoginResult: Pair<String, SimpleAccount>? = null

    private suspend fun awaitLoginServices(): LoginServices? = serviceInitMutex.withLock {
        val cachedRuntime = appRuntime
        val cachedService = wtService
        if (cachedRuntime != null && cachedService != null && isRuntimeRunning(cachedRuntime)) {
            return@withLock LoginServices(cachedRuntime, cachedService)
        }

        var resolved: LoginServices? = null
        withTimeoutOrNull(SERVICE_INIT_TIMEOUT_MS) {
            while (resolved == null) {
                val runtime = withContext(Dispatchers.IO) {
                    runCatching { MobileQQ.sMobileQQ?.waitAppRuntime() }.getOrNull()
                        ?: QmceApplication.ensureRuntime()
                }
                val service = runtime?.let {
                    runCatching {
                        it.getRuntimeService(
                            IWtLoginService::class.java,
                            ""
                        )
                    }.getOrNull()
                }
                if (runtime != null && service != null && isRuntimeRunning(runtime)) {
                    resolved = LoginServices(runtime, service)
                } else {
                    delay(250L)
                }
            }
        }
        resolved?.also {
            appRuntime = it.runtime
            wtService = it.wtService
        }
        resolved
    }

    private fun isRuntimeRunning(runtime: AppRuntime): Boolean =
        runCatching { runtime.isRunning }.getOrDefault(false)

    private fun beginRequest(): Long {
        invalidateRequest(clearQr = true)
        agreementsAccepted = false
        _scannedAccount.value = null
        requestGeneration += 1L
        return requestGeneration
    }

    private fun invalidateRequest(clearQr: Boolean) {
        requestGeneration += 1L
        pollJob?.cancel()
        pollJob = null
        callbackWatchdogJob?.cancel()
        callbackWatchdogJob = null
        ticketRetryJob?.cancel()
        ticketRetryJob = null
        ticketAccount = null
        ticketAttempt = 0
        unregisterLoginObserver()
        if (clearQr) _qrBitmap.value = null
    }

    private fun isCurrent(generation: Long): Boolean = requestGeneration == generation

    private fun setState(state: LoginUiState, status: String, busy: Boolean) {
        _loginUiState.value = state
        _statusText.value = status
        _isBusy.value = busy
    }

    private fun failRequest(
        generation: Long,
        message: String,
        detail: String? = null,
        throwable: Throwable? = null,
    ) {
        if (!isCurrent(generation)) return
        val logMsg = buildString {
            append("auth fail gen=$generation status=\"$message\"")
            if (!detail.isNullOrBlank()) append(" detail=$detail")
            append(" ui=${_loginUiState.value} wt=${wtService != null} runtime=${appRuntime != null}")
        }
        if (throwable != null) {
            QmceLog.e(TAG, logMsg, throwable)
        } else {
            QmceLog.e(TAG, logMsg)
        }
        appendLog(message)
        invalidateRequest(clearQr = false)
        QmceApplication.endLoginTransition()
        _loginUiState.value = LoginUiState.Error(message)
        _statusText.value = message
        _isBusy.value = false
        viewModelScope.launch {
            resetFailedLoginSession()
        }
    }

    private fun expireRequest(generation: Long) {
        if (!isCurrent(generation)) return
        appendLog(text(R.string.login_qr_expired_status))
        invalidateRequest(clearQr = false)
        _loginUiState.value = LoginUiState.Expired
        _statusText.value = text(R.string.login_qr_expired_status)
        _qrRemainingSec.value = 0L
        _isBusy.value = false
    }

    private fun armCallbackWatchdog(generation: Long, message: String) {
        callbackWatchdogJob?.cancel()
        callbackWatchdogJob = viewModelScope.launch {
            delay(CALLBACK_TIMEOUT_MS)
            if (isCurrent(generation)) failRequest(generation, message)
        }
    }

    private fun armTicketCallbackWatchdog(generation: Long) {
        callbackWatchdogJob?.cancel()
        callbackWatchdogJob = viewModelScope.launch {
            delay(CALLBACK_TIMEOUT_MS)
            if (isCurrent(generation) && _loginUiState.value == LoginUiState.ExchangingTicket) {
                // Same QR sig is effectively one-shot; retrying without a fresh code rarely helps.
                failRequest(
                    generation,
                    text(R.string.login_ticket_timeout),
                    detail = "type=3 watchdog after ${CALLBACK_TIMEOUT_MS}ms " +
                        "attempt=$ticketAttempt transition=${QmceApplication.isLoginTransitionActive()} " +
                        "observer=${loginObserver != null} runtime=$appRuntime",
                )
            }
        }
    }

    private fun requestTicket(generation: Long) {
        if (!isCurrent(generation)) return
        val account = ticketAccount
        val service = wtService
        if (account.isNullOrBlank()) {
            failRequest(generation, text(R.string.login_account_missing))
            return
        }
        if (service == null) {
            failRequest(generation, text(R.string.login_service_disconnected))
            return
        }

        ticketAttempt += 1
        val attempt = ticketAttempt
        val observer = loginObserver
        setState(
            LoginUiState.ExchangingTicket,
            if (attempt == 1) {
                text(R.string.login_ticket_exchanging)
            } else {
                text(R.string.login_ticket_retrying, attempt, MAX_TICKET_ATTEMPTS)
            },
            busy = true,
        )
        QmceLog.d(
            TAG,
            "auth: requestTicket attempt=$attempt account=$account " +
                "transition=${QmceApplication.isLoginTransitionActive()} " +
                "observer=${observer != null} runtime=$appRuntime",
        )
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                // Prefer the registered observer on the Intent; null falls back to class notify.
                runCatching { service.getStWithQrSig(account, LOGIN_APP_ID, observer) }
            }
            if (!isCurrent(generation)) return@launch
            val immediateRet = result.getOrNull()
            when {
                result.isFailure -> scheduleTicketRetry(
                    generation,
                    text(R.string.login_ticket_exception, result.exceptionOrNull()?.message ?: text(R.string.login_fetch_qr_error_unknown)),
                )

                immediateRet != 0 -> scheduleTicketRetry(
                    generation,
                    text(R.string.login_ticket_failed, immediateRet ?: 0),
                )

                _loginUiState.value == LoginUiState.ExchangingTicket && ticketAttempt == attempt -> {
                    appendLog("换票请求已发送 attempt=$attempt")
                    armTicketCallbackWatchdog(generation)
                }
            }
        }
    }

    private fun scheduleTicketRetry(generation: Long, reason: String) {
        if (!isCurrent(generation)) return
        callbackWatchdogJob?.cancel()
        if (ticketAttempt >= MAX_TICKET_ATTEMPTS) {
            failRequest(generation, text(R.string.login_ticket_retry_final, reason))
            return
        }
        appendLog(text(R.string.login_ticket_retry_status, reason, ticketAttempt + 1, MAX_TICKET_ATTEMPTS))
        _statusText.value = text(R.string.login_ticket_retry_status, reason, ticketAttempt + 1, MAX_TICKET_ATTEMPTS)
        _isBusy.value = true
        ticketRetryJob?.cancel()
        ticketRetryJob = viewModelScope.launch {
            delay(TICKET_RETRY_DELAY_MS)
            if (isCurrent(generation)) requestTicket(generation)
        }
    }

    private fun startPolling(service: IWtLoginService, generation: Long) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive && isCurrent(generation)) {
                val elapsed = System.currentTimeMillis() - buildTime
                if (expireTimeSec > 0 && elapsed >= expireTimeSec * 1000L) {
                    expireRequest(generation)
                    return@launch
                }
                if (expireTimeSec > 0 && _loginUiState.value == LoginUiState.QrReady) {
                    remainingSec = ((expireTimeSec * 1000L - elapsed) / 1000L).coerceAtLeast(0L)
                    _qrRemainingSec.value = remainingSec
                    _statusText.value = text(R.string.login_qr_scan_status, remainingSec)
                }
                val queryRet = withContext(Dispatchers.IO) {
                    runCatching { service.queryCodeResult(null) }.getOrDefault(-1)
                }
                if (queryRet != 0) appendLog("query=$queryRet")
                delay(queryTimeSec.coerceAtLeast(1L) * 1000L)
            }
        }
    }

    private fun makeObserver(generation: Long): QrWtLoginExtObserver =
        object : QrWtLoginExtObserver() {
            // IMPORTANT: The SDK's QrWtLoginExtObserver.onReceive() dispatches callbacks
            // via obfuscated JVM method names (a, b, c, d). However qq-sdk.jar's Kotlin
            // metadata incorrectly advertises the readable names (OnFetchCodeSig, etc.)
            // as the JVM names. The Kotlin compiler trusts the metadata and generates
            // override methods with those readable names, which are NEVER called at runtime.
            //
            // Fix: Override onReceive() ourselves and manually unpack the Bundle, completely
            // bypassing the SDK's broken dispatch. Bundle keys confirmed from javap + logcat.

            override fun onReceive(type: Int, isSuccess: Boolean, data: Bundle?) {
                val keys = data?.keySet()?.joinToString(",") ?: ""
                QmceLog.d(TAG, "auth observer type=$type success=$isSuccess keys=$keys")
                // Do NOT call super.onReceive() — it would dispatch to a/b/c/d which are no-ops.
                if (data == null) {
                    // type=0 with null bundle: treat as generic error
                    viewModelScope.launch {
                        failRequest(
                            generation,
                            text(R.string.login_service_error),
                            detail = "observer onReceive type=$type success=$isSuccess data=null",
                        )
                    }
                    return
                }
                when (type) {
                    0 -> {
                        // OnException: failure/error from the login service
                        val error = data.getString("error").orEmpty()
                        viewModelScope.launch {
                            failRequest(
                                generation,
                                error.takeIf { it.isNotBlank() } ?: text(R.string.login_service_error),
                                detail = "observer OnException type=0 keys=$keys",
                            )
                        }
                    }
                    1 -> {
                        // OnFetchCodeSig: QR code image data ready (picBuf = JPEG bytes)
                        val picBuf = data.getByteArray("picBuf")
                        val expireTime = data.getLong("expireTime")
                        val queryTime = data.getLong("queryTime")
                        val ret = data.getInt("ret")
                        val errMsg = data.getString("errMsg")
                        viewModelScope.launch(Dispatchers.Default) {
                            val bitmap = if (ret == 0 && picBuf != null) {
                                BitmapFactory.decodeByteArray(picBuf, 0, picBuf.size)
                            } else {
                                null
                            }
                            withContext(Dispatchers.Main) {
                                if (!isCurrent(generation)) return@withContext
                                callbackWatchdogJob?.cancel()
                                if (ret != 0 || picBuf == null) {
                                    failRequest(
                                        generation,
                                        text(R.string.login_qr_fetch_failed, ret) + (errMsg?.let { "：$it" } ?: ""),
                                        detail = "OnFetchCodeSig ret=$ret picBuf=${picBuf?.size} errMsg=$errMsg",
                                    )
                                    return@withContext
                                }
                                if (bitmap == null) {
                                    failRequest(
                                        generation,
                                        text(R.string.login_qr_decode_failed),
                                        detail = "picBuf.size=${picBuf.size}",
                                    )
                                    return@withContext
                                }
                                _qrBitmap.value = bitmap
                                buildTime = System.currentTimeMillis()
                                expireTimeSec = expireTime.coerceAtLeast(1L)
                                queryTimeSec = queryTime.coerceAtLeast(1L)
                                remainingSec = expireTimeSec
                                _qrRemainingSec.value = expireTimeSec
                                setState(LoginUiState.QrReady, text(R.string.login_qr_scan_status, expireTimeSec), busy = false)
                                appendLog("二维码 ${bitmap.width}x${bitmap.height} expire=$expireTime query=$queryTime")
                                val service = wtService
                                if (service != null) startPolling(service, generation)
                                else failRequest(
                                    generation,
                                    text(R.string.login_service_disconnected),
                                    detail = "wtService null after QR ready",
                                )
                            }
                        }
                    }
                    2 -> {
                        // OnQueryCodeResult: scan status poll response
                        val account = data.getString("account")
                        val accountType = data.getInt("accountType")
                        val sigCreateTime = data.getLong("sigCreateTime")
                        val ret = data.getInt("ret")
                        val errMsg = data.getString("errMsg")
                        viewModelScope.launch {
                            if (!isCurrent(generation)) return@launch
                            when (ret) {
                                0 -> {
                                    val cleanAccount = account.orEmpty()
                                    if (cleanAccount.isBlank()) {
                                        failRequest(generation, text(R.string.login_account_missing))
                                        return@launch
                                    }
                                    appendLog("扫码确认 account=$cleanAccount")
                                    pollJob?.cancel()
                                    callbackWatchdogJob?.cancel()
                                    ticketAccount = cleanAccount
                                    ticketAttempt = 0
                                    _scannedAccount.value = cleanAccount
                                    // Auto exchange ticket after phone confirm (ret=0).
                                    requestTicket(generation)
                                }
                                48 -> Unit
                                53 -> {
                                    callbackWatchdogJob?.cancel()
                                    _scannedAccount.value = account?.takeIf { it.isNotBlank() }
                                    setState(
                                        LoginUiState.WaitingPhoneConfirm,
                                        text(R.string.login_phone_confirmed),
                                        busy = false,
                                    )
                                }
                                17, 54 -> expireRequest(generation)
                                else -> appendLog("query ret=$ret ${errMsg.orEmpty()}")
                            }
                        }
                    }
                    3 -> {
                        // OnGetStWithQrSig: ticket exchange result after scan confirmed
                        val userAccount = data.getString("userAccount")
                        val appId = data.getLong("dwAppid")
                        val mainSigMap = data.getInt("dwMainSigMap")
                        val subDstAppId = data.getLong("dwSubDstAppid")
                        val ret = data.getInt("ret")
                        @Suppress("DEPRECATION")
                        val lastError = data.getParcelable("lastError") as? ErrMsg
                        val error = data.getString("error")
                        val errorUrl = data.getString("errorurl")
                        QmceLog.important(
                            TAG,
                            "auth type=3 ret=$ret account=$userAccount " +
                                "transition=${QmceApplication.isLoginTransitionActive()} " +
                                "errTitle=${lastError?.title} errMsg=${lastError?.message} " +
                                "error=$error errorurl=$errorUrl",
                        )
                        viewModelScope.launch {
                            if (!isCurrent(generation)) return@launch
                            pollJob?.cancel()
                            callbackWatchdogJob?.cancel()
                            val cleanAccount = userAccount.orEmpty()
                            if (ret != 0 || cleanAccount.isBlank()) {
                                val detail = buildString {
                                    lastError?.title?.takeIf { it.isNotBlank() }?.let { append(": $it") }
                                    lastError?.message?.takeIf { it.isNotBlank() }?.let { append(" — $it") }
                                    error?.takeIf { it.isNotBlank() }?.let { append(" [$it]") }
                                    errorUrl?.takeIf { it.isNotBlank() }?.let { append(" url=$it") }
                                }
                                scheduleTicketRetry(
                                    generation,
                                    text(R.string.login_ticket_failed_status, ret, detail),
                                )
                                return@launch
                            }
                            ticketRetryJob?.cancel()
                            appendLog("换票成功 uin=$cleanAccount")
                            QmceApplication.beginLoginTransition()
                            setState(LoginUiState.Binding, text(R.string.login_binding_session), busy = true)
                            val account = SimpleAccount().apply {
                                uin = cleanAccount
                                loginProcess = BuildConfig.APPLICATION_ID
                                setAttribute(SimpleAccount._ISLOGINED, "true")
                                setAttribute(SimpleAccount._LOGINPROCESS, BuildConfig.APPLICATION_ID)
                                setAttribute(
                                    SimpleAccount._LOGINTIME,
                                    System.currentTimeMillis().toString()
                                )
                            }
                            val bindResult = withContext(Dispatchers.IO) {
                                LoginPrefs.saveAccount(BaseApplication.getContext(), account)
                                KernelBridge.bindLoggedInAccount(
                                    cleanAccount,
                                    account,
                                    waitForReady = true,
                                )
                            }
                            appendLog("bind result=$bindResult sessionReady=${KernelBridge.isSessionReady()}")
                            if (bindResult != "ok" || !KernelBridge.areCoreServicesReady()) {
                                val reason = if (bindResult == "kernel-not-ready" ||
                                    bindResult == "ok"
                                ) {
                                    text(R.string.login_session_not_ready)
                                } else {
                                    text(R.string.login_session_bind_failed)
                                }
                                failRequest(
                                    generation,
                                    reason,
                                    detail = "bindLoggedInAccount=$bindResult",
                                )
                                return@launch
                            }
                            runCatching { QmceNotifyLifecycle.reinforceMsf() }
                                .onFailure { QmceLog.w(TAG, "auth: early reinforceMsf failed", it) }
                            pendingLoginResult = cleanAccount to account
                            if (agreementsAccepted) {
                                invalidateRequest(clearQr = true)
                                _statusText.value = text(R.string.login_success, cleanAccount)
                                QmceLog.important(TAG, "auth: login success uin=$cleanAccount")
                                _isBusy.value = false
                                _loginResult.emit(cleanAccount to account)
                                pendingLoginResult = null
                            } else {
                                setState(
                                    LoginUiState.AwaitingAgreement,
                                    text(R.string.login_confirm_account, cleanAccount),
                                    busy = false,
                                )
                            }
                        }
                    }
                    else -> QmceLog.d(TAG, "auth observer: unhandled type=$type")
                }
            }
        }

    private fun appendLog(msg: String) {
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        _logText.value = "$ts $msg\n${_logText.value}"
        QmceLog.d(TAG, "auth: $msg")
    }

    private fun unregisterLoginObserver() {
        val observer = loginObserver ?: return
        runCatching { (observerRuntime ?: appRuntime)?.unRegistObserver(observer) }
        loginObserver = null
        observerRuntime = null
    }

    private suspend fun resetFailedLoginSession() {
        appRuntime = null
        wtService = null
        withContext(Dispatchers.IO) {
            runCatching {
                (com.tencent.qphone.base.util.BaseApplication.getContext() as? QmceApplication)
                    ?.clearLocalLoginState()
            }
                .onFailure { appendLog("清理失败登录会话失败: ${it.message}") }
        }
    }

    private fun text(id: Int, vararg args: Any): String =
        BaseApplication.getContext().getString(id, *args)

    override fun onCleared() {
        reset()
        super.onCleared()
    }
}
