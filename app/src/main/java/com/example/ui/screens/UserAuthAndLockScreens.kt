package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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

private enum class OnboardingStage {
    FEATURE_TOUR,
    WELCOME_CONNECT,
    SECURITY_PIN
}

@Composable
fun WelcomeSetupScreen(
    authState: UserAuthState,
    viewModel: PocketManagerViewModel
) {
    val context = LocalContext.current
    val hasBiometricHw = remember { UserAuthManager.isBiometricHardwareAvailable(context) }
    val scope = rememberCoroutineScope()

    var stage by remember { mutableStateOf(OnboardingStage.FEATURE_TOUR) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })

    var connectedName by remember { mutableStateOf(authState.userName) }
    var connectedEmail by remember { mutableStateOf(authState.backupEmail) }
    var googleError by remember { mutableStateOf<String?>(null) }

    // Optional PIN & Biometric state after Google Sign-In
    var enableBiometric by remember { mutableStateOf(hasBiometricHw) }
    var pinDigits by remember { mutableStateOf("") }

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

            googleError = null
            connectedName = gName
            connectedEmail = gEmail
            viewModel.onGoogleAccountConnected(gName, gEmail, gPhoto)
            stage = OnboardingStage.SECURITY_PIN
        }.onFailure { err ->
            val msg = err.message ?: "Google Sign-In failed"
            googleError = msg
            viewModel.showToast(msg, ToastKind.WARN)
        }
    }

    BackHandler(enabled = stage != OnboardingStage.FEATURE_TOUR || pagerState.currentPage > 0) {
        when (stage) {
            OnboardingStage.SECURITY_PIN -> stage = OnboardingStage.WELCOME_CONNECT
            OnboardingStage.WELCOME_CONNECT -> stage = OnboardingStage.FEATURE_TOUR
            OnboardingStage.FEATURE_TOUR -> {
                if (pagerState.currentPage > 0) {
                    scope.launch {
                        pagerState.animateScrollToPage(pagerState.currentPage - 1)
                    }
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
            AnimatedContent(
                targetState = stage,
                transitionSpec = {
                    if (targetState.ordinal > initialState.ordinal) {
                        (slideInHorizontally { width -> width / 3 } + fadeIn(tween(240)))
                            .togetherWith(slideOutHorizontally { width -> -width / 3 } + fadeOut(tween(180)))
                    } else {
                        (slideInHorizontally { width -> -width / 3 } + fadeIn(tween(240)))
                            .togetherWith(slideOutHorizontally { width -> width / 3 } + fadeOut(tween(180)))
                    }
                },
                label = "onboarding_stage_transition",
                modifier = Modifier.fillMaxSize()
            ) { currentStage ->
                when (currentStage) {
                    OnboardingStage.FEATURE_TOUR -> {
                        OnboardingFeatureTourContent(
                            pagerState = pagerState,
                            onNextSlide = {
                                if (pagerState.currentPage < 2) {
                                    scope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                    }
                                } else {
                                    stage = OnboardingStage.WELCOME_CONNECT
                                }
                            },
                            onSkipToWelcome = {
                                stage = OnboardingStage.WELCOME_CONNECT
                            }
                        )
                    }

                    OnboardingStage.WELCOME_CONNECT -> {
                        OnboardingWelcomeConnectScreen(
                            googleError = googleError,
                            onBackToTour = { stage = OnboardingStage.FEATURE_TOUR },
                            onContinueWithGoogle = {
                                googleError = null
                                try {
                                    val client = UserAuthManager.buildGoogleSignInClient(context)
                                    googleSignInLauncher.launch(client.signInIntent)
                                } catch (e: Exception) {
                                    val msg = e.message ?: "Could not launch Google Sign-In"
                                    googleError = msg
                                    viewModel.showToast(msg, ToastKind.ERROR)
                                }
                            },
                            onSkipSetupForNow = {
                                viewModel.skipOnboardingSetup()
                            }
                        )
                    }

                    OnboardingStage.SECURITY_PIN -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.1f))
                                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                        .clickable { stage = OnboardingStage.WELCOME_CONNECT },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0xFF37D0A0).copy(alpha = 0.14f))
                                        .border(1.dp, Color(0xFF37D0A0).copy(alpha = 0.35f), CircleShape)
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = Color(0xFF4EE0B0),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Google Connected",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF4EE0B0)
                                    )
                                }
                            }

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
                                        name = connectedName.trim(),
                                        mobile = "",
                                        backupEmail = connectedEmail.trim(),
                                        pin = pinDigits,
                                        enableAppLock = pinDigits.length == 4,
                                        enableBiometric = enableBiometric
                                    )
                                },
                                onSkipPinAndFinish = {
                                    viewModel.completeOnboardingSetup(
                                        name = connectedName.trim(),
                                        mobile = "",
                                        backupEmail = connectedEmail.trim(),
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
}

@Composable
private fun OnboardingFeatureTourContent(
    pagerState: androidx.compose.foundation.pager.PagerState,
    onNextSlide: () -> Unit,
    onSkipToWelcome: () -> Unit
) {
    val isLastSlide = pagerState.currentPage == 2

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Header with Brand Badge & "Skip" Action on Slides 1-2
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF37D0A0), Color(0xFF0B6B54))
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = "Pocket Manager",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column {
                    Text(
                        text = "Pocket Manager",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                    Text(
                        text = "Personal & Business Finance OS",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = Color(0xFF9AC0B5)
                    )
                }
            }

            if (!isLastSlide) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.1f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .clickable { onSkipToWelcome() }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                        .testTag("onboarding_tour_skip_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Skip",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = Color(0xFF4EE0B0)
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(56.dp))
            }
        }

        // Interactive 3-Slide HorizontalPager
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 12.dp)
        ) { page ->
            when (page) {
                0 -> FeatureTourSlidePage(
                    badgeText = "ALL-IN-ONE FINANCE & MULTI-PROFILE",
                    headline = "Track Every Rupee Across Personal & Business",
                    subtitle = "Manage separate isolated profiles, smart categories, and daily budgets effortlessly.",
                    illustration = { Slide1MultiProfileIllustration() }
                )

                1 -> FeatureTourSlidePage(
                    badgeText = "DEBTS, SPLIT BILLS & SMART REMINDERS",
                    headline = "Never Miss a Due Date or Shared Expense",
                    subtitle = "Track money you lend or owe, split group bills fairly, and reach your savings goals faster.",
                    illustration = { Slide2DebtsSplitGoalsIllustration() }
                )

                else -> FeatureTourSlidePage(
                    badgeText = "100% OFFLINE PRIVACY & GOOGLE DRIVE BACKUP",
                    headline = "Your Data Stays Yours — Private & Encrypted",
                    subtitle = "Works 100% offline with PIN & Fingerprint lock, plus one-tap private backup to your own Google Drive.",
                    illustration = { Slide3PrivacyCloudBackupIllustration() }
                )
            }
        }

        // Bottom Controls: Animated Page Indicator Dots + Next / Get Started Button
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(3) { index ->
                    val isSelected = pagerState.currentPage == index
                    val pillWidth by animateDpAsState(
                        targetValue = if (isSelected) 30.dp else 9.dp,
                        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                        label = "pager_dot_width"
                    )
                    Box(
                        modifier = Modifier
                            .height(9.dp)
                            .width(pillWidth)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) Color(0xFF37D0A0)
                                else Color.White.copy(alpha = 0.22f)
                            )
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .shadow(
                        elevation = 10.dp,
                        shape = CircleShape,
                        ambientColor = Color(0xFF37D0A0),
                        spotColor = Color(0xFF37D0A0)
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color(0xFF37D0A0), Color(0xFF12866A))
                        )
                    )
                    .clickable { onNextSlide() }
                    .testTag("onboarding_tour_next_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isLastSlide) "Get Started" else "Next",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.5.sp,
                        color = Color(0xFF041712)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Color(0xFF041712),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureTourSlidePage(
    badgeText: String,
    headline: String,
    subtitle: String,
    illustration: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Feature Highlight Illustration Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.11f),
                            Color.White.copy(alpha = 0.05f)
                        )
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(26.dp))
                .padding(18.dp)
        ) {
            illustration()
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Pill Badge
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xFF37D0A0).copy(alpha = 0.14f))
                .border(1.dp, Color(0xFF37D0A0).copy(alpha = 0.32f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = badgeText,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
                letterSpacing = 0.8.sp,
                color = Color(0xFF4EE0B0)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = headline,
            fontFamily = SoraFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 23.sp,
            lineHeight = 30.sp,
            color = Color.White,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = subtitle,
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
            color = Color(0xFFB3CEC5),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}

@Composable
private fun Slide1MultiProfileIllustration() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Isolated Workspace Switcher Preview
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0B6B54))
                    .border(1.dp, Color(0xFF4EE0B0).copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Column {
                    Text(
                        text = "Personal",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Color.White
                    )
                    Text(
                        text = "Active Workspace",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.sp,
                        color = Color(0xFFB9F3DF)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Storefront,
                    contentDescription = null,
                    tint = Color(0xFF4EE0B0),
                    modifier = Modifier.size(16.dp)
                )
                Column {
                    Text(
                        text = "Business",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Color.White
                    )
                    Text(
                        text = "Isolated Ledger",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.sp,
                        color = Color(0xFFA7C4BC)
                    )
                }
            }
        }

        // Daily Income & Expense Summary Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF071B15))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "MONTHLY INFLOW",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = Color(0xFF9AC0B5)
                )
                Text(
                    text = "+₹68,500",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = Color(0xFF4EE0B0)
                )
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(30.dp)
                    .background(Color.White.copy(alpha = 0.14f))
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "SMART BUDGET SPENT",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = Color(0xFF9AC0B5)
                )
                Text(
                    text = "-₹19,240",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = Color(0xFFF6B955)
                )
            }
        }

        // Smart Categories Preview Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TourFeatureChip(
                icon = Icons.Default.Restaurant,
                label = "Food & Dining",
                accent = Color(0xFF37D0A0),
                modifier = Modifier.weight(1f)
            )
            TourFeatureChip(
                icon = Icons.Default.Celebration,
                label = "Events & Bills",
                accent = Color(0xFFE8A33D),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun Slide2DebtsSplitGoalsIllustration() {
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        // Debt / Receivable Alert Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(15.dp))
                .background(Color(0xFF071B15))
                .border(1.dp, Color(0xFF37D0A0).copy(alpha = 0.3f), RoundedCornerShape(15.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF37D0A0).copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = Color(0xFF4EE0B0),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = "Receivable Due Alert",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = Color.White
                    )
                    Text(
                        text = "Rahul · WhatsApp & SMS reminder ready",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.5.sp,
                        color = Color(0xFFA7C4BC)
                    )
                }
            }
            Text(
                text = "₹4,500",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                color = Color(0xFF4EE0B0)
            )
        }

        // Group Split Settlement Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(15.dp))
                .background(Color.White.copy(alpha = 0.07f))
                .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(15.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFE8A33D).copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Groups,
                        contentDescription = null,
                        tint = Color(0xFFF6B955),
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column {
                    Text(
                        text = "Weekend Trip Split",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = Color.White
                    )
                    Text(
                        text = "4 friends · Exact per-member shares",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.5.sp,
                        color = Color(0xFFA7C4BC)
                    )
                }
            }
            Text(
                text = "Settled ✓",
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                color = Color(0xFFF6B955)
            )
        }

        // Savings Goal Progress Bar Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(15.dp))
                .background(Color.White.copy(alpha = 0.07f))
                .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(15.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Savings Goal · Emergency Fund",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Color.White
                )
                Text(
                    text = "82%",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    color = Color(0xFF4EE0B0)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.82f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xFF37D0A0), Color(0xFF0B6B54))
                            )
                        )
                )
            }
        }
    }
}

@Composable
private fun Slide3PrivacyCloudBackupIllustration() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Offline & Biometric Lock Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF071B15))
                .border(1.dp, Color(0xFF37D0A0).copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF37D0A0), Color(0xFF0B6B54))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Fingerprint,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "PIN & Biometric App Lock",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = Color.White
                )
                Text(
                    text = "100% local SQLite storage — works offline with zero ads or tracking",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = Color(0xFFA7C4BC)
                )
            }
        }

        // Private Google Drive appDataFolder Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Color(0xFF37D0A0).copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CloudDone,
                    contentDescription = null,
                    tint = Color(0xFF4EE0B0),
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Private Google Drive Backup",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = Color.White
                )
                Text(
                    text = "Encrypted hidden appDataFolder sync & 1-tap restore across devices",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = Color(0xFFA7C4BC)
                )
            }
        }
    }
}

@Composable
private fun TourFeatureChip(
    icon: ImageVector,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OnboardingWelcomeConnectScreen(
    googleError: String?,
    onBackToTour: () -> Unit,
    onContinueWithGoogle: () -> Unit,
    onSkipSetupForNow: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Bar with Back Button to Feature Tour
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.1f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                    .clickable { onBackToTour() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to feature tour",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF37D0A0).copy(alpha = 0.14f))
                    .border(1.dp, Color(0xFF37D0A0).copy(alpha = 0.32f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = Color(0xFF4EE0B0),
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Ready to Launch",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = Color(0xFF4EE0B0)
                )
            }
        }

        // Center Brand Hero Section
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .shadow(
                        elevation = 18.dp,
                        shape = RoundedCornerShape(24.dp),
                        ambientColor = Color(0xFF37D0A0),
                        spotColor = Color(0xFF37D0A0)
                    )
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF37D0A0), Color(0xFF0B6B54))
                        )
                    )
                    .border(1.5.dp, Color.White.copy(alpha = 0.32f), RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AccountBalanceWallet,
                    contentDescription = "Pocket Manager Emblem",
                    tint = Color.White,
                    modifier = Modifier.size(38.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Pocket Manager",
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 27.sp,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Your complete offline-first Personal & Business Finance OS",
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.5.sp,
                color = Color(0xFFB3CEC5),
                textAlign = TextAlign.Center
            )
        }

        // Streamlined Bottom Welcome Card (ONLY 2 Clean Options)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .background(Color(0xFFF8FAF9))
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Choose how you want to start",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 19.sp,
                    color = Color(0xFF0B1F1A)
                )
                Text(
                    text = "Sign in with Google for 1-tap private Drive backup, or start immediately in local offline mode.",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = Color(0xFF526660)
                )
            }

            // Option 1: Primary Prominent "Continue with Google" Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color(0xFF12866A), Color(0xFF0B6B54))
                        )
                    )
                    .clickable { onContinueWithGoogle() }
                    .padding(horizontal = 20.dp)
                    .testTag("onboarding_continue_google_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "G",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = Color(0xFF0B6B54)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Continue with Google",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    color = Color.White
                )
            }

            if (!googleError.isNullOrBlank()) {
                Text(
                    text = googleError,
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = Color(0xFFD9383A),
                    textAlign = TextAlign.Center
                )
            }

            // Option 2: Secondary Subtle "Skip setup for now" Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEAF2EF))
                    .border(1.dp, Color(0xFFD0DFDA), CircleShape)
                    .clickable { onSkipSetupForNow() }
                    .testTag("onboarding_skip_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Skip setup for now",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Color(0xFF28423B)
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
                        text = "Enter 4-digit PIN · $activeWorkspaceName · ${authState.appLockTimeout.shortLabel} lock",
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
