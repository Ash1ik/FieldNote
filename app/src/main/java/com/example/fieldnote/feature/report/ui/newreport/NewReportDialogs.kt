package com.example.fieldnote.feature.report.ui.newreport

import android.content.Context
import android.content.DialogInterface
import android.graphics.drawable.GradientDrawable
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.example.fieldnote.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder

internal class NewReportDialogs(private val context: Context) {

    // Both delete entry points share the same look and button behavior.
    fun confirmRemove(@StringRes message: Int, onRemove: () -> Unit) {
        val dialog = builder()
            .setTitle(R.string.nr_remove_draft_title)
            .setMessage(message)
            .setNegativeButton(R.string.nr_draft_stay, null)
            .setPositiveButton(R.string.nr_remove_draft) { _, _ -> onRemove() }
            .create()

        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                .setTextColor(ContextCompat.getColor(context, R.color.fn_failed_text))
        }
        dialog.show()
    }

    fun titleRequired(onAddTitle: () -> Unit, onLeave: () -> Unit) {
        builder()
            .setMessage(R.string.nr_draft_title_needed)
            .setPositiveButton(R.string.nr_draft_add_title) { _, _ -> onAddTitle() }
            .setNegativeButton(R.string.nr_draft_leave) { _, _ -> onLeave() }
            .show()
    }

    fun saveFailed(onRetry: () -> Unit, onLeave: () -> Unit) {
        builder()
            .setMessage(R.string.nr_draft_save_failed)
            .setPositiveButton(R.string.nr_draft_retry) { _, _ -> onRetry() }
            .setNegativeButton(R.string.nr_draft_leave) { _, _ -> onLeave() }
            .setNeutralButton(R.string.nr_draft_stay, null)
            .show()
    }

    private fun builder() = MaterialAlertDialogBuilder(context)
        .setBackground(GradientDrawable().apply {
            setColor(ContextCompat.getColor(context, R.color.fn_surface))
            cornerRadius = context.resources.getDimension(R.dimen.fn_nr_dialog_radius)
        })
}
