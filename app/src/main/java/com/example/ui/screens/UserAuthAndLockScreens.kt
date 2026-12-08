package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.UserAuthManager
import com.example.data.UserAuthState
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.ToastKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun WelcomeSetupScreen(
    authState: UserAuthState,
    viewModel: PocketManagerViewModel
) {
    val context = LocalContext.current
    val hasBiometricHw = remember { UserAuthManager.isBiometricHardwareAvailable(context) }

    var currentStep by remember { mutableIntStateOf(1) }

    // Step 1 state
    var fullName by remember { mutableStateOf(authState.userName) }
    var mobileDigits by remember {
        mutableStateOf(authState.mobileNumber.filter { it.isDigit() }.takeLast(10))
    }
    var step1GoogleError by remember { mutableStateOf<String?>(null) }

    // Step 2 state
    var otpCode by remember { mutableStateOf("") }
    var isMobileVerified by remember { mutableStateOf(false) }
    var backupEmail by remember { mutableStateOf(authState.backupEmail) }
    var isEmailVerified by remember {
        mutableStateOf(authState.isGoogleConnected && UserAuthManager.isValidEmail(authState.backupEmail))
    }
    var step2Error by remember { mutableStateOf<String?>(null) }

    // Step 3 state
    var enableBiometric by remember { mutableStateOf(hasBiometricHw) }
    var pinDigits by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val parsed = UserAuthManager.parseGoogleSignInIntent(result.data)
        parsed.onSuccess { account ->
            val gName = account.displayName.orEmpty().ifBlank {
                account.email.orEmpty().substringBefore('@')
            }
            val gEmail = account.email.orEmpty()
            val gPhoto = account.photoUrl?.toString().orEmpty()

            step1GoogleError = null
            if (fullName.isBlank()) {
                fullName = gName
            }
            backupEmail = gEmail
            isEmailVerified = true
            viewModel.onGoogleAccountConnected(gName, gEmail, gPhoto)
            currentStep = 3
        }.onFailure { err ->
            val msg = err.message ?: "Google Sign-In failed"
            step1GoogleError = msg
            viewModel.showToast(msg, ToastKind.WARN)
        }
    }

    BackHandler(enabled = currentStep > 1) {
        currentStep -= 1
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF051511),
                        Color(0xFF0A241D),
                        Color(0xFF06120F)
                    )
                )
            )
            .systemBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Progress & Header
            OnboardingTopHeader(
                step = currentStep,
                onBack = if (currentStep > 1) ({ currentStep -= 1 }) else null
            )

            // Animated Step Content
            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInHorizontally { width -> width / 3 } + fadeIn(tween(240)))
                            .togetherWith(slideOutHorizontally { width -> -width / 3 } + fadeOut(tween(180)))
                    } else {
                        (slideInHorizontally { width -> -width / 3 } + fadeIn(tween(240)))
                            .togetherWith(slideOutHorizontally { width -> width / 3 } + fadeOut(tween(180)))
                    }
                },
                label = "onboarding_step_transition",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { step ->
                when (step) {
                    1 -> {
                        OnboardingStep1Identity(
                            fullName = fullName,
                            onNameChange = { fullName = it },
                            mobileDigits = mobileDigits,
                            onMobileChange = { input ->
                                val cleaned = input.filter { it.isDigit() }.take(10)
                                if (cleaned != mobileDigits) {
                                    mobileDigits = cleaned
                                    isMobileVerified = false
                                    otpCode = ""
                                }
                            },
                            googleError = step1GoogleError,
                            onContinueWithGoogle = {
                                step1GoogleError = null
                                try {
                                    val client = UserAuthManager.buildGoogleSignInClient(context)
                                    googleSignInLauncher.launch(client.signInIntent)
                                } catch (e: Exception) {
                                    val msg = e.message ?: "Could not launch Google Sign-In"
                                    step1GoogleError = msg
                                    viewModel.showToast(msg, ToastKind.ERROR)
                                }
                            },
                            onContinue = {
                                step2Error = null
                                currentStep = 2
                            },
                            onSkip = { viewModel.skipOnboardingSetup() }
                        )
                    }

                    2 -> {
                        val expectedLast4 = remember(mobileDigits) { mobileDigits.takeLast(4) }
                        OnboardingStep2Verification(
                            mobileDigits = mobileDigits,
                            otpCode = otpCode,
                            isMobileVerified = isMobileVerified,
                            onOtpChange = { rawInput ->
                                val cleaned = rawInput.filter { it.isDigit() }.take(4)
                                otpCode = cleaned
                                isMobileVerified = cleaned.length == 4 && expectedLast4.length == 4 && cleaned == expectedLast4
                                if (isMobileVerified) {
                                    step2Error = null
                                }
                            },
                            backupEmail = backupEmail,
                            onEmailChange = { newEmail ->
                                if (newEmail != backupEmail) {
                                    backupEmail = newEmail
                                    isEmailVerified = false
                                    step2Error = null
                                }
                            },
                            isEmailVerified = isEmailVerified,
                            onVerifyEmail = {
                                if (UserAuthManager.isValidEmail(backupEmail)) {
                                    isEmailVerified = true
                                    step2Error = null
                                } else {
                                    isEmailVerified = false
                                    step2Error = "Enter a valid email address (e.g. name@gmail.com)"
                                }
                            },
                            errorMessage = step2Error,
                            onNext = {
                                when {
                                    !isMobileVerified -> {
                                        step2Error = "Please enter the last 4 digits of your mobile number to confirm"
                                    }
                                    !UserAuthManager.isValidEmail(backupEmail) -> {
                                        step2Error = "Please enter a valid backup email address"
                                    }
                                    !isEmailVerified -> {
                                        step2Error = "Please tap 'Verify' next to your backup email to confirm it"
                                    }
                                    else -> {
                                        step2Error = null
                                        currentStep = 3
                                    }
                                }
                            }
                        )
                    }

                    else -> {
                        OnboardingStep3Security(
                            hasBiometricHw = hasBiometricHw,
                            enableBiometric = enableBiometric,
                            onBiometricToggle = { enableBiometric = it },
                            pinDigits = pinDigits,
                            onPinDigitTap = { digit ->
                                if (pinDigits.length < 4) {
                                    pinDigits += digit
                                }
                            },
                            onPinBackspace = {
                                if (pinDigits.isNotEmpty()) {
                                    pinDigits = pinDigits.dropLast(1)
                                }
                            },
                            onPinClear = { pinDigits = "" },
                            onFinishWithPin = {
                                viewModel.completeOnboardingSetup(
                                    name = fullName.trim(),
                                    mobile = "+91 $mobileDigits",
                                    backupEmail = backupEmail.trim(),
                                    pin = pinDigits,
                                    enableAppLock = pinDigits.length == 4,
                                    enableBiometric = enableBiometric
                                )
                            },
                            onSkipPinAndFinish = {
                                viewModel.completeOnboardingSetup(
                                    name = fullName.trim(),
                                    mobile = "+91 $mobileDigits",
                                    backupEmail = backupEmail.trim(),
                                    pin = "",
                                    enableAppLock = false,
                                    enableBiometric = false
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingTopHeader(
    step: Int,
    onBack: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top navigation bar with back button and 3-pill step progress bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (onBack != null) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.1f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(38.dp))
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 1..3) {
                    val active = i == step
                    val completed = i < step
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (active) 28.dp else 12.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    active -> Color(0xFF37D0A0)
                                    completed -> Color(0xFF37D0A0).copy(alpha = 0.55f)
                                    else -> Color.White.copy(alpha = 0.18f)
                                }
                            )
                    )
                }
            }

            Text(
                text = "$step/3",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = Color(0xFF4EE0B0),
                modifier = Modifier.width(38.dp),
                textAlign = TextAlign.End
            )
        }

        if (step == 1) {
            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .shadow(
                        elevation = 16.dp,
                        shape = RoundedCornerShape(20.dp),
                        ambientColor = Color(0xFF37D0A0),
                        spotColor = Color(0xFF37D0A0)
                    )
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF37D0A0), Color(0xFF0B6B54))
                        )
                    )
                    .border(1.5.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AccountBalanceWallet,
                    contentDescription = "Pocket Manager Emblem",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Pocket Manager",
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 24.sp,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "Smart Personal & Business Finance",
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = Color(0xFFA7C4BC)
            )
        }
    }
}

@Composable
private fun OnboardingStep1Identity(
    fullName: String,
    onNameChange: (String) -> Unit,
    mobileDigits: String,
    onMobileChange: (String) -> Unit,
    googleError: String?,
    onContinueWithGoogle: () -> Unit,
    onContinue: () -> Unit,
    onSkip: () -> Unit
) {
    val isValid = fullName.trim().length >= 2 && mobileDigits.length == 10

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 8.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .background(Color(0xFFF8FAF9))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Get started with your identity",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    color = Color(0xFF0B1F1A)
                )
                Text(
                    text = "Connect your Google account in 1 tap or register with your mobile number.",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.5.sp,
                    color = Color(0xFF526660)
                )
            }

            // Sleek Prominent "Continue with Google" Pill Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .shadow(3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(1.2.dp, Color(0xFF0B6B54).copy(alpha = 0.35f), CircleShape)
                    .clickable { onContinueWithGoogle() }
                    .padding(horizontal = 18.dp)
                    .testTag("onboarding_continue_google_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE6F4F0)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "G",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = Color(0xFF0B6B54)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Continue with Google",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    color = Color(0xFF0B1F1A)
                )
            }

            if (!googleError.isNullOrBlank()) {
                Text(
                    text = googleError,
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    color = Color(0xFFD9383A)
                )
            }

            // Clean "OR" Divider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = Color(0xFFD5E0DC)
                )
                Text(
                    text = "OR",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    color = Color(0xFF7A8E87)
                )
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = Color(0xFFD5E0DC)
                )
            }

            // Full Name Field
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "FULL NAME",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    color = Color(0xFF3E544D)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .border(
                            width = 1.2.dp,
                            color = if (fullName.trim().length >= 2) Color(0xFF0B6B54) else Color(0xFFD5E0DC),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = Color(0xFF0B6B54),
                        modifier = Modifier.size(20.dp)
                    )
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (fullName.isEmpty()) {
                            Text(
                                text = "Enter your full name",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 14.sp,
                                color = Color(0xFF94A6A0),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = fullName,
                            onValueChange = { raw ->
                                val chars = raw.toCharArray()
                                var capWord = true
                                for (i in chars.indices) {
                                    val ch = chars[i]
                                    if (ch.isWhitespace()) {
                                        capWord = true
                                    } else if (capWord) {
                                        if (ch.isLowerCase()) chars[i] = ch.titlecaseChar()
                                        capWord = false
                                    }
                                }
                                onNameChange(String(chars))
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                keyboardType = KeyboardType.Text
                            ),
                            textStyle = TextStyle(
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp,
                                color = Color(0xFF0B1F1A)
                            ),
                            cursorBrush = SolidColor(Color(0xFF0B6B54)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_name_input")
                        )
                    }
                    if (fullName.trim().length >= 2) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Valid name",
                            tint = Color(0xFF12866A),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Mobile Number Field with Fixed +91 Chip and 0/10 Counter
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MOBILE NUMBER",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        color = Color(0xFF3E544D)
                    )
                    Text(
                        text = "${mobileDigits.length}/10",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = if (mobileDigits.length == 10) Color(0xFF0B6B54) else Color(0xFF6C807A)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .border(
                            width = 1.2.dp,
                            color = if (mobileDigits.length == 10) Color(0xFF0B6B54) else Color(0xFFD5E0DC),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Fixed +91 Prefix Chip
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color(0xFFE6F4F0))
                            .border(1.dp, Color(0xFF0B6B54).copy(alpha = 0.25f), RoundedCornerShape(9.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhoneAndroid,
                            contentDescription = null,
                            tint = Color(0xFF0B6B54),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "+91",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = Color(0xFF0B6B54)
                        )
                    }

                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (mobileDigits.isEmpty()) {
                            Text(
                                text = "10-digit mobile number",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 14.sp,
                                color = Color(0xFF94A6A0),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = mobileDigits,
                            onValueChange = onMobileChange,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.None,
                                keyboardType = KeyboardType.Phone
                            ),
                            textStyle = TextStyle(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp,
                                letterSpacing = 1.1.sp,
                                color = Color(0xFF0B1F1A)
                            ),
                            cursorBrush = SolidColor(Color(0xFF0B6B54)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_mobile_input")
                        )
                    }

                    if (mobileDigits.length == 10) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "10 digits entered",
                            tint = Color(0xFF12866A),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Primary Pill Button "Continue →"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(CircleShape)
                    .background(
                        if (isValid) {
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xFF12866A), Color(0xFF0B6B54))
                            )
                        } else {
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xFFD5E0DC), Color(0xFFC8D6D1))
                            )
                        }
                    )
                    .clickable(enabled = isValid) { onContinue() }
                    .testTag("onboarding_continue_step1"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Continue",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = if (isValid) Color.White else Color(0xFF7A8E87)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = if (isValid) Color.White else Color(0xFF7A8E87),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Subtle "Skip setup" text button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .clickable { onSkip() }
                    .padding(vertical = 8.dp)
                    .testTag("onboarding_skip_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Skip setup for now",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = Color(0xFF526660)
                )
            }
        }
    }
}

@Composable
private fun OnboardingStep2Verification(
    mobileDigits: String,
    otpCode: String,
    isMobileVerified: Boolean,
    onOtpChange: (String) -> Unit,
    backupEmail: String,
    onEmailChange: (String) -> Unit,
    isEmailVerified: Boolean,
    onVerifyEmail: () -> Unit,
    errorMessage: String?,
    onNext: () -> Unit
) {
    val formattedMobile = remember(mobileDigits) {
        if (mobileDigits.length == 10) {
            "+91 ${mobileDigits.substring(0, 5)} ${mobileDigits.substring(5, 10)}"
        } else {
            "+91 $mobileDigits"
        }
    }
    val expectedLast4 = remember(mobileDigits) { mobileDigits.takeLast(4) }
    val hasOtpMismatch = otpCode.length == 4 && !isMobileVerified
    val isEmailFormatValid = remember(backupEmail) { UserAuthManager.isValidEmail(backupEmail) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Verification & Backup Email",
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 21.sp,
                color = Color.White
            )
            Text(
                text = "Confirm your number and link a backup email for safe offline data recovery.",
                fontFamily = PlusJakartaFontFamily,
                fontSize = 12.5.sp,
                color = Color(0xFFA7C4BC)
            )
        }

        // Card 1: Mobile Verification Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFFF8FAF9))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color(0xFFE6F4F0)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sms,
                            contentDescription = null,
                            tint = Color(0xFF0B6B54),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Mobile Verification",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = Color(0xFF0B1F1A)
                        )
                        Text(
                            text = formattedMobile,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = Color(0xFF435952)
                        )
                    }
                }

                // Status Pill
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (isMobileVerified) Color(0xFFDDF5EC) else Color(0xFFFFF3DC)
                        )
                        .border(
                            1.dp,
                            if (isMobileVerified) Color(0xFF12866A).copy(alpha = 0.35f) else Color(0xFFE39A2C).copy(alpha = 0.4f),
                            CircleShape
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isMobileVerified) "Verified ✓" else "Pending",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (isMobileVerified) Color(0xFF0B6B54) else Color(0xFFB46B08)
                    )
                }
            }

            Text(
                text = "Enter the last 4 digits of your mobile number to confirm",
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                color = Color(0xFF435952)
            )

            // Interactive 4-Digit Numeric Input backing the 4 styled digit boxes
            BasicTextField(
                value = otpCode,
                onValueChange = onOtpChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_otp_input"),
                decorationBox = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (i in 0 until 4) {
                            val ch = otpCode.getOrNull(i)?.toString().orEmpty()
                            val filled = ch.isNotEmpty()
                            val activeSlot = otpCode.length == i
                            val borderColor = when {
                                hasOtpMismatch -> Color(0xFFD9383A)
                                isMobileVerified -> Color(0xFF12866A)
                                filled || activeSlot -> Color(0xFF0B6B54)
                                else -> Color(0xFFD5E0DC)
                            }
                            val bgColor = when {
                                hasOtpMismatch -> Color(0xFFFFF1F1)
                                isMobileVerified -> Color(0xFFEAF7F2)
                                filled -> Color(0xFFF2F9F6)
                                else -> Color.White
                            }
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(bgColor)
                                    .border(
                                        width = if (filled || activeSlot || hasOtpMismatch) 1.5.dp else 1.dp,
                                        color = borderColor,
                                        shape = RoundedCornerShape(13.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (filled) ch else "•",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
                                    color = when {
                                        hasOtpMismatch -> Color(0xFFD9383A)
                                        filled -> Color(0xFF0B6B54)
                                        else -> Color(0xFFB0C0BB)
                                    }
                                )
                            }
                        }
                    }
                }
            )

            if (hasOtpMismatch) {
                Text(
                    text = "Digits don't match your number (expected ending in $expectedLast4)",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    color = Color(0xFFD9383A)
                )
            } else if (isMobileVerified) {
                Text(
                    text = "Mobile number confirmed ✓",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    color = Color(0xFF0B6B54)
                )
            }
        }

        // Card 2: Backup Email Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFFF8FAF9))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color(0xFFE6F4F0)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MarkEmailRead,
                            contentDescription = null,
                            tint = Color(0xFF0B6B54),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Backup Email",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = Color(0xFF0B1F1A)
                        )
                        Text(
                            text = "For JSON & PDF backup recovery",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = Color(0xFF526660)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isEmailVerified) Color(0xFFDDF5EC) else Color(0xFFFFF3DC))
                        .border(
                            1.dp,
                            if (isEmailVerified) Color(0xFF12866A).copy(alpha = 0.35f) else Color(0xFFE39A2C).copy(alpha = 0.4f),
                            CircleShape
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isEmailVerified) "Verified ✓" else "Pending",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (isEmailVerified) Color(0xFF0B6B54) else Color(0xFFB46B08)
                    )
                }
            }

            // Email Input + Inline Verify Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .border(
                        width = 1.2.dp,
                        color = if (isEmailVerified) Color(0xFF0B6B54) else Color(0xFFD5E0DC),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(start = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Email,
                    contentDescription = null,
                    tint = Color(0xFF0B6B54),
                    modifier = Modifier.size(18.dp)
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (backupEmail.isEmpty()) {
                        Text(
                            text = "you@gmail.com",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 13.5.sp,
                            color = Color(0xFF94A6A0),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = backupEmail,
                        onValueChange = onEmailChange,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            keyboardType = KeyboardType.Email
                        ),
                        textStyle = TextStyle(
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            color = Color(0xFF0B1F1A)
                        ),
                        cursorBrush = SolidColor(Color(0xFF0B6B54)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_email_input")
                    )
                }

                val canTapVerify = isEmailFormatValid && !isEmailVerified
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            when {
                                isEmailVerified -> Color(0xFFDDF5EC)
                                isEmailFormatValid -> Color(0xFF0B6B54)
                                else -> Color(0xFFD5E0DC)
                            }
                        )
                        .clickable(enabled = canTapVerify) { onVerifyEmail() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("onboarding_verify_email_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isEmailVerified) "Verified ✓" else "Verify",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = when {
                            isEmailVerified -> Color(0xFF0B6B54)
                            isEmailFormatValid -> Color.White
                            else -> Color(0xFF7A8E87)
                        }
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    color = Color(0xFFD9383A)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Full-Width "Next: Security Setup →" Pill Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(CircleShape)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color(0xFF37D0A0), Color(0xFF12866A))
                    )
                )
                .clickable { onNext() }
                .testTag("onboarding_next_step2"),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Next: Security Setup",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color(0xFF041712)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = Color(0xFF041712),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun OnboardingStep3Security(
    hasBiometricHw: Boolean,
    enableBiometric: Boolean,
    onBiometricToggle: (Boolean) -> Unit,
    pinDigits: String,
    onPinDigitTap: (String) -> Unit,
    onPinBackspace: () -> Unit,
    onPinClear: () -> Unit,
    onFinishWithPin: () -> Unit,
    onSkipPinAndFinish: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "biometric_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Large Pulsing Circular Fingerprint Badge
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(top = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(Color(0xFF37D0A0).copy(alpha = 0.14f))
            )
            Box(
                modifier = Modifier
                    .size(66.dp)
                    .shadow(10.dp, CircleShape)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF37D0A0), Color(0xFF0B6B54))
                        )
                    )
                    .border(1.5.dp, Color.White.copy(alpha = 0.3f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Fingerprint,
                    contentDescription = "Biometric & PIN Security",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Secure Your Workspace",
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 20.sp,
                color = Color.White
            )
            Text(
                text = "Set a 4-digit PIN & enable instant Fingerprint unlock",
                fontFamily = PlusJakartaFontFamily,
                fontSize = 12.sp,
                color = Color(0xFFA7C4BC)
            )
        }

        // Prominent "Enable Fingerprint Unlock" Toggle Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.09f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color(0xFF37D0A0).copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Fingerprint,
                        contentDescription = null,
                        tint = Color(0xFF4EE0B0),
                        modifier = Modifier.size(21.dp)
                    )
                }
                Column {
                    Text(
                        text = "Enable Fingerprint Unlock",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = Color.White
                    )
                    Text(
                        text = if (hasBiometricHw) "Instant 1-tap biometric login" else "Biometric sensor enabled when supported",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = Color(0xFFA7C4BC)
                    )
                }
            }
            Switch(
                checked = enableBiometric,
                onCheckedChange = onBiometricToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Color(0xFF2F9E7D)
                )
            )
        }

        // 4 Sleek Rounded PIN Boxes
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (i in 0 until 4) {
                val digit = pinDigits.getOrNull(i)?.toString().orEmpty()
                val filled = digit.isNotEmpty()
                val isCurrent = i == pinDigits.length
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (filled) Color(0xFF37D0A0).copy(alpha = 0.2f)
                            else Color.White.copy(alpha = 0.08f)
                        )
                        .border(
                            width = if (isCurrent || filled) 1.5.dp else 1.dp,
                            color = when {
                                filled -> Color(0xFF4EE0B0)
                                isCurrent -> Color.White.copy(alpha = 0.65f)
                                else -> Color.White.copy(alpha = 0.18f)
                            },
                            shape = RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (filled) "•" else "",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                        color = Color(0xFF4EE0B0)
                    )
                }
            }
        }

        // Compact Numeric Keypad for Setting 4-Digit PIN
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9")
            )
            rows.forEach { rowDigits ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowDigits.forEach { d ->
                        SetupKeypadCircle(
                            label = d,
                            onClick = { onPinDigitTap(d) }
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.07f))
                        .clickable { onPinClear() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "CLR",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = Color(0xFFA7C4BC)
                    )
                }

                SetupKeypadCircle(
                    label = "0",
                    onClick = { onPinDigitTap("0") }
                )

                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.07f))
                        .clickable { onPinBackspace() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "Backspace",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Primary Finish Button & Skip PIN Button
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val pinReady = pinDigits.length == 4
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(
                        if (pinReady) {
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xFF37D0A0), Color(0xFF12866A))
                            )
                        } else {
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.14f),
                                    Color.White.copy(alpha = 0.09f)
                                )
                            )
                        }
                    )
                    .clickable(enabled = pinReady) { onFinishWithPin() }
                    .testTag("onboarding_submit_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (pinReady) "Enable PIN Lock & Finish ✓" else "Enter 4 digits to enable PIN",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    color = if (pinReady) Color(0xFF041712) else Color.White.copy(alpha = 0.45f)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .clickable { onSkipPinAndFinish() }
                    .padding(vertical = 8.dp)
                    .testTag("onboarding_skip_pin_finish"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Skip PIN & Finish →",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = Color(0xFF4EE0B0)
                )
            }
        }
    }
}

@Composable
private fun SetupKeypadCircle(
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.11f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 21.sp,
            color = Color.White
        )
    }
}

// ============================================================================
// 4. MODERN APP LOCK / LOGIN SCREEN (WHEN appLockEnabled == true)
// ============================================================================

@Composable
fun AppLockScreen(
    authState: UserAuthState,
    activeWorkspaceName: String,
    viewModel: PocketManagerViewModel
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val hasBiometricHw = remember { UserAuthManager.isBiometricHardwareAvailable(context) }
    val canUseBiometric = authState.biometricEnabled && hasBiometricHw

    var enteredPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val displayName = authState.userName.ifBlank { "Friend" }
    val initials = remember(displayName) {
        displayName.trim().split("\\s+".toRegex()).filter { it.isNotEmpty() }.take(2)
            .joinToString("") { it.take(1).uppercase() }.ifBlank { "PM" }
    }

    fun triggerBiometric() {
        if (activity != null && canUseBiometric) {
            UserAuthManager.promptBiometricUnlock(
                activity = activity,
                onSuccess = {
                    viewModel.unlockAppWithBiometric()
                },
                onErrorOrCancel = { _ -> }
            )
        }
    }

    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric) {
            delay(250)
            triggerBiometric()
        }
    }

    fun onDigitTapped(digit: String) {
        if (enteredPin.length >= 4) return
        errorText = null
        val next = enteredPin + digit
        enteredPin = next
        if (next.length == 4) {
            val verified = viewModel.verifyPin(next)
            if (!verified) {
                errorText = "Incorrect PIN. Try again."
                scope.launch {
                    delay(420)
                    enteredPin = ""
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF051511),
                        Color(0xFF0B271F),
                        Color(0xFF040F0C)
                    )
                )
            )
            .systemBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp)
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Center-aligned User Avatar / Initials + Welcome Greeting
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .shadow(14.dp, CircleShape, ambientColor = Color(0xFF37D0A0), spotColor = Color(0xFF37D0A0))
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF37D0A0), Color(0xFF0B6B54))
                            )
                        )
                        .border(2.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 24.sp,
                        color = Color.White
                    )
                }

                Text(
                    text = "Welcome back, $displayName",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.09f))
                        .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)
                        .padding(horizontal = 13.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = Color(0xFF4EE0B0),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Enter 4-digit PIN · $activeWorkspaceName",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        color = Color(0xFFD5E6E0)
                    )
                }
            }

            // 4 Sleek Animated PIN Dots
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(4) { index ->
                        val filled = index < enteredPin.length
                        val isError = errorText != null
                        Box(
                            modifier = Modifier
                                .size(if (filled) 20.dp else 16.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isError -> Color(0xFFFF7A6C)
                                        filled -> Color(0xFF4EE0B0)
                                        else -> Color.White.copy(alpha = 0.14f)
                                    }
                                )
                                .border(
                                    width = 1.5.dp,
                                    color = when {
                                        isError -> Color(0xFFFF7A6C)
                                        filled -> Color(0xFF4EE0B0)
                                        else -> Color.White.copy(alpha = 0.35f)
                                    },
                                    shape = CircleShape
                                )
                        )
                    }
                }

                Text(
                    text = errorText ?: " ",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = Color(0xFFFF7A6C),
                    textAlign = TextAlign.Center
                )
            }

            // Large Custom Circular Numeric Keypad with Bottom-Right Fingerprint Button
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9")
                )
                rows.forEach { rowDigits ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        rowDigits.forEach { digit ->
                            PinKeypadButton(
                                label = digit,
                                onClick = { onDigitTapped(digit) }
                            )
                        }
                    }
                }

                // Bottom row: Backspace (bottom-left), 0 (center), Fingerprint (bottom-right)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Bottom-Left: Backspace
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)
                            .clickable {
                                if (enteredPin.isNotEmpty()) {
                                    enteredPin = enteredPin.dropLast(1)
                                    errorText = null
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Backspace,
                            contentDescription = "Backspace",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Bottom-Center: 0
                    PinKeypadButton(
                        label = "0",
                        onClick = { onDigitTapped("0") }
                    )

                    // Bottom-Right: Prominent Fingerprint Button
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .shadow(
                                elevation = if (canUseBiometric) 8.dp else 0.dp,
                                shape = CircleShape,
                                ambientColor = Color(0xFF37D0A0),
                                spotColor = Color(0xFF37D0A0)
                            )
                            .clip(CircleShape)
                            .background(
                                if (canUseBiometric) {
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFF37D0A0), Color(0xFF0B6B54))
                                    )
                                } else {
                                    Brush.linearGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.1f),
                                            Color.White.copy(alpha = 0.06f)
                                        )
                                    )
                                }
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (canUseBiometric) Color(0xFF4EE0B0) else Color.White.copy(alpha = 0.15f),
                                shape = CircleShape
                            )
                            .clickable(enabled = canUseBiometric) { triggerBiometric() }
                            .testTag("pin_key_biometric"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fingerprint,
                            contentDescription = "Unlock with Fingerprint",
                            tint = if (canUseBiometric) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PinKeypadButton(
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(68.dp)
            .shadow(4.dp, CircleShape)
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.07f)
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable(onClick = onClick)
            .testTag("pin_key_$label"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            color = Color.White
        )
    }
}
