package com.example.fieldnote.feature.report

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.fieldnote.R
import com.example.fieldnote.databinding.FragmentReportsBinding
import com.example.fieldnote.feature.report.data.local.ReportDatabaseProvide
import com.example.fieldnote.feature.report.data.local.ReportEntity
import kotlinx.coroutines.launch
import java.util.Date


class ReportsFragment : Fragment(R.layout.fragment_reports) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val binding = FragmentReportsBinding.bind(view)
        val context = requireContext()
        val dao = ReportDatabaseProvide.reportsDatabase(context).reportDao()
        var latestReports = emptyList<ReportEntity>()

        fun color(id: Int) = ContextCompat.getColor(context,id)

        fun showStat(titleID: Int, count: Int, label: Int) {
            val title = view.findViewById<View>(titleID)
            title.findViewById<TextView>(R.id.stat_value).text = count.toString()
            title.findViewById<TextView>(R.id.stat_label).setText(label)
        }

        fun render(reports: List<ReportEntity>) {
            latestReports = reports

            showStat(R.id.stat_total, reports.size, R.string.mr_total)
            showStat(R.id.stat_synced, reports.count { it.status == "SYNCED" }, R.string.mr_synced)
            showStat(R.id.stat_pending, reports.count { it.status == "PENDING" }, R.string.mr_pending)
            showStat(R.id.stat_failed, reports.count { it.status == "FAILED" }, R.string.mr_failed)

            val checkedId = binding.reportFilters.checkedChipId
            val selectedID = if (checkedId == View.NO_ID) R.id.filter_all else checkedId
            val chips = listOf(
                Triple(binding.filterAll, R.color.fn_border, R.color.fn_text_primary),
                Triple(binding.filterSynced, R.color.fn_synced_bg, R.color.fn_synced_text),
                Triple(binding.filterPending, R.color.fn_pending_bg, R.color.fn_pending_text),
                Triple(binding.filterFailed, R.color.fn_failed_bg, R.color.fn_failed_text)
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
                else -> null
            }

            val recent = reports.asSequence()
                .filter { it.status == filter || filter == null }
                .take(5)
                .toList()

            binding.reportsEmpty.isVisible = recent.isEmpty()
            binding.reportRows.removeAllViews()

            recent.forEach { report ->

                val date = Date(report.timeStamp)
                val clock = DateFormat.getTimeFormat(requireContext()).format(date)

                val row = layoutInflater.inflate(R.layout.item_report, binding.reportRows, false)
                val title = row.findViewById<TextView>(R.id.report_title)
                val time = row.findViewById<TextView>(R.id.report_meta)
                val status = row.findViewById<TextView>(R.id.report_status)
                title.text = report.title
                val (label, background, foreground) = when (report.status) {
                    "SYNCED" -> Triple(R.string.mr_synced, R.color.fn_synced_bg, R.color.fn_synced_text)
                    "PENDING" -> Triple(R.string.mr_pending, R.color.fn_pending_bg, R.color.fn_pending_text)
                    "FAILED" -> Triple(R.string.mr_failed, R.color.fn_failed_bg, R.color.fn_failed_text)
                    else -> Triple(R.string.mr_unknown, R.color.fn_border, R.color.fn_text_secondary)
                }
                time.text = when {
                    report.timeStamp <= 0L -> getString(R.string.mr_time_unknown)
                    DateUtils.isToday(report.timeStamp) -> getString(R.string.mr_today_at,clock)
                    else -> DateFormat.getDateFormat(requireContext()).format(date) + "," + clock
                }
                time.setTextColor(color(R.color.fn_status_bar))
                status.setText(label)
                status.setTextColor(color(foreground))
                status.background = GradientDrawable().apply {
                    setColor(color(background))
                    cornerRadius = resources.getDimension(R.dimen.fn_reports_badge_radius)
                }
                binding.reportRows.addView(row)
            }

            binding.newReportButton.setOnClickListener {
                parentFragmentManager.beginTransaction()
                    .setReorderingAllowed(true)
                    .replace(R.id.fragment_host, NewReportFragment())
                    .addToBackStack("new_report")
                    .commit()
            }
        }

        binding.reportFilters.setOnCheckedStateChangeListener { _, _ ->
            render(latestReports)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            // Keep the existing practice row for this UI checkpoint only.
            if (dao.getReportsOnce().isEmpty()) {
                dao.insert(ReportEntity(title = getString(R.string.mr_seed)))
            }
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                dao.observeReports().collect { reports -> render(reports) }
            }
        }

    }

}
