package com.meetingalert.app.presentation.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.meetingalert.app.core.designsystem.MeetingAlertColors
import com.meetingalert.app.core.designsystem.MeetingAlertSpacing
import com.meetingalert.app.core.designsystem.StatusDotPill
import com.meetingalert.app.core.designsystem.subtleCardBorder

@Composable
fun AuthScreenContainer(
    topBar: @Composable () -> Unit = { Spacer(modifier = Modifier.height(64.dp)) },
    content: @Composable ColumnScope.() -> Unit
) {
    Scaffold(
        topBar = topBar,
        containerColor = MeetingAlertColors.ObsidianBg
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = MeetingAlertSpacing.Xl, vertical = MeetingAlertSpacing.Sm),
            verticalArrangement = Arrangement.Top,
            content = content
        )
    }
}

@Composable
fun AuthBrandHeader(
    title: String,
    subtitle: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MeetingAlertColors.IrisContainer)
                .border(
                    width = 1.dp,
                    color = MeetingAlertColors.PrimaryViolet.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.NotificationsActive,
                contentDescription = "Meeting Alert",
                tint = MeetingAlertColors.LavenderAccent,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Md))
        Text(
            text = "MEETING ALERT",
            style = MaterialTheme.typography.labelSmall,
            color = MeetingAlertColors.LavenderAccent,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(MeetingAlertSpacing.Xxs))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MeetingAlertColors.ObsidianTextPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = MeetingAlertColors.ObsidianTextSecondary
        )
    }
}

@Composable
fun AuthenticationTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    leadingIcon: ImageVector,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    errorMessage: String? = null,
    placeholder: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    imeAction: ImeAction = ImeAction.Next,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        leadingIcon = {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (errorMessage != null) {
                    MeetingAlertColors.PriorityCritical
                } else {
                    MeetingAlertColors.ObsidianTextSecondary
                }
            )
        },
        singleLine = true,
        enabled = enabled,
        isError = errorMessage != null,
        supportingText = errorMessage?.let { msg -> { Text(msg) } },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MeetingAlertColors.ObsidianSurfaceElevated,
            unfocusedContainerColor = MeetingAlertColors.ObsidianSurface,
            focusedBorderColor = MeetingAlertColors.PrimaryViolet,
            unfocusedBorderColor = MeetingAlertColors.ObsidianBorder,
            focusedLabelColor = MeetingAlertColors.LavenderAccent,
            unfocusedLabelColor = MeetingAlertColors.ObsidianTextSecondary,
            cursorColor = MeetingAlertColors.PrimaryViolet
        ),
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            capitalization = capitalization,
            imeAction = imeAction,
            autoCorrectEnabled = keyboardType == KeyboardType.Text
        ),
        keyboardActions = keyboardActions,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun PasswordTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isVisible: Boolean,
    onToggleVisibility: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    errorMessage: String? = null,
    supportingHint: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = if (errorMessage != null) {
                    MeetingAlertColors.PriorityCritical
                } else {
                    MeetingAlertColors.ObsidianTextSecondary
                }
            )
        },
        trailingIcon = {
            IconButton(
                onClick = onToggleVisibility,
                enabled = enabled
            ) {
                Icon(
                    imageVector = if (isVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = if (isVisible) "Hide password" else "Show password",
                    tint = MeetingAlertColors.ObsidianTextSecondary
                )
            }
        },
        singleLine = true,
        enabled = enabled,
        isError = errorMessage != null,
        supportingText = when {
            errorMessage != null -> ({ Text(errorMessage) })
            supportingHint != null -> ({ Text(supportingHint) })
            else -> null
        },
        visualTransformation = if (isVisible) VisualTransformation.None else PasswordVisualTransformation(),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MeetingAlertColors.ObsidianSurfaceElevated,
            unfocusedContainerColor = MeetingAlertColors.ObsidianSurface,
            focusedBorderColor = MeetingAlertColors.PrimaryViolet,
            unfocusedBorderColor = MeetingAlertColors.ObsidianBorder,
            focusedLabelColor = MeetingAlertColors.LavenderAccent,
            unfocusedLabelColor = MeetingAlertColors.ObsidianTextSecondary,
            cursorColor = MeetingAlertColors.PrimaryViolet
        ),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = imeAction,
            autoCorrectEnabled = false
        ),
        keyboardActions = keyboardActions,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun PrimaryAuthButton(
    text: String,
    onClick: () -> Unit,
    isLoading: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loadingText: String? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled && !isLoading,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MeetingAlertColors.PrimaryViolet,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        if (isLoading) {
            AuthLoadingIndicator(label = loadingText)
        } else {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun AuthLoadingIndicator(label: String? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.semantics {
            contentDescription = label ?: "Loading"
        }
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary
        )
        if (!label.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun AuthErrorMessage(
    message: String,
    onDismiss: (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MeetingAlertColors.PriorityCritical.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, MeetingAlertColors.PriorityCritical.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = MeetingAlertSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = "Error",
                tint = MeetingAlertColors.PriorityCritical,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MeetingAlertColors.ObsidianTextPrimary,
                modifier = Modifier.weight(1f)
            )
            if (onDismiss != null) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = "Dismiss",
                        color = MeetingAlertColors.LavenderAccent
                    )
                }
            }
        }
    }
}

@Composable
fun AuthInfoBanner(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MeetingAlertColors.IrisContainer,
        border = BorderStroke(1.dp, MeetingAlertColors.PrimaryViolet.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = MeetingAlertSpacing.Sm),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Outlined.MarkEmailRead,
                contentDescription = "Information",
                tint = MeetingAlertColors.LavenderAccent,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MeetingAlertColors.OnIrisContainer
            )
        }
    }
}

@Composable
fun LocalDevModeCard(
    isFirebaseConfigured: Boolean,
    isLoading: Boolean,
    onContinueLocalDev: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MeetingAlertColors.ObsidianSurface
        ),
        border = subtleCardBorder()
    ) {
        Column(modifier = Modifier.padding(MeetingAlertSpacing.Md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Development Local Mode",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MeetingAlertColors.ObsidianTextPrimary
                )
                StatusDotPill(
                    label = "Debug",
                    color = MeetingAlertColors.WarningAmber
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isFirebaseConfigured) {
                    "Debug build: test local Room, notification, and simulator features offline."
                } else {
                    "Firebase is not configured. Use Local Mode to test the Android MVP without cloud sync."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MeetingAlertColors.ObsidianTextSecondary
            )
            Spacer(modifier = Modifier.height(MeetingAlertSpacing.Sm))
            OutlinedButton(
                onClick = onContinueLocalDev,
                enabled = !isLoading,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MeetingAlertColors.ObsidianBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(MeetingAlertSpacing.MinTouchTarget)
            ) {
                Text(
                    text = "Continue in Local Dev Mode",
                    color = MeetingAlertColors.LavenderAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
