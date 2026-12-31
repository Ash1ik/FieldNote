package com.example.fieldnote.feature.report.ui.newreport

import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.addCallback
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.fieldnote.R
import com.example.fieldnote.databinding.FragmentNewReportBinding
import com.example.fieldnote.feature.report.data.local.ReportDatabaseProvide
import com.example.fieldnote.feature.report.data.local.ReportEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

class NewReportFragment : Fragment(R.layout.fragment_new_report) {

    companion object {
        private const val TAG = "NewReport"
        private const val ARG_DRAFT_ID = "draft_id"
        private const val KEY_SUBMISSION_ID = "submissionId"
        private const val KEY_LAST_ATTEMPT = "last_save_attempt"
        private const val KEY_DRAFT_LOADED = "draft_loaded"
        private const val SAVE_INTERVAL_MS = 1_000L

        fun forDraft(submissionId: String) = NewReportFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_DRAFT_ID, submissionId)
            }
        }
    }

    private val actionsMenu = NewReportActionsMenu()
    private lateinit var submissionId: String
    private var lastSaveAttemptAt = -1L
    private var draftLoaded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep the same ID when rotating, reopening, or retrying a submission.
        submissionId = savedInstanceState?.getString(KEY_SUBMISSION_ID)
            ?: arguments?.getString(ARG_DRAFT_ID)
                    ?: UUID.randomUUID().toString()

        lastSaveAttemptAt = savedInstanceState?.getLong(KEY_LAST_ATTEMPT, -1L) ?: -1L
        draftLoaded = savedInstanceState?.getBoolean(KEY_DRAFT_LOADED) ?: false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SUBMISSION_ID, submissionId)
        outState.putLong(KEY_LAST_ATTEMPT, lastSaveAttemptAt)
        outState.putBoolean(KEY_DRAFT_LOADED, draftLoaded)
    }

    override fun onDestroyView() {
        actionsMenu.dismiss()
        super.onDestroyView()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val binding = FragmentNewReportBinding.bind(view)
        val dialogs = NewReportDialogs(requireContext())
        val dao = ReportDatabaseProvide.reportsDatabase(requireContext()).reportDao()
        val scope = viewLifecycleOwner.lifecycleScope

        val fromDraft = arguments?.getString(ARG_DRAFT_ID) != null
        var ready = !fromDraft || (savedInstanceState != null && draftLoaded)
        var busy = false

        fun setBusy(value: Boolean) {
            busy = value
            val editable = ready && !value
            binding.backButton.isEnabled = !value
            binding.issueTitleInput.isEnabled = editable
            binding.locationInput.isEnabled = editable
            binding.descriptionInput.isEnabled = editable
            binding.saveReportButton.isEnabled = editable
            binding.reportActionsButton.isEnabled = editable
        }

        fun back() {
            parentFragmentManager.popBackStack()
        }

        fun snapshot() = ReportEntity(
            title = binding.issueTitleInput.text?.toString().orEmpty(),
            location = binding.locationInput.text?.toString().orEmpty(),
            description = binding.descriptionInput.text?.toString().orEmpty(),
            submissionId = submissionId,
            timeStamp = System.currentTimeMillis()
        )

        fun clearForm() {
            binding.issueTitleInput.text?.clear()
            binding.locationInput.text?.clear()
            binding.descriptionInput.text?.clear()
            binding.issueTitleLayout.error = null
            binding.locationLayout.error = null
            binding.descriptionLayout.error = null
        }

        fun deleteDraftAndExit() {
            if (!fromDraft || busy) return
            setBusy(true)

            scope.launch {
                try {
                    dao.deleteDraft(submissionId)
                    back()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Could not delete draft", e)
                    setBusy(false)
                    Toast.makeText(
                        requireContext(),
                        R.string.nr_delete_draft_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        fun saveAndGoBack() {
            if (busy) return
            if (!ready) {
                back()
                return
            }

            val raw = snapshot()
            val report = raw.copy(title = raw.title.trim())
            val blank = report.title.isBlank() &&
                    report.location.isBlank() &&
                    report.description.isBlank()

            // An empty new form needs no draft. Removing an existing one needs confirmation.
            if (blank) {
                if (fromDraft) {
                    dialogs.confirmRemove(R.string.nr_remove_empty_draft_message) {
                        deleteDraftAndExit()
                    }
                } else {
                    back()
                }
                return
            }

            if (report.title.isBlank()) {
                binding.issueTitleLayout.error = getString(R.string.nr_title_required)
                dialogs.titleRequired(
                    onAddTitle = { binding.issueTitleInput.requestFocus() },
                    onLeave = { back() }
                )
                return
            }

            setBusy(true)
            scope.launch {
                try {
                    dao.saveDraft(report)
                    back()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Could not save draft", e)
                    setBusy(false)
                    dialogs.saveFailed(
                        onRetry = { saveAndGoBack() },
                        onLeave = { back() }
                    )
                }
            }
        }

        // Toolbar Back and Android Back follow the same draft rules.
        binding.backButton.setOnClickListener { saveAndGoBack() }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner) {
            saveAndGoBack()
        }

        binding.reportActionsButton.setOnClickListener { anchor ->
            if (!ready || busy) return@setOnClickListener

            actionsMenu.show(
                anchor = anchor,
                fromDraft = fromDraft,
                onClear = { clearForm() },
                onDelete = {
                    dialogs.confirmRemove(R.string.nr_delete_draft_confirm) {
                        deleteDraftAndExit()
                    }
                }
            )
        }

        binding.addPhotoButton.isEnabled = false
        setBusy(false)

        // Fetch an existing draft only when its form state has not already been restored.
        if (!ready) {
            setBusy(true)
            scope.launch {
                try {
                    val draft = requireNotNull(dao.getDraft(submissionId)) {
                        "Draft not found"
                    }
                    binding.issueTitleInput.setText(draft.title)
                    binding.locationInput.setText(draft.location)
                    binding.descriptionInput.setText(draft.description)
                    draftLoaded = true
                    ready = true
                    setBusy(false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Could not load draft", e)
                    setBusy(false)
                    Toast.makeText(
                        requireContext(),
                        R.string.nr_draft_load_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        binding.saveReportButton.setOnClickListener {
            if (!ready || busy) return@setOnClickListener

            val raw = snapshot()
            val report = raw.copy(
                title = raw.title.trim(),
                location = raw.location.trim(),
                description = raw.description.trim()
            )

            binding.issueTitleLayout.error =
                if (report.title.isBlank()) getString(R.string.nr_title_required) else null
            binding.locationLayout.error =
                if (report.location.isBlank()) getString(R.string.nr_location_required) else null
            binding.descriptionLayout.error =
                if (report.description.isBlank()) getString(R.string.nr_description_required) else null

            if (report.title.isBlank() || report.location.isBlank() ||
                report.description.isBlank()
            ) return@setOnClickListener

            val now = SystemClock.elapsedRealtime()
            val sinceLastAttempt = now - lastSaveAttemptAt
            if (lastSaveAttemptAt >= 0L && sinceLastAttempt in 0L until SAVE_INTERVAL_MS) {
                return@setOnClickListener
            }
            lastSaveAttemptAt = now

            // An existing draft becomes Pending without creating a second row.
            setBusy(true)
            scope.launch {
                try {
                    dao.submitReport(report)
                    back()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Could not submit report", e)
                    setBusy(false)
                    Toast.makeText(
                        requireContext(),
                        R.string.nr_save_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }
}
