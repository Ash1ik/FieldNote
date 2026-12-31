package com.example.fieldnote.feature.report.ui.reports

import android.graphics.drawable.GradientDrawable
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.fieldnote.R
import com.example.fieldnote.databinding.ItemReportBinding
import com.example.fieldnote.feature.report.data.local.ReportEntity
import java.util.Date

/**
 * RecyclerView adapter for the reports list (the XML View equivalent of Compose's LazyColumn).
 *
 * Flow:
 * 1. [ReportsFragment] calls `submitList(reports)`.
 * 2. [ListAdapter] runs [ReportDiffCallback] on a background thread to compare the old and new lists.
 * 3. Only inserted, removed, moved, or changed rows are updated—visible rows are recycled instead
 *    of re-inflating the entire list.
 *
 * @param onDraftClick Called when the user taps a `DRAFT` row (passes its `submissionId`).
 * @param onPendingClick Called when the user taps a `PENDING` row to queue a sync.
 */
class ReportsAdapter(
    private val onDraftClick: (String) -> Unit,
    private val onPendingClick: (ReportEntity) -> Unit,
) : ListAdapter<ReportEntity, ReportsAdapter.ReportViewHolder>(ReportDiffCallback) {

    /**
     * Called only when the RecyclerView does not have a spare row view to recycle
     * (typically enough to fill the screen plus a small scroll buffer).
     */
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ReportViewHolder {
        val binding = ItemReportBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false,
        )
        return ReportViewHolder(binding, onDraftClick, onPendingClick)
    }

    /**
     * Called every time a row scrolls onto the screen or its data changes.
     * Reuses an existing [ReportViewHolder] and binds the item at [position] to it.
     */
    override fun onBindViewHolder(holder: ReportViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    /**
     * Holds the ViewBinding references for a single `item_report.xml` row so `findViewById`
     * is never needed while scrolling.
     */
    class ReportViewHolder(
        private val binding: ItemReportBinding,
        private val onDraftClick: (String) -> Unit,
        private val onPendingClick: (ReportEntity) -> Unit,
    ) : RecyclerView.ViewHolder(binding.root) {

        // Create the rounded pill background once per ViewHolder and only swap its color in bind().
        private val statusBackground = GradientDrawable().apply {
            cornerRadius = binding.root.resources.getDimension(R.dimen.fn_reports_badge_radius)
        }

        init {
            binding.reportStatus.background = statusBackground
        }

        /**
         * Populates all views in this row for the given [report].
         */
        fun bind(report: ReportEntity) {
            val context = binding.root.context
            val isDraft = report.status == "DRAFT"

            // Step 1: Set the title (show a placeholder label if a draft has no title yet).
            binding.reportTitle.text = if (isDraft && report.title.isBlank()) {
                context.getString(R.string.mr_draft_untitled)
            } else {
                report.title
            }

            // Step 2: Configure row click behavior.
            // Because ViewHolders are recycled, we must explicitly clear the listener for
            // non-clickable statuses (SYNCED/FAILED) so a stale listener from an older row doesn't fire.
            when {
                isDraft && report.submissionId != null -> {
                    val submissionId = report.submissionId
                    binding.root.setOnClickListener { onDraftClick(submissionId) }
                }
                report.status == "PENDING" -> {
                    binding.root.setOnClickListener { onPendingClick(report) }
                }
                else -> {
                    binding.root.setOnClickListener(null)
                    binding.root.isClickable = false
                }
            }

            // Step 3: Map the report status to its label text and pill colors.
            val (label, background, foreground) = when (report.status) {
                "SYNCED" -> Triple(R.string.mr_synced, R.color.fn_synced_bg, R.color.fn_synced_text)
                "PENDING" -> Triple(R.string.mr_pending, R.color.fn_pending_bg, R.color.fn_pending_text)
                "FAILED" -> Triple(R.string.mr_failed, R.color.fn_failed_bg, R.color.fn_failed_text)
                "DRAFT" -> Triple(R.string.mr_drafts, R.color.fn_drafts_bg, R.color.fn_drafts_text)
                else -> Triple(R.string.mr_unknown, R.color.fn_border, R.color.fn_text_secondary)
            }

            // Step 4: Format the timestamp (unknown, "Today, <time>", or "<date>,<time>").
            val date = Date(report.timeStamp)
            val clock = DateFormat.getTimeFormat(context).format(date)
            binding.reportMeta.text = when {
                report.timeStamp <= 0L -> context.getString(R.string.mr_time_unknown)
                DateUtils.isToday(report.timeStamp) -> context.getString(R.string.mr_today_at, clock)
                else -> DateFormat.getDateFormat(context).format(date) + "," + clock
            }
            binding.reportMeta.setTextColor(ContextCompat.getColor(context, R.color.fn_status_bar))

            // Step 5: Apply the status badge text and colors.
            binding.reportStatus.setText(label)
            binding.reportStatus.setTextColor(ContextCompat.getColor(context, foreground))
            statusBackground.setColor(ContextCompat.getColor(context, background))
        }
    }

    /**
     * Tells [ListAdapter] how to detect whether items changed between two submitted lists.
     */
    private object ReportDiffCallback : DiffUtil.ItemCallback<ReportEntity>() {

        /**
         * Identity check: do these two objects represent the same logical report?
         * Uses `submissionId` when available because Parse SYNCED reports always have `id == 0L`,
         * while Room rows have auto-generated `id > 0L`.
         */
        override fun areItemsTheSame(oldItem: ReportEntity, newItem: ReportEntity): Boolean {
            return if (oldItem.submissionId != null && newItem.submissionId != null) {
                oldItem.submissionId == newItem.submissionId
            } else {
                oldItem.id == newItem.id && oldItem.status == newItem.status
            }
        }

        /**
         * Content check: only called when [areItemsTheSame] returns true.
         * Because [ReportEntity] is a data class, `==` compares every field; if false,
         * RecyclerView re-binds that single row to reflect the updated values.
         */
        override fun areContentsTheSame(oldItem: ReportEntity, newItem: ReportEntity): Boolean {
            return oldItem == newItem
        }
    }
}
