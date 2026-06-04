package com.dnyzhnyk.carcarelog.auth.ui

import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.auth0.android.provider.WebAuthProvider
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.auth.data.repository.AuthRepository
import com.dnyzhnyk.carcarelog.auth.presentation.AuthState
import com.dnyzhnyk.carcarelog.auth.presentation.AuthViewModel
import com.dnyzhnyk.carcarelog.main.ui.MainActivity

/**
 * Host activity for the authentication flow.
 * Serves as the primary entry point for user login and registration
 */
class AuthActivity : AppCompatActivity() {

    private lateinit var viewModel: AuthViewModel

    /**
     * Initializes the activity, sets up the UI, and starts observing the authentication state
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_auth)

        setupEdgeToEdge()
        initViewModel()
        observeViewModel()

        if (savedInstanceState == null) {
            showEmailFragment()
        }
    }

    /**
     * Processes incoming intents for Auth0 web-based session resumption
     * @param intent The new intent that was started for the activity
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (WebAuthProvider.resume(intent)) return
    }

    /**
     * Configures the fragment container to handle system window insets
     */
    private fun setupEdgeToEdge() {
        val container = findViewById<FrameLayout>(R.id.auth_fragment_container)
        ViewCompat.setOnApplyWindowInsetsListener(container) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    /**
     * Instantiates [AuthViewModel] using a custom [ViewModelProvider.Factory]
     */
    private fun initViewModel() {
        val repository = AuthRepository(this)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AuthViewModel(repository) as T
        }
        viewModel = ViewModelProvider(this, factory)[AuthViewModel::class.java]
    }

    /**
     * Subscribes to [AuthState] changes to drive fragment transitions and navigation
     */
    private fun observeViewModel() {
        viewModel.authState.observe(this) { state ->
            when (state) {
                is AuthState.Authenticated -> navigateToMain()
                is AuthState.Success -> {
                    if (state.message.contains("sent", ignoreCase = true)) {
                        showOtpFragment()
                    }
                }
                else -> Unit
            }
        }
    }

    /**
     * Displays the initial [AuthEmailFragment] within the container
     */
    private fun showEmailFragment() {
        supportFragmentManager.beginTransaction()
            .replace(R.id.auth_fragment_container, AuthEmailFragment())
            .commit()
    }

    /**
     * Transitions the UI to [AuthOtpFragment] to allow the user to enter verification code
     */
    private fun showOtpFragment() {
        val current = supportFragmentManager.findFragmentById(R.id.auth_fragment_container)
        if (current is AuthOtpFragment) return

        supportFragmentManager.beginTransaction()
            .setCustomAnimations(
                R.anim.slide_in_right, R.anim.slide_out_left,
                R.anim.slide_in_left, R.anim.slide_out_right
            )
            .replace(R.id.auth_fragment_container, AuthOtpFragment())
            .addToBackStack(null)
            .commit()
    }

    /**
     * Terminates the authentication flow and redirects to the [MainActivity]
     */
    private fun navigateToMain() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }

}