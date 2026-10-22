package com.example.ui.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.JarvisBgDeep
import com.example.ui.theme.JarvisBgSurface
import com.example.ui.theme.JarvisBorder
import com.example.ui.theme.JarvisCardSurface
import com.example.ui.theme.JarvisCoral
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisInnerSurface
import com.example.ui.theme.JarvisTextPrimary
import com.example.ui.theme.JarvisTextSecondary

@Composable
fun JarvisAuthScreen(
    onAuthSuccess: (accountId: String) -> Unit
) {
    val context = LocalContext.current

    val hasExistingAccount = remember { LocalAccountStore.hasAccount(context) }
    val biometricEnabled = remember { LocalAccountStore.isBiometricEnabled(context) }
    var isCreateMode by remember { mutableStateOf(!hasExistingAccount) }
    var username by remember { mutableStateOf(LocalAccountStore.getSavedUsername(context).ifBlank { "Midhun" }) }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Automatically trigger BiometricPrompt on launch if user enabled Biometric Lock
    LaunchedEffect(biometricEnabled, hasExistingAccount) {
        if (biometricEnabled && hasExistingAccount) {
            BiometricLockHelper.showBiometricPrompt(
                context = context,
                onSuccess = {
                    val accountId = LocalAccountStore.unlockWithBiometric(context)
                    onAuthSuccess(accountId)
                },
                onErrorOrUnavailable = { /* User can still unlock with password or tap button */ }
            )
        }
    }

    // Spider-Man / MCU Easter Egg Quotes when tapping the logo
    val mcuQuotes = remember {
        listOf(
            "\"With great power comes great financial responsibility.\"",
            "\"E.D.I.T.H. Protocol Online — Every Rupee Is Tracked Here.\"",
            "\"I love you 3000. Your Stark Vault is ready, Commander.\"",
            "\"Pizza Time! Keep your friendly neighborhood ledger balanced.\"",
            "\"J.A.R.V.I.S. & Karen UI systems calibrated for Midhun.\""
        )
    }
    var quoteIndex by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        JarvisBgDeep,
                        JarvisBgSurface,
                        JarvisBgDeep
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Custom Attached Spider-Stark Emblem Logo (Tap for MCU Easter Egg Quotes!)
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                JarvisCyan.copy(alpha = 0.16f),
                                Color.Transparent
                            )
                        )
                    )
                    .clickable { quoteIndex = (quoteIndex + 1) % mcuQuotes.size }
                    .testTag("app_logo_easter_egg"),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_midh_spider_logo),
                    contentDescription = "Midh-Expense Spider-Stark Emblem Logo",
                    modifier = Modifier.size(86.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Midh-Expense",
                style = MaterialTheme.typography.displayMedium,
                color = JarvisTextPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            AnimatedContent(targetState = mcuQuotes[quoteIndex], label = "mcu_quote") { quote ->
                Text(
                    text = quote,
                    style = MaterialTheme.typography.bodyMedium,
                    color = JarvisTextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Pure, Simple Username & Password Card (No Google Sign-In Required)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = JarvisCardSurface),
                border = BorderStroke(1.dp, JarvisBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Mode Switcher: Sign In vs Create Account
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(JarvisInnerSurface)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable {
                                    isCreateMode = false
                                    errorMessage = null
                                }
                                .testTag("mode_sign_in_tab"),
                            color = if (!isCreateMode) JarvisCyan.copy(alpha = 0.18f) else Color.Transparent,
                            border = if (!isCreateMode) BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.45f)) else null
                        ) {
                            Text(
                                text = "Sign In",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                                color = if (!isCreateMode) JarvisCyan else JarvisTextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable {
                                    isCreateMode = true
                                    errorMessage = null
                                }
                                .testTag("mode_create_account_tab"),
                            color = if (isCreateMode) JarvisCyan.copy(alpha = 0.18f) else Color.Transparent,
                            border = if (isCreateMode) BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.45f)) else null
                        ) {
                            Text(
                                text = "Create Account",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                                color = if (isCreateMode) JarvisCyan else JarvisTextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = username,
                        onValueChange = {
                            username = it
                            errorMessage = null
                        },
                        label = { Text("Username") },
                        leadingIcon = {
                            Icon(Icons.Default.Person, contentDescription = null, tint = JarvisCyan)
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("username_input")
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorMessage = null
                        },
                        label = { Text("Password") },
                        leadingIcon = {
                            Icon(Icons.Default.Key, contentDescription = null, tint = JarvisCyan)
                        },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Toggle password visibility",
                                    tint = JarvisTextSecondary
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("password_input")
                    )

                    if (errorMessage != null) {
                        Surface(
                            color = JarvisCoral.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, JarvisCoral.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = errorMessage ?: "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = JarvisCoral,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    // Direct Username & Password Login / Create Account Button
                    Button(
                        onClick = {
                            val cleanUser = username.trim()
                            if (cleanUser.length < 2) {
                                errorMessage = "Please enter a username (at least 2 characters)."
                                return@Button
                            }
                            if (password.length < 3) {
                                errorMessage = "Please enter a password (at least 3 characters)."
                                return@Button
                            }

                            if (isCreateMode) {
                                val accountId = LocalAccountStore.registerAccount(context, cleanUser, password)
                                onAuthSuccess(accountId)
                            } else {
                                val ok = LocalAccountStore.verifyLogin(context, cleanUser, password)
                                if (!ok) {
                                    errorMessage = "Incorrect username or password. Switch to 'Create Account' if you are setting up a new account."
                                    return@Button
                                }
                                onAuthSuccess(LocalAccountStore.toAccountId(cleanUser))
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("username_password_submit_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JarvisCyan,
                            contentColor = Color(0xFF061926)
                        )
                    ) {
                        Text(
                            text = if (isCreateMode) "Create Account & Enter" else "Sign In",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        )
                    }

                    if (biometricEnabled) {
                        OutlinedButton(
                            onClick = {
                                BiometricLockHelper.showBiometricPrompt(
                                    context = context,
                                    onSuccess = {
                                        val accountId = LocalAccountStore.unlockWithBiometric(context)
                                        onAuthSuccess(accountId)
                                    },
                                    onErrorOrUnavailable = { msg ->
                                        errorMessage = msg
                                    }
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("biometric_unlock_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, JarvisBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = JarvisTextPrimary)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = "Unlock with Fingerprint",
                                tint = JarvisCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Unlock with Fingerprint",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Tap the Spider-Stark emblem above for MCU transmissions",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = JarvisTextSecondary.copy(alpha = 0.65f),
                textAlign = TextAlign.Center
            )
        }
    }
}
