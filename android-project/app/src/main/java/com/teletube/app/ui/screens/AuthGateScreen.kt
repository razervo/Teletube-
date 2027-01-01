package com.teletube.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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

/**
 * Full-screen Telegram OTP login gate supporting both initial login and adding extra accounts.
 * Uses crisp segmented OTP digit boxes with Light + Dark theme parity.
 */
@Composable
fun AuthGateScreen(
    authState: TelegramAuthState,
    isAddingAccount: Boolean = false,
    isSubmitting: Boolean = false,
    submittingLabel: String? = null,
    onCancelAddAccount: () -> Unit = {},
    onSubmitPhone: (String) -> Unit,
    onSubmitOtp: (String) -> Unit,
    onResendOtp: () -> Unit,
    onSubmitTwoFactor: (String) -> Unit,
    onEditPhone: () -> Unit
) {
    var phone by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    val bg = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val outline = MaterialTheme.colorScheme.outline
    val errorColor = MaterialTheme.colorScheme.error

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        bg
                    )
                )
            )
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_launcher_background),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(76.dp)
                )
                Icon(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = "TeleTube",
                    tint = Color.Unspecified,
                    modifier = Modifier.size(76.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = if (isAddingAccount) "Add Telegram Account" else "TeleTube",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = onBg,
                letterSpacing = (-0.5).sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (isAddingAccount) {
                    "Connect another Telegram session with its own private library."
                } else {
                    "Your music, videos, and Telegram channel library."
                },
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(28.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(surface)
                    .border(1.dp, outline, RoundedCornerShape(24.dp))
                    .padding(22.dp)
            ) {
                when (authState) {
                    is TelegramAuthState.Initializing -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text("Preparing Telegram session…", color = muted)
                        }
                    }

                    is TelegramAuthState.UnconfiguredBuild -> {
                        Text(
                            text = "Build Configuration Needed",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = onBg
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "The app builder must configure TELEGRAM_API_ID and TELEGRAM_API_HASH once when compiling this APK. Users never enter API keys.",
                            style = MaterialTheme.typography.bodySmall,
                            color = muted
                        )
                    }

                    is TelegramAuthState.WaitPhoneNumber -> {
                        Text(
                            text = "Sign in with Telegram",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = onBg
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Enter your phone number with country code to receive a one-time code.",
                            style = MaterialTheme.typography.bodySmall,
                            color = muted
                        )
                        Spacer(Modifier.height(16.dp))
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            placeholder = { Text("+1 555 010 9988", color = muted.copy(alpha = 0.65f)) },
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
                            enabled = !isSubmitting && phone.trim().length >= 7,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primary,
                                contentColor = onPrimary
                            )
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(color = onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(submittingLabel ?: "Sending code…", fontWeight = FontWeight.SemiBold)
                            } else {
                                Text("Continue", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    is TelegramAuthState.WaitCode -> {
                        val codeLength = authState.codeLength.coerceIn(4, 6)
                        val focusRequester = remember { FocusRequester() }
                        LaunchedEffect(Unit) {
                            runCatching { focusRequester.requestFocus() }
                        }

                        Text(
                            text = "Enter verification code",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = onBg
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Sent to ${authState.maskedPhone}",
                            style = MaterialTheme.typography.bodySmall,
                            color = muted
                        )
                        Spacer(Modifier.height(18.dp))

                        // Segmented OTP digit boxes backed by one single numeric input
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { runCatching { focusRequester.requestFocus() } }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                            ) {
                                repeat(codeLength) { index ->
                                    val char = otp.getOrNull(index)?.toString().orEmpty()
                                    val focused = index == otp.length.coerceAtMost(codeLength - 1)
                                    Box(
                                        modifier = Modifier
                                            .size(width = 48.dp, height = 56.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                            .border(
                                                width = if (focused) 2.dp else 1.dp,
                                                color = if (focused) primary else outline,
                                                shape = RoundedCornerShape(14.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = char,
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = onBg
                                        )
                                    }
                                }
                            }
                            BasicTextField(
                                value = otp,
                                onValueChange = { raw ->
                                    val cleaned = raw.filter { it.isDigit() }.take(codeLength)
                                    otp = cleaned
                                    if (cleaned.length == codeLength) {
                                        onSubmitOtp(cleaned)
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { onSubmitOtp(otp) }),
                                modifier = Modifier
                                    .matchParentSize()
                                    .focusRequester(focusRequester),
                                decorationBox = { /* Rendered via segmented digit boxes above */ }
                            )
                        }

                        Spacer(Modifier.height(18.dp))
                        Button(
                            onClick = { onSubmitOtp(otp) },
                            enabled = !isSubmitting && otp.length >= 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primary,
                                contentColor = onPrimary
                            )
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(color = onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(submittingLabel ?: "Verifying…", fontWeight = FontWeight.SemiBold)
                            } else {
                                Text("Verify & Enter", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = onEditPhone) {
                                Text("Change number", color = muted)
                            }
                            TextButton(onClick = onResendOtp) {
                                Text("Resend code", color = onBg)
                            }
                        }
                    }

                    is TelegramAuthState.WaitPassword -> {
                        Text(
                            text = "Cloud password",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = onBg
                        )
                        if (authState.passwordHint.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Hint: ${authState.passwordHint}",
                                style = MaterialTheme.typography.bodySmall,
                                color = muted
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            placeholder = { Text("Enter 2FA password", color = muted.copy(alpha = 0.65f)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { onSubmitTwoFactor(password) }),
                            shape = RoundedCornerShape(14.dp),
                            colors = gateFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { onSubmitTwoFactor(password) },
                            enabled = !isSubmitting && password.isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primary,
                                contentColor = onPrimary
                            )
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(color = onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(submittingLabel ?: "Unlocking…", fontWeight = FontWeight.SemiBold)
                            } else {
                                Text("Unlock TeleTube", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    is TelegramAuthState.Error -> {
                        Text(
                            text = authState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = errorColor
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = onEditPhone,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primary,
                                contentColor = onPrimary
                            )
                        ) {
                            Text("Try Again", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    is TelegramAuthState.Ready -> Unit
                }
            }

            if (isAddingAccount) {
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onCancelAddAccount) {
                    Text("Cancel & Back to Account", color = muted)
                }
            }
        }
    }
}

@Composable
private fun gateFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    cursorColor = MaterialTheme.colorScheme.primary
)
