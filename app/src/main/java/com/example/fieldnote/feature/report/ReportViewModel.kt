package com.example.fieldnote.feature.report

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fieldnote.feature.report.data.local.ReportEntity
import com.parse.ParseException
import com.parse.ParseObject
import com.parse.ParseQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReportViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(ReportUiState())
    val uiState: StateFlow<ReportUiState> = _uiState.asStateFlow()

    private var isFetching = false
    private var hasFetchedThisSession = false

    // Fetches SYNCED reports directly from Parse on IO (not persisted in Room).
    fun fetchReports(force: Boolean = false) {
        if (isFetching || (!force && hasFetchedThisSession)) return
        isFetching = true

        viewModelScope.launch {
            try {
                val reports = withContext(Dispatchers.IO) {
                    val query = ParseQuery.getQuery<ParseObject>("Report")
                        .selectKeys(listOf("title", "location", "description", "submissionId"))
                        .orderByDescending("createdAt")

                    query.find().orEmpty().map { report ->
                        Log.d("Back4App", "Fetched report: ${report.getString("title")} (${report.objectId})")
                        report.toReportEntity()
                    }
                }
                hasFetchedThisSession = true
                _uiState.value = ReportUiState(
                    total = reports.size,
                    reports = reports
                )
            } catch (e: ParseException) {
                Log.e("Back4App", "Error fetching reports: ${e.message}")
            } finally {
                isFetching = false
            }
        }
    }

    private fun ParseObject.toReportEntity(): ReportEntity = ReportEntity(
        title = getString("title") ?: "No Title",
        status = "SYNCED",
        timeStamp = createdAt?.time ?: 0L,
        location = getString("location") ?: "",
        description = getString("description") ?: "",
        submissionId = getString("submissionId") ?: objectId
    )
}