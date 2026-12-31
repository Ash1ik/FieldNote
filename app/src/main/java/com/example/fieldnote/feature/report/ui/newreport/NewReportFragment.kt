package com.example.fieldnote.feature.report.ui.newreport

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.fieldnote.R
import com.example.fieldnote.databinding.FragmentNewReportBinding
import com.example.fieldnote.feature.report.data.local.ReportDatabaseProvide
import com.example.fieldnote.feature.report.data.local.ReportEntity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.max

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

    private val photoPaths = mutableListOf<String>()
    private var tempCameraUri: Uri? = null

    private val galleryLauncher = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            val allowedCount = 3 - photoPaths.size
            if (allowedCount <= 0) {
                Toast.makeText(requireContext(), R.string.nr_max_photos_error, Toast.LENGTH_SHORT).show()
                return@registerForActivityResult
            }
            val urisToProcess = uris.take(allowedCount)
            if (uris.size > allowedCount) {
                Toast.makeText(requireContext(), R.string.nr_max_photos_error, Toast.LENGTH_SHORT).show()
            }
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val compressedPaths = withContext(Dispatchers.IO) {
                        urisToProcess.mapNotNull { uri ->
                            try {
                                val bytes = compressImage(requireContext(), uri)
                                val outFile = File(requireContext().cacheDir, "report_photo_${System.currentTimeMillis()}_${UUID.randomUUID()}.jpg")
                                outFile.writeBytes(bytes)
                                outFile.absolutePath
                            } catch (_: Exception) {
                                null
                            }
                        }
                    }
                    if (compressedPaths.isNotEmpty()) {
                        photoPaths.addAll(compressedPaths)
                        renderThumbnails()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error processing images", e)
                    Toast.makeText(requireContext(), R.string.nr_photo_compression_error, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private val cameraLauncher = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) {
            tempCameraUri?.let { uri ->
                handleSelectedImageUri(uri)
            }
        }
    }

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

    private fun handleSelectedImageUri(uri: Uri) {
        if (photoPaths.size >= 3) {
            Toast.makeText(requireContext(), R.string.nr_max_photos_error, Toast.LENGTH_SHORT).show()
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val compressedBytes = withContext(Dispatchers.IO) {
                    compressImage(requireContext(), uri)
                }
                val outFile = File(requireContext().cacheDir, "report_photo_${System.currentTimeMillis()}.jpg")
                withContext(Dispatchers.IO) {
                    outFile.writeBytes(compressedBytes)
                }
                photoPaths.add(outFile.absolutePath)
                renderThumbnails()
            } catch (e: Exception) {
                Log.e(TAG, "Error processing image", e)
                Toast.makeText(requireContext(), R.string.nr_photo_compression_error, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private suspend fun compressImage(context: android.content.Context, uri: Uri, maxSide: Int = 1280): ByteArray =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val scale = maxSide.toFloat() / max(info.size.width, info.size.height)
                    if (scale < 1f) {
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt(),
                            (info.size.height * scale).toInt()
                        )
                    }
                }
                ByteArrayOutputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                    bitmap.recycle()
                    out.toByteArray()
                }
            } else {
                val inputStream = context.contentResolver.openInputStream(uri)
                val options = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                BitmapFactory.decodeStream(inputStream, null, options)
                inputStream?.close()

                val width = options.outWidth
                val height = options.outHeight
                var inSampleSize = 1
                if (width > maxSide || height > maxSide) {
                    val halfWidth = width / 2
                    val halfHeight = height / 2
                    while ((halfWidth / inSampleSize) >= maxSide && (halfHeight / inSampleSize) >= maxSide) {
                        inSampleSize *= 2
                    }
                }

                val decodeOptions = BitmapFactory.Options().apply {
                    this.inSampleSize = inSampleSize
                }
                val input2 = context.contentResolver.openInputStream(uri)
                val bitmap = BitmapFactory.decodeStream(input2, null, decodeOptions)
                input2?.close()

                val finalBitmap = if (bitmap != null && (bitmap.width > maxSide || bitmap.height > maxSide)) {
                    val scale = maxSide.toFloat() / max(bitmap.width, bitmap.height)
                    Bitmap.createScaledBitmap(
                        bitmap,
                        (bitmap.width * scale).toInt(),
                        (bitmap.height * scale).toInt(),
                        true
                    ).also { if (it !== bitmap) bitmap.recycle() }
                } else {
                    bitmap
                }

                ByteArrayOutputStream().use { out ->
                    finalBitmap?.compress(Bitmap.CompressFormat.JPEG, 80, out)
                    finalBitmap?.recycle()
                    out.toByteArray()
                }
            }
        }

    private fun renderThumbnails() {
        val view = view ?: return
        val binding = FragmentNewReportBinding.bind(view)
        binding.photoContainer.removeAllViews()
        binding.photoContainer.isVisible = photoPaths.isNotEmpty()

        val context = requireContext()
        val dp8 = resources.getDimensionPixelSize(R.dimen.fn_reports_space_8)
        val size = resources.getDimensionPixelSize(R.dimen.fn_nr_field_min_height) * 2

        photoPaths.forEach { path ->
            val thumbnailLayout = FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginEnd = dp8
                }
            }

            val imageView = ImageView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
                try {
                    val bitmap = BitmapFactory.decodeFile(path)
                    setImageBitmap(bitmap)
                } catch (_: Exception) {
                    setImageResource(R.drawable.ic_clear)
                }
            }

            val removeButton = ImageButton(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.END
                }
                setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
                background = ContextCompat.getDrawable(context, android.R.drawable.screen_background_dark_transparent)
                setOnClickListener {
                    photoPaths.remove(path)
                    try {
                        File(path).delete()
                    } catch (_: Exception) {}
                    renderThumbnails()
                }
            }

            thumbnailLayout.addView(imageView)
            thumbnailLayout.addView(removeButton)
            binding.photoContainer.addView(thumbnailLayout)
        }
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
            binding.addPhotoButton.isEnabled = editable
        }

        fun back() {
            parentFragmentManager.popBackStack()
        }

        fun snapshot() = ReportEntity(
            title = binding.issueTitleInput.text?.toString().orEmpty(),
            location = binding.locationInput.text?.toString().orEmpty(),
            description = binding.descriptionInput.text?.toString().orEmpty(),
            submissionId = submissionId,
            timeStamp = System.currentTimeMillis(),
            photoPaths = photoPaths.joinToString(",")
        )

        fun clearForm() {
            binding.issueTitleInput.text?.clear()
            binding.locationInput.text?.clear()
            binding.descriptionInput.text?.clear()
            binding.issueTitleLayout.error = null
            binding.locationLayout.error = null
            binding.descriptionLayout.error = null
            photoPaths.clear()
            renderThumbnails()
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
                    report.description.isBlank() &&
                    report.photoPaths.isBlank()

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

        binding.addPhotoButton.setOnClickListener {
            if (photoPaths.size >= 3) {
                Toast.makeText(requireContext(), R.string.nr_max_photos_error, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val options = arrayOf(
                getString(R.string.nr_camera),
                getString(R.string.nr_gallery)
            )
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.nr_photo_source_title)
                .setItems(options) { _, which ->
                    when (which) {
                        0 -> {
                            val photoFile = File(requireContext().cacheDir, "camera_${System.currentTimeMillis()}.jpg")
                            tempCameraUri = FileProvider.getUriForFile(
                                requireContext(),
                                "${requireContext().packageName}.fileprovider",
                                photoFile
                            )
                            tempCameraUri?.let { cameraLauncher.launch(it) }
                        }
                        1 -> {
                            galleryLauncher.launch("image/*")
                        }
                    }
                }
                .show()
        }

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
                    if (draft.photoPaths.isNotBlank()) {
                        photoPaths.clear()
                        photoPaths.addAll(draft.photoPaths.split(",").filter { it.isNotBlank() })
                        renderThumbnails()
                    }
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
