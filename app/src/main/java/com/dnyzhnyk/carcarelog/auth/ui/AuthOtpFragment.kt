package com.dnyzhnyk.carcarelog.auth.ui

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.view.animation.AnimationUtils
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.auth.presentation.AuthState
import com.dnyzhnyk.carcarelog.auth.presentation.AuthViewModel
import com.dnyzhnyk.carcarelog.settings.ui.SettingsActivity
import com.google.android.material.button.MaterialButton
import java.util.Locale

/**
 * Fragment for verifying the 6-digit OTP code delivered via email
 */
class AuthOtpFragment : Fragment(R.layout.fragment_auth_otp) {

    private lateinit var viewModel: AuthViewModel
    private lateinit var otpBoxes: Array<EditText>
    private lateinit var tvOtpError: TextView
    private lateinit var tvResendTimer: TextView
    private lateinit var btnResendOtp: MaterialButton
    private lateinit var btnVerify: MaterialButton

    /**
     * Connects to the shared [AuthViewModel] and initializes UI state observation
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel = ViewModelProvider(requireActivity())[AuthViewModel::class.java]

        initializeViews(view)
        setupSubtitle(view)
        setupListeners(view)
        setupOtpInputLogic()
        observeAuthState()
        observeTimer()
    }

    /**
     * Binds layout components and initializes the OTP input field array.
     */
    private fun initializeViews(view: View) {
        tvOtpError = view.findViewById(R.id.tvOtpError)
        tvResendTimer = view.findViewById(R.id.tvResendTimer)
        btnResendOtp = view.findViewById(R.id.btnResendOtp)
        btnVerify = view.findViewById(R.id.btnVerify)

        otpBoxes = arrayOf(
            view.findViewById(R.id.otp1),
            view.findViewById(R.id.otp2),
            view.findViewById(R.id.otp3),
            view.findViewById(R.id.otp4),
            view.findViewById(R.id.otp5),
            view.findViewById(R.id.otp6)
        )
    }

    /**
     * Displays verification instructions formatted with the current user email
     */
    private fun setupSubtitle(view: View) {
        val tvSubtitle = view.findViewById<TextView>(R.id.tvOtpSubtitle)
        val currentEmail = viewModel.userEmail.value ?: ""
        tvSubtitle.text = getString(R.string.enter_the_code_text, currentEmail)
    }

    /**
     * Attaches click listeners for navigation, settings, and verification actions
     */
    private fun setupListeners(view: View) {
        val animationRotate = AnimationUtils.loadAnimation(context, R.anim.rotate_settings)
        val animationClick = AnimationUtils.loadAnimation(context, R.anim.click_button)

        view.findViewById<ImageButton>(R.id.btnReturn).setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        view.findViewById<TextView>(R.id.btnChangeMethod).setOnClickListener {
            viewModel.setUserEmail("")
            parentFragmentManager.popBackStack()
        }

        view.findViewById<ImageButton>(R.id.btnSettings).setOnClickListener { btn ->
            btn.startAnimation(animationRotate)
            startActivity(Intent(context, SettingsActivity::class.java))
        }

        btnVerify.setOnClickListener {
            it.startAnimation(animationClick)
            handleVerification()
        }

        btnResendOtp.setOnClickListener {
            it.startAnimation(animationClick)
            handleResend()
        }

        view.findViewById<View>(R.id.llOtpContainer).setOnClickListener {
            focusCorrectCell()
        }
    }

    /**
     * Validates the input length and initiates the verification process via [AuthViewModel]
     */
    private fun handleVerification() {
        val code = getOtpFromCells()
        val email = viewModel.userEmail.value ?: ""

        if (code.length == 6) {
            viewModel.verifyOtp(email, code)
        } else {
            showError(getString(R.string.please_enter_all_6_digits))
        }
    }

    /**
     * Concatenates text from all OTP cells into a single verification string
     */
    private fun getOtpFromCells(): String {
        return otpBoxes.joinToString("") {
            it.text.toString()
        }
    }

    /**
     * Triggers a new OTP delivery request for the current email
     */
    private fun handleResend() {
        val email = viewModel.userEmail.value ?: ""
        viewModel.requestOtp(email)
    }

    /**
     * Configures input monitoring and focus transitions for the OTP fields
     */
    private fun setupOtpInputLogic() {
        otpBoxes.forEachIndexed { index, editText ->
            editText.isCursorVisible = false
            editText.setOnClickListener { focusCorrectCell() }
            editText.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) focusCorrectCell() }

            editText.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    if (tvOtpError.isVisible) tvOtpError.text = ""

                    if (s?.isNotEmpty() == true && index < otpBoxes.size - 1) {
                        otpBoxes[index + 1].requestFocus()
                    }
                }
            })

            handleBackspace(editText, index)
        }
    }

    /**
     * Manages backward focus transitions when the delete key is pressed
     */
    private fun handleBackspace(editText: EditText, index: Int) {
        editText.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_DEL && event.action == KeyEvent.ACTION_DOWN) {
                if (editText.text.isEmpty() && index > 0) {
                    val prevBox = otpBoxes[index - 1]
                    prevBox.setText("")
                    prevBox.post {
                        prevBox.requestFocus()
                        prevBox.setSelection(prevBox.text.length)
                    }
                    return@setOnKeyListener true
                }
            }
            false
        }
    }

    /**
     * Automatically focuses the appropriate OTP cell and displays the soft keyboard
     */
    private fun focusCorrectCell() {
        val firstEmptyIndex = otpBoxes.indexOfFirst { it.text.isEmpty() }
        val targetCell = if (firstEmptyIndex != -1) otpBoxes[firstEmptyIndex] else otpBoxes.last()

        targetCell.requestFocus()

        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        targetCell.post {
            imm.showSoftInput(targetCell, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    /**
     * Monitors [AuthState] to display errors or clear validation UI during loading
     */
    private fun observeAuthState() {
        viewModel.authState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is AuthState.Error -> showError(state.error)
                is AuthState.Loading -> tvOtpError.visibility = View.GONE
                else -> {}
            }
        }
    }

    /**
     * Synchronizes the resend timer UI and button interactivity with ViewModel state
     */
    private fun observeTimer() {
        viewModel.resendTimerSeconds.observe(viewLifecycleOwner) { seconds ->
            tvResendTimer.text = if (seconds > 0) {
                "00:%02d".format(Locale.getDefault(), seconds)
            } else {
                "00:00"
            }
        }

        viewModel.isResendAllowed.observe(viewLifecycleOwner) { allowed ->
            if (allowed) {
                updateResendButtonToActive()
            } else {
                updateResendButtonToDisabled()
            }
        }
    }

    /**
     * Styles the Resend button for an enabled, interactive state
     */
    private fun updateResendButtonToActive() {
        val bgColor = getColorFromAttr(R.attr.secondaryColor)
        val textColor = getColorFromAttr(R.attr.contrastTextColor)

        btnResendOtp.apply {
            isEnabled = true
            alpha = 1.0f
            strokeWidth = 0
            backgroundTintList = ColorStateList.valueOf(bgColor)
            setTextColor(textColor)
        }
    }

    /**
     * Styles the Resend button for a disabled state during the cooldown period
     */
    private fun updateResendButtonToDisabled() {
        val secondaryColor = getColorFromAttr(R.attr.secondaryColor)
        btnResendOtp.apply {
            isEnabled = false
            alpha = 0.6f
            strokeWidth = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 2F, resources.displayMetrics).toInt()
            backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
            strokeColor = ColorStateList.valueOf(secondaryColor)
            setTextColor(secondaryColor)
        }
    }

    /**
     * Renders a validation or server error message
     */
    private fun showError(message: String) {
        tvOtpError.text = message
        tvOtpError.isVisible = true
    }

    /**
     * Resolves a color value from the current theme attributes
     */
    private fun getColorFromAttr(attr: Int): Int {
        val typedValue = TypedValue()
        requireContext().theme.resolveAttribute(attr, typedValue, true)
        return typedValue.data
    }

}