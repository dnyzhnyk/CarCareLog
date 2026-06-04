package com.dnyzhnyk.carcarelog.vehicles_garage.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSnapHelper
import androidx.recyclerview.widget.RecyclerView
import coil.dispose
import coil.load
import com.dnyzhnyk.carcarelog.BuildConfig
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.auth.data.repository.AuthRepository
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types.TransportType
import com.dnyzhnyk.carcarelog.vehicles_garage.data.network.VehicleApi
import com.dnyzhnyk.carcarelog.vehicles_garage.data.repository.VehicleRepository
import com.dnyzhnyk.carcarelog.vehicles_garage.presentation.AddEditVehicleViewModel
import com.dnyzhnyk.carcarelog.utils.vin.VinDecoder
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import kotlin.math.abs

/**
 * Fragment for adding a new vehicle or editing an existing one
 */
class AddEditVehicleFragment : Fragment(R.layout.fragment_vehicles_add_edit) {

    private lateinit var viewModel: AddEditVehicleViewModel
    private lateinit var transportAdapter: CarouselAdapter
    private lateinit var fuelAdapter: CarouselAdapter
    private lateinit var transmissionAdapter: CarouselAdapter

    private val pickMedia = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.uploadRealImage(requireContext(), uri)
        }
    }

    override fun onResume() {
        super.onResume()
        requireActivity().findViewById<View>(R.id.bottomNavigation)?.visibility = View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        requireActivity().findViewById<View>(R.id.bottomNavigation)?.visibility = View.VISIBLE
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupViewModel()
        initViews(view)
        setupObservers(view)
        setupWindowInsets(view)

        if (savedInstanceState == null) {
            loadInitialData()
            checkEditMode(view)
            updatePhotoPlaceholder(view)
        }
    }

    /**
     * Sets up window insets to handle keyboard visibility
     * @param view The root view of the fragment
     */
    private fun setupWindowInsets(view: View) {
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.ime() or WindowInsetsCompat.Type.systemBars())
            v.updatePadding(bottom = insets.bottom)
            windowInsets
        }
    }

    /**
     * Resolves the appropriate vector icon ID based on the transport type ID
     * @param transportId The ID of the currently selected transport type
     * @return Drawable resource ID of the icon
     */
    @androidx.annotation.DrawableRes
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
     * Configures the image view to display a real uploaded photo without padding
     * @param imageView The target ImageView
     */
    private fun prepareImageViewForRealPhoto(imageView: ImageView) {
        imageView.imageTintList = null
        imageView.setPadding(0, 0, 0, 0)
        imageView.scaleType = ImageView.ScaleType.FIT_CENTER
        imageView.adjustViewBounds = true

        imageView.updateLayoutParams<ViewGroup.LayoutParams> {
            width = ViewGroup.LayoutParams.MATCH_PARENT
            height = ViewGroup.LayoutParams.WRAP_CONTENT
        }
    }

    /**
     * Updates the image view to show a placeholder icon
     * @param view The root view of the fragment
     */
    private fun updatePhotoPlaceholder(view: View) {
        if (viewModel.currentImageUrl.isNullOrEmpty()) {
            val transportId = viewModel.selectedTransportType.value
            val imageView = view.findViewById<ImageView>(R.id.ivVehiclePhoto)

            imageView.dispose()
            imageView.setImageResource(getPlaceholderIconForTransport(transportId))
            imageView.scaleType = ImageView.ScaleType.FIT_CENTER

            val paddingPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 10f, resources.displayMetrics).toInt()
            imageView.setPadding(paddingPx, paddingPx, paddingPx, paddingPx)

            val color = MaterialColors.getColor(requireView(), R.attr.contrastTextColor)
            imageView.imageTintList = ColorStateList.valueOf(color)
        }
    }

    /**
     * Loads the initial data for all carousels
     */
    private fun loadInitialData() {
        transportAdapter.submitList(TransportType.entries.map {
            CarouselItem(it.id, it.nameResId, R.drawable.ic_steering_wheel)
        })
        updateFuelList()
        updateTransmissionList()
    }

    /**
     * Initializes all UI components
     * @param view The root view of the fragment
     */
    private fun initViews(view: View) {
        setupInputListeners(view)
        setupClickListeners(view)
        setupAdapters(view)
    }

    /**
     * Sets up text change listeners and focus handlers for input fields
     * @param view The root view of the fragment
     */
    private fun setupInputListeners(view: View) {
        val etName = view.findViewById<TextInputEditText>(R.id.etName)
        val etMake = view.findViewById<TextInputEditText>(R.id.etMake)
        val etModel = view.findViewById<TextInputEditText>(R.id.etModel)
        val etYear = view.findViewById<TextInputEditText>(R.id.etYear)
        val etVin = view.findViewById<TextInputEditText>(R.id.etVin)

        val tilMake = view.findViewById<TextInputLayout>(R.id.tilMake)
        val tilModel = view.findViewById<TextInputLayout>(R.id.tilModel)
        val tilYear = view.findViewById<TextInputLayout>(R.id.tilYear)
        val tilVin = view.findViewById<TextInputLayout>(R.id.tilVin)

        var isNameManuallyEdited = false
        etName.doAfterTextChanged { if (etName.hasFocus()) isNameManuallyEdited = true }

        val autoUpdateName = {
            if (!isNameManuallyEdited) {
                val generated = "${etMake.text?.trim()} ${etModel.text?.trim()}".trim()
                if (etName.text?.toString() != generated) etName.setText(generated)
            }
        }

        etMake.doAfterTextChanged { tilMake.error = null; autoUpdateName() }
        etModel.doAfterTextChanged { tilModel.error = null; autoUpdateName() }
        etYear.doAfterTextChanged { tilYear.error = null }
        etVin.doAfterTextChanged {
            tilVin.error = null
            tilVin.isHelperTextEnabled = false
        }

        tilVin.setEndIconOnClickListener { handleVinDecoding(view, etVin.text.toString(), tilVin) }
    }

    /**
     * Sets up click listeners for buttons and actionable images
     * @param view The root view of the fragment
     */
    private fun setupClickListeners(view: View) {
        view.findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        view.findViewById<MaterialButton>(R.id.btnSaveVehicle).setOnClickListener {
            validateAndSave(view)
        }

        view.findViewById<ImageView>(R.id.ivVehiclePhoto).setOnClickListener {
            pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    /**
     * Instantiates ViewModel with required dependencies
     */
    private fun setupViewModel() {
        val appContext = requireContext().applicationContext
        val authRepository = AuthRepository(appContext)

        val authClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                authRepository.getAccessToken()?.let { request.header("Authorization", "Bearer $it") }
                chain.proceed(request.build())
            }
            .build()

        val backendRetrofit = Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(authClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        val api = backendRetrofit.create(VehicleApi::class.java)
        val repository = VehicleRepository(api)

        val vinRetrofit = Retrofit.Builder()
            .baseUrl("https://dummy")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
        val vinDecoder = VinDecoder(vinRetrofit.create(com.dnyzhnyk.carcarelog.utils.vin.VinApiService::class.java))

        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AddEditVehicleViewModel(repository, vinDecoder) as T
            }
        }
        viewModel = ViewModelProvider(this, factory)[AddEditVehicleViewModel::class.java]
    }

    /**
     * Handles the asynchronous decoding of a VIN string
     * @param view The root view
     * @param vin The VIN string to decode
     * @param til The TextInputLayout to display errors or success messages
     */
    private fun handleVinDecoding(view: View, vin: String, til: TextInputLayout) {
        if (vin.length < 17) {
            til.error = getString(R.string.error_vin_length)
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            view.findViewById<View>(R.id.flLoadingOverlay).visibility = View.VISIBLE
            val decoded = viewModel.decodeVin(vin)
            view.findViewById<View>(R.id.flLoadingOverlay).visibility = View.GONE

            if (decoded.isNullOrEmpty()) {
                til.isHelperTextEnabled = false
                til.error = getString(R.string.error_vehicle_not_found)
            } else {
                til.error = null
                til.helperText = getString(R.string.msg_vin_decoded)
                til.setHelperTextColor(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), android.R.color.holo_green_dark)))
                fillVehicleData(view, decoded)
            }
        }
    }

    /**
     * Populates the form fields using data decoded from a VIN
     * @param view The root view
     * @param data The map containing decoded vehicle attributes
     */
    private fun fillVehicleData(view: View, data: Map<String, String>) {
        view.findViewById<TextInputEditText>(R.id.etMake).setText(data["make"])
        view.findViewById<TextInputEditText>(R.id.etModel).setText(data["model"])
        view.findViewById<TextInputEditText>(R.id.etYear).setText(data["year"])

        data["transportTypeId"]?.toIntOrNull()?.let { viewModel.selectedTransportType.value = it }
        data["fuelTypeId"]?.toIntOrNull()?.let { viewModel.selectedFuelType.value = it }

        updateTransmissionList()
        data["transmissionTypeId"]?.toIntOrNull()?.let { viewModel.selectedTransmissionType.value = it }
        scrollToSelectedPositions(view)
    }

    /**
     * Validates input fields and triggers the save event in ViewModel
     * @param view The root view
     */
    private fun validateAndSave(view: View) {
        val make = view.findViewById<TextInputEditText>(R.id.etMake).text.toString()
        val model = view.findViewById<TextInputEditText>(R.id.etModel).text.toString()
        val year = view.findViewById<TextInputEditText>(R.id.etYear).text.toString().toIntOrNull() ?: 0

        if (make.isEmpty() || model.isEmpty() || year == 0) {
            Toast.makeText(requireContext(), getString(R.string.error_fill_required_fields), Toast.LENGTH_SHORT).show()
            return
        }

        viewModel.saveVehicle(
            name = view.findViewById<TextInputEditText>(R.id.etName).text.toString().takeIf { it.isNotEmpty() },
            make = make,
            model = model,
            year = year,
            vin = view.findViewById<TextInputEditText>(R.id.etVin).text.toString().takeIf { it.isNotEmpty() }
        )
    }

    /**
     * Subscribes to ViewModel state events
     * @param view The root view
     */
    private fun setupObservers(view: View) {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.saveEvent.collect { event ->
                    val loader = view.findViewById<View>(R.id.flLoadingOverlay)
                    when (event) {
                        is AddEditVehicleViewModel.SaveEvent.Loading -> loader.visibility = View.VISIBLE
                        is AddEditVehicleViewModel.SaveEvent.Success -> {
                            loader.visibility = View.GONE
                            if (viewModel.currentVehicleId == null) {
                                parentFragmentManager.setFragmentResult("vehicle_added", Bundle())
                            }
                            parentFragmentManager.popBackStack()
                        }
                        is AddEditVehicleViewModel.SaveEvent.PhotoUploaded -> {
                            loader.visibility = View.GONE
                            val imageView = view.findViewById<ImageView>(R.id.ivVehiclePhoto)
                            prepareImageViewForRealPhoto(imageView)
                            imageView.load(event.imageUrl)
                        }
                        is AddEditVehicleViewModel.SaveEvent.Error -> {
                            loader.visibility = View.GONE
                            Toast.makeText(requireContext(), event.message, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
    }

    /**
     * Initializes and sets up all carousel adapters
     * @param view The root view
     */
    private fun setupAdapters(view: View) {
        transportAdapter = CarouselAdapter { pos -> view.findViewById<RecyclerView>(R.id.rvTransportType).smoothScrollToPosition(pos) }
        fuelAdapter = CarouselAdapter { pos -> view.findViewById<RecyclerView>(R.id.rvFuelType).smoothScrollToPosition(pos) }
        transmissionAdapter = CarouselAdapter { pos -> view.findViewById<RecyclerView>(R.id.rvTransmissionType).smoothScrollToPosition(pos) }

        setupTransportCarousel(view)
        setupFuelCarousel(view)
        setupTransmissionCarousel(view)
    }

    /**
     * Configures the transport type carousel
     * @param view The root view
     */
    private fun setupTransportCarousel(view: View) {
        setupCarousel(view.findViewById(R.id.rvTransportType), transportAdapter) { pos ->
            val newTransportId = transportAdapter.currentList[pos].id
            if (viewModel.selectedTransportType.value != newTransportId) {
                viewModel.selectedTransportType.value = newTransportId

                if (viewModel.currentVehicleId == null) {
                    val availableFuels = viewModel.getAvailableFuels(newTransportId)
                    availableFuels.firstOrNull()?.let { viewModel.selectedFuelType.value = it.id }

                    val availableTransmissions = viewModel.getAvailableTransmissions(newTransportId)
                    availableTransmissions.firstOrNull()?.let { viewModel.selectedTransmissionType.value = it.id }
                }

                updateTransmissionList()
                updateFuelList()
                updatePhotoPlaceholder(view)
            }
        }
    }

    /**
     * Configures the fuel type carousel
     * @param view The root view
     */
    private fun setupFuelCarousel(view: View) {
        setupCarousel(view.findViewById(R.id.rvFuelType), fuelAdapter) { pos ->
            val newFuelId = fuelAdapter.currentList[pos].id
            if (viewModel.selectedFuelType.value != newFuelId) {
                viewModel.selectedFuelType.value = newFuelId
            }
        }
    }

    /**
     * Configures the transmission type carousel
     * @param view The root view
     */
    private fun setupTransmissionCarousel(view: View) {
        setupCarousel(view.findViewById(R.id.rvTransmissionType), transmissionAdapter) { pos ->
            val newTransmissionId = transmissionAdapter.currentList[pos].id
            if (viewModel.selectedTransmissionType.value != newTransmissionId) {
                viewModel.selectedTransmissionType.value = newTransmissionId
            }
        }
    }

    /**
     * Updates the available fuel items based on transport selection
     */
    private fun updateFuelList() {
        val allowed = viewModel.getAvailableFuels(viewModel.selectedTransportType.value)
        val currentSelected = viewModel.selectedFuelType.value

        if (allowed.none { it.id == currentSelected }) {
            allowed.firstOrNull()?.id?.let { newId -> viewModel.selectedFuelType.value = newId }
        }

        fuelAdapter.submitList(allowed.map { CarouselItem(it.id, it.nameResId, R.drawable.ic_fuel) }) {
            val idx = allowed.indexOfFirst { it.id == viewModel.selectedFuelType.value }
            if (idx >= 0) view?.findViewById<RecyclerView>(R.id.rvFuelType)?.scrollToPosition(idx)
        }
    }

    /**
     * Updates the available transmission items based on transport selection
     */
    private fun updateTransmissionList() {
        val allowed = viewModel.getAvailableTransmissions(viewModel.selectedTransportType.value)
        val currentSelected = viewModel.selectedTransmissionType.value

        if (allowed.none { it.id == currentSelected }) {
            allowed.firstOrNull()?.id?.let { newId -> viewModel.selectedTransmissionType.value = newId }
        }

        transmissionAdapter.submitList(allowed.map { CarouselItem(it.id, it.nameResId, R.drawable.ic_transmission) }) {
            val idx = allowed.indexOfFirst { it.id == viewModel.selectedTransmissionType.value }
            if (idx >= 0) view?.findViewById<RecyclerView>(R.id.rvTransmissionType)?.scrollToPosition(idx)
        }
    }

    /**
     * Attaches layout manager and scroll listeners to a generic carousel RecyclerView
     * @param rv The RecyclerView to configure
     * @param adapter The adapter for the RecyclerView
     * @param onSelected Callback triggered when a new item snaps to the center
     */
    private fun setupCarousel(rv: RecyclerView, adapter: CarouselAdapter, onSelected: (Int) -> Unit) {
        val layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
        rv.layoutManager = layoutManager
        rv.adapter = adapter

        val metrics = resources.displayMetrics
        val padding = (metrics.widthPixels - (120 * metrics.density).toInt()) / 2
        rv.setPadding(padding, 0, padding, 0)
        rv.clipToPadding = false

        val snapHelper = LinearSnapHelper()
        snapHelper.attachToRecyclerView(rv)

        rv.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                val centerX = recyclerView.width / 2f
                for (i in 0 until recyclerView.childCount) {
                    val child = recyclerView.getChildAt(i)
                    val childCenter = (child.left + child.right) / 2f
                    val dist = abs(centerX - childCenter)
                    val scale = (1 - (dist / centerX) * 0.4f).coerceAtLeast(0.7f)
                    child.scaleX = scale
                    child.scaleY = scale
                    child.alpha = scale.coerceAtLeast(0.4f)
                }
            }

            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    snapHelper.findSnapView(layoutManager)?.let {
                        val pos = layoutManager.getPosition(it)
                        if (pos != RecyclerView.NO_POSITION) onSelected(pos)
                    }
                }
            }
        })
    }

    /**
     * Populates UI if fragment is launched in edit mode
     * @param view The root view
     */
    private fun checkEditMode(view: View) {
        arguments?.let { args ->
            viewModel.currentVehicleId = args.getInt("id")
            viewModel.currentOdometer = args.getInt("odometer")
            viewModel.currentImageUrl = args.getString("imageUrl")

            view.findViewById<TextView>(R.id.tvScreenTitle)?.text = getString(R.string.title_edit_vehicle)
            view.findViewById<MaterialButton>(R.id.btnSaveVehicle).text = getString(R.string.btn_update_vehicle)

            populateEditFields(view, args)
            loadEditImage(view, args.getString("imageUrl"))

            viewModel.selectedTransportType.value = args.getInt("transportTypeId")
            viewModel.selectedFuelType.value = args.getInt("fuelTypeId")
            viewModel.selectedTransmissionType.value = args.getInt("transmissionTypeId")

            view.post { scrollToSelectedPositions(view) }
        }
    }

    /**
     * Populates input fields from arguments
     * @param view The root view
     * @param args The arguments bundle
     */
    private fun populateEditFields(view: View, args: Bundle) {
        view.findViewById<TextInputEditText>(R.id.etName).setText(args.getString("name"))
        view.findViewById<TextInputEditText>(R.id.etMake).setText(args.getString("make"))
        view.findViewById<TextInputEditText>(R.id.etModel).setText(args.getString("model"))
        view.findViewById<TextInputEditText>(R.id.etYear).setText(args.getInt("year").toString())
        view.findViewById<TextInputEditText>(R.id.etVin).setText(args.getString("vin"))
    }

    /**
     * Loads the existing image or a placeholder if none exists
     * @param view The root view
     * @param imageUrl The URL of the image
     */
    private fun loadEditImage(view: View, imageUrl: String?) {
        if (imageUrl != null) {
            val imageView = view.findViewById<ImageView>(R.id.ivVehiclePhoto)
            prepareImageViewForRealPhoto(imageView)
            imageView.load(imageUrl) { crossfade(true) }
        } else {
            updatePhotoPlaceholder(view)
        }
    }

    /**
     * Scrolls all carousels to the currently selected positions in the ViewModel
     * @param view The root view
     */
    private fun scrollToSelectedPositions(view: View) {
        val rvT = view.findViewById<RecyclerView>(R.id.rvTransportType)
        val rvF = view.findViewById<RecyclerView>(R.id.rvFuelType)
        val rvTr = view.findViewById<RecyclerView>(R.id.rvTransmissionType)

        transportAdapter.currentList.indexOfFirst { it.id == viewModel.selectedTransportType.value }.takeIf { it != -1 }?.let { rvT.scrollToPosition(it) }
        fuelAdapter.currentList.indexOfFirst { it.id == viewModel.selectedFuelType.value }.takeIf { it != -1 }?.let { rvF.scrollToPosition(it) }
        transmissionAdapter.currentList.indexOfFirst { it.id == viewModel.selectedTransmissionType.value }.takeIf { it != -1 }?.let { rvTr.scrollToPosition(it) }
    }

}