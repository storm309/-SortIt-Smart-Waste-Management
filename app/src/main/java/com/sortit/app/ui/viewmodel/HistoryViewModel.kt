package com.sortit.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sortit.app.data.local.SortItDatabase
import com.sortit.app.data.local.entity.WasteRecordEntity
import com.sortit.app.data.repository.WasteRepository
import com.sortit.app.data.repository.WasteRepositoryImpl
import com.sortit.app.model.WasteCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

import com.sortit.app.model.UserRole

data class HistoryUiState(
    val records: List<WasteRecordEntity> = emptyList(),
    val totalCount: Int = 0,
    val categoryCounts: Map<WasteCategory, Int> = emptyMap(),
    val diversionRatePercent: Int = 0,
    val selectedFilterCategory: WasteCategory? = null,
    val canDelete: Boolean = false,
    val userRole: UserRole = UserRole.STUDENT
)

/**
 * ViewModel for Personal Waste Sorting History & Analytics
 * ViewModel for waste sorting history logs with role-based visibility filters.
 */
class HistoryViewModel @JvmOverloads constructor(
    application: Application,
    private val repository: WasteRepository = WasteRepositoryImpl(
        SortItDatabase.getDatabase(application).wasteRecordDao()
    )
) : AndroidViewModel(application) {

    private val _filterCategory = MutableStateFlow<WasteCategory?>(null)
    val filterCategory: StateFlow<WasteCategory?> = _filterCategory.asStateFlow()

    private val _userContext = MutableStateFlow<Triple<UserRole, String, String>?>(null)

    fun setUserContext(role: UserRole, userId: String, email: String) {
        _userContext.value = Triple(role, userId, email)
    }

    val uiState: StateFlow<HistoryUiState> = combine(
        repository.allRecordsFlow,
        _filterCategory,
        _userContext
    ) { allRecords, filter, userContext ->
        val role = userContext?.first ?: UserRole.STUDENT
        val userId = userContext?.second ?: ""
        val email = userContext?.third ?: ""

        // Role-based filtering:
        // 1. Student: ONLY their own sorting records
        // 2. Worker & Admin: Everyone's sorting records across campus
        val scopedRecords = if (role == UserRole.STUDENT) {
            allRecords.filter { r ->
                (userId.isNotBlank() && r.userId == userId) ||
                (email.isNotBlank() && r.userEmail.equals(email, ignoreCase = true))
            }
        } else {
            allRecords
        }

        val counts = scopedRecords.groupingBy { it.confirmedCategory }.eachCount()
        val total = scopedRecords.size
        val recyclable = scopedRecords.count {
            it.confirmedCategory != WasteCategory.HAZARDOUS_SANITARY
        }
        val rate = if (total > 0) ((recyclable.toFloat() / total) * 100).toInt() else 100

        val filteredList = if (filter == null) scopedRecords else scopedRecords.filter { it.confirmedCategory == filter }

        // Only Admin can delete sorting history records
        val canDelete = (role == UserRole.ADMIN)

        HistoryUiState(
            records = filteredList,
            totalCount = total,
            categoryCounts = counts,
            diversionRatePercent = rate,
            selectedFilterCategory = filter,
            canDelete = canDelete,
            userRole = role
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HistoryUiState()
    )

    fun setFilterCategory(category: WasteCategory?) {
        _filterCategory.value = category
    }

    fun deleteRecord(record: WasteRecordEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteRecord(record)
        }
    }
}
