package dev.harbroi.memories.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import dev.harbroi.memories.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.harbroi.memories.telegram.AuthStep

@Composable
fun LoginScreen(
    authStep: AuthStep,
    authError: String?,
    onSendPhone: (String) -> Unit,
    onSendCode: (String) -> Unit,
    onSendPassword: (String) -> Unit,
    onSendEmail: (String) -> Unit,
    onSendEmailCode: (String) -> Unit,
    onChangeNumber: () -> Unit
) {
    var input by remember(authStep) { mutableStateOf("") }
    var isSubmitting by remember(authStep, authError) { mutableStateOf(false) }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Image(
                painter = painterResource(id = R.drawable.login_banner),
                contentDescription = "Memories",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(2f)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Top,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Memories",
                    style = MaterialTheme.typography.headlineMedium
                )
                Spacer(modifier = Modifier.height(12.dp))

            if (authStep == AuthStep.Loading) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(12.dp))
                Text("Connecting to Telegram...", style = MaterialTheme.typography.bodyMedium)
            } else {
                val label = when (authStep) {
                    AuthStep.Phone -> "Phone Number (e.g. +639XXXXXXXXX)"
                    AuthStep.Code -> "Verification Code"
                    AuthStep.Password -> "2FA Password"
                    AuthStep.Email -> "Email Address"
                    AuthStep.EmailCode -> "Email Verification Code"
                    else -> ""
                }
                val keyboardType = when (authStep) {
                    AuthStep.Phone -> KeyboardType.Phone
                    AuthStep.Code, AuthStep.EmailCode -> KeyboardType.Number
                    AuthStep.Password -> KeyboardType.Password
                    AuthStep.Email -> KeyboardType.Email
                    else -> KeyboardType.Text
                }

                if (authStep == AuthStep.Code) {
                    Text(
                        text = "A verification code has been sent to your Telegram account.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(label) },
                    prefix = if (authStep == AuthStep.Phone) {
                        { Text("+") }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    visualTransformation = if (authStep == AuthStep.Password) {
                        PasswordVisualTransformation()
                    } else {
                        androidx.compose.ui.text.input.VisualTransformation.None
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (!authError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = formatAuthError(authError),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        isSubmitting = true
                        when (authStep) {
                            AuthStep.Phone -> {
                                val trimmed = input.trim()
                                onSendPhone(if (trimmed.startsWith("+")) trimmed else "+$trimmed")
                            }
                            AuthStep.Code -> onSendCode(input)
                            AuthStep.Password -> onSendPassword(input)
                            AuthStep.Email -> onSendEmail(input)
                            AuthStep.EmailCode -> onSendEmailCode(input)
                            else -> {}
                        }
                    },
                    enabled = input.isNotBlank() && !isSubmitting,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Please wait...")
                    } else {
                        Text("Continue")
                    }
                }
                if (authStep == AuthStep.Code) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = onChangeNumber) {
                        Text("Change Number")
                    }
                }
            }
            }
        }
    }
}

private fun formatAuthError(raw: String): String {
    val match = Regex("""retry after (\d+)""", RegexOption.IGNORE_CASE).find(raw) ?: return raw
    val totalSeconds = match.groupValues[1].toLongOrNull() ?: return raw
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    val formatted = buildString {
        if (hours > 0L) append("${hours}h ")
        if (minutes > 0L || hours > 0L) append("${minutes}m")
        if (hours == 0L && minutes == 0L) append("${seconds}s")
    }.trim()
    return raw.replaceRange(match.range, "retry after $formatted")
}
