package com.dnyzhnyk.carcarelog.vehicles_garage.ui

import android.content.Context
import android.content.res.ColorStateList
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.ProgressBar
import android.widget.RadioGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.dnyzhnyk.carcarelog.BuildConfig
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.auth.data.repository.AuthRepository
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.VehicleResponse
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_sort.SortDirection
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_sort.SortField
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types.FuelType
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types.TransportType
import com.dnyzhnyk.carcarelog.vehicles_garage.data.network.VehicleApi
import com.dnyzhnyk.carcarelog.vehicles_garage.data.repository.VehicleRepository
import com.dnyzhnyk.carcarelog.vehicles_garage.presentation.GarageViewModel
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Main fragment displaying the user's list of vehicles
 * Handles sorting, filtering, deleting, and navigating to vehicle details
 */
class GarageFragment : Fragment(R.layout.fragment_vehicles_garage) {

    private lateinit var viewModel: GarageViewModel
    private lateinit var vehicleAdapter: VehicleAdapter
    private lateinit var repository: VehicleRepository

    private lateinit var rvVehicles: RecyclerView
    private lateinit var pbLoading: ProgressBar
    private lateinit var llEmptyState: View
    private lateinit var swipeRefresh: SwipeRefreshLayout

    override fun onResume() {
        super.onResume()
        viewModel.fetchVehicles()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initViews(view)
        setupViewModel()
        setupRecyclerView()
        setupClickListeners(view)
        setupFragmentResultListeners()
        observeViewModel()
    }

    /**
     * Initializes core UI views
     * @param view The root view of the fragment
     */
    private fun initViews(view: View) {
        rvVehicles = view.findViewById(R.id.rvVehicles)
        pbLoading = view.findViewById(R.id.pbGarageLoading)
        llEmptyState = view.findViewById(R.id.llEmptyState)
        swipeRefresh = view.findViewById(R.id.swipeRefresh)
    }

    /**
     * Sets up UI interaction listeners
     * @param view The root view of the fragment
     */
    private fun setupClickListeners(view: View) {
        view.findViewById<View>(R.id.btnSort).setOnClickListener { showSortBottomSheet() }
        view.findViewById<View>(R.id.btnFilter).setOnClickListener { showFilterBottomSheet() }

        swipeRefresh.setOnRefreshListener { viewModel.fetchVehicles() }

        view.findViewById<View>(R.id.btnAddVehicle).setOnClickListener {
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out, android.R.anim.fade_in, android.R.anim.fade_out)
                .replace(R.id.main_fragment_container, AddEditVehicleFragment())
                .addToBackStack(null)
                .commit()
        }
    }

    /**
     * Sets up listeners for results returned from child fragments
     */
    private fun setupFragmentResultListeners() {
        parentFragmentManager.setFragmentResultListener("vehicle_added", viewLifecycleOwner) { _, _ ->
            UpdateOdometerBottomSheet(repository = repository, isAfterCreation = true)
                .show(parentFragmentManager, "OdometerSheet")
        }

        parentFragmentManager.setFragmentResultListener("odometer_updated", viewLifecycleOwner) { _, _ ->
            viewModel.fetchVehicles()
        }
    }

    /**
     * Configures the main RecyclerView and its adapter
     */
    private fun setupRecyclerView() {
        vehicleAdapter = VehicleAdapter(
            onOptionsClicked = { vehicle -> showVehicleOptionsBottomSheet(vehicle) },
            onVehicleClicked = { vehicle -> navigateToVehicleDetails(vehicle) }
        )

        rvVehicles.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = vehicleAdapter
            (itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        }
    }

    /**
     * Observes the ViewModel state updates to reflect changes in the UI
     */
    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    when (state) {
                        is GarageState.Loading -> handleLoadingState()
                        is GarageState.Success -> handleSuccessState(state.vehicles)
                        is GarageState.Error -> handleErrorState()
                    }
                }
            }
        }
    }

    private fun handleLoadingState() {
        if (!swipeRefresh.isRefreshing) {
            pbLoading.visibility = View.VISIBLE
        }
        rvVehicles.visibility = View.GONE
        llEmptyState.visibility = View.GONE
    }

    private fun handleSuccessState(vehicles: List<VehicleResponse>) {
        pbLoading.visibility = View.GONE
        swipeRefresh.isRefreshing = false

        rvVehicles.visibility = View.VISIBLE
        if (vehicles.isEmpty()) {
            llEmptyState.visibility = View.VISIBLE
            vehicleAdapter.submitList(emptyList())
        } else {
            llEmptyState.visibility = View.GONE
            vehicleAdapter.submitList(vehicles)
        }
    }

    private fun handleErrorState() {
        pbLoading.visibility = View.GONE
        swipeRefresh.isRefreshing = false
        rvVehicles.visibility = View.VISIBLE
        llEmptyState.visibility = if (vehicleAdapter.currentList.isEmpty()) View.VISIBLE else View.GONE
    }

    /**
     * Instantiates the ViewModel and its network dependencies
     */
    private fun setupViewModel() {
        val authRepository = AuthRepository(requireContext().applicationContext)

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

        repository = VehicleRepository(retrofit.create(VehicleApi::class.java))

        val sharedPrefs = requireContext().getSharedPreferences("garage_prefs", Context.MODE_PRIVATE)

        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return GarageViewModel(repository, sharedPrefs) as T
            }
        }
        viewModel = ViewModelProvider(this, factory)[GarageViewModel::class.java]
    }

    /**
     * Shows a bottom sheet with options for a specific vehicle
     * @param vehicle The selected vehicle
     */
    private fun showVehicleOptionsBottomSheet(vehicle: VehicleResponse) {
        val bottomSheet = BottomSheetDialog(requireContext())
        val view = layoutInflater.inflate(R.layout.dialog_vehicles_options, null)
        bottomSheet.setContentView(view)

        view.findViewById<TextView>(R.id.tvSheetVehicleName).text = vehicle.name ?: "${vehicle.make} ${vehicle.model}"

        view.findViewById<View>(R.id.btnOptionDetails).setOnClickListener {
            bottomSheet.dismiss()
            navigateToVehicleDetails(vehicle)
        }

        view.findViewById<View>(R.id.btnOdometerEdit).setOnClickListener {
            bottomSheet.dismiss()
            UpdateOdometerBottomSheet(repository = repository, preselectedVehicleId = vehicle.id)
                .show(parentFragmentManager, "OdometerSheet")
        }

        view.findViewById<View>(R.id.btnOptionEdit).setOnClickListener {
            bottomSheet.dismiss()
            navigateToEditVehicle(vehicle)
        }

        view.findViewById<View>(R.id.btnOptionDelete).setOnClickListener {
            bottomSheet.dismiss()
            showDeleteConfirmationDialog(vehicle)
        }

        bottomSheet.show()
    }

    /**
     * Shows an alert dialog to confirm vehicle deletion
     * @param vehicle The vehicle to be deleted
     */
    private fun showDeleteConfirmationDialog(vehicle: VehicleResponse) {
        val carName = vehicle.name ?: "${vehicle.make} ${vehicle.model}"

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.dialog_title_delete_vehicle))
            .setMessage(getString(R.string.dialog_message_delete_vehicle, carName))
            .setNegativeButton(getString(R.string.btn_cancel)) { dialog, _ -> dialog.dismiss() }
            .setPositiveButton(getString(R.string.btn_delete)) { dialog, _ ->
                viewModel.deleteVehicle(vehicle.id)
                dialog.dismiss()
            }
            .show()
    }

    /**
     * Shows a bottom sheet to configure list sorting options
     */
    private fun showSortBottomSheet() {
        val bottomSheet = BottomSheetDialog(requireContext())
        val view = layoutInflater.inflate(R.layout.dialog_vehicles_sort, null)
        bottomSheet.setContentView(view)

        val rgField = view.findViewById<RadioGroup>(R.id.rgSortField)
        val rgDirection = view.findViewById<RadioGroup>(R.id.rgSortDirection)

        when (viewModel.currentSortField) {
            SortField.CREATED_AT -> rgField.check(R.id.rbSortCreatedAt)
            SortField.NAME -> rgField.check(R.id.rbSortName)
            SortField.YEAR -> rgField.check(R.id.rbSortYear)
            SortField.ODOMETER -> rgField.check(R.id.rbSortOdometer)
            SortField.TRANSPORT_TYPE -> rgField.check(R.id.rbSortType)
        }

        when (viewModel.currentSortDirection) {
            SortDirection.ASC -> rgDirection.check(R.id.rbSortAsc)
            SortDirection.DESC -> rgDirection.check(R.id.rbSortDesc)
        }

        view.findViewById<View>(R.id.btnApplySort).setOnClickListener {
            val selectedField = when (rgField.checkedRadioButtonId) {
                R.id.rbSortCreatedAt -> SortField.CREATED_AT
                R.id.rbSortYear -> SortField.YEAR
                R.id.rbSortOdometer -> SortField.ODOMETER
                R.id.rbSortType -> SortField.TRANSPORT_TYPE
                else -> SortField.NAME
            }

            val selectedDirection = if (rgDirection.checkedRadioButtonId == R.id.rbSortAsc) SortDirection.ASC else SortDirection.DESC

            viewModel.setSortConfig(selectedField, selectedDirection)
            bottomSheet.dismiss()
        }

        bottomSheet.show()
    }

    /**
     * Shows a bottom sheet to filter vehicles by transport and fuel type
     */
    private fun showFilterBottomSheet() {
        val bottomSheet = BottomSheetDialog(requireContext())
        val view = layoutInflater.inflate(R.layout.dialog_vehicles_filter, null)
        bottomSheet.setContentView(view)

        val cgTransport = view.findViewById<ChipGroup>(R.id.cgTransportType)
        val cgFuel = view.findViewById<ChipGroup>(R.id.cgFuelType)

        val selectedColor = requireContext().getColorFromAttr(R.attr.secondaryColor)
        val unselectedColor = requireContext().getColorFromAttr(R.attr.primaryColor)
        val strokeColor = requireContext().getColorFromAttr(R.attr.contrastTextColor)
        val textColor = requireContext().getColorFromAttr(R.attr.contrastTextColor)

        val chipStates = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(selectedColor, unselectedColor)
        )

        TransportType.entries.forEach { type ->
            cgTransport.addView(createFilterChip(type.id, type.nameResId, textColor, strokeColor, chipStates, viewModel.currentTransportFilter))
        }

        FuelType.entries.forEach { type ->
            if (type.id == 9) return@forEach
            cgFuel.addView(createFilterChip(type.id, type.nameResId, textColor, strokeColor, chipStates, viewModel.currentFuelFilter))
        }

        view.findViewById<View>(R.id.btnClearFilters).setOnClickListener {
            viewModel.setFilters(null, null)
            bottomSheet.dismiss()
        }

        view.findViewById<View>(R.id.btnApplyFilters).setOnClickListener {
            val transportId = view.findViewById<Chip>(cgTransport.checkedChipId)?.tag as? Int
            val fuelId = view.findViewById<Chip>(cgFuel.checkedChipId)?.tag as? Int

            viewModel.setFilters(transportId, fuelId)
            bottomSheet.dismiss()
        }

        bottomSheet.show()
    }

    private fun createFilterChip(idTag: Int, nameResId: Int, textColor: Int, strokeColor: Int, chipStates: ColorStateList, currentFilterId: Int?): Chip {
        return Chip(requireContext()).apply {
            ensureAccessibleTouchTarget(0)
            setTextColor(textColor)
            chipBackgroundColor = chipStates
            chipStrokeColor = ColorStateList.valueOf(strokeColor)
            chipStrokeWidth = 2f
            id = View.generateViewId()
            tag = idTag
            text = getString(nameResId)
            isCheckable = true
            isChecked = currentFilterId == idTag
        }
    }

    private fun navigateToEditVehicle(vehicle: VehicleResponse) {
        val bundle = Bundle().apply {
            putInt("id", vehicle.id)
            putString("name", vehicle.name)
            putString("make", vehicle.make)
            putString("model", vehicle.model)
            putInt("year", vehicle.yearProduced)
            putString("vin", vehicle.vin)
            putInt("odometer", vehicle.odometer)
            putString("imageUrl", vehicle.imageUrl)
            putInt("transportTypeId", vehicle.transportTypeId)
            putInt("fuelTypeId", vehicle.fuelTypeId)
            putInt("transmissionTypeId", vehicle.transmissionTypeId)
        }

        parentFragmentManager.beginTransaction()
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out, android.R.anim.fade_in, android.R.anim.fade_out)
            .replace(R.id.main_fragment_container, AddEditVehicleFragment().apply { arguments = bundle })
            .addToBackStack(null)
            .commit()
    }

    private fun navigateToVehicleDetails(vehicle: VehicleResponse) {
        val bundle = Bundle().apply {
            putInt("id", vehicle.id)
            putString("name", vehicle.name)
            putString("make", vehicle.make)
            putString("model", vehicle.model)
            putInt("year", vehicle.yearProduced)
            putString("vin", vehicle.vin)
            putInt("odometer", vehicle.odometer)
            putString("imageUrl", vehicle.imageUrl)
            putInt("transportTypeId", vehicle.transportTypeId)
            putInt("fuelTypeId", vehicle.fuelTypeId)
            putInt("transmissionTypeId", vehicle.transmissionTypeId)
        }

        parentFragmentManager.beginTransaction()
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out, android.R.anim.fade_in, android.R.anim.fade_out)
            .replace(R.id.main_fragment_container, VehicleDetailsFragment().apply { arguments = bundle })
            .addToBackStack(null)
            .commit()
    }

    /**
     * Extension to easily resolve colors from theme attributes
     */
    private fun Context.getColorFromAttr(attr: Int): Int {
        val typedValue = TypedValue()
        theme.resolveAttribute(attr, typedValue, true)
        return typedValue.data
    }

}