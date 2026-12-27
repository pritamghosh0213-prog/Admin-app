package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AdminEntity
import com.example.data.MAIN_ADMIN_PHONE
import com.example.ui.components.LocalModeNoticeBanner
import com.example.ui.theme.*

@Composable
fun LoginScreen(
    loginError: String?,
    pinRequiredFor: AdminEntity?,
    onSignIn: (phone: String, pin: String) -> Unit,
) {
    var phone by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceSoft)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.safeDrawing),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Editorial Maroon Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(MaroonPrimary, MaroonPrimaryDark)
                    )
                )
                .padding(horizontal = 24.dp, vertical = 36.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.gyan_mukut_icon_1798393214873),
                    contentDescription = "Gyan Mukut emblem",
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(22.dp)),
                )
                Text(
                    text = "Gyan Mukut",
                    style = MaterialTheme.typography.displaySmall,
                    color = GoldAccent,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Institute Management • West Bengal",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.9f),
                    textAlign = TextAlign.Center,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LocalModeNoticeBanner()

            Surface(
                color = Color.White,
                shape = RoundedCornerShape(18.dp),
                tonalElevation = 1.dp,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "Admin Sign In",
                        style = MaterialTheme.typography.headlineSmall,
                        color = InkPrimary,
                    )
                    Text(
                        text = "Enter your registered 10-digit admin mobile number. Students, teachers without admin access, and guardians cannot sign in.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                    )

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { input ->
                            phone = input.filter { it.isDigit() }.take(10)
                        },
                        label = { Text("Mobile Number (Login ID)") },
                        placeholder = { Text("10-digit number") },
                        leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null, tint = MaroonPrimary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_phone_input"),
                    )

                    if (pinRequiredFor != null) {
                        OutlinedTextField(
                            value = pin,
                            onValueChange = { input ->
                                pin = input.filter { it.isDigit() }.take(4)
                            },
                            label = { Text("4-Digit PIN (${pinRequiredFor.name})") },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = MaroonPrimary) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_pin_input"),
                        )
                    }

                    if (!loginError.isNullOrBlank()) {
                        Surface(
                            color = DueRedContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = loginError,
                                style = MaterialTheme.typography.bodySmall,
                                color = DueRed,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }

                    Button(
                        onClick = { onSignIn(phone, pin) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("login_submit_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign In", style = MaterialTheme.typography.labelLarge)
                    }

                    HorizontalDivider(color = OutlineSoft)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Main Admin ID",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted,
                            )
                            Text(
                                text = MAIN_ADMIN_PHONE,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaroonPrimary,
                            )
                        }
                        TextButton(
                            onClick = { phone = MAIN_ADMIN_PHONE },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Fill Main Admin")
                        }
                    }
                }
            }

            Text(
                text = "Secondary admins can be assigned by the Main Admin from saved Teachers using each teacher's mobile number.",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}
