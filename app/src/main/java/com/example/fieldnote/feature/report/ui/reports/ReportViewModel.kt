package com.example.fieldnote.feature.report.ui.reports

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.fieldnote.R
import com.example.fieldnote.feature.report.data.local.ReportEntity
import com.parse.ParseException
import com.parse.ParseObject
import com.parse.ParseQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ReportViewModel handles state management, business logic, and backend data fetching for reports.
 *
 * ## Data Flow & Architecture:
 * 1. **State Flow (`uiState`)**:
 *    - Exposes immutable `StateFlow<ReportUiState>` to the UI ([ReportsFragment]).
 *    - Tracks loading states, offline status (`isOffline`), error messages (`errorRes`), and session expiration.
 * 2. **Internet Availability & Optimization**:
 *    - Before making any Parse backend query, `isNetworkAvailable()` checks for active internet connection.
 *    - If offline, it sets `isOffline = true` immediately without making redundant backend calls.
 * 3. **Automatic Online Recovery**:
 *    - Registers a `ConnectivityManager.NetworkCallback` during initialization.
 *    - When the device regains connectivity (`onAvailable`), it automatically triggers `fetchReports(force = true)`
 *      if the app was previously offline or in an error state.
 * 4. **Backend Fetching (`fetchReports`)**:
 *    - Queries Parse backend (`Report` object) on Dispatchers.IO.
 *    - Handles specific exception codes (`ParseException.CONNECTION_FAILED`, `ParseException.INVALID_SESSION_TOKEN`).
 */
class ReportViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(ReportUiState())
    val uiState: StateFlow<ReportUiState> = _uiState.asStateFlow()

    private var isFetching = false
    private var hasFetchedThisSession = false

    private val connectivityManager = application.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    /**
     * Network callback to detect when the device comes back online and auto-fetch reports.
     */
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            super.onAvailable(network)
            Log.d("Back4App", "Network available callback triggered")
            if (_uiState.value.isOffline || _uiState.value.errorRes != null) {
                fetchReports(force = true)
            }
        }
    }

    init {
        // Register network callback to monitor connectivity changes.
        try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(request, networkCallback)
        } catch (e: Exception) {
            Log.e("Back4App", "Error registering network callback", e)
        }
    }

    override fun onCleared() {
        super.onCleared()
        // Unregister network callback to avoid memory leaks.
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        } catch (e: Exception) {
            Log.e("Back4App", "Error unregistering network callback", e)
        }
    }

    /**
     * Checks whether the device currently has active internet connectivity.
     */
    private fun isNetworkAvailable(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Fetches SYNCED reports directly from Parse on IO (not persisted in Room).
     *
     * @param force If true, bypasses session cache and forces a fresh network fetch.
     */
    fun fetchReports(force: Boolean = false) {
        if (isFetching || (!force && hasFetchedThisSession)) return

        // Prevent redundant backend calls if offline.
        if (!isNetworkAvailable()) {
            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    isOffline = true,
                    errorRes = R.string.mr_load_failed,
                )
            }
            return
        }

        isFetching = true
        _uiState.update {
            it.copy(
                isLoading = true,
                isOffline = false,
                errorRes = null,
                sessionExpired = false,
            )
        }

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
                    reports = reports,
                    isLoading = false,
                )
            } catch (e: ParseException) {
                Log.e("Back4App", "Error fetching reports (code=${e.code}): ${e.message}")
                // Keep any previously loaded reports in state so a failed refresh doesn't clear the UI.
                _uiState.update { current ->
                    when (e.code) {
                        ParseException.CONNECTION_FAILED -> current.copy(
                            isLoading = false,
                            isOffline = true,
                            errorRes = R.string.mr_load_failed,
                        )
                        ParseException.INVALID_SESSION_TOKEN -> current.copy(
                            isLoading = false,
                            sessionExpired = true,
                        )
                        else -> current.copy(
                            isLoading = false,
                            errorRes = R.string.mr_load_failed,
                        )
                    }
                }
            } finally {
                isFetching = false
                if (_uiState.value.isLoading) {
                    _uiState.update { it.copy(isLoading = false) }
                }
            }
        }
    }

    /**
     * Resets ViewModel state upon sign out.
     */
    fun resetForSignOut() {
        isFetching = false
        hasFetchedThisSession = false
        _uiState.value = ReportUiState()
    }

    /**
     * Extension helper mapping ParseObject to ReportEntity.
     */
    private fun ParseObject.toReportEntity(): ReportEntity = ReportEntity(
        title = getString("title") ?: "No Title",
        status = "SYNCED",
        timeStamp = createdAt?.time ?: 0L,
        location = getString("location") ?: "",
        description = getString("description") ?: "",
        submissionId = getString("submissionId") ?: objectId
    )
}
