package rj.qmce.lite.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.CircularProgressIndicatorDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import rj.qmce.lite.ui.wear.QmceScreenScaffold
import androidx.wear.compose.material3.SplitCheckboxButton
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.tencent.qphone.base.remote.SimpleAccount
import rj.qmce.lite.R
import rj.qmce.lite.data.reporting.OfficialReportBridge
import rj.qmce.lite.data.reporting.OfficialReportTargetBox
import rj.qmce.lite.ui.theme.LocalQmceAdaptive
import rj.qmce.lite.viewmodel.AuthViewModel

private enum class LoginGuideStep {
    Welcome,
    Qr,
}

private val LoginGuideStep.officialPageId: String?
    get() = when (this) {
        LoginGuideStep.Welcome -> OfficialReportBridge.PageIds.WELCOME
        LoginGuideStep.Qr -> OfficialReportBridge.PageIds.LOGIN
    }

@Composable
fun LoginScreen(
    onLoginSuccess: (String, SimpleAccount) -> Unit,
    onPageIdChanged: (String?) -> Unit = {},
    startAtQr: Boolean = false,
    onDismiss: (() -> Unit)? = null,
    vm: AuthViewModel = viewModel(),
) {
    val qrBitmap by vm.qrBitmap.collectAsState()
    val statusText by vm.statusText.collectAsState()
    val qrRemainingSec by vm.qrRemainingSec.collectAsState()
    val loginUiState by vm.loginUiState.collectAsState()
    val isBusy by vm.isBusy.collectAsState()
    val logText by vm.logText.collectAsState()
    val scannedAccount by vm.scannedAccount.collectAsState()
    var step by remember {
        mutableStateOf(if (startAtQr) LoginGuideStep.Qr else LoginGuideStep.Welcome)
    }
    var showErrorDetail by remember { mutableStateOf(false) }
    var userAgreement by remember { mutableStateOf(false) }
    var usageAgreement by remember { mutableStateOf(false) }

    LaunchedEffect(step, loginUiState) {
        val pageId = when {
            loginUiState is AuthViewModel.LoginUiState.AwaitingAgreement ->
                OfficialReportBridge.PageIds.PROTOCOL_CONFIRMATION
            else -> step.officialPageId
        }
        onPageIdChanged(pageId)
    }
    LaunchedEffect(Unit) { vm.initWtService() }
    LaunchedEffect(Unit) {
        if (startAtQr) vm.fetchQrCode()
    }
    LaunchedEffect(Unit) {
        vm.loginResult.collect { (uin, account) -> onLoginSuccess(uin, account) }
    }
    LaunchedEffect(loginUiState) {
        if (loginUiState !is AuthViewModel.LoginUiState.Error) {
            showErrorDetail = false
        }
        if (loginUiState !is AuthViewModel.LoginUiState.AwaitingAgreement) {
            userAgreement = false
            usageAgreement = false
        }
    }

    when (step) {
        LoginGuideStep.Welcome -> WelcomeGuide(
            onContinue = {
                step = LoginGuideStep.Qr
                vm.fetchQrCode()
            },
        )

        LoginGuideStep.Qr -> {
            if (showErrorDetail && loginUiState is AuthViewModel.LoginUiState.Error) {
                LoginErrorDetailScreen(
                    message = (loginUiState as AuthViewModel.LoginUiState.Error).message,
                    logText = logText,
                    onRelogin = {
                        showErrorDetail = false
                        vm.fetchQrCode()
                    },
                    onBack = { showErrorDetail = false },
                )
            } else {
                QrLoginGuide(
                    qrBitmap = qrBitmap,
                    statusText = statusText,
                    qrRemainingSec = qrRemainingSec,
                    uiState = loginUiState,
                    isBusy = isBusy,
                    scannedAccount = scannedAccount,
                    userAgreement = userAgreement,
                    usageAgreement = usageAgreement,
                    onUserAgreementChanged = { userAgreement = it },
                    onUsageAgreementChanged = { usageAgreement = it },
                    onConfirmLogin = vm::confirmLogin,
                    onShowErrorDetail = { showErrorDetail = true },
                    onRetry = { vm.fetchQrCode() },
                    onBack = {
                        vm.reset()
                        if (onDismiss != null) {
                            onDismiss()
                        } else {
                            step = LoginGuideStep.Welcome
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun WelcomeGuide(
    onContinue: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    GuideScrollColumn(
        edgeButton = {
            OfficialReportTargetBox(
                key = "login-guide:welcome",
                modifier = Modifier.fillMaxWidth(),
                elementId = OfficialReportBridge.ElementIds.LOGIN,
            ) { reportTarget ->
                EdgeButton(
                    onClick = {
                        OfficialReportBridge.reportElementClick(
                            target = reportTarget,
                            elementId = OfficialReportBridge.ElementIds.LOGIN,
                        )
                        onContinue()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    buttonSize = EdgeButtonSize.Large,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                    ),
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .border(2.dp, scheme.onPrimary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.login_next),
                            modifier = Modifier.size(16.dp),
                            tint = scheme.onPrimary,
                        )
                    }
                }
            }
        },
    ) {
        item(key = "welcome-content") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.login_welcome),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onBackground,
                )
                Spacer(Modifier.height(16.dp))
                QhoriumLogo(76.dp)
                Spacer(Modifier.height(14.dp))
                Text(
                    "Qhorium",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun QrLoginGuide(
    qrBitmap: Bitmap?,
    statusText: String,
    qrRemainingSec: Long,
    uiState: AuthViewModel.LoginUiState,
    isBusy: Boolean,
    scannedAccount: String?,
    userAgreement: Boolean,
    usageAgreement: Boolean,
    onUserAgreementChanged: (Boolean) -> Unit,
    onUsageAgreementChanged: (Boolean) -> Unit,
    onConfirmLogin: () -> Unit,
    onShowErrorDetail: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val showConfirm = uiState is AuthViewModel.LoginUiState.AwaitingAgreement
    val showLoginError = uiState is AuthViewModel.LoginUiState.Error
    val showExpired = uiState is AuthViewModel.LoginUiState.Expired
    val showLoading = uiState is AuthViewModel.LoginUiState.Preparing ||
            uiState is AuthViewModel.LoginUiState.RequestingQr ||
            uiState is AuthViewModel.LoginUiState.WaitingPhoneConfirm ||
            uiState is AuthViewModel.LoginUiState.ExchangingTicket ||
            uiState is AuthViewModel.LoginUiState.Binding ||
            (qrBitmap == null && !showLoginError && !showExpired && !showConfirm)

    GuideScrollColumn(
        edgeButton = when {
            showConfirm -> {
                {
                    OfficialReportTargetBox(
                        key = "login-guide:confirm",
                        modifier = Modifier.fillMaxWidth(),
                        elementId = OfficialReportBridge.ElementIds.AGREE,
                    ) { reportTarget ->
                        EdgeButton(
                            onClick = {
                                OfficialReportBridge.reportElementClick(
                                    target = reportTarget,
                                    elementId = OfficialReportBridge.ElementIds.AGREE,
                                )
                                onConfirmLogin()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            buttonSize = EdgeButtonSize.Large,
                            enabled = userAgreement && usageAgreement,
                        ) { Text(stringResource(R.string.login_button)) }
                    }
                }
            }
            showLoginError -> {
                {
                    EdgeButton(
                        onClick = onShowErrorDetail,
                        modifier = Modifier.fillMaxWidth(),
                        buttonSize = EdgeButtonSize.Large,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Notes,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.login_error_info))
                    }
                }
            }
            showExpired -> {
                {
                    EdgeButton(
                        onClick = onRetry,
                        modifier = Modifier.fillMaxWidth(),
                        buttonSize = EdgeButtonSize.Large,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.login_retry))
                    }
                }
            }
            else -> null
        },
    ) {
        item(key = "qr-content") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when {
                    showLoginError -> LoginErrorWarning()
                    showExpired -> LoginExpiredContent()
                    showConfirm -> LoginConfirmContent(
                        account = scannedAccount,
                        statusText = statusText,
                        userAgreement = userAgreement,
                        usageAgreement = usageAgreement,
                        onUserAgreementChanged = onUserAgreementChanged,
                        onUsageAgreementChanged = onUsageAgreementChanged,
                    )
                    showLoading -> LoginLoadingContent(uiState = uiState, statusText = statusText)
                    qrBitmap != null -> QrCodeContent(
                        qrBitmap = qrBitmap,
                        isBusy = isBusy,
                        canRefresh = uiState is AuthViewModel.LoginUiState.QrReady,
                        remainingSec = if (uiState is AuthViewModel.LoginUiState.QrReady) {
                            qrRemainingSec
                        } else {
                            null
                        },
                        onRetry = onRetry,
                    )
                    else -> LoginLoadingContent(uiState = uiState, statusText = statusText)
                }
            }
        }
    }
}

@Composable
private fun QrCodeContent(
    qrBitmap: Bitmap,
    isBusy: Boolean,
    canRefresh: Boolean,
    remainingSec: Long? = null,
    onRetry: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Icon(
        imageVector = Icons.AutoMirrored.Filled.Login,
        contentDescription = null,
        modifier = Modifier.size(30.dp),
        tint = scheme.onBackground,
    )
    Spacer(Modifier.height(8.dp))
    Text(
        stringResource(R.string.login_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(10.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(scheme.surfaceContainerHigh, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.login_scan_instruction_1),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.login_scan_instruction_2),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
    Spacer(Modifier.height(14.dp))
    Box(
        modifier = Modifier
            .size(146.dp)
            .background(Color.White, RoundedCornerShape(16.dp))
            .padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = qrBitmap.asImageBitmap(),
            contentDescription = stringResource(R.string.login_qr_code_desc),
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
        )
    }
    if (remainingSec != null) {
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.login_remaining_sec, remainingSec),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
    if (isBusy) {
        Spacer(Modifier.height(10.dp))
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
    } else {
        Spacer(Modifier.height(14.dp))
    }
    Button(
        onClick = onRetry,
        enabled = canRefresh && !isBusy,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(
            containerColor = scheme.surfaceContainerHigh,
            contentColor = scheme.onSurface,
        ),
        contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
        icon = {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                tint = scheme.onSurface,
            )
        },
    ) {
        Text(
            stringResource(R.string.login_refresh_qr),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurface,
        )
    }
}

@Composable
private fun LoginExpiredContent() {
    val scheme = MaterialTheme.colorScheme
    LoginGuideHeaderIcon()
    Spacer(Modifier.height(18.dp))
    Text(
        stringResource(R.string.login_qr_expired),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        color = scheme.onBackground,
    )
    Spacer(Modifier.height(8.dp))
    Text(
        stringResource(R.string.login_qr_expired_hint),
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
        color = scheme.onSurfaceVariant,
    )
}

@Composable
private fun LoginGuideHeaderIcon() {
    Icon(
        imageVector = Icons.Default.HowToReg,
        contentDescription = null,
        modifier = Modifier.size(28.dp),
        tint = MaterialTheme.colorScheme.onBackground,
    )
}

@Composable
private fun LoginLoadingContent(
    uiState: AuthViewModel.LoginUiState,
    statusText: String,
) {
    val scheme = MaterialTheme.colorScheme
    val title = when (uiState) {
        is AuthViewModel.LoginUiState.Preparing -> stringResource(R.string.login_status_preparing)
        is AuthViewModel.LoginUiState.RequestingQr -> stringResource(R.string.login_status_requesting_qr)
        is AuthViewModel.LoginUiState.WaitingPhoneConfirm -> stringResource(R.string.login_status_waiting_phone)
        is AuthViewModel.LoginUiState.ExchangingTicket -> stringResource(R.string.login_status_exchanging_ticket)
        is AuthViewModel.LoginUiState.Binding -> stringResource(R.string.login_status_binding)
        else -> statusText.ifBlank { stringResource(R.string.login_status_please_wait) }
    }
    QhoriumLogo(56.dp)
    Spacer(Modifier.height(16.dp))
    CircularProgressIndicator(
        modifier = Modifier.size(48.dp),
        colors = ProgressIndicatorDefaults.colors(
            indicatorColor = scheme.primary,
            trackColor = scheme.primaryContainer,
        ),
        strokeWidth = CircularProgressIndicatorDefaults.smallStrokeWidth,
    )
    Spacer(Modifier.height(14.dp))
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
    )
    if (statusText.isNotBlank() && statusText != title) {
        Spacer(Modifier.height(4.dp))
        Text(
            statusText,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun LoginErrorWarning() {
    val scheme = MaterialTheme.colorScheme
    LoginGuideHeaderIcon()
    Spacer(Modifier.height(18.dp))
    Box(
        modifier = Modifier
            .size(72.dp)
            .background(scheme.error, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = scheme.onError,
            modifier = Modifier.size(40.dp),
        )
    }
    Spacer(Modifier.height(14.dp))
    Text(
        stringResource(R.string.login_error_contact),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
        color = scheme.onBackground,
    )
}

@Composable
private fun LoginConfirmContent(
    account: String?,
    statusText: String,
    userAgreement: Boolean,
    usageAgreement: Boolean,
    onUserAgreementChanged: (Boolean) -> Unit,
    onUsageAgreementChanged: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    LoginGuideHeaderIcon()
    Spacer(Modifier.height(12.dp))
    QhoriumLogo(72.dp)
    Spacer(Modifier.height(10.dp))
    Text(
        stringResource(R.string.login_username_label),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        account?.takeIf { it.isNotBlank() } ?: statusText.ifBlank { stringResource(R.string.login_status_waiting_phone_confirm) },
        style = MaterialTheme.typography.bodyMedium,
        color = scheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(12.dp))
    SplitCheckboxButton(
        checked = userAgreement,
        onCheckedChange = onUserAgreementChanged,
        toggleContentDescription = stringResource(R.string.login_user_agreement),
        onContainerClick = { onUserAgreementChanged(!userAgreement) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.login_agreement_accepted)) },
        secondaryLabel = { Text(stringResource(R.string.login_user_agreement)) },
    )
    Spacer(Modifier.height(6.dp))
    SplitCheckboxButton(
        checked = usageAgreement,
        onCheckedChange = onUsageAgreementChanged,
        toggleContentDescription = stringResource(R.string.login_usage_agreement),
        onContainerClick = { onUsageAgreementChanged(!usageAgreement) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.login_agreement_accepted)) },
        secondaryLabel = { Text(stringResource(R.string.login_usage_agreement)) },
    )
}

@Composable
private fun LoginErrorDetailScreen(
    message: String,
    logText: String,
    onRelogin: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val transformationSpec = rememberTransformationSpec()
    val scheme = MaterialTheme.colorScheme
    val fallbackDetail = stringResource(R.string.login_error_no_detail)
    val detail = buildString {
        append(message)
        if (logText.isNotBlank()) {
            append("\n\n")
            append(logText)
        }
    }.ifBlank { fallbackDetail }
    GuideScrollColumn {
        item(key = "error-body") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.surfaceContainerHigh, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurface,
                    textAlign = if (detail.length < 40) TextAlign.Center else TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item(key = "error-relogin") {
            GuideActionButton(
                icon = Icons.Default.Refresh,
                title = stringResource(R.string.login_relogin),
                subtitle = stringResource(R.string.login_return_to_login),
                onClick = onRelogin,
                modifier = Modifier
                    .transformedHeight(this, transformationSpec)
                    .padding(vertical = 4.dp),
                transformation = SurfaceTransformation(transformationSpec),
            )
        }
        item(key = "error-copy") {
            GuideActionButton(
                icon = Icons.Default.ContentCopy,
                title = stringResource(R.string.login_copy_error),
                subtitle = stringResource(R.string.login_send_to_developer),
                enabled = detail != fallbackDetail,
                onClick = {
                    val clipboard =
                        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("qhorium-login-error", detail))
                    Toast.makeText(context, context.getString(R.string.copied_to_clipboard), Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier
                    .transformedHeight(this, transformationSpec)
                    .padding(vertical = 4.dp),
                transformation = SurfaceTransformation(transformationSpec),
            )
        }
    }
}

@Composable
private fun GuideActionButton(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    transformation: SurfaceTransformation,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val contentColor = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.38f)
    val subtitleColor = if (enabled) scheme.onSurfaceVariant else scheme.onSurfaceVariant.copy(alpha = 0.38f)
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        transformation = transformation,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = scheme.surfaceContainerHigh,
            contentColor = scheme.onSurface,
            disabledContainerColor = scheme.surfaceContainerHigh.copy(alpha = 0.38f),
            disabledContentColor = scheme.onSurface.copy(alpha = 0.38f),
        ),
        contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
        icon = { Icon(icon, contentDescription = null, tint = contentColor) },
        secondaryLabel = {
            Text(
                subtitle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = subtitleColor,
            )
        },
    ) {
        Text(title, fontWeight = FontWeight.Medium, maxLines = 1, color = contentColor)
    }
}

@Composable
private fun GuideSurface(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        content = { content() },
    )
}

@Composable
private fun GuideScrollColumn(
    edgeButton: (@Composable BoxScope.() -> Unit)? = null,
    content: TransformingLazyColumnScope.() -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val adaptive = LocalQmceAdaptive.current
    GuideSurface {
        if (edgeButton != null) {
            QmceScreenScaffold(
                scrollState = listState,
                edgeButtonSpacing = adaptive.edgeButtonSpacing,
                edgeButton = edgeButton,
            ) { contentPadding ->
                TransformingLazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = contentPadding,
                    content = content,
                )
            }
        } else {
            QmceScreenScaffold(scrollState = listState) { contentPadding ->
                TransformingLazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = contentPadding,
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun QhoriumLogo(size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .background(
                colorResource(R.color.ic_launcher_qhr_background),
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_qhr_splash),
            contentDescription = "Qhorium",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
        )
    }
}
