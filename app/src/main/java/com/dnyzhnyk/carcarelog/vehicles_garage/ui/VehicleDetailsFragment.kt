package com.dnyzhnyk.carcarelog.vehicles_garage.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.transition.AutoTransition
import androidx.transition.TransitionManager
import androidx.viewpager2.widget.ViewPager2
import coil.dispose
import coil.load
import com.dnyzhnyk.carcarelog.BuildConfig
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.auth.data.repository.AuthRepository
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types.FuelType
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types.TransmissionType
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types.TransportType
import com.dnyzhnyk.carcarelog.vehicles_garage.data.network.VehicleApi
import com.dnyzhnyk.carcarelog.vehicles_garage.data.repository.VehicleRepository
import com.dnyzhnyk.carcarelog.vehicles_garage.presentation.GarageViewModel
import com.dnyzhnyk.carcarelog.vehicles_tasks.ui.TasksPagerAdapter
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Fragment displaying the detailed view of a selected vehicle
 */
class VehicleDetailsFragment : Fragment(R.layout.fragment_vehicles_details) {

    private lateinit var viewModel: GarageViewModel
    private lateinit var repository: VehicleRepository

    private var isDetailsExpanded = false
    private var currentVin: String? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupViewModel()

        arguments?.let { args ->
            populateUI(view, args)
            setupViewPager(view, args.getInt("id"), args.getInt("odometer"))
        }

        updateToggleState(view, animate = false)
        setupClickListeners(view)

        observeViewModel(view)
    }

    override fun onResume() {
        super.onResume()
        requireActivity().findViewById<View>(R.id.bottomNavigation)?.visibility = View.GONE

        viewModel.fetchVehicles()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        requireActivity().findViewById<View>(R.id.bottomNavigation)?.visibility = View.VISIBLE
    }

    /**
     * Listens for successful network fetches and updates the UI silently
     */
    private fun observeViewModel(view: View) {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    if (state is GarageState.Success) {
                        val currentId = arguments?.getInt("id") ?: return@collect

                        val updatedVehicle = state.vehicles.find { it.id == currentId }

                        updatedVehicle?.let { vehicle ->
                            arguments?.apply {
                                putString("make", vehicle.make)
                                putString("model", vehicle.model)
                                putInt("year", vehicle.yearProduced)
                                putString("name", vehicle.name)
                                putString("vin", vehicle.vin)
                                putInt("odometer", vehicle.odometer)
                                putString("imageUrl", vehicle.imageUrl)
                                putInt("transportTypeId", vehicle.transportTypeId)
                                putInt("fuelTypeId", vehicle.fuelTypeId)
                                putInt("transmissionTypeId", vehicle.transmissionTypeId)
                            }

                            arguments?.let { args -> populateUI(view, args) }
                        }
                    }
                }
            }
        }
    }

    /**
     * Populates the UI elements using the provided Bundle arguments
     */
    private fun populateUI(view: View, args: Bundle) {
        val make = args.getString("make") ?: ""
        val model = args.getString("model") ?: ""
        val year = args.getInt("year")
        val name = args.getString("name")
        val odometer = args.getInt("odometer")
        val imageUrl = args.getString("imageUrl")
        val transportId = args.getInt("transportTypeId")
        currentVin = args.getString("vin")

        val transportStr = TransportType.fromId(transportId)?.let { getString(it.nameResId) } ?: ""
        val fuelStr = FuelType.fromId(args.getInt("fuelTypeId"))?.let { getString(it.nameResId) } ?: ""
        val transmissionStr = TransmissionType.fromId(args.getInt("transmissionTypeId"))?.let { getString(it.nameResId) } ?: ""

        val displayName = if (!name.isNullOrBlank()) name else "$make $model"
        view.findViewById<TextView>(R.id.tvName).text = displayName
        view.findViewById<TextView>(R.id.tvMakeModelYear).text = "$make $model, $year"

        val llVinContainer = view.findViewById<View>(R.id.llVinContainer)
        if (!currentVin.isNullOrBlank()) {
            view.findViewById<TextView>(R.id.tvVin).text = "VIN: $currentVin"
            llVinContainer.visibility = View.VISIBLE
        } else {
            llVinContainer.visibility = View.GONE
        }

        val specsList = listOf(transportStr, fuelStr, transmissionStr).filter { it.isNotBlank() && it != "None" }
        view.findViewById<TextView>(R.id.tvSpecs).text = specsList.joinToString(" • ")
        view.findViewById<TextView>(R.id.tvOdometer).text = getString(R.string.odometer_km, odometer.toString())

        loadVehicleImage(view, imageUrl, transportId)
    }

    /**
     * Resolves the appropriate vector icon ID based on the transport type
     */
    @DrawableRes
    private fun getPlaceholderIconForTransport(transportId: Int): Int {
        return when (transportId) {
            1 -> R.drawable.ic_car
            2 -> R.drawable.ic_motorcycle
            3 -> R.drawable.ic_truck
            4 -> R.drawable.ic_bus
            5 -> R.drawable.ic_bicycle
            6 -> R.drawable.ic_atv
            else -> R.drawable.ic_car
        }
    }

    /**
     * Smartly loads the vehicle photo or a neatly formatted vector placeholder
     * @param view The root view
     * @param imageUrl The URL of the photo
     * @param transportId The ID of the vehicle's transport type
     */
    private fun loadVehicleImage(view: View, imageUrl: String?, transportId: Int) {
        val ivExpanded = view.findViewById<ImageView>(R.id.ivExpandedPhoto)
        val ivCollapsed = view.findViewById<ImageView>(R.id.ivCollapsedPhoto)
        val placeholderIcon = getPlaceholderIconForTransport(transportId)

        val paddingPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, 0f, resources.displayMetrics
        ).toInt()

        val stableCacheKey = imageUrl?.substringBefore("?")

        listOf(ivExpanded, ivCollapsed).forEach { imageView ->
            if (imageUrl.isNullOrEmpty() || stableCacheKey == null) {
                imageView.dispose()
                imageView.scaleType = ImageView.ScaleType.FIT_CENTER
                imageView.setImageResource(placeholderIcon)
                imageView.setPadding(paddingPx, paddingPx, paddingPx, paddingPx)

                val color = MaterialColors.getColor(view, R.attr.contrastTextColor)
                imageView.imageTintList = ColorStateList.valueOf(color)
            } else {
                imageView.imageTintList = null

                imageView.load(imageUrl) {
                    crossfade(true)
                    placeholder(placeholderIcon)
                    error(placeholderIcon)

                    memoryCacheKey(stableCacheKey)
                    diskCacheKey(stableCacheKey)

                    listener(
                        onStart = {
                            imageView.scaleType = ImageView.ScaleType.FIT_CENTER
                            imageView.setPadding(paddingPx, paddingPx, paddingPx, paddingPx)
                        },
                        onSuccess = { _, _ ->
                            imageView.setPadding(0, 0, 0, 0)
                            imageView.scaleType = ImageView.ScaleType.CENTER_CROP
                        },
                        onError = { _, _ ->
                            imageView.scaleType = ImageView.ScaleType.FIT_CENTER
                            imageView.setPadding(paddingPx, paddingPx, paddingPx, paddingPx)
                        }
                    )
                }
            }
        }
    }

    /**
     * Sets up all click listeners for interactive elements in the fragment
     * @param view The root view
     */
    private fun setupClickListeners(view: View) {
        view.findViewById<View>(R.id.btnBack).setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        view.findViewById<View>(R.id.btnEdit).setOnClickListener {
            val addEditFragment = AddEditVehicleFragment().apply { arguments = this@VehicleDetailsFragment.arguments }
            parentFragmentManager.beginTransaction()
                .replace(R.id.main_fragment_container, addEditFragment)
                .addToBackStack(null)
                .commit()
        }

        view.findViewById<View>(R.id.btnDelete).setOnClickListener {
            val name = view.findViewById<TextView>(R.id.tvName).text.toString()
            val id = arguments?.getInt("id") ?: return@setOnClickListener
            showDeleteConfirmationDialog(id, name)
        }

        view.findViewById<View>(R.id.btnUpdateOdometer).setOnClickListener {
            val id = arguments?.getInt("id")
            UpdateOdometerBottomSheet(repository = repository, preselectedVehicleId = id)
                .show(parentFragmentManager, "OdometerSheet")
        }

        view.findViewById<View>(R.id.btnToggleDetails).setOnClickListener {
            isDetailsExpanded = !isDetailsExpanded
            updateToggleState(view, animate = true)
        }

        view.findViewById<View>(R.id.btnCopyVin).setOnClickListener {
            copyVinToClipboard()
        }
    }

    /**
     * Updates the UI to reflect the expanded/collapsed state of the vehicle card
     */
    private fun updateToggleState(view: View, animate: Boolean = false) {
        val cvInfo = view.findViewById<ViewGroup>(R.id.cvVehicleInfo)

        if (animate) {
            val transition = AutoTransition().apply {
                duration = 0L
            }
            TransitionManager.beginDelayedTransition(cvInfo, transition)
        }

        val ivExpanded = view.findViewById<View>(R.id.ivExpandedPhoto)
        val ivCollapsed = view.findViewById<View>(R.id.ivCollapsedPhoto)
        val llDetails = view.findViewById<View>(R.id.llExpandedDetails)
        val btnToggle = view.findViewById<ImageButton>(R.id.btnToggleDetails)

        if (isDetailsExpanded) {
            ivExpanded.visibility = View.VISIBLE
            ivCollapsed.visibility = View.GONE
            llDetails.visibility = View.VISIBLE
            btnToggle.rotation = 180f
        } else {
            ivExpanded.visibility = View.GONE
            ivCollapsed.visibility = View.VISIBLE
            llDetails.visibility = View.GONE
            btnToggle.rotation = 0f
        }
    }

    /**
     * Copies the current VIN to the system clipboard and shows a confirmation toast
     */
    private fun copyVinToClipboard() {
        currentVin?.let { vin ->
            val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("VIN", vin)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(requireContext(), getString(R.string.msg_vin_copied), Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Sets up the ViewPager and TabLayout for the History and Maintenance Plan tabs
     */
    private fun setupViewPager(view: View, vehicleId: Int, odometer: Int) {
        val tabLayout = view.findViewById<TabLayout>(R.id.tabLayout)
        val viewPager = view.findViewById<ViewPager2>(R.id.viewPager)

        viewPager.adapter = TasksPagerAdapter(this, vehicleId, odometer)

        TabLayoutMediator(tabLayout, viewPager) { tab, position ->
            tab.text = when (position) {
                0 -> getString(R.string.tab_maintenance_plan)
                1 -> getString(R.string.tab_history)
                else -> ""
            }
        }.attach()
    }

    /**
     * Shows a confirmation dialog before deleting the vehicle
     */
    private fun showDeleteConfirmationDialog(vehicleId: Int, carName: String) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.dialog_title_delete_vehicle))
            .setMessage(getString(R.string.dialog_message_delete_vehicle_details, carName))
            .setNegativeButton(getString(R.string.btn_cancel)) { dialog, _ -> dialog.dismiss() }
            .setPositiveButton(getString(R.string.btn_delete)) { dialog, _ ->
                viewModel.deleteVehicle(vehicleId)
                Toast.makeText(requireContext(), getString(R.string.msg_vehicle_deleted), Toast.LENGTH_SHORT).show()
                parentFragmentManager.popBackStack()
                dialog.dismiss()
            }
            .show()
    }

    /**
     * Initializes the ViewModel and its repository dependencies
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
        val sharedPreferences = requireContext().getSharedPreferences("car_care_prefs", Context.MODE_PRIVATE)

        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return GarageViewModel(repository, sharedPreferences) as T
            }
        }
        viewModel = ViewModelProvider(this, factory)[GarageViewModel::class.java]
    }

}