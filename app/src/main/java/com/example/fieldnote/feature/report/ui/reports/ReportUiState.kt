package com.example.fieldnote.feature.report.ui.reports

import com.example.fieldnote.feature.report.data.local.ReportEntity

data class ReportUiState(
    val total: Int = 0,
    val reports: List<ReportEntity> = emptyList(),
    val isLoading: Boolean = false,
    val isOffline: Boolean = false,
    val errorRes: Int? = null,
    val sessionExpired: Boolean = false,
)