package com.dnyzhnyk.carcarelog.main.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.dnyzhnyk.carcarelog.BuildConfig
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.auth.data.repository.AuthRepository
import com.dnyzhnyk.carcarelog.auth.ui.AuthActivity
import com.dnyzhnyk.carcarelog.settings.ui.SettingsActivity
import com.dnyzhnyk.carcarelog.utils.network.NetworkChecker
import com.dnyzhnyk.carcarelog.main.presentation.MainEvent
import com.dnyzhnyk.carcarelog.main.presentation.MainState
import com.dnyzhnyk.carcarelog.main.presentation.MainViewModel
import com.dnyzhnyk.carcarelog.tasks_analytics.ui.AnalyticsFragment
import com.dnyzhnyk.carcarelog.vehicles_garage.data.network.VehicleApi
import com.dnyzhnyk.carcarelog.vehicles_garage.data.repository.VehicleRepository
import com.dnyzhnyk.carcarelog.vehicles_garage.ui.GarageFragment
import com.dnyzhnyk.carcarelog.vehicles_garage.ui.UpdateOdometerBottomSheet
import com.dnyzhnyk.carcarelog.vehicles_tasks.ui.AddEditTaskFragment
import com.dnyzhnyk.carcarelog.vehicles_tasks.ui.AllTasksFragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Manages the bottom navigation, handles global network and authentication states,
 * and routes intent shortcuts to the appropriate fragments
 */
class MainActivity : AppCompatActivity() {

    private lateinit var viewModel: MainViewModel
    private lateinit var pbGlobalLoading: View
    private lateinit var fragmentContainer: FrameLayout
    private lateinit var bottomNavigationView: BottomNavigationView

    /**
     * Launcher for requesting the POST_NOTIFICATIONS permission at runtime
     * Delegates the result handling back to the ViewModel
     */
    private val requestPushPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        viewModel.onPushPermissionResult(isGranted)
    }

    /**
     * Initializes the layout, UI components, ViewModel, and bottom navigation
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.main_fragment_container, GarageFragment())
                .commit()
        }

        initializeViews()
        setupEdgeToEdge()
        initViewModel()
        setupBottomNavigation()

        viewModel.checkConnection()

        observeState()
        observeEvents()
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.checkConnection()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun initializeViews() {
        pbGlobalLoading = findViewById(R.id.pbGlobalLoading)
        fragmentContainer = findViewById(R.id.main_fragment_container)
        bottomNavigationView = findViewById(R.id.bottomNavigation)
    }

    /**
     * Initializes the MainViewModel using a custom factory to inject dependencies.
     * Note: Creating heavy network dependencies manually here is a placeholder
     * until a proper DI framework (like Hilt or Koin) is implemented.
     */
    private fun initViewModel() {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val context = applicationContext
                val authRepository = AuthRepository(context)

                val okHttpClient = OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        val token = authRepository.getAccessToken()
                        val requestBuilder = chain.request().newBuilder()
                        if (!token.isNullOrEmpty()) {
                            requestBuilder.header("Authorization", "Bearer $token")
                        }
                        chain.proceed(requestBuilder.build())
                    }
                    .build()

                val retrofit = Retrofit.Builder()
                    .baseUrl(BuildConfig.BASE_URL)
                    .client(okHttpClient)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()

                val vehicleRepository = VehicleRepository(retrofit.create(VehicleApi::class.java))
                val sharedPrefs = context.getSharedPreferences("app_settings", MODE_PRIVATE)

                return MainViewModel(
                    networkChecker = NetworkChecker(context),
                    authRepository = authRepository,
                    vehicleRepository = vehicleRepository,
                    sharedPreferences = sharedPrefs
                ) as T
            }
        }
        viewModel = ViewModelProvider(this, factory)[MainViewModel::class.java]
    }

    private fun setupEdgeToEdge() {
        val rootView = findViewById<View>(android.R.id.content)
        val windowInsetsController = WindowInsetsControllerCompat(window, window.decorView)
        val isDarkMode = AppCompatDelegate.getDefaultNightMode() == AppCompatDelegate.MODE_NIGHT_YES
        windowInsetsController.isAppearanceLightStatusBars = !isDarkMode

        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    private fun setupBottomNavigation() {
        bottomNavigationView.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_garage -> {
                    showFragment(GarageFragment(), "GARAGE")
                    true
                }
                R.id.nav_tasks -> {
                    showFragment(AllTasksFragment(), "ALL_TASKS")
                    true
                }
                R.id.nav_analytics -> {
                    showFragment(AnalyticsFragment(), "ANALYTICS")
                    true
                }
                R.id.nav_settings -> {
                    startActivity(Intent(this, SettingsActivity::class.java))
                    false
                }
                else -> false
            }
        }
    }

    /**
     * Sets up a coroutine to observe the UI state from the ViewModel
     */
    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    handleState(state)
                }
            }
        }
    }

    /**
     * Sets up a coroutine to observe single-fire events from the ViewModel
     */
    private fun observeEvents() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.events.collect { event ->
                    when (event) {
                        is MainEvent.RequestPushPermission -> {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                requestPushPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun handleState(state: MainState) {
        pbGlobalLoading.visibility = if (state is MainState.Loading) View.VISIBLE else View.GONE

        when (state) {
            is MainState.Offline -> handleOfflineState()
            is MainState.Online -> handleOnlineState()
            is MainState.Unauthenticated -> startAuthActivity()
            else -> {}
        }
    }

    private fun handleOfflineState() {
        showFragment(OfflineFragment(), "OFFLINE")
        bottomNavigationView.visibility = View.GONE
        findViewById<View>(R.id.vBottomDivider).visibility = View.GONE
    }

    private fun handleOnlineState() {
        bottomNavigationView.visibility = View.VISIBLE
        findViewById<View>(R.id.vBottomDivider).visibility = View.VISIBLE

        val currentFragment = supportFragmentManager.findFragmentById(R.id.main_fragment_container)
        if (currentFragment == null || currentFragment is OfflineFragment) {
            showFragment(GarageFragment(), "GARAGE")
        }

        viewModel.checkPushPermissions(requiresRuntimePermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            "com.dnyzhnyk.carcarelog.ACTION_UPDATE_ODOMETER" -> {
                showOdometerBottomSheetFromShortcut()
            }
            "com.dnyzhnyk.carcarelog.ACTION_QUICK_TEMPLATE" -> {
                val templateJson = intent.getStringExtra("extra_template_json")
                if (templateJson != null) {
                    showAddEntryFromShortcut(templateJson)
                }
            }
        }
    }

    private fun showAddEntryFromShortcut(templateJson: String) {
        val fragment = AddEditTaskFragment.newInstance(
            vehicleId = 0,
            entryJson = templateJson,
            showVehicleSelector = true
        )

        supportFragmentManager.beginTransaction()
            .setCustomAnimations(
                android.R.anim.fade_in,
                android.R.anim.fade_out,
                android.R.anim.fade_in,
                android.R.anim.fade_out
            )
            .replace(R.id.main_fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }

    /**
     * Opens the UpdateOdometerBottomSheet using the repository provided by the ViewModel
     */
    private fun showOdometerBottomSheetFromShortcut() {
        val bottomSheet = UpdateOdometerBottomSheet(repository = viewModel.vehicleRepository)
        bottomSheet.show(supportFragmentManager, "OdometerSheet")
    }

    private fun showFragment(fragment: Fragment, tag: String) {
        val currentFragment = supportFragmentManager.findFragmentByTag(tag)
        if (currentFragment != null && currentFragment.isAdded) return

        supportFragmentManager.beginTransaction()
            .setCustomAnimations(R.anim.fade_in, R.anim.fade_out)
            .replace(R.id.main_fragment_container, fragment, tag)
            .commit()
    }

    private fun startAuthActivity() {
        val intent = Intent(this, AuthActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        @Suppress("DEPRECATION")
        overridePendingTransition(R.anim.fade_in, R.anim.fade_out)
        finish()
    }

}