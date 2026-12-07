package com.spendwise.ai.ui.more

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.spendwise.ai.core.BudgetLabels
import com.spendwise.ai.core.inr
import com.spendwise.ai.domain.MonitoringState
import com.spendwise.ai.ui.UiState
import com.spendwise.ai.ui.components.PrivacyShieldIllustration
import com.spendwise.ai.ui.components.Section
import com.spendwise.ai.ui.components.SwCard
import com.spendwise.ai.ui.components.bounceClick
import com.spendwise.ai.ui.theme.SW

@Composable
fun MoreScreen(
    s: UiState,
    onOpenBudget: () -> Unit,
    onOpenAssistant: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenAuth: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenPolicy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val monSubtitle = when (s.monitoring.status) {
        MonitoringState.Status.ACTIVE -> "Notification monitoring is active"
        MonitoringState.Status.NEEDS_PERMISSION -> "Waiting for Android notification access"
        MonitoringState.Status.OFF -> "Monitoring is turned off"
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Privacy & status overview banner card
        item {
            SwCard(
                radius = 24.dp,
                containerColor = SW.MintSoft,
                borderColor = SW.MintBorder.copy(alpha = 0.7f),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PrivacyShieldIllustration(size = 54.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Privacy-First Controls", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                        Text(monSubtitle, style = MaterialTheme.typography.bodySmall, color = SW.Emerald, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        item { Section("Tools & Planning") }
        item {
            SwCard(padding = 6.dp) {
                Column {
                    MoreRow(
                        title = "Budget Planner",
                        subtitle = "${BudgetLabels.AVAILABLE}: ${s.summary.availableBudget.inr()}",
                        icon = Icons.Filled.AccountBox,
                        accent = SW.Emerald,
                        container = SW.MintSoft,
                        onClick = onOpenBudget,
                    )
                    HorizontalDivider(color = SW.OutlineSoft, modifier = Modifier.padding(horizontal = 12.dp))
                    MoreRow(
                        title = "AI Advisor",
                        subtitle = "Ask questions using verified on-device figures",
                        icon = Icons.Filled.Face,
                        accent = SW.Violet,
                        container = SW.Lavender,
                        onClick = onOpenAssistant,
                    )
                    HorizontalDivider(color = SW.OutlineSoft, modifier = Modifier.padding(horizontal = 12.dp))
                    MoreRow(
                        title = "Reports & PDF Export",
                        subtitle = "Generate monthly spending statements on-device",
                        icon = Icons.Filled.DateRange,
                        accent = SW.Sky,
                        container = SW.SkySoft,
                        onClick = onOpenReports,
                    )
                }
            }
        }

        item { Section("Privacy & Settings") }
        item {
            SwCard(padding = 6.dp) {
                Column {
                    MoreRow(
                        title = "Privacy & Notification Monitoring",
                        subtitle = "Consent toggles, sample data, clear or delete data",
                        icon = Icons.Filled.Lock,
                        accent = SW.Emerald,
                        container = SW.MintSoft,
                        onClick = onOpenPrivacy,
                    )
                    HorizontalDivider(color = SW.OutlineSoft, modifier = Modifier.padding(horizontal = 12.dp))
                    MoreRow(
                        title = "Settings & Cloud Sync",
                        subtitle = if (s.security.signedIn) "Signed in · Optional aggregate-only sync" else "Account sign-in & cloud sync preferences",
                        icon = Icons.Filled.Person,
                        accent = SW.Violet,
                        container = SW.Lavender,
                        onClick = onOpenAuth,
                    )
                    HorizontalDivider(color = SW.OutlineSoft, modifier = Modifier.padding(horizontal = 12.dp))
                    MoreRow(
                        title = "Security Information",
                        subtitle = if (s.security.databaseEncrypted) "SQLCipher & Android Keystore active" else "View encryption & build security status",
                        icon = Icons.Filled.Settings,
                        accent = SW.Amber,
                        container = SW.AmberSoft,
                        onClick = onOpenSecurity,
                    )
                    HorizontalDivider(color = SW.OutlineSoft, modifier = Modifier.padding(horizontal = 12.dp))
                    MoreRow(
                        title = "Privacy Policy",
                        subtitle = "Data collection, storage, and user rights",
                        icon = Icons.Filled.Info,
                        accent = SW.Muted,
                        container = SW.SurfaceHigh,
                        onClick = onOpenPolicy,
                    )
                }
            }
        }
    }
}

@Composable
private fun MoreRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    container: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .bounceClick(onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(container),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = SW.Text)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SW.Muted)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = SW.SubtleText)
    }
}
