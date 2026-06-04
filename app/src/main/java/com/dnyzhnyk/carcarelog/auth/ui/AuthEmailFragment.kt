package com.dnyzhnyk.carcarelog.auth.ui

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.auth.presentation.AuthViewModel
import com.dnyzhnyk.carcarelog.settings.ui.SettingsActivity

/**
 * Fragment handling the initial stage of authentication
 * Manages email validation, social login triggers, and navigation to the settings screen
 */
class AuthEmailFragment : Fragment(R.layout.fragment_auth_email) {

    /**
     * Shared ViewModel to coordinate authentication states between fragments and the activity
     */
    private lateinit var viewModel: AuthViewModel

    /**
     * Connects to the shared [AuthViewModel] and initializes UI logic
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewModel = ViewModelProvider(requireActivity())[AuthViewModel::class.java]

        setupObservers(view)
        setupListeners(view)
    }

    /**
     * Subscribes to ViewModel state to keep the email input synchronized
     */
    private fun setupObservers(view: View) {
        val etEmail = view.findViewById<EditText>(R.id.etEmail)

        viewModel.userEmail.observe(viewLifecycleOwner) { email ->
            if (etEmail.text.toString() != email) {
                etEmail.setText(email)
            }
        }
    }

    /**
     * Configures click listeners for social login providers
     */
    private fun setupSocialLoginButtons(view: View) {
        val socialButtons = mapOf(
            R.id.btnGoogle to "google-oauth2",
            R.id.btnX to "twitter",
            R.id.btnTelegram to "telegram"
        )

        val animationClick = AnimationUtils.loadAnimation(requireContext(), R.anim.click_button)

        socialButtons.forEach { (id, provider) ->
            view.findViewById<Button>(id).setOnClickListener { btn ->
                btn.startAnimation(animationClick)
                viewModel.performSocialLogin(requireActivity(), provider)
            }
        }
    }

    /**
     * Attaches interaction listeners for primary actions and text input monitoring
     */
    private fun setupListeners(view: View) {
        val etEmail = view.findViewById<EditText>(R.id.etEmail)
        val tvError = view.findViewById<TextView>(R.id.tvError)

        val animationRotate = AnimationUtils.loadAnimation(requireContext(), R.anim.rotate_settings)
        val animationClick = AnimationUtils.loadAnimation(requireContext(), R.anim.click_button)

        view.findViewById<Button>(R.id.btnLogin).setOnClickListener { btn ->
            btn.startAnimation(animationClick)
            handleLogin(etEmail.text.toString().trim(), tvError)
        }

        view.findViewById<ImageButton>(R.id.btnSettings).setOnClickListener { btn ->
            btn.startAnimation(animationRotate)
            startActivity(Intent(requireContext(), SettingsActivity::class.java))
        }

        etEmail.addTextChangedListener {
            if (tvError.isVisible) tvError.text = ""
        }

        setupSocialLoginButtons(view)
    }

    /**
     * Validates the email format and initiates the OTP request via [AuthViewModel].
     * @param email The trimmed email string from the input
     * @param tvError TextView to display validation feedback
     */
    private fun handleLogin(email: String, tvError: TextView) {
        if (isValidEmail(email)) {
            tvError.text = ""
            viewModel.requestOtp(email)
        } else {
            tvError.text = getString(R.string.invalid_email_error)
        }
    }

    /**
     * Determines if a string matches the standard email pattern
     * @return True if valid, false otherwise
     */
    private fun isValidEmail(email: String): Boolean {
        return Patterns.EMAIL_ADDRESS.matcher(email).matches()
    }

}