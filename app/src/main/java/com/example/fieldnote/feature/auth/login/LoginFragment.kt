package com.example.fieldnote.feature.auth.login

import android.os.Bundle
import android.view.View
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.example.fieldnote.R
import com.example.fieldnote.databinding.FragmentLoginBinding

class LoginFragment: Fragment(R.layout.fragment_login) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val binding = FragmentLoginBinding.bind(view)
        val viewModel = ViewModelProvider(this)[LoginViewModel::class.java]

        binding.signInButton.setOnClickListener {
            viewModel.signIn(
                rawEmail = binding.emailInput.text?.toString().orEmpty(),
                password = binding.passwordInput.text?.toString().orEmpty()
            )
        }

        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            binding.emailLayout.error = state.emailError?.let { getString(it) }
            binding.passwordLayout.error = state.passwordError?.let { getString(it) }

            binding.emailInput.isEnabled = !state.isLoading
            binding.passwordInput.isEnabled = !state.isLoading

            binding.signInButton.isEnabled = !state.isLoading
            binding.signInButton.isClickable = !state.isLoading

            binding.signInButton.text =
                if (state.isLoading) "" else getString(R.string.action_sign_in)
            binding.signInButton.contentDescription =
                if (state.isLoading) getString(R.string.login_loading) else null
            binding.signInProgress.visibility =
                if (state.isLoading) View.VISIBLE else View.GONE

            val statusColor = if (state.isSignedIn) {
                R.color.fn_success_text
            } else {
                R.color.fn_failed_text
            }
            binding.loginStatus.text = state.message?.let { getString(it) }.orEmpty()
            binding.loginStatus.setTextColor(
                ContextCompat.getColor(requireContext(), statusColor)
            )
            binding.loginStatus.visibility =
                if (state.message == null) View.GONE else View.VISIBLE

        }

    }

}