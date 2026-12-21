package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.LedgerRepository
import com.example.data.NotebookRepository
import com.example.engine.CustomerNameNormalizer
import com.example.engine.SmartSearchEngine
import com.example.engine.UnifiedSearchEngine
import com.example.model.CustomerWithStats
import com.example.model.DailyNotebookWithStats
import com.example.model.NotebookSummary
import com.example.model.SearchFilterType
import com.example.model.UnifiedSearchResult
import com.example.model.WritingDirection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

data class CustomerDetailUiState(
    val customer: CustomerWithStats? = null,
    val notebooks: List<NotebookSummary> = emptyList(),
    val searchQuery: String = "",
    val isLoaded: Boolean = false
)

class CustomerDetailViewModel(
    private val customerId: String,
    private val ledgerRepository: LedgerRepository,
    private val notebookRepository: NotebookRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val createGuard = AtomicBoolean(false)

    val uiState: StateFlow<CustomerDetailUiState> = combine(
        ledgerRepository.observeCustomerWithStats(customerId),
        ledgerRepository.observeSummariesForCustomer(customerId),
        searchQuery
    ) { customer, notebooks, query ->
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            notebooks
        } else {
            notebooks.filter { nb ->
                val dateText = nb.dailyDateKey?.let { CustomerNameNormalizer.formatDisplayDate(it) }.orEmpty()
                SmartSearchEngine.matchesQuery("${nb.title} $dateText ${nb.dailyDateKey.orEmpty()}", trimmed)
            }
        }
        CustomerDetailUiState(
            customer = customer,
            notebooks = filtered,
            searchQuery = query,
            isLoaded = true
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CustomerDetailUiState()
    )

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun updateCustomerInfo(name: String, phone: String?, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = runCatching { ledgerRepository.updateCustomer(customerId, name, phone) }
                .getOrDefault(false)
            onResult(ok)
        }
    }

    fun deleteCustomerKeepNotebooks(onDone: () -> Unit) {
        viewModelScope.launch {
            runCatching { ledgerRepository.deleteCustomerKeepNotebooks(customerId) }
            onDone()
        }
    }

    fun createNote(
        title: String,
        direction: WritingDirection,
        linkToTodayDaily: Boolean,
        onCreated: (String) -> Unit
    ) {
        if (!createGuard.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val dateKey = if (linkToTodayDaily) CustomerNameNormalizer.todayDateKey() else null
                val note = runCatching {
                    ledgerRepository.createLinkedNotebook(
                        title = title,
                        direction = direction,
                        customerId = customerId,
                        dateKey = dateKey
                    )
                }.getOrNull()
                if (note != null) onCreated(note.id)
            } finally {
                createGuard.set(false)
            }
        }
    }

    fun unlinkNotebookFromCustomer(notebookId: String) {
        viewModelScope.launch {
            runCatching { ledgerRepository.unlinkCustomerFromNotebook(notebookId) }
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

    class Factory(
        private val customerId: String,
        private val ledgerRepository: LedgerRepository,
        private val notebookRepository: NotebookRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CustomerDetailViewModel(customerId, ledgerRepository, notebookRepository) as T
        }
    }
}

data class DailyJournalDetailUiState(
    val daily: DailyNotebookWithStats? = null,
    val entries: List<NotebookSummary> = emptyList(),
    val customers: List<CustomerWithStats> = emptyList(),
    val isLoaded: Boolean = false
)

class DailyJournalDetailViewModel(
    private val dailyId: String,
    private val ledgerRepository: LedgerRepository,
    private val notebookRepository: NotebookRepository
) : ViewModel() {

    private val createGuard = AtomicBoolean(false)

    val uiState: StateFlow<DailyJournalDetailUiState> = combine(
        ledgerRepository.observeDailyNotebookWithStats(dailyId),
        ledgerRepository.observeSummariesForDaily(dailyId),
        ledgerRepository.observeCustomersWithStats()
    ) { daily, entries, customers ->
        DailyJournalDetailUiState(
            daily = daily,
            entries = entries,
            customers = customers,
            isLoaded = true
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DailyJournalDetailUiState()
    )

    fun createEntryForThisDate(
        title: String,
        direction: WritingDirection,
        customerId: String?,
        onCreated: (String) -> Unit
    ) {
        val dateKey = uiState.value.daily?.dateKey ?: CustomerNameNormalizer.todayDateKey()
        if (!createGuard.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val created = runCatching {
                    ledgerRepository.createLinkedNotebook(
                        title = title,
                        direction = direction,
                        customerId = customerId,
                        dateKey = dateKey
                    )
                }.getOrNull()
                if (created != null) onCreated(created.id)
            } finally {
                createGuard.set(false)
            }
        }
    }

    fun openAdjacentDay(deltaDays: Int, onOpened: (String) -> Unit) {
        val currentKey = uiState.value.daily?.dateKey ?: return
        val nextKey = CustomerNameNormalizer.shiftDateKey(currentKey, deltaDays)
        viewModelScope.launch {
            val target = runCatching { ledgerRepository.getOrCreateDailyNotebook(nextKey) }.getOrNull()
            if (target != null) onOpened(target.id)
        }
    }

    fun linkEntryToCustomer(notebookId: String, customerId: String?) {
        viewModelScope.launch {
            runCatching { ledgerRepository.linkNotebookToCustomer(notebookId, customerId) }
        }
    }

    fun renameEntry(notebookId: String, newTitle: String) {
        viewModelScope.launch {
            runCatching { notebookRepository.renameNotebook(notebookId, newTitle) }
        }
    }

    fun deleteEntry(notebookId: String) {
        viewModelScope.launch {
            runCatching { notebookRepository.deleteNotebook(notebookId) }
        }
    }

    class Factory(
        private val dailyId: String,
        private val ledgerRepository: LedgerRepository,
        private val notebookRepository: NotebookRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DailyJournalDetailViewModel(dailyId, ledgerRepository, notebookRepository) as T
        }
    }
}

data class SmartSearchUiState(
    val query: String = "",
    val filterType: SearchFilterType = SearchFilterType.ALL,
    val selectedCustomerId: String? = null,
    val selectedDateKey: String? = null,
    val selectedMonthKey: String? = null,
    val selectedYear: String? = null,
    val customers: List<CustomerWithStats> = emptyList(),
    val availableDates: List<String> = emptyList(),
    val availableMonths: List<String> = emptyList(),
    val availableYears: List<String> = emptyList(),
    val results: List<UnifiedSearchResult> = emptyList(),
    val isLoaded: Boolean = false
)

class SmartSearchViewModel(
    initialCustomerId: String?,
    private val ledgerRepository: LedgerRepository
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val filterType = MutableStateFlow(
        if (!initialCustomerId.isNullOrBlank()) SearchFilterType.CUSTOMER else SearchFilterType.ALL
    )
    private val selectedCustomerId = MutableStateFlow(initialCustomerId?.takeIf { it.isNotBlank() })
    private val selectedDateKey = MutableStateFlow<String?>(null)
    private val selectedMonthKey = MutableStateFlow<String?>(null)
    private val selectedYear = MutableStateFlow<String?>(null)

    private val criteria = combine(
        query,
        filterType,
        selectedCustomerId,
        selectedDateKey,
        selectedMonthKey
    ) { q, type, cust, date, month ->
        SearchCriteria(q, type, cust, date, month)
    }

    val uiState: StateFlow<SmartSearchUiState> = combine(
        ledgerRepository.observeSearchIndexRows(),
        ledgerRepository.observeCustomersWithStats(),
        criteria,
        selectedYear
    ) { rows, customers, crit, year ->
        val dateKeys = rows.map { it.dailyDateKey ?: CustomerNameNormalizer.dateKeyFromMillis(it.createdAt) }
        val results = UnifiedSearchEngine.search(
            rows = rows,
            rawQuery = crit.query,
            filterType = crit.type,
            selectedCustomerId = crit.customerId,
            selectedDateKey = crit.dateKey,
            selectedMonthKey = crit.monthKey,
            selectedYear = year
        )
        SmartSearchUiState(
            query = crit.query,
            filterType = crit.type,
            selectedCustomerId = crit.customerId,
            selectedDateKey = crit.dateKey,
            selectedMonthKey = crit.monthKey,
            selectedYear = year,
            customers = customers,
            availableDates = dateKeys.distinct().sortedDescending(),
            availableMonths = dateKeys.map { CustomerNameNormalizer.extractYearMonth(it) }.distinct().sortedDescending(),
            availableYears = dateKeys.map { CustomerNameNormalizer.extractYear(it) }.distinct().sortedDescending(),
            results = results,
            isLoaded = true
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SmartSearchUiState()
    )

    fun updateQuery(newQuery: String) {
        query.value = newQuery
    }

    fun selectFilterType(type: SearchFilterType) {
        filterType.value = type
    }

    fun selectCustomer(customerId: String?) {
        selectedCustomerId.value = customerId
        filterType.value = if (customerId != null) SearchFilterType.CUSTOMER else SearchFilterType.ALL
    }

    fun selectDate(dateKey: String?) {
        selectedDateKey.value = dateKey
        filterType.value = if (dateKey != null) SearchFilterType.DATE else SearchFilterType.ALL
    }

    fun selectMonth(monthKey: String?) {
        selectedMonthKey.value = monthKey
        filterType.value = if (monthKey != null) SearchFilterType.MONTH else SearchFilterType.ALL
    }

    fun selectYear(year: String?) {
        selectedYear.value = year
        filterType.value = if (year != null) SearchFilterType.YEAR else SearchFilterType.ALL
    }

    private data class SearchCriteria(
        val query: String,
        val type: SearchFilterType,
        val customerId: String?,
        val dateKey: String?,
        val monthKey: String?
    )

    class Factory(
        private val initialCustomerId: String?,
        private val ledgerRepository: LedgerRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SmartSearchViewModel(initialCustomerId, ledgerRepository) as T
        }
    }
}
