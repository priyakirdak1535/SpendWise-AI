package com.spendwise.ai.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.spendwise.ai.core.BudgetEngine
import com.spendwise.ai.core.BudgetSummary
import com.spendwise.ai.core.LocalAssistant
import com.spendwise.ai.core.UnusualAlert
import com.spendwise.ai.core.UnusualSpending
import com.spendwise.ai.data.AppContainer
import com.spendwise.ai.data.NewManualTxn
import com.spendwise.ai.domain.BudgetMethod
import com.spendwise.ai.domain.BudgetProfile
import com.spendwise.ai.domain.Consents
import com.spendwise.ai.domain.MonitoringState
import com.spendwise.ai.domain.Origin
import com.spendwise.ai.domain.SecurityStatus
import com.spendwise.ai.domain.Txn
import com.spendwise.ai.service.ListenerDiagnostics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

data class ChatMessage(val fromUser: Boolean, val text: String)

data class UiState(
    val today: LocalDate,
    val profile: BudgetProfile,
    val summary: BudgetSummary,
    val transactions: List<Txn>,                 // newest first, already filtered by the sample-data choice
    val categoryTotals: Map<String, BigDecimal>, // this month
    val dailyTotals: List<BigDecimal>,           // day 1..today of this month
    val last7Days: List<Pair<LocalDate, BigDecimal>>,
    val unusual: List<UnusualAlert>,
    val insight: String,
    val tips: List<String>,
    val enoughData: Boolean,
    val consents: Consents,
    val monitoring: MonitoringState,
    val includeSample: Boolean,
    val security: SecurityStatus,
    val isDemoBuild: Boolean,
) {
    val showingSample: Boolean get() = includeSample && transactions.any { it.origin == Origin.DEMO }
}

class AppViewModel(private val c: AppContainer, private val clock: () -> LocalDate = { LocalDate.now() }) : ViewModel() {

    private val permission = MutableStateFlow(c.notificationAccess.isGranted())
    private val _chat = MutableStateFlow(
        listOf(ChatMessage(false, "Ask me about your budget. I only use the figures calculated on this phone, and nothing is sent anywhere."))
    )
    val chat: StateFlow<List<ChatMessage>> = _chat.asStateFlow()

    val state: StateFlow<UiState> = combine(
        c.transactions.transactions, c.settings.profile, c.settings.consents,
        combine(c.settings.monitoringEnabled, c.settings.monitoringConsentAcknowledged, permission) { e, a, p -> MonitoringState(e, a, p) },
        c.settings.includeSampleData,
    ) { txns, profile, consents, monitoring, includeSample ->
        build(txns, profile, consents, monitoring, includeSample)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), build(emptyList(), initialProfile(), Consents(), MonitoringState(), false))

    private fun initialProfile() = BudgetProfile(BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2), BudgetMethod.FIXED)

    private fun build(all: List<Txn>, profile: BudgetProfile, consents: Consents, monitoring: MonitoringState, includeSample: Boolean): UiState {
        val today = clock()
        val visible = UnusualSpending.eligible(all, includeSample).sortedByDescending { it.at }
        val origins = if (includeSample) BudgetEngine.DEFAULT_ORIGINS + Origin.DEMO else BudgetEngine.DEFAULT_ORIGINS
        val summary = BudgetEngine.compute(profile, visible, today, origins)
        val ym = YearMonth.from(today)
        val cats = BudgetEngine.categoryTotals(visible, ym.atDay(1), today, origins)
        val daily = (1..today.dayOfMonth).map { day ->
            val d = ym.atDay(day); BudgetEngine.totalSpending(visible, d, d, origins)
        }
        val last7 = (6 downTo 0).map { back ->
            val d = today.minusDays(back.toLong()); d to BudgetEngine.totalSpending(visible, d, d, origins)
        }
        val daysWithData = daily.count { it.signum() > 0 }
        val enough = LocalAssistant.hasEnoughData(daysWithData, summary)
        return UiState(
            today = today, profile = profile, summary = summary, transactions = visible, categoryTotals = cats,
            dailyTotals = daily, last7Days = last7, unusual = UnusualSpending.detect(visible, today),
            insight = LocalAssistant.insight(summary, cats, enough), tips = LocalAssistant.tips(summary, cats, enough),
            enoughData = enough, consents = consents, monitoring = monitoring, includeSample = includeSample,
            security = c.security, isDemoBuild = c.isDemo,
        )
    }

    // ---- actions
    val apiClient = c.apiClient
    fun refreshPermission() { permission.value = c.notificationAccess.isGranted() }
    fun settingsIntent() = c.notificationAccess.settingsIntent()

    fun addManual(t: NewManualTxn) = viewModelScope.launch { c.transactions.addManual(t) }
    fun saveProfile(p: BudgetProfile) = viewModelScope.launch { c.settings.saveProfile(p) }
    fun saveConsents(x: Consents) = viewModelScope.launch { c.settings.saveConsents(x) }
    fun setIncludeSample(v: Boolean) = viewModelScope.launch { c.settings.setIncludeSampleData(v) }

    /** Called only after the user confirmed the explanation dialog. Monitoring stays inactive until Android access is granted. */
    fun enableMonitoring() = viewModelScope.launch {
        c.settings.acknowledgeMonitoringConsent()
        c.settings.setMonitoringEnabled(true)
        refreshPermission()
    }

    fun disableMonitoring() = viewModelScope.launch {
        ListenerDiagnostics.clear()
        c.settings.setMonitoringEnabled(false)
    }
    fun clearTransactions() = viewModelScope.launch { c.transactions.clearAll() }

    fun deleteEverything() = viewModelScope.launch {
        ListenerDiagnostics.clear()
        c.transactions.clearAll()
        c.settings.deleteEverything()
        _chat.value = _chat.value.take(1)
    }

    fun ask(question: String) {
        val q = question.trim().take(300)
        if (q.length < 2) return
        val s = state.value
        _chat.value = _chat.value + ChatMessage(true, q)
        viewModelScope.launch {
            var answer = LocalAssistant.answer(q, s.summary, s.categoryTotals, s.enoughData)
            if (s.consents.aiBackend && c.apiClient?.isSignedIn() == true) {
                try {
                    val facts = org.json.JSONObject().apply {
                        put("income", s.profile.monthlyIncome.toDouble())
                        put("fixed_expenses", s.profile.fixedExpenses.toDouble())
                        put("savings_target", s.profile.savingsTarget.toDouble())
                        put("total_spent", s.summary.totalSpent.toDouble())
                        put("available_budget", s.summary.availableBudget.toDouble())
                        put("pace_status", if (s.summary.overspent) "behind" else "on_track")
                        val catObj = org.json.JSONObject()
                        s.categoryTotals.forEach { (k, v) -> catObj.put(k, v.toDouble()) }
                        put("category_totals", catObj)
                    }
                    val result = c.apiClient?.getAiInsight(facts, aiConsent = true)
                    result?.getOrNull()?.let { serverAnswer ->
                        if (serverAnswer.isNotBlank()) {
                            answer = serverAnswer
                        }
                    }
                } catch (_: Exception) {
                    // Fall back cleanly to on-device assistant
                }
            }
            _chat.value = _chat.value + ChatMessage(false, answer)
        }
    }

    companion object {
        fun factory(c: AppContainer) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = AppViewModel(c) as T
        }
    }
}
