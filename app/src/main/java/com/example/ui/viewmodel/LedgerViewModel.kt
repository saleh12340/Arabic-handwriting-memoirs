package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.LedgerRepository
import com.example.data.NotebookRepository
import com.example.engine.CustomerNameNormalizer
import com.example.model.CustomerCreationOutcome
import com.example.model.CustomerSortOption
import com.example.model.CustomerWithStats
import com.example.model.DailyNotebookWithStats
import com.example.model.HomeTab
import com.example.model.NotebookSummary
import com.example.model.WritingDirection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

data class LedgerHomeUiState(
    val activeTab: HomeTab = HomeTab.CUSTOMERS,
    val customerSort: CustomerSortOption = CustomerSortOption.LAST_ACTIVITY,
    val customers: List<CustomerWithStats> = emptyList(),
    val legacyNotebooks: List<NotebookSummary> = emptyList(),
    val dailyJournals: List<DailyNotebookWithStats> = emptyList(),
    val todayDateKey: String = CustomerNameNormalizer.todayDateKey(),
    val selectedMonthFilter: String? = null, // YYYY-MM or null = all
    val selectedYearFilter: String? = null,  // YYYY or null = all
    val availableMonths: List<String> = emptyList(),
    val availableYears: List<String> = emptyList(),
    val isBusy: Boolean = false,
    val isLoaded: Boolean = false
)

class LedgerViewModel(
    private val ledgerRepository: LedgerRepository,
    private val notebookRepository: NotebookRepository
) : ViewModel() {

    private val activeTab = MutableStateFlow(HomeTab.CUSTOMERS)
    private val customerSort = MutableStateFlow(CustomerSortOption.LAST_ACTIVITY)
    private val selectedMonth = MutableStateFlow<String?>(null)
    private val selectedYear = MutableStateFlow<String?>(null)
    private val isBusy = MutableStateFlow(false)
    private val createGuard = AtomicBoolean(false)

    private val filterBundle = combine(
        activeTab,
        customerSort,
        selectedMonth,
        selectedYear,
        isBusy
    ) { tab, sort, month, year, busy ->
        FilterBundle(tab, sort, month, year, busy)
    }

    val uiState: StateFlow<LedgerHomeUiState> = combine(
        ledgerRepository.observeCustomersWithStats(),
        ledgerRepository.observeLegacySummaries(),
        ledgerRepository.observeDailyNotebooksWithStats(),
        filterBundle
    ) { customers, legacy, dailies, filters ->
        val sortedCustomers = when (filters.sort) {
            CustomerSortOption.LAST_ACTIVITY -> customers.sortedWith(
                compareByDescending<CustomerWithStats> { it.lastActivityAt }
                    .thenBy { it.normalizedName }
            )
            CustomerSortOption.NAME -> customers.sortedWith(
                compareBy<CustomerWithStats> { it.normalizedName }
                    .thenByDescending { it.lastActivityAt }
            )
        }

        val years = dailies.map { CustomerNameNormalizer.extractYear(it.dateKey) }
            .distinct()
            .sortedDescending()
        val months = dailies
            .filter { filters.year == null || it.dateKey.startsWith(filters.year) }
            .map { CustomerNameNormalizer.extractYearMonth(it.dateKey) }
            .distinct()
            .sortedDescending()

        val filteredDailies = dailies.filter { daily ->
            val matchYear = filters.year == null || daily.dateKey.startsWith(filters.year)
            val matchMonth = filters.month == null || daily.dateKey.startsWith(filters.month)
            matchYear && matchMonth
        }

        LedgerHomeUiState(
            activeTab = filters.tab,
            customerSort = filters.sort,
            customers = sortedCustomers,
            legacyNotebooks = legacy,
            dailyJournals = filteredDailies,
            todayDateKey = CustomerNameNormalizer.todayDateKey(),
            selectedMonthFilter = filters.month,
            selectedYearFilter = filters.year,
            availableMonths = months,
            availableYears = years,
            isBusy = filters.busy,
            isLoaded = true
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LedgerHomeUiState()
    )

    fun selectTab(tab: HomeTab) {
        activeTab.value = tab
    }

    fun toggleCustomerSort() {
        customerSort.value = if (customerSort.value == CustomerSortOption.LAST_ACTIVITY) {
            CustomerSortOption.NAME
        } else {
            CustomerSortOption.LAST_ACTIVITY
        }
    }

    fun setYearFilter(year: String?) {
        selectedYear.value = if (selectedYear.value == year) null else year
        if (selectedMonth.value != null && year != null && !selectedMonth.value!!.startsWith(year)) {
            selectedMonth.value = null
        }
    }

    fun setMonthFilter(yearMonth: String?) {
        selectedMonth.value = if (selectedMonth.value == yearMonth) null else yearMonth
    }

    fun clearDailyFilters() {
        selectedYear.value = null
        selectedMonth.value = null
    }

    fun createCustomerSafely(
        rawName: String,
        rawPhone: String?,
        defaultDirection: WritingDirection = WritingDirection.RTL,
        onResult: (CustomerCreationOutcome?) -> Unit
    ) {
        if (!createGuard.compareAndSet(false, true)) return
        isBusy.value = true
        viewModelScope.launch {
            try {
                val outcome = runCatching {
                    ledgerRepository.createCustomerSafely(rawName, rawPhone, defaultDirection)
                }.getOrNull()
                onResult(outcome)
            } finally {
                isBusy.value = false
                createGuard.set(false)
            }
        }
    }

    fun openOrCreateCustomerNotebook(
        customerId: String,
        direction: WritingDirection = WritingDirection.RTL,
        onOpened: (String) -> Unit
    ) {
        if (!createGuard.compareAndSet(false, true)) return
        isBusy.value = true
        viewModelScope.launch {
            try {
                val notebook = runCatching {
                    ledgerRepository.getOrCreateCustomerNotebook(
                        customerId = customerId,
                        direction = direction
                    )
                }.getOrNull()
                if (notebook != null) onOpened(notebook.id)
            } finally {
                isBusy.value = false
                createGuard.set(false)
            }
        }
    }

    fun openOrCreateTodayJournal(onOpened: (String) -> Unit) {
        openOrCreateDailyJournal(CustomerNameNormalizer.todayDateKey(), onOpened)
    }

    fun openOrCreateDailyJournal(dateKey: String, onOpened: (String) -> Unit) {
        if (!createGuard.compareAndSet(false, true)) return
        isBusy.value = true
        viewModelScope.launch {
            try {
                val daily = runCatching {
                    ledgerRepository.getOrCreateDailyNotebook(dateKey)
                }.getOrNull()
                if (daily != null) onOpened(daily.id)
            } finally {
                isBusy.value = false
                createGuard.set(false)
            }
        }
    }

    fun createQuickDailyNote(
        dateKey: String,
        customerId: String?,
        rawTitle: String,
        direction: WritingDirection,
        onCreated: (String) -> Unit
    ) {
        if (!createGuard.compareAndSet(false, true)) return
        isBusy.value = true
        viewModelScope.launch {
            try {
                val note = runCatching {
                    ledgerRepository.createLinkedNotebook(
                        title = rawTitle,
                        direction = direction,
                        customerId = customerId,
                        dateKey = dateKey
                    )
                }.getOrNull()
                if (note != null) onCreated(note.id)
            } finally {
                isBusy.value = false
                createGuard.set(false)
            }
        }
    }

    fun createNoteForCustomer(
        customerId: String,
        rawTitle: String,
        direction: WritingDirection,
        linkToToday: Boolean = true,
        onCreated: (String) -> Unit
    ) {
        if (!createGuard.compareAndSet(false, true)) return
        isBusy.value = true
        viewModelScope.launch {
            try {
                val dateKey = if (linkToToday) CustomerNameNormalizer.todayDateKey() else null
                val note = runCatching {
                    ledgerRepository.getOrCreateCustomerNotebook(
                        customerId = customerId,
                        direction = direction,
                        dateKey = dateKey,
                        preferredTitle = rawTitle
                    )
                }.getOrNull()
                if (note != null) onCreated(note.id)
            } finally {
                isBusy.value = false
                createGuard.set(false)
            }
        }
    }

    fun createIndependentLegacyNotebook(
        title: String,
        direction: WritingDirection,
        onCreated: (String) -> Unit
    ) {
        if (!createGuard.compareAndSet(false, true)) return
        isBusy.value = true
        viewModelScope.launch {
            try {
                val created = runCatching {
                    notebookRepository.createNotebook(title, direction)
                }.getOrNull()
                if (created != null) onCreated(created.id)
            } finally {
                isBusy.value = false
                createGuard.set(false)
            }
        }
    }

    fun linkNotebookToCustomer(notebookId: String, customerId: String?) {
        viewModelScope.launch {
            runCatching { ledgerRepository.linkNotebookToCustomer(notebookId, customerId) }
        }
    }

    fun renameNotebook(notebookId: String, newTitle: String) {
        viewModelScope.launch {
            runCatching { notebookRepository.renameNotebook(notebookId, newTitle) }
        }
    }

    fun deleteNotebook(notebookId: String) {
        viewModelScope.launch {
            runCatching { notebookRepository.deleteNotebook(notebookId) }
        }
    }

    private data class FilterBundle(
        val tab: HomeTab,
        val sort: CustomerSortOption,
        val month: String?,
        val year: String?,
        val busy: Boolean
    )

    class Factory(
        private val ledgerRepository: LedgerRepository,
        private val notebookRepository: NotebookRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LedgerViewModel(ledgerRepository, notebookRepository) as T
        }
    }
}
