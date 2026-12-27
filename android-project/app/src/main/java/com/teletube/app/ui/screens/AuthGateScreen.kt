package com.teletube.app.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teletube.app.R
import com.teletube.app.model.TelegramAuthState
import com.teletube.app.ui.theme.AlabasterPrimary
import com.teletube.app.ui.theme.ObsidianCanvas
import com.teletube.app.ui.theme.PlatinumMuted
import com.teletube.app.ui.theme.SubtleSignalRose

/**
 * Compulsory full-screen frosted Telegram OTP login gate.
 * Users must verify their Telegram phone number before entering TeleTube.
 */
@Composable
fun AuthGateScreen(
    authState: TelegramAuthState,
    onSubmitPhone: (String) -> Unit,
    onSubmitOtp: (String) -> Unit,
    onResendOtp: () -> Unit,
    onSubmitTwoFactor: (String) -> Unit,
    onEditPhone: () -> Unit
) {
    var phone by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF1A1A22), ObsidianCanvas),
                    radius = 950f
                )
            )
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Centered anodized obsidian hybrid emblem & calm display lockup
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF16161B))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = "TeleTube",
                    tint = Color.Unspecified,
                    modifier = Modifier.size(64.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "TeleTube",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = AlabasterPrimary,
                letterSpacing = (-0.5).sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Your music, videos, and cloud library.",
                style = MaterialTheme.typography.bodySmall,
                color = PlatinumMuted,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(32.dp))

            // Frosted obsidian OTP card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
                    .padding(24.dp)
            ) {
                when (authState) {
                    is TelegramAuthState.Initializing -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = AlabasterPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.size(12.dp))
                            Text("Preparing Telegram session…", color = PlatinumMuted)
                        }
                    }

                    is TelegramAuthState.UnconfiguredBuild -> {
                        Text(
                            text = "Build Configuration Needed",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = AlabasterPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "The app builder must configure TELEGRAM_API_ID and TELEGRAM_API_HASH once when compiling this APK. Users never enter API keys.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PlatinumMuted
                        )
                    }

                    is TelegramAuthState.WaitPhoneNumber -> {
                        Text(
                            text = "Sign in with Telegram",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = AlabasterPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Enter your phone number to receive a one-time code.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PlatinumMuted
                        )
                        Spacer(Modifier.height(18.dp))
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            placeholder = { Text("+1 555 010 9988", color = PlatinumMuted.copy(alpha = 0.6f)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Phone,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { onSubmitPhone(phone) }),
                            shape = RoundedCornerShape(14.dp),
                            colors = gateFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { onSubmitPhone(phone) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AlabasterPrimary,
                                contentColor = ObsidianCanvas
                            )
                        ) {
                            Text("Continue", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    is TelegramAuthState.WaitCode -> {
                        Text(
                            text = "Enter verification code",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = AlabasterPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Sent to ${authState.maskedPhone}",
                            style = MaterialTheme.typography.bodySmall,
                            color = PlatinumMuted
                        )
                        Spacer(Modifier.height(18.dp))
                        OutlinedTextField(
                            value = otp,
                            onValueChange = { otp = it.filter { ch -> ch.isDigit() }.take(authState.codeLength) },
                            placeholder = { Text("• • • • •", color = PlatinumMuted.copy(alpha = 0.6f)) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.Center,
                                letterSpacing = 8.sp
                            ),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { onSubmitOtp(otp) }),
                            shape = RoundedCornerShape(14.dp),
                            colors = gateFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { onSubmitOtp(otp) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AlabasterPrimary,
                                contentColor = ObsidianCanvas
                            )
                        ) {
                            Text("Verify & Enter", fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = onEditPhone) {
                                Text("Change number", color = PlatinumMuted)
                            }
                            TextButton(onClick = onResendOtp) {
                                Text("Resend code", color = AlabasterPrimary)
                            }
                        }
                    }

                    is TelegramAuthState.WaitPassword -> {
                        Text(
                            text = "Cloud password",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = AlabasterPrimary
                        )
                        if (authState.passwordHint.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Hint: ${authState.passwordHint}",
                                style = MaterialTheme.typography.bodySmall,
                                color = PlatinumMuted
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            placeholder = { Text("Enter 2FA password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            shape = RoundedCornerShape(14.dp),
                            colors = gateFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { onSubmitTwoFactor(password) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AlabasterPrimary,
                                contentColor = ObsidianCanvas
                            )
                        ) {
                            Text("Unlock TeleTube", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    is TelegramAuthState.Error -> {
                        Text(
                            text = authState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = SubtleSignalRose
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onEditPhone,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AlabasterPrimary,
                                contentColor = ObsidianCanvas
                            )
                        ) {
                            Text("Try Again", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    is TelegramAuthState.Ready -> Unit
                }
            }
        }
    }
}

@Composable
private fun gateFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AlabasterPrimary.copy(alpha = 0.45f),
    unfocusedBorderColor = Color.White.copy(alpha = 0.08f),
    focusedContainerColor = Color.White.copy(alpha = 0.03f),
    unfocusedContainerColor = Color.White.copy(alpha = 0.02f),
    focusedTextColor = AlabasterPrimary,
    unfocusedTextColor = AlabasterPrimary,
    cursorColor = AlabasterPrimary
)
