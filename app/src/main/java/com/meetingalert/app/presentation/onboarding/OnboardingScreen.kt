package com.meetingalert.app.presentation.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meetingalert.app.BuildConfig
import com.meetingalert.app.core.designsystem.MeetingAlertColors
import com.meetingalert.app.core.designsystem.MeetingAlertSpacing
import com.meetingalert.app.core.designsystem.subtleCardBorder

private data class OnboardingPage(
    val title: String,
    val subtitle: String,
    val detail: String,
    val icon: ImageVector
)

private val onboardingPages = listOf(
    OnboardingPage(
        title = "Welcome to Meeting Alert",
        subtitle = "Never miss your moment in long online meetings.",
        detail = "Focus on your work while Meeting Alert watches for your name, roll number, or assigned topics.",
        icon = Icons.Outlined.Psychology
    ),
    OnboardingPage(
        title = "Smart Alarm, Not Just a Ping",
        subtitle = "Escalating alerts that repeat until acknowledged.",
        detail = "Configure repetition intervals, quiet hours, and priority levels so urgent requests stand out immediately.",
        icon = Icons.Outlined.NotificationsActive
    ),
    OnboardingPage(
        title = "How It Works Across Devices",
        subtitle = "Android MVP + Future Chrome Extension.",
        detail = "This Android app manages your profiles, keywords, and alert history. Live Google Meet caption monitoring will be provided by the upcoming Chrome Extension.",
        icon = Icons.Outlined.Extension
    ),
    OnboardingPage(
        title = "Notification Permission",
        subtitle = "Required for timely smart alerts.",
        detail = "Meeting Alert only requests notification permission—never microphone, contacts, or location.",
        icon = Icons.Outlined.VerifiedUser
    ),
    OnboardingPage(
        title = "Account & Cloud Sync",
        subtitle = "Keep your profiles ready across devices.",
        detail = if (BuildConfig.DEBUG) {
            "Sign in with your account to sync profiles and receive alerts, or use local development mode for offline testing."
        } else {
            "Sign in with your account to sync your meeting profiles, keywords, and alert settings across devices."
        },
        icon = Icons.Outlined.AccountCircle
    ),
    OnboardingPage(
        title = "Ready to Configure",
        subtitle = "Create your profile and keywords next.",
        detail = if (BuildConfig.DEBUG) {
            "You can set up multiple meeting profiles (University, Team Standup, Client Call) and test alerts using the debug simulator."
        } else {
            "You can set up multiple meeting profiles (University, Team Standup, Client Call) and customize alert priorities next."
        },
        icon = Icons.Outlined.Tune
    )
)

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val page = onboardingPages[state.currentStep]

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setNotificationGranted(granted)
    }

    Scaffold(
        containerColor = MeetingAlertColors.ObsidianBg
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(MeetingAlertSpacing.Xl),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Step ${state.currentStep + 1} of ${state.totalSteps}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MeetingAlertColors.LavenderAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = { viewModel.completeOnboarding(onFinished) }) {
                        Text(
                            text = "Skip",
                            color = MeetingAlertColors.ObsidianTextSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xs))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(state.totalSteps) { index ->
                        val isActive = index == state.currentStep
                        val isCompleted = index < state.currentStep
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (isActive) 24.dp else 8.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isActive -> MeetingAlertColors.PrimaryViolet
                                        isCompleted -> MeetingAlertColors.LavenderAccent.copy(alpha = 0.55f)
                                        else -> MeetingAlertColors.ObsidianSurfaceHighest
                                    }
                                )
                        )
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                border = subtleCardBorder(),
                colors = CardDefaults.cardColors(containerColor = MeetingAlertColors.ObsidianSurface)
            ) {
                Column(modifier = Modifier.padding(MeetingAlertSpacing.Xl)) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MeetingAlertColors.IrisContainer)
                            .border(
                                width = 1.dp,
                                color = MeetingAlertColors.PrimaryViolet.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(18.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = page.icon,
                            contentDescription = null,
                            tint = MeetingAlertColors.LavenderAccent,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(MeetingAlertSpacing.Lg))
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MeetingAlertColors.ObsidianTextPrimary
                    )
                    Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xs))
                    Text(
                        text = page.subtitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MeetingAlertColors.LavenderAccent,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))
                    Text(
                        text = page.detail,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MeetingAlertColors.ObsidianTextSecondary
                    )

                    if (state.currentStep == 3) {
                        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Md))
                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.setNotificationGranted(true)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (state.notificationGranted) {
                                    MeetingAlertColors.SuccessGreen.copy(alpha = 0.5f)
                                } else {
                                    MeetingAlertColors.PrimaryViolet.copy(alpha = 0.5f)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(MeetingAlertSpacing.MinTouchTarget)
                        ) {
                            if (state.notificationGranted) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = MeetingAlertColors.SuccessGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = if (state.notificationGranted) {
                                    "Notification Permission Granted"
                                } else {
                                    "Grant Notification Permission"
                                },
                                color = if (state.notificationGranted) {
                                    MeetingAlertColors.SuccessGreen
                                } else {
                                    MeetingAlertColors.LavenderAccent
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MeetingAlertSpacing.Sm)
            ) {
                if (state.currentStep > 0) {
                    OutlinedButton(
                        onClick = viewModel::previousStep,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MeetingAlertColors.ObsidianBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Text(
                            text = "Back",
                            color = MeetingAlertColors.ObsidianTextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Button(
                    onClick = {
                        if (state.currentStep == state.totalSteps - 1) {
                            viewModel.completeOnboarding(onFinished)
                        } else {
                            viewModel.nextStep()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MeetingAlertColors.PrimaryViolet,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Text(
                        text = if (state.currentStep == state.totalSteps - 1) "Get Started" else "Continue",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
