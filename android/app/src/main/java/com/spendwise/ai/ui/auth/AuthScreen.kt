package com.spendwise.ai.ui.auth

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.spendwise.ai.network.BackendApiClient
import com.spendwise.ai.ui.UiState
import com.spendwise.ai.ui.components.NoticeBanner
import com.spendwise.ai.ui.components.PrivacyShieldIllustration
import com.spendwise.ai.ui.components.Section
import com.spendwise.ai.ui.components.SwCard
import com.spendwise.ai.ui.theme.SW
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun AuthScreen(
    state: UiState,
    apiClient: BackendApiClient?,
    onStatusChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isRegisterMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }

    val signedIn = apiClient?.isSignedIn() ?: false

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SwCard(containerColor = SW.Lavender, borderColor = SW.LavenderBorder) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrivacyShieldIllustration(size = 48.dp)
                    Text(
                        "Privacy First: Your transactions, merchant names, bank balances and notification text NEVER leave this phone. " +
                            "If you enable backup or server insights, only calculated monthly totals are synced.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SW.Text,
                    )
                }
            }
        }

        if (apiClient == null) {
            item {
                SwCard {
                    Text(
                        "Cloud backend client is not available in this build.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SW.Muted,
                    )
                }
            }
        } else if (signedIn) {
            item { Section("Connected Account") }
            item {
                SwCard(raised = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Account Status", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                            Text(
                                "Signed In",
                                style = MaterialTheme.typography.labelMedium,
                                color = SW.Emerald,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SW.MintSoft)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                        Text(
                            "Your session token is encrypted and stored safely in Android Keystore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SW.Muted,
                        )
                    }
                }
            }

            item { Section("Cloud Synchronization") }
            item {
                SwCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "Sync calculated monthly aggregate totals to your secure server account:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SW.Text,
                        )

                        if (!state.consents.sync) {
                            NoticeBanner("Synchronization switch is currently turned off in Privacy Settings.")
                        }

                        if (errorMessage != null) {
                            Text(errorMessage ?: "", color = SW.Coral, style = MaterialTheme.typography.bodySmall)
                        }
                        if (successMessage != null) {
                            Text(successMessage ?: "", color = SW.Emerald, style = MaterialTheme.typography.bodySmall)
                        }

                        Button(
                            onClick = {
                                scope.launch {
                                    loading = true
                                    errorMessage = null
                                    successMessage = null
                                    val currentMonth = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"))
                                    val res = apiClient.syncMonthlySummary(
                                        month = currentMonth,
                                        totalSpent = state.summary.totalSpent,
                                        categoryTotals = state.categoryTotals,
                                        txnCount = state.transactions.size,
                                        syncConsent = state.consents.sync,
                                    )
                                    loading = false
                                    res.fold(
                                        onSuccess = {
                                            successMessage = "Monthly totals synced successfully for $currentMonth"
                                            Toast.makeText(context, "Monthly aggregate synced!", Toast.LENGTH_SHORT).show()
                                        },
                                        onFailure = { err ->
                                            errorMessage = err.message ?: "Sync failed"
                                        },
                                    )
                                }
                            },
                            enabled = !loading && state.consents.sync,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SW.Emerald, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            if (loading) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            else Text("Sync Monthly Summary", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            item { Section("Account Management") }
            item {
                SwCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    apiClient.logout()
                                    onStatusChanged()
                                    Toast.makeText(context, "Signed out", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Sign Out", color = SW.Text)
                        }

                        Button(
                            onClick = { showDeleteDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SW.Coral, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Delete Server Account", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            item { Section(if (isRegisterMode) "Create Account" else "Sign In") }
            item {
                SwCard {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email address") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SW.Emerald,
                                unfocusedBorderColor = SW.Outline,
                                focusedLabelColor = SW.Emerald,
                                cursorColor = SW.Emerald,
                            ),
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SW.Emerald,
                                unfocusedBorderColor = SW.Outline,
                                focusedLabelColor = SW.Emerald,
                                cursorColor = SW.Emerald,
                            ),
                        )

                        if (isRegisterMode) {
                            OutlinedTextField(
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it },
                                label = { Text("Confirm Password") },
                                visualTransformation = PasswordVisualTransformation(),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = SW.Emerald,
                                    unfocusedBorderColor = SW.Outline,
                                    focusedLabelColor = SW.Emerald,
                                    cursorColor = SW.Emerald,
                                ),
                            )

                            Text(
                                "Password must be at least 8 characters with at least one uppercase letter, one lowercase letter, and one digit.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SW.Muted,
                            )
                        }

                        if (errorMessage != null) {
                            Text(errorMessage ?: "", color = SW.Coral, style = MaterialTheme.typography.bodySmall)
                        }
                        if (successMessage != null) {
                            Text(successMessage ?: "", color = SW.Emerald, style = MaterialTheme.typography.bodySmall)
                        }

                        Button(
                            onClick = {
                                if (isRegisterMode && password != confirmPassword) {
                                    errorMessage = "Passwords do not match."
                                    return@Button
                                }
                                scope.launch {
                                    loading = true
                                    errorMessage = null
                                    successMessage = null
                                    if (isRegisterMode) {
                                        val reg = apiClient.register(email.trim(), password)
                                        reg.fold(
                                            onSuccess = {
                                                val log = apiClient.login(email.trim(), password)
                                                loading = false
                                                log.fold(
                                                    onSuccess = {
                                                        onStatusChanged()
                                                        Toast.makeText(context, "Account registered & signed in!", Toast.LENGTH_SHORT).show()
                                                    },
                                                    onFailure = { err ->
                                                        errorMessage = "Registered! Please sign in: ${err.message}"
                                                        isRegisterMode = false
                                                    },
                                                )
                                            },
                                            onFailure = { err ->
                                                loading = false
                                                errorMessage = err.message ?: "Registration failed."
                                            },
                                        )
                                    } else {
                                        val log = apiClient.login(email.trim(), password)
                                        loading = false
                                        log.fold(
                                            onSuccess = {
                                                onStatusChanged()
                                                Toast.makeText(context, "Signed in successfully!", Toast.LENGTH_SHORT).show()
                                            },
                                            onFailure = { err ->
                                                errorMessage = err.message ?: "Sign-in failed."
                                            },
                                        )
                                    }
                                }
                            },
                            enabled = !loading && email.isNotBlank() && password.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SW.Emerald, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            if (loading) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            else Text(if (isRegisterMode) "Register" else "Sign In", fontWeight = FontWeight.SemiBold)
                        }

                        TextButton(
                            onClick = {
                                isRegisterMode = !isRegisterMode
                                errorMessage = null
                                successMessage = null
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) {
                            Text(
                                if (isRegisterMode) "Already have an account? Sign In" else "Don't have an account? Register",
                                color = SW.Emerald,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDialog && apiClient != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = SW.Card,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Delete Server Account?", color = SW.Text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This permanently deletes your server account and all stored monthly summaries. Enter your password to confirm:", color = SW.Muted)
                    OutlinedTextField(
                        value = deletePassword,
                        onValueChange = { deletePassword = it },
                        label = { Text("Account password") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            val res = apiClient.deleteAccount(deletePassword)
                            res.fold(
                                onSuccess = {
                                    showDeleteDialog = false
                                    onStatusChanged()
                                    Toast.makeText(context, "Server account deleted.", Toast.LENGTH_LONG).show()
                                },
                                onFailure = { err ->
                                    Toast.makeText(context, "Error: ${err.message}", Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                    },
                ) {
                    Text("Delete Account", color = SW.Coral, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel", color = SW.Muted) }
            },
        )
    }
}
