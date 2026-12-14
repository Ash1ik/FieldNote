package com.example.fieldnote.feature.report

import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.addCallback
import androidx.annotation.RequiresApi
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.fieldnote.R
import com.example.fieldnote.databinding.FragmentNewReportBinding
import com.example.fieldnote.feature.report.data.local.ReportDatabaseProvide
import com.example.fieldnote.feature.report.data.local.ReportEntity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

class NewReportFragment : Fragment(R.layout.fragment_new_report) {

    companion object {
        private const val ARG_DRAFT_ID = "draft_id"
        private const val KEY_SUBMISSION_ID = "submissionId"
        private const val KEY_LAST_ATTEMPT = "last_save_attempt"
        private const val KEY_DRAFT_LOADED = "draft_loaded"

        fun forDraft(submissionId: String) = NewReportFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_DRAFT_ID, submissionId)
            }
        }

    }

    private lateinit var submissionId: String
    private var lastSaveAttemptAt = -1L
    private var draftLoaded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        submissionId =
            savedInstanceState?.getString(KEY_SUBMISSION_ID) ?: arguments?.getString(ARG_DRAFT_ID)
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


    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val binding = FragmentNewReportBinding.bind(view)
        val dao = ReportDatabaseProvide.reportsDatabase(requireContext()).reportDao()

        val scope = viewLifecycleOwner.lifecycleScope
        val fromDraft = arguments?.getString(ARG_DRAFT_ID) != null
        var ready = !fromDraft || (savedInstanceState != null && draftLoaded)
        var busy = false


        fun setBusy(value: Boolean) {
            busy = value
            binding.backButton.isEnabled = !value
            binding.issueTitleInput.isEnabled = ready && !value
            binding.locationInput.isEnabled = ready && !value
            binding.descriptionInput.isEnabled = ready && !value
            binding.saveReportButton.isEnabled = ready && !value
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

        fun saveAndGoBack() {
            if (busy) return
            if (!ready) {
                back()
                return
            }

            val report = snapshot()
            val blank =
                report.title.isBlank() && report.location.isBlank() && report.description.isBlank()
            if (!fromDraft && blank) {
                back()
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
                    Log.e("NewReport", "Could not save draft", e)
                    setBusy(false)
                    MaterialAlertDialogBuilder(requireContext()).setMessage(R.string.nr_draft_save_failed)
                        .setPositiveButton(R.string.nr_draft_retry) { _, _ -> saveAndGoBack() }
                        .setNegativeButton(R.string.nr_draft_leave) { _, _ -> back() }
                        .setNeutralButton(R.string.nr_draft_stay, null).show()
                }
            }
        }

        binding.backButton.setOnClickListener { saveAndGoBack() }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner) {
            saveAndGoBack()
        }

        // Photo picker
        binding.addPhotoButton.isEnabled = false
        setBusy(false)

        if (!ready) {
            setBusy(true)
            scope.launch {
                try {
                    val draft = dao.getDraft(submissionId)
                    binding.issueTitleInput.setText(draft.title)
                    binding.locationInput.setText(draft.location)
                    binding.descriptionInput.setText(draft.description)
                    draftLoaded = true
                    ready = true
                    setBusy(false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("NewReport", "Could not load draft", e)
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
            if (lastSaveAttemptAt >= 0L && now - lastSaveAttemptAt in 0L..999L) {
                return@setOnClickListener
            }
            lastSaveAttemptAt = now

            setBusy(true)
            scope.launch {
                try {
                    dao.submitReport(report)
                    back()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("NewReport", "Could not submit report", e)
                    setBusy(false)
                    Toast.makeText(requireContext(), R.string.nr_save_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}