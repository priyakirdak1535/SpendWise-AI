package com.spendwise.ai.ui.privacy

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spendwise.ai.domain.Consents
import com.spendwise.ai.domain.MonitoringState
import com.spendwise.ai.domain.SecurityStatus
import com.spendwise.ai.service.ListenerDiagnostics
import com.spendwise.ai.ui.UiState
import com.spendwise.ai.ui.components.NoticeBanner
import com.spendwise.ai.ui.components.PrivacyShieldIllustration
import com.spendwise.ai.ui.components.Section
import com.spendwise.ai.ui.components.SwCard
import com.spendwise.ai.ui.theme.SW

class PrivacyActions(
    val enableMonitoring: () -> Unit,
    val disableMonitoring: () -> Unit,
    val openAndroidSettings: () -> Unit,
    val saveConsents: (Consents) -> Unit,
    val setIncludeSample: (Boolean) -> Unit,
    val clearTransactions: () -> Unit,
    val deleteEverything: () -> Unit,
    val openPolicy: () -> Unit,
    val openSecurity: () -> Unit,
    val openAuth: () -> Unit = {},
)

@Composable
fun PrivacyScreen(s: UiState, a: PrivacyActions, modifier: Modifier = Modifier) {
    var explain by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val mon = s.monitoring
    val diag by ListenerDiagnostics.state.collectAsStateWithLifecycle()

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (s.isDemoBuild) item {
            NoticeBanner("This is a preview build. It records your choices below but cannot read notifications, store data permanently, or use the network yet.")
        }

        // Monitoring Status Hero Card with Shield & Lock Illustration
        item {
            SwCard(
                raised = true,
                radius = 24.dp,
                containerColor = SW.MintSoft,
                borderColor = SW.MintBorder,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PrivacyShieldIllustration(size = 54.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Transaction monitoring", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                            val (text, color) = when (mon.status) {
                                MonitoringState.Status.ACTIVE -> "Active. Reading only supported payment apps." to SW.Emerald
                                MonitoringState.Status.NEEDS_PERMISSION -> "Waiting for Android notification access." to SW.Amber
                                MonitoringState.Status.OFF -> "Off. No notifications are being read." to SW.Muted
                            }
                            Text(text, style = MaterialTheme.typography.bodySmall, color = color, fontWeight = FontWeight.Medium)
                        }
                        Switch(
                            checked = mon.enabled && mon.consentAcknowledged,
                            onCheckedChange = { on -> if (on) explain = true else a.disableMonitoring() },
                            colors = SwitchDefaults.colors(checkedTrackColor = SW.Emerald, checkedThumbColor = Color.White),
                        )
                    }
                    if (mon.status == MonitoringState.Status.NEEDS_PERMISSION) {
                        OutlinedButton(onClick = a.openAndroidSettings, shape = RoundedCornerShape(14.dp)) {
                            Text("Open Android notification access", color = SW.Emerald)
                        }
                        Text(
                            "Android 13+: If SpendWise AI is greyed out as a 'Restricted setting', open phone Settings > Apps > SpendWise AI > 3-dots menu > Allow restricted settings first.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SW.Amber,
                        )
                    }
                    Text(
                        "When you turn this off, new notifications are no longer processed. Transactions already saved stay until you clear them below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SW.Muted,
                    )
                    Text(
                        "Service status: ${if (diag.bound) "Connected" else "Waiting for OS bind"} · ${diag.lastEventSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (diag.bound) SW.Emerald else SW.Muted,
                    )
                }
            }
        }

        item { Section("What is collected") }
        item {
            SwCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Only from payment and banking apps on a fixed allow-list; every other app is ignored:", style = MaterialTheme.typography.bodyMedium, color = SW.Text)
                    Bullet("Amount, and whether it was a payment, receipt or refund", SW.Emerald)
                    Bullet("Merchant or recipient name, when the notification shows one", SW.Emerald)
                    Bullet("Date, time and which app sent it", SW.Emerald)
                    HorizontalDivider(color = SW.OutlineSoft, modifier = Modifier.padding(vertical = 4.dp))
                    Text("Never collected or stored:", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                    Bullet("OTPs, UPI PINs, passwords, CVVs, login or verification messages", SW.Coral)
                    Bullet("Bank credentials or your bank balance", SW.Coral)
                    Bullet("The full text of any notification", SW.Coral)
                    Text("Messages that look like OTPs, failed or pending payments, or that are unclear are skipped instead of guessed.", style = MaterialTheme.typography.bodySmall, color = SW.Muted)
                }
            }
        }

        item { Section("Where your data lives") }
        item {
            SwCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "On this phone. ${if (s.security.databaseEncrypted) "The database is encrypted with a key held in Android Keystore." else "In this preview build the sample data is held in memory only and is not encrypted."}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SW.Text,
                    )
                    Text("The app excludes itself from Android cloud backup and device transfer.", style = MaterialTheme.typography.bodySmall, color = SW.Muted)
                }
            }
        }

        item { Section("What can leave your phone") }
        item {
            SwCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (s.security.networkPermissionPresent) "Nothing leaves your phone unless you switch it on here. Even then only totals, never individual transactions, merchants or notification text."
                        else "In this build nothing can leave your phone: the app has no internet permission. The switches below record your choice for when online features are added.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SW.Text,
                    )
                    HorizontalDivider(color = SW.OutlineSoft)
                    ConsentRow("Back up monthly totals to my account", "Monthly and category totals only.", s.consents.sync) { a.saveConsents(s.consents.copy(sync = it)) }
                    HorizontalDivider(color = SW.OutlineSoft)
                    ConsentRow("Get insights computed on the server", "Sends totals such as spent so far and spending by category.", s.consents.aiBackend) {
                        a.saveConsents(if (it) s.consents.copy(aiBackend = true) else s.consents.copy(aiBackend = false, aiExternal = false))
                    }
                    HorizontalDivider(color = SW.OutlineSoft)
                    ConsentRow("Let the server use an outside AI service", "The server may pass the same totals to an AI provider to word insights. Needs the option above.", s.consents.aiExternal, enabled = s.consents.aiBackend) {
                        a.saveConsents(s.consents.copy(aiExternal = it))
                    }
                }
            }
        }

        item { Section("Sample data") }
        item {
            SwCard {
                ConsentRow("Show sample data", "Made-up transactions so you can explore the app. Always labelled \"Sample\".", s.includeSample) { a.setIncludeSample(it) }
            }
        }

        item { Section("Your data") }
        item {
            SwCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = a.openAuth,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = SW.Lavender, contentColor = SW.Violet),
                    ) {
                        Text(if (s.security.signedIn) "Manage Cloud Account & Sync" else "Sign In / Register Cloud Account", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(onClick = { confirmClear = true }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("Clear transaction history", color = SW.Text)
                    }
                    Button(
                        onClick = { confirmDelete = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = SW.Coral, contentColor = Color.White),
                    ) { Text("Delete my data", fontWeight = FontWeight.SemiBold) }
                    Text(
                        if (s.security.signedIn) "Signed in. Cloud synchronization is active (monthly totals only)."
                        else "You are not signed in. Accounts are optional for encrypted cloud totals backup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SW.Muted,
                    )
                }
            }
        }

        item {
            SwCard(padding = 10.dp) {
                Column {
                    TextButton(onClick = a.openPolicy, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                            Text("Privacy policy", color = SW.Emerald, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    HorizontalDivider(color = SW.OutlineSoft)
                    TextButton(onClick = a.openSecurity, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                            Text("Security information", color = SW.Emerald, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    if (explain) {
        AlertDialog(
            onDismissRequest = { explain = false },
            containerColor = SW.Card,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Allow payment notification monitoring?", color = SW.Text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("To log spending automatically, Android needs you to give this app notification access in system settings.", color = SW.Text)
                    Text("The app will read only notifications from supported payment and banking apps, keep the amount, merchant, time and type, and discard the rest. It skips OTPs and anything it cannot clearly read.", color = SW.Muted)
                    Text("It cannot see past transactions, may miss some, and can never see your bank balance. You can turn this off at any time.", color = SW.Muted)
                }
            },
            confirmButton = {
                TextButton(onClick = { explain = false; a.enableMonitoring(); a.openAndroidSettings() }) {
                    Text("Continue to Android settings", color = SW.Emerald, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { TextButton(onClick = { explain = false }) { Text("Not now", color = SW.Muted) } },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = SW.Card,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Clear transaction history?", color = SW.Text) },
            text = { Text("This permanently deletes every saved transaction, including manual and sample ones. Your budget settings are kept. This cannot be undone.", color = SW.Muted) },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; a.clearTransactions() }) {
                    Text("Delete transactions", color = SW.Coral, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel", color = SW.Muted) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = SW.Card,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Delete all my data?", color = SW.Text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This permanently deletes transactions, budget settings, consent choices and preferences from this phone, and turns monitoring off.", color = SW.Text)
                    Text(if (s.security.signedIn) "Server-side records need to be deleted from your account separately." else "There is no server account in this build, so nothing is stored elsewhere.", color = SW.Muted)
                    Text("Android notification access stays granted until you revoke it in system settings.", color = SW.Muted)
                }
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; a.deleteEverything() }) {
                    Text("Delete everything", color = SW.Coral, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = SW.Muted) } },
        )
    }
}

@Composable
private fun Bullet(text: String, dotColor: Color = SW.Violet) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = SW.Text)
    }
}

@Composable
private fun ConsentRow(title: String, detail: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = if (enabled) SW.Text else SW.Muted)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = SW.Muted)
        }
        Switch(
            checked = checked && enabled,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = SW.Emerald, checkedThumbColor = Color.White),
        )
    }
}

@Composable
fun SecurityInfoScreen(sec: SecurityStatus, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            SwCard(containerColor = SW.MintSoft, borderColor = SW.MintBorder) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrivacyShieldIllustration(size = 50.dp)
                    Text(sec.buildDescription, style = MaterialTheme.typography.bodySmall, color = SW.Text)
                }
            }
        }
        item { Section("Status of this build") }
        item {
            SwCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    StatusRow("Encrypted local database", sec.databaseEncrypted, "Transactions are stored in an encrypted database.", "Not active in this build. Data is held in memory only.")
                    HorizontalDivider(color = SW.OutlineSoft)
                    StatusRow("Encryption key in Android Keystore", sec.keyInKeystore, "The key never leaves secure hardware or the Keystore.", "Not active in this build.")
                    HorizontalDivider(color = SW.OutlineSoft)
                    StatusRow("Internet access", sec.networkPermissionPresent, "The app can contact its server over HTTPS only.", "This build has no internet permission, so it cannot send anything.")
                    HorizontalDivider(color = SW.OutlineSoft)
                    StatusRow("Server connection", sec.backendConfigured, "A server is configured.", "No server is configured.")
                }
            }
        }
        item { Section("Always true") }
        item {
            SwCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Line("Notifications are read only after you allow it, and only from an allow-list of payment apps.")
                    Line("OTPs, PINs, passwords and the full text of notifications are never stored.")
                    Line("The app excludes itself from Android backups and device transfers.")
                    Line("Screenshots and the recent-apps preview are blocked in release builds.")
                    Line("Release builds contain no logging of financial data.")
                    Line("\"Remaining Budget\" is calculated from your inputs. It is never your bank balance.")
                }
            }
        }
        item { Section("Limits you should know about") }
        item {
            SwCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Line("The app only sees notifications Android shows it after permission. It cannot import past bank history.")
                    Line("Some transactions never produce a notification, and some are missed, so totals can be incomplete.")
                    Line("Unusual-spending alerts compare against your own history. They are not fraud detection.")
                    Line("Insights are estimates from the data available, not financial advice.")
                }
            }
        }
    }
}

@Composable
private fun StatusRow(title: String, on: Boolean, onText: String, offText: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = SW.Text)
            Text(
                if (on) "Active" else "Not active",
                style = MaterialTheme.typography.labelMedium,
                color = if (on) SW.Emerald else SW.Amber,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (on) SW.MintSoft else SW.AmberSoft)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Text(if (on) onText else offText, style = MaterialTheme.typography.bodySmall, color = SW.Muted)
    }
}

@Composable
private fun Line(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(SW.Violet))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = SW.Text)
    }
}

@Composable
fun PrivacyPolicyScreen(modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { NoticeBanner("Draft template. Have it reviewed by a qualified person and add your organisation's details before publishing the app.") }
        policy.forEach { (h, body) ->
            item { Section(h) }
            item { SwCard { Text(body, style = MaterialTheme.typography.bodyMedium, color = SW.Text) } }
        }
    }
}

private val policy = listOf(
    "What this app is" to "SpendWise AI helps you track and understand your own spending. It is not a payment, banking or UPI app, and it never connects to your bank account or knows your bank balance.",
    "What we collect" to "With your permission, details of payment notifications from supported apps: amount, type, merchant or recipient name if shown, date and time, and the source app. Plus what you type: income, fixed expenses, savings target and manual transactions. We never collect OTPs, PINs, passwords, card security codes, login messages or bank credentials, and we do not keep the text of notifications.",
    "Where it is stored" to "On your phone. Online features, where you switch them on, send only totals (such as monthly and category totals), never individual transactions, merchant names or notification text.",
    "Who sees it" to "Nobody else by default. If you allow server insights, the totals go to our server. If you also allow an outside AI service, the server may pass the same totals to that provider to word an insight. You can turn each of these off at any time.",
    "How long we keep it" to "Until you delete it. 'Clear transaction history' and 'Delete my data' remove it from your phone permanently. If you have a server account, its records are deleted when you delete the account. Backups, where they exist, are described in the account settings and may keep data for a limited time.",
    "Your choices" to "You can turn monitoring off, revoke notification access in Android settings, withdraw any consent, clear your history, or delete everything, from Privacy and security.",
    "Limits" to "Totals can be incomplete because the app only sees notifications Android makes available. Insights and alerts are estimates and are not financial advice or fraud detection.",
)
