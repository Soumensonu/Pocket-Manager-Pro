package com.example.ui.screens

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.UserAuthManager
import com.example.data.UserAuthState
import com.example.ui.components.*
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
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
    val c = PocketTheme.colors
    val context = LocalContext.current
    val hasBiometricHw = remember { UserAuthManager.isBiometricHardwareAvailable(context) }

    var fullName by remember { mutableStateOf(authState.userName) }
    var mobileNumber by remember { mutableStateOf(authState.mobileNumber) }
    var backupEmail by remember { mutableStateOf(authState.backupEmail) }
    var enablePinLock by remember { mutableStateOf(false) }
    var pinCode by remember { mutableStateOf("") }
    var enableBiometric by remember { mutableStateOf(hasBiometricHw) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF071612), Color(0xFF0D2821), Color(0xFF06110E))
                )
            )
            .systemBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 3D Brand Header Badge
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .shadow(12.dp, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF37D0A0), Color(0xFF0B6B54))
                        )
                    )
                    .border(1.5.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AccountBalanceWallet,
                    contentDescription = "Pocket Manager",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Welcome to Pocket Manager",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 23.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Set up your identity, backup email & optional 4-digit App Lock",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.5.sp,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center
                )
            }

            // Main Tactile Setup Card
            Panel(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(c.brand50),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = c.brand600,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "User Identity & Backup Contact",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = c.ink900
                            )
                            Text(
                                text = "Used for profile identification & data backup recovery",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.sp,
                                color = c.ink600
                            )
                        }
                    }

                    PocketField(label = "Full Name *") {
                        PocketInput(
                            value = fullName,
                            onValueChange = {
                                fullName = it
                                errorMessage = null
                            },
                            placeholder = "e.g. Soumen Giri",
                            modifier = Modifier.testTag("onboarding_name_input")
                        )
                    }

                    PocketField(
                        label = "Mobile Number *",
                        hint = "Enter your 10-digit mobile number"
                    ) {
                        PocketInput(
                            value = mobileNumber,
                            onValueChange = {
                                mobileNumber = it.filter { ch -> ch.isDigit() || ch == '+' || ch == '-' || ch == ' ' }.take(15)
                                errorMessage = null
                            },
                            placeholder = "e.g. 9876543210",
                            keyboardType = KeyboardType.Phone,
                            modifier = Modifier.testTag("onboarding_mobile_input")
                        )
                    }

                    PocketField(
                        label = "Backup Email Address *",
                        hint = "For sending or recovering JSON & PDF backups"
                    ) {
                        PocketInput(
                            value = backupEmail,
                            onValueChange = {
                                backupEmail = it
                                errorMessage = null
                            },
                            placeholder = "e.g. you@gmail.com",
                            keyboardType = KeyboardType.Email,
                            modifier = Modifier.testTag("onboarding_email_input")
                        )
                    }

                    // Optional 4-Digit Security PIN Section
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.paper200.copy(alpha = 0.6f))
                            .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = c.brand600,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Enable 4-Digit PIN App Lock (Optional)",
                                        fontFamily = SoraFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = c.ink900
                                    )
                                    Text(
                                        text = "Protect your financial data when opening the app",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 11.sp,
                                        color = c.ink600
                                    )
                                }
                            }
                            Switch(
                                checked = enablePinLock,
                                onCheckedChange = {
                                    enablePinLock = it
                                    errorMessage = null
                                }
                            )
                        }

                        if (enablePinLock) {
                            PocketField(
                                label = "4-Digit Security PIN",
                                hint = "Enter exactly 4 digits (e.g. 1234)"
                            ) {
                                PocketInput(
                                    value = pinCode,
                                    onValueChange = { input ->
                                        pinCode = input.filter { it.isDigit() }.take(4)
                                        errorMessage = null
                                    },
                                    placeholder = "••••",
                                    keyboardType = KeyboardType.NumberPassword,
                                    modifier = Modifier.testTag("onboarding_pin_input")
                                )
                            }

                            if (hasBiometricHw) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Fingerprint,
                                            contentDescription = null,
                                            tint = c.brand600,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Text(
                                            text = "Allow Fingerprint / Biometric unlock",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = c.ink800
                                        )
                                    }
                                    Switch(
                                        checked = enableBiometric,
                                        onCheckedChange = { enableBiometric = it }
                                    )
                                }
                            }
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.coral.copy(alpha = 0.12f))
                                .border(1.dp, c.coral.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = c.coral,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = errorMessage!!,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = c.coral
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PocketBtn(
                            text = "Skip for now",
                            variant = BtnVariant.GHOST,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("onboarding_skip_button"),
                            onClick = { viewModel.skipOnboardingSetup() }
                        )
                        PocketBtn(
                            text = "Complete Setup",
                            variant = BtnVariant.PRIMARY,
                            modifier = Modifier
                                .weight(1.4f)
                                .testTag("onboarding_submit_button"),
                            onClick = {
                                val cleanName = fullName.trim()
                                val cleanMobile = mobileNumber.trim()
                                val cleanEmail = backupEmail.trim()

                                when {
                                    cleanName.isBlank() -> {
                                        errorMessage = "Please enter your full name"
                                    }
                                    !UserAuthManager.isValidMobile(cleanMobile) -> {
                                        errorMessage = "Please enter a valid 10-digit mobile number"
                                    }
                                    !UserAuthManager.isValidEmail(cleanEmail) -> {
                                        errorMessage = "Please enter a valid backup email address"
                                    }
                                    enablePinLock && !UserAuthManager.isValidPin(pinCode) -> {
                                        errorMessage = "Please enter a valid 4-digit numeric PIN"
                                    }
                                    else -> {
                                        viewModel.completeOnboardingSetup(
                                            name = cleanName,
                                            mobile = cleanMobile,
                                            backupEmail = cleanEmail,
                                            pin = pinCode,
                                            enableAppLock = enablePinLock,
                                            enableBiometric = enableBiometric
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AppLockScreen(
    authState: UserAuthState,
    activeWorkspaceName: String,
    viewModel: PocketManagerViewModel
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val canUseBiometric = remember(authState.biometricEnabled) {
        authState.biometricEnabled && UserAuthManager.isBiometricHardwareAvailable(context)
    }

    var enteredPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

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
                errorText = "Incorrect 4-digit PIN. Please try again."
                scope.launch {
                    delay(450)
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
                    colors = listOf(Color(0xFF061310), Color(0xFF0D2821), Color(0xFF050E0C))
                )
            )
            .systemBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Lock Icon & User Info
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .shadow(10.dp, CircleShape)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF37D0A0), Color(0xFF0B6B54))
                            )
                        )
                        .border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "App Locked",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Text(
                    text = if (authState.userName.isNotBlank()) "Welcome back, ${authState.userName}" else "Pocket Manager Locked",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.1f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = Color(0xFF4EE0B0),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Enter 4-Digit PIN · $activeWorkspaceName",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            // 4-Digit PIN Dots Indicator
            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(4) { index ->
                    val filled = index < enteredPin.length
                    val isError = errorText != null
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isError -> Color(0xFFFF7A6C)
                                    filled -> Color(0xFF4EE0B0)
                                    else -> Color.White.copy(alpha = 0.15f)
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

            if (errorText != null) {
                Text(
                    text = errorText!!,
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    color = Color(0xFFFF7A6C),
                    textAlign = TextAlign.Center
                )
            } else {
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Tactile 3D Keypad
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
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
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

                // Bottom row: Biometric, 0, Backspace
                Row(
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canUseBiometric) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF4EE0B0).copy(alpha = 0.16f))
                                .border(1.dp, Color(0xFF4EE0B0).copy(alpha = 0.45f), CircleShape)
                                .clickable { triggerBiometric() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = "Unlock with Fingerprint",
                                tint = Color(0xFF4EE0B0),
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(68.dp))
                    }

                    PinKeypadButton(
                        label = "0",
                        onClick = { onDigitTapped("0") }
                    )

                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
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
                }
            }

            if (canUseBiometric) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)
                        .clickable { triggerBiometric() }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Fingerprint,
                        contentDescription = null,
                        tint = Color(0xFF4EE0B0),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Tap to Unlock with Fingerprint",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = Color.White
                    )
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
