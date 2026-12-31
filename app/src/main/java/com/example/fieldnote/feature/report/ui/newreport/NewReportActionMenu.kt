package com.example.fieldnote.feature.report.ui.newreport

import android.R.attr.elevation
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupWindow
import androidx.core.content.ContextCompat
import com.example.fieldnote.R
import com.example.fieldnote.databinding.PopupNewReportActionsBinding

internal class NewReportActionsMenu {
    private var popup: PopupWindow? = null

    // This class only shows the menu. The Fragment decides what each action does.
    fun show(
        anchor: View,
        fromDraft: Boolean,
        onClear: () -> Unit,
        onDelete: () -> Unit
    ) {
        dismiss()
        val context = anchor.context
        val resources = anchor.resources
        val binding = PopupNewReportActionsBinding.inflate(LayoutInflater.from(context))

        binding.popupDeleteDraft.visibility = if (fromDraft) View.VISIBLE else View.GONE

        val window = PopupWindow(
            binding.root, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true
        ).apply {
            setBackgroundDrawable(GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, R.color.fn_surface))
                cornerRadius = resources.getDimension(R.dimen.fn_nr_popup_radius)
            })
            elevation = resources.getDimension(R.dimen.fn_nr_popup_elevation)
            isOutsideTouchable = true
        }

        binding.popupClearForm.setOnClickListener {
            dismiss()
            onClear()
        }
        binding.popupDeleteDraft.setOnClickListener {
            dismiss()
            onDelete()
        }
        window.setOnDismissListener {
            if (popup === window) popup = null
        }

        popup = window
        val offset = resources.getDimensionPixelSize(R.dimen.fn_nr_popup_offset)
        window.showAsDropDown(anchor, -164, offset, Gravity.NO_GRAVITY)
    }

    // Also called when the Fragment's view goes away.
    fun dismiss() {
        popup?.dismiss()
        popup = null
    }
}
