package com.example.fieldnote.feature.report

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import com.example.fieldnote.R
import com.example.fieldnote.databinding.FragmentNewReportBinding

class NewReportFragment : Fragment(R.layout.fragment_new_report) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val binding =  FragmentNewReportBinding.bind(view)

        binding.backButton.setOnClickListener {
            parentFragmentManager.popBackStack()
        }
    }
}