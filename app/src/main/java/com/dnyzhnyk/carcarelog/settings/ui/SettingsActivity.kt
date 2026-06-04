package com.dnyzhnyk.carcarelog.settings.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.constraintlayout.widget.Group
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.load
import coil.transform.CircleCropTransformation
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.auth.data.repository.AuthRepository
import com.dnyzhnyk.carcarelog.main.ui.MainActivity
import com.dnyzhnyk.carcarelog.main.presentation.MainState
import com.dnyzhnyk.carcarelog.settings.presentation.SettingsViewModel
import com.dnyzhnyk.carcarelog.tasks_templates.ui.TemplatesActivity
import com.dnyzhnyk.carcarelog.utils.image.ImageManager
import com.dnyzhnyk.carcarelog.utils.network.NetworkChecker
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * SettingsActivity manages application-wide configurations, user profile settings, and localization preferences.
 */
class SettingsActivity : AppCompatActivity() {

    lateinit var viewModel: SettingsViewModel
    private lateinit var authRepository: AuthRepository

    private lateinit var etUsername: EditText
    private lateinit var btnEditUsername: ImageButton
    private lateinit var ivProfilePlaceholder: ImageView
    private lateinit var switchTheme: SwitchMaterial
    private lateinit var switchPush: SwitchMaterial
    private lateinit var tvCurrentLanguage: TextView
    private lateinit var tvCurrentCurrency: TextView
    private lateinit var btnLogout: TextView
    private lateinit var groupAuthRequired: Group
    private lateinit var lineUsernameFocus: View
    private lateinit var progressBar: View

    private val PREFS_NAME = "app_settings"
    private val KEY_DARK_MODE = "dark_mode"
    private val KEY_PUSH_ENABLED = "push_enabled"
    private val KEY_CURRENCY = "selected_currency"

    private val languageCodes = arrayOf("ru", "uk", "en")
    private val languageNames = arrayOf("Русский", "Українська", "English")

    private val currencyNames = arrayOf("UAH (₴)", "USD ($)", "EUR (€)")

    private var isEditingUsername = false
    private var isFadedIn = false

    /**
     * Launcher for the system photo picker to update the user avatar
     */
    private val pickMedia = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.uploadAvatar(it) }
    }

    /**
     * Handles the result of the runtime permission request for posting notifications
     */
    private val requestPushPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        if (isGranted) {
            prefs.edit { putBoolean(KEY_PUSH_ENABLED, true) }
            switchPush.isChecked = true
            viewModel.updatePushPreference(true)
            viewModel.syncFcmToken()
        } else {
            prefs.edit { putBoolean(KEY_PUSH_ENABLED, false) }
            switchPush.isChecked = false
            viewModel.updatePushPreference(false)
            Toast.makeText(this, getString(R.string.notifications_are_disabled), Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Checks the network connection every time the activity is resumed to ensure accurate state representation
     */
    override fun onResume() {
        super.onResume()
        if (::viewModel.isInitialized) {
            viewModel.checkConnection()
        }
    }

    /**
     * Initializes the activity, sets up the ViewModel, and configures the UI components
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val rootView = findViewById<View>(android.R.id.content)
        rootView.alpha = 0f
        rootView.postDelayed({ startFadeIn() }, 200)

        authRepository = AuthRepository(this)

        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SettingsViewModel(
                    authRepository,
                    ImageManager(contentResolver),
                    NetworkChecker(applicationContext)
                ) as T
            }
        }
        viewModel = ViewModelProvider(this, factory)[SettingsViewModel::class.java]

        initializeViews()
        setupObservers()
        setupEdgeToEdge()
        setupUI()
        setupListeners(authRepository.isLoggedIn())
    }

    /**
     * Binds UI elements to their respective view references
     */
    private fun initializeViews() {
        ivProfilePlaceholder = findViewById(R.id.ivProfilePlaceholder)
        groupAuthRequired = findViewById(R.id.groupAuthRequired)
        etUsername = findViewById(R.id.etUsername)
        btnEditUsername = findViewById(R.id.btnEditUsername)
        switchTheme = findViewById(R.id.switchTheme)
        switchPush = findViewById(R.id.switchPush)
        lineUsernameFocus = findViewById(R.id.lineUsernameFocus)
        tvCurrentLanguage = findViewById(R.id.tvCurrentLanguage)
        btnLogout = findViewById(R.id.btnLogout)
        progressBar = findViewById(R.id.pbSettingsLoading)
        tvCurrentCurrency = findViewById(R.id.tvCurrentCurrency)
    }

    /**
     * Sets up lifecycle-aware observers for ViewModel state, profile data, and network results
     */
    private fun setupObservers() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    handleState(state)
                }
            }
        }

        viewModel.profileData.observe(this) { profile ->
            profile?.let {
                if (!isEditingUsername) etUsername.setText(it.username)
                it.avatarUrl?.let { url -> loadAvatar(url) } ?: startFadeIn()
            }
        }

        viewModel.isUpdating.observe(this) { updating ->
            progressBar.isVisible = updating
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.actionResult.collect { result ->
                    when (result) {
                        is NetworkResult.Success -> {
                            if (isEditingUsername) toggleUsernameEditMode()
                        }
                        is NetworkResult.Error -> {
                            Toast.makeText(this@SettingsActivity, result.message, Toast.LENGTH_SHORT).show()
                            if (isEditingUsername) {
                                etUsername.setText(viewModel.profileData.value?.username)
                                toggleUsernameEditMode()
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Handles the visibility of network-dependent settings and triggers data loads based on the current [MainState]
     * @param state The current state of network and authentication.
     */
    private fun handleState(state: MainState) {
        val isLoggedIn = authRepository.isLoggedIn()

        when (state) {
            is MainState.Loading -> {
                progressBar.isVisible = true
            }
            is MainState.Online -> {
                progressBar.isVisible = false
                groupAuthRequired.isVisible = isLoggedIn

                if (isLoggedIn && viewModel.profileData.value == null) {
                    viewModel.loadProfile()
                }
            }
            is MainState.Offline -> {
                progressBar.isVisible = false
                groupAuthRequired.isVisible = false
            }
            is MainState.Unauthenticated -> {
                progressBar.isVisible = false
                groupAuthRequired.isVisible = false
            }
        }
    }

    /**
     * Configures click listeners and toggle behaviors for all interactive UI elements
     * @param isLoggedIn Boolean indicating if the user is currently authenticated
     */
    private fun setupListeners(isLoggedIn: Boolean) {
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            finish()
        }

        switchTheme.setOnCheckedChangeListener { button, isChecked ->
            button.isEnabled = false
            findViewById<View>(android.R.id.content).animate()
                .alpha(0f)
                .setDuration(250)
                .withEndAction {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit {
                        putBoolean(KEY_DARK_MODE, isChecked)
                    }
                    AppCompatDelegate.setDefaultNightMode(
                        if (isChecked) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
                    )
                }.start()
        }

        findViewById<View>(R.id.btnLanguage).setOnClickListener {
            showLanguageDialog()
        }

        if (isLoggedIn) {
            ivProfilePlaceholder.setOnClickListener {
                pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            btnEditUsername.setOnClickListener { toggleUsernameEditMode() }

            switchPush.setOnCheckedChangeListener { buttonView, isChecked ->
                if (!buttonView.isPressed) return@setOnCheckedChangeListener

                val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)

                if (isChecked) {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        val hasPermission = androidx.core.content.ContextCompat.checkSelfPermission(
                            this, android.Manifest.permission.POST_NOTIFICATIONS
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

                        if (hasPermission) {
                            prefs.edit { putBoolean(KEY_PUSH_ENABLED, true) }
                            viewModel.updatePushPreference(true)
                            viewModel.syncFcmToken()
                        } else {
                            buttonView.isChecked = false
                            requestPushPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                    } else {
                        prefs.edit { putBoolean(KEY_PUSH_ENABLED, true) }
                        viewModel.updatePushPreference(true)
                        viewModel.syncFcmToken()
                    }
                } else {
                    prefs.edit { putBoolean(KEY_PUSH_ENABLED, false) }
                    viewModel.updatePushPreference(false)
                }
            }

            findViewById<View>(R.id.btnCurrency).setOnClickListener { showCurrencyDialog() }

            findViewById<View>(R.id.btnTemplateSettings).setOnClickListener {
                startActivity(Intent(this, TemplatesActivity::class.java))
            }

            findViewById<View>(R.id.btnShortcuts).setOnClickListener {
                supportFragmentManager.beginTransaction()
                    .setCustomAnimations(
                        android.R.anim.slide_in_left,
                        android.R.anim.slide_out_right,
                        android.R.anim.slide_in_left,
                        android.R.anim.slide_out_right
                    )
                    .add(R.id.settings_fragment_container, ShortcutsFragment())
                    .addToBackStack(null)
                    .commit()
            }
            btnLogout.setOnClickListener { performLogout() }
        }
    }

    /**
     * Loads and caches the user's avatar image using Coil with a circular crop transformation
     * @param url The remote URL of the avatar image
     */
    private fun loadAvatar(url: String) {
        val stableKey = url.substringBefore("?")
        ivProfilePlaceholder.imageTintList = null
        ivProfilePlaceholder.load(url) {
            placeholder(R.drawable.ic_avatar)
            error(R.drawable.ic_avatar)
            transformations(CircleCropTransformation())
            memoryCacheKey(stableKey)
            diskCacheKey(stableKey)
            listener(
                onSuccess = { _, _ -> startFadeIn() },
                onError = { _, _ -> startFadeIn() }
            )
        }
    }

    /**
     * Toggles the username field between display and edit modes, triggering a network update if the name was modified
     */
    private fun toggleUsernameEditMode() {
        if (isEditingUsername) {
            val newName = etUsername.text.toString().trim()
            if (newName.isNotEmpty() && newName != viewModel.profileData.value?.username) {
                viewModel.updateUsername(newName)
                return
            }
        }
        isEditingUsername = !isEditingUsername
        enableEditUi(isEditingUsername)
    }

    /**
     * Updates the UI state of the username input field and manages the soft keyboard visibility
     * @param enable Boolean indicating whether edit mode should be active
     */
    private fun enableEditUi(enable: Boolean) {
        etUsername.apply {
            isFocusable = enable
            isFocusableInTouchMode = enable
            isCursorVisible = enable
            if (enable) {
                requestFocus()
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                    .showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
            } else {
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                    .hideSoftInputFromWindow(windowToken, 0)
            }
        }
        lineUsernameFocus.isVisible = enable
        btnEditUsername.setImageResource(if (enable) R.drawable.ic_confirm else R.drawable.ic_pencil)
    }

    /**
     * Clears the user's local session, revokes access tokens, and navigates back to the root main screen
     */
    private fun performLogout() {
        authRepository.saveAccessToken(null, immediate = true)
        startActivity(Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        authRepository.logout(this)
    }

    /**
     * Displays an alert dialog allowing the user to select the application language
     */
    private fun showLanguageDialog() {
        val currentTag = AppCompatDelegate.getApplicationLocales()[0]?.language ?: Locale.getDefault().language
        val currentIndex = languageCodes.indexOf(currentTag).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle(R.string.choose_language_dialog)
            .setSingleChoiceItems(languageNames, currentIndex) { dialog, which ->
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(languageCodes[which]))
                dialog.dismiss()
            }.show()
    }

    /**
     * Displays an alert dialog for selecting the preferred application currency
     */
    private fun showCurrencyDialog() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val currentSymbol = prefs.getString(KEY_CURRENCY, "UAH (₴)") ?: "UAH (₴)"
        val currentIndex = currencyNames.indexOf(currentSymbol).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.choose_currency_dialog))
            .setSingleChoiceItems(currencyNames, currentIndex) { dialog, which ->
                val selectedSymbol = currencyNames[which]
                prefs.edit { putString(KEY_CURRENCY, selectedSymbol) }
                tvCurrentCurrency.text = selectedSymbol
                dialog.dismiss()
            }.show()
    }

    /**
     * Initializes offline UI components such as theme, language, and currency display
     */
    private fun setupUI() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        switchPush.isChecked = prefs.getBoolean(KEY_PUSH_ENABLED, true)
        switchTheme.isChecked = prefs.getBoolean(KEY_DARK_MODE, false)

        val currentCurrency = prefs.getString(KEY_CURRENCY, "UAH (₴)") ?: "UAH (₴)"
        tvCurrentCurrency.text = currentCurrency

        val tag = AppCompatDelegate.getApplicationLocales()[0]?.language ?: Locale.getDefault().language
        tvCurrentLanguage.text = languageNames[languageCodes.indexOf(tag).coerceAtLeast(0)]
    }

    /**
     * Configures window insets to apply the correct padding for edge-to-edge layout support
     */
    private fun setupEdgeToEdge() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.settingsContainer)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    /**
     * Animates the appearance of the root view to create a smooth fade-in transition
     */
    private fun startFadeIn() {
        if (isFadedIn) return
        isFadedIn = true
        findViewById<View>(android.R.id.content).animate().alpha(1f).setDuration(300).start()
    }

}