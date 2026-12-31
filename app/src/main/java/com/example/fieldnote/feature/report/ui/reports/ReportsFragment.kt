package com.example.fieldnote.feature.report.ui.reports

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.fieldnote.R
import com.example.fieldnote.databinding.FragmentReportsBinding
import com.example.fieldnote.feature.auth.login.LoginFragment
import com.example.fieldnote.feature.report.data.local.ReportDatabaseProvide
import com.example.fieldnote.feature.report.data.local.ReportEntity
import com.example.fieldnote.feature.report.ui.newreport.NewReportFragment
import com.example.fieldnote.feature.report.worker.DemoReportSyncWorker
import com.google.android.material.badge.BadgeDrawable
import com.google.android.material.badge.BadgeUtils
import com.google.android.material.badge.ExperimentalBadgeUtils
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.parse.ParseUser
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.UUID
import androidx.fragment.app.FragmentManager

/**
 * ReportsFragment acts as the primary View layer in MVVM for displaying, filtering,
 * and managing reports (Drafts, Pending, Synced, Failed).
 *
 * ## Data Flow & Architecture:
 * 1. **Local & Remote State Combination**:
 *    - Uses [ReportViewModel] to fetch remote synced reports from Parse.
 *    - Combines local database flow (`dao.observeReports()`) with remote UI state (`reportViewModel.uiState`)
 *      using Kotlin Flows (`combine`).
 *    - Merges local non-synced reports (Drafts, Pending) with remote Synced reports cleanly without UI flicker.
 * 2. **Offline & Error Handling**:
 *    - Binds offline status (`remoteState.isOffline`) to show/hide the offline banner and halts invalid sync attempts.
 *    - Preserves existing reports on network failure so that failed refreshes never wipe the screen.
 * 3. **Background Sync Observation**:
 *    - Observes WorkManager status (`DemoReportSyncWorker`) to animate the sync icon during active sync jobs
 *      and trigger automatic remote refresh upon completion.
 */
class ReportsFragment : Fragment(R.layout.fragment_reports) {

    @OptIn(ExperimentalBadgeUtils::class)
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val binding = FragmentReportsBinding.bind(view)
        val context = requireContext()

        // Obtain shared ReportViewModel instance scoped to the activity.
        val reportViewModel = ViewModelProvider(requireActivity())[ReportViewModel::class.java]

        // Setup draft badge on chip.
        val draftBadge = BadgeDrawable.create(context).apply {
            setTextAppearance(R.style.FieldNoteDraftBadgeText)
            backgroundColor = ContextCompat.getColor(context, R.color.fn_drafts_badge_bg)
            badgeTextColor = ContextCompat.getColor(context, R.color.fn_drafts_badge_text)
            badgeGravity = BadgeDrawable.TOP_END
            horizontalOffset = resources.getDimensionPixelSize(R.dimen.fn_draft_badge_inset_horizontal)
            verticalOffset = resources.getDimensionPixelSize(R.dimen.fn_draft_badge_inset_vertical)
            isVisible = false
        }

        binding.filterDrafts.doOnLayout { chip ->
            BadgeUtils.attachBadgeDrawable(draftBadge, chip)
        }

        val defaultEmptyText = binding.reportsEmpty.text

        /**
         * Helper function to navigate to [NewReportFragment] (form entry).
         */
        fun openForm(form: NewReportFragment) {
            parentFragmentManager.beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.fragment_host, form)
                .addToBackStack("new_report")
                .commit()
        }

        binding.newReportButton.setOnClickListener { openForm(NewReportFragment()) }

        // Setup RecyclerView adapter with callbacks for drafts and pending reports.
        val reportsAdapter = ReportsAdapter(
            onDraftClick = { submissionId -> openForm(NewReportFragment.forDraft(submissionId)) },
            onPendingClick = { report ->
                MaterialAlertDialogBuilder(context)
                    .setTitle(report.title)
                    .setMessage(R.string.mr_demo_work_message)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.mr_demo_work_queue) { _, _ ->
                        DemoReportSyncWorker.enqueue(context, report.id)
                    }
                    .show()
            },
        )
        binding.reportRows.adapter = reportsAdapter
        binding.reportRows.setHasFixedSize(true)

        val dao = ReportDatabaseProvide.reportsDatabase(context).reportDao()
        var latestReports = emptyList<ReportEntity>()
        var latestRemoteState = reportViewModel.uiState.value

        // Setup sync icon rotation animator.
        val syncAnimator = ObjectAnimator.ofFloat(binding.reportSyncIcon, View.ROTATION, 0f, 360f).apply {
            duration = 1000L
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
        }

        /**
         * Controls sync icon spinning animation and click enablement.
         */
        fun setSyncing(syncing: Boolean) {
            binding.reportSyncIcon.isEnabled = !syncing
            if (syncing) {
                if (!syncAnimator.isRunning) syncAnimator.start()
            } else {
                if (syncAnimator.isRunning) syncAnimator.cancel()
                binding.reportSyncIcon.rotation = 0f
            }
        }

        /**
         * Manual sync button click handler:
         * - If offline, blocks sync and displays "Device is offline" toast every time.
         * - If pending reports exist, queues WorkManager sync.
         * - Otherwise, forces a remote fetch via [ReportViewModel].
         */
        binding.reportSyncIcon.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                if (latestRemoteState.isOffline) {
                    Toast.makeText(context, "Device is offline", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val pendingIds = dao.getPendingReportIds()
                if (pendingIds.isNotEmpty()) {
                    setSyncing(true)
                    DemoReportSyncWorker.enqueueAll(context, pendingIds)
                } else {
                    val hasRemoteError = latestRemoteState.errorRes != null
                    if (!hasRemoteError) {
                        Toast.makeText(context, R.string.mr_nothing_to_sync, Toast.LENGTH_SHORT).show()
                    }
                    reportViewModel.fetchReports(force = true)
                }
            }
        }

        fun color(id: Int) = ContextCompat.getColor(context,id)

        val statAnimators = mutableMapOf<Int, ValueAnimator>()
        val statTargets = mutableMapOf<Int, Int>()

        fun stopStatAnimations() {
            statAnimators.forEach { (id, animator) ->
                animator.cancel()
                statTargets[id]?.let { target ->
                    view.findViewById<View>(id)
                        ?.findViewById<TextView>(R.id.stat_value)
                        ?.text = target.toString()
                }
            }
            statAnimators.clear()
        }

        /**
         * Animates statistics counter changes smoothly.
         */
        fun showStat(titleID: Int, count: Int, label: Int) {
            val title = view.findViewById<View>(titleID)
            val valueView = title.findViewById<TextView>(R.id.stat_value)
            title.findViewById<TextView>(R.id.stat_label).setText(label)

            if (statTargets[titleID] == count) return
            statTargets[titleID] = count

            statAnimators.remove(titleID)?.cancel()

            val start = valueView.text.toString().toIntOrNull() ?: 0
            if (start == count) {
                valueView.text = count.toString()
                return
            }

            statAnimators[titleID] = ValueAnimator.ofInt(start, count).apply {
                duration = (abs(count - start) * 30L).coerceIn(250L, 700L)
                interpolator = DecelerateInterpolator()
                addUpdateListener { animator ->
                    valueView.text = (animator.animatedValue as Int).toString()
                }
                start()
            }
        }

        /**
         * Renders the UI state: updates statistics, category filter chips, offline banner,
         * empty state messages, shimmer loading indicators, and report rows list.
         */
        fun render(reports: List<ReportEntity>) {
            latestReports = reports

            val drafts = reports.filter { it.status == "DRAFT" }
            val submitted = reports.filterNot { it.status == "DRAFT" }

            if (drafts.size > 9) {
                draftBadge.text = "9+"
            } else {
                draftBadge.number = drafts.size
            }
            draftBadge.isVisible = drafts.isNotEmpty()

            binding.filterDrafts.contentDescription = getString(R.string.mr_draft_count, drafts.size)

            showStat(R.id.stat_total, submitted.size, R.string.mr_total)
            showStat(R.id.stat_synced, submitted.count { it.status == "SYNCED" }, R.string.mr_synced)
            showStat(R.id.stat_pending, submitted.count { it.status == "PENDING" }, R.string.mr_pending)
            showStat(R.id.stat_failed, submitted.count { it.status == "FAILED" }, R.string.mr_failed)

            val checkedId = binding.reportFilters.checkedChipId
            val selectedID = if (checkedId == View.NO_ID) R.id.filter_all else checkedId
            val chips = listOf(
                Triple(binding.filterAll, R.color.fn_border, R.color.fn_text_primary),
                Triple(binding.filterSynced, R.color.fn_synced_bg, R.color.fn_synced_text),
                Triple(binding.filterPending, R.color.fn_pending_bg, R.color.fn_pending_text),
                Triple(binding.filterFailed, R.color.fn_failed_bg, R.color.fn_failed_text),
                Triple(binding.filterDrafts, R.color.fn_drafts_bg, R.color.fn_drafts_text)
            )

            chips.forEach { (chip, background, foreground) ->
                val selected = chip.id == selectedID
                chip.chipBackgroundColor = ColorStateList.valueOf(color(if (selected) R.color.fn_primary else background))
                chip.setTextColor(color(if (selected) R.color.fn_surface else foreground))
            }

            val filter = when (selectedID) {
                R.id.filter_synced -> "SYNCED"
                R.id.filter_pending -> "PENDING"
                R.id.filter_failed -> "FAILED"
                R.id.filter_drafts -> "DRAFTS"
                else -> null
            }

            val showingDrafts = selectedID == R.id.filter_drafts
            val recent = if (showingDrafts) {
                drafts.sortedByDescending { it.timeStamp }
            } else {
                submitted.filter { filter == null || it.status == filter }
            }
            binding.offlineBanner.isVisible = latestRemoteState.isOffline

            val remoteRelevantFilter = filter == null || filter == "SYNCED"
            val errorRes = latestRemoteState.errorRes
            binding.reportsEmpty.text = when {
                showingDrafts -> getString(R.string.mr_drafts_empty)
                remoteRelevantFilter && errorRes != null -> getString(errorRes)
                else -> defaultEmptyText
            }

            val showShimmer =
                latestRemoteState.isLoading && !showingDrafts && remoteRelevantFilter && recent.isEmpty()
            binding.reportsShimmer.isVisible = showShimmer
            binding.reportsEmpty.isVisible = !showShimmer && recent.isEmpty()
            binding.reportRows.isVisible = !showShimmer && recent.isNotEmpty()
            reportsAdapter.submitList(recent)
        }

        binding.reportFilters.setOnCheckedStateChangeListener { _, _ ->
            render(latestReports)
        }

        var initializedSyncObserver = false
        var pendingRefresh = false
        val seenSucceededIds = mutableSetOf<UUID>()

        /**
         * Lifecycle-aware coroutine collecting local Room reports and remote ViewModel state flow,
     * as well as WorkManager background sync work progress.
         */
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Data Flow 1: Combine local Room DB reports observation with ViewModel remote state flow
                launch {
                    combine(dao.observeReports(), reportViewModel.uiState) { localReports, remoteState ->
                        val syncedRemote = remoteState.reports.filter { it.status == "SYNCED" }
                        val syncedIds = syncedRemote.asSequence()
                            .mapNotNull { it.submissionId }
                            .toSet()

                        // Any local PENDING row already returned by Parse can be deleted safely
                        // after the UI switches that card to SYNCED (zero flicker).
                        val confirmedPendingIds = localReports.asSequence()
                            .filter { it.status == "PENDING" && it.submissionId in syncedIds }
                            .mapNotNull { it.submissionId }
                            .toList()

                        val nonSyncedLocal = localReports.filter {
                            it.status != "SYNCED" && (it.submissionId == null || it.submissionId !in syncedIds)
                        }
                        val merged = (nonSyncedLocal + syncedRemote).sortedWith(
                            compareByDescending<ReportEntity> { it.timeStamp }
                                .thenByDescending { it.id },
                        )
                        Triple(remoteState, merged, confirmedPendingIds)
                    }.collect { (remoteState, reports, confirmedPendingIds) ->
                        // Handle session expiration: sign out and navigate back to LoginFragment
                        if (remoteState.sessionExpired) {
                            Toast.makeText(context, R.string.mr_session_expired, Toast.LENGTH_SHORT).show()
                            reportViewModel.resetForSignOut()
                            ParseUser.logOutInBackground()
                            parentFragmentManager.popBackStack(
                                null,
                                FragmentManager.POP_BACK_STACK_INCLUSIVE,
                            )
                            parentFragmentManager.beginTransaction()
                                .setReorderingAllowed(true)
                                .replace(R.id.fragment_host, LoginFragment())
                                .commit()
                            return@collect
                        }

                        val wasOffline = latestRemoteState.isOffline
                        latestRemoteState = remoteState
                        render(reports)

                        // Stop sync rotation immediately if offline or error state occurs
                        if (remoteState.isOffline || remoteState.errorRes != null) {
                            setSyncing(false)
                        }
                        // Show toast message when device transitions to offline state
                        if (remoteState.isOffline && !wasOffline) {
                            Toast.makeText(context, "Device is offline", Toast.LENGTH_SHORT).show()
                        }
                        if (confirmedPendingIds.isNotEmpty()) {
                            dao.deletePendingBySubmissionIds(confirmedPendingIds)
                        }
                    }
                }

                // Data Flow 2: Observe WorkManager sync task progress
                launch {
                    try {
                        WorkManager.getInstance(context)
                            .getWorkInfosByTagFlow(DemoReportSyncWorker.WORK_TAG)
                            .collect { workInfos ->
                                val hasActiveWork = workInfos.any { !it.state.isFinished } && !latestRemoteState.isOffline
                                val succeededIds = workInfos
                                    .asSequence()
                                    .filter { it.state == WorkInfo.State.SUCCEEDED }
                                    .map { it.id }
                                    .toSet()

                                setSyncing(hasActiveWork)

                                if (!initializedSyncObserver) {
                                    seenSucceededIds.addAll(succeededIds)
                                    initializedSyncObserver = true
                                } else {
                                    if (seenSucceededIds.addAll(succeededIds)) {
                                        pendingRefresh = true
                                    }
                                    // Refresh Parse once after the entire batch finishes.
                                    if (!hasActiveWork && pendingRefresh) {
                                        pendingRefresh = false
                                        reportViewModel.fetchReports(force = true)
                                    }
                                }
                            }
                    } finally {
                        setSyncing(false)
                        stopStatAnimations()
                    }
                }
            }
        }

    }

}
