package com.dnyzhnyk.carcarelog.vehicles_tasks.ui

import android.content.Context
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.WindowInsetsCompat
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.dnyzhnyk.carcarelog.BuildConfig
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.auth.data.repository.AuthRepository
import com.dnyzhnyk.carcarelog.utils.image.uploadPhotoToS3
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.VehicleResponse
import com.dnyzhnyk.carcarelog.vehicles_garage.data.network.VehicleApi
import com.dnyzhnyk.carcarelog.vehicles_garage.data.repository.VehicleRepository
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.AdditionalField
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskPhoto
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskRequest
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateRequest
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.network.MaintenanceApi
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.repository.TasksRepository
import com.dnyzhnyk.carcarelog.vehicles_tasks.presentation.TasksViewModel
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.CategoryResponse
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.gson.Gson
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Fragment responsible for creating and editing vehicle maintenance tasks
 */
class AddEditTaskFragment : Fragment(R.layout.fragment_tasks_add_edit) {

    private lateinit var llCustomFieldsContainer: LinearLayout
    private lateinit var etTotalPrice: TextInputEditText
    private lateinit var etTitle: TextInputEditText
    private lateinit var etDescription: TextInputEditText
    private lateinit var etCategory: TextInputEditText
    private lateinit var tilVehicleSelect: TextInputLayout
    private lateinit var actvVehicleSelect: AutoCompleteTextView
    private lateinit var switchCompleted: MaterialSwitch
    private lateinit var etDateOrTarget: TextInputEditText
    private lateinit var etMileageOrTarget: TextInputEditText
    private lateinit var etRepeatDistance: TextInputEditText
    private lateinit var etRepeatTime: TextInputEditText
    private lateinit var actvRepeatTimeUnit: AutoCompleteTextView
    private lateinit var cbSaveAsTemplate: MaterialCheckBox
    private lateinit var btnFinalSave: MaterialButton
    private lateinit var rvPhotos: RecyclerView

    private lateinit var viewModel: TasksViewModel
    private lateinit var vehicleRepository: VehicleRepository
    private lateinit var photosAdapter: TaskPhotosAdapter

    private var categoryMap = mapOf<String, Int>()
    private var vehiclesMap = mapOf<String, Int>()
    private var loadedTemplates = listOf<TemplateResponse>()
    private var vehiclesList = listOf<VehicleResponse>()

    private var currentVehicle: VehicleResponse? = null
    private var editingEntryId: Int? = null
    private var selectedVehicleId: Int? = null
    private var isEntrySavedLocally = false
    private var pendingTaskRequest: TaskRequest? = null

    private val pickMultipleMedia = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        if (uris.isNotEmpty()) {
            val remainingSlots = 10 - photosAdapter.photos.size
            uris.take(remainingSlots).forEach { uri -> photosAdapter.addPhoto(uri) }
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

    override fun onStart() {
        super.onStart()
        requireActivity().findViewById<View>(R.id.bottomNavigation)?.visibility = View.GONE
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initDependencies()
        initViews(view)
        setupPhotosAdapter()
        setupListeners(view)
        setupObservers()
        setupVehicleSelector()
        checkEditMode()

        ViewCompat.setOnApplyWindowInsetsListener(view) { v, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.ime() or WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, 0, 0, insets.bottom)
            WindowInsetsCompat.CONSUMED
        }

        viewModel.loadCategoriesAndTemplates()
    }

    /**
     * Initializes network and repository dependencies manually
     */
    private fun initDependencies() {
        val authRepository = AuthRepository(requireContext().applicationContext)
        val okHttpClient = okhttp3.OkHttpClient.Builder()
            .addInterceptor { chain ->
                val token = authRepository.getAccessToken()
                val requestBuilder = chain.request().newBuilder()
                if (!token.isNullOrEmpty()) requestBuilder.header("Authorization", "Bearer $token")
                chain.proceed(requestBuilder.build())
            }.build()

        val retrofit = retrofit2.Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(retrofit2.converter.gson.GsonConverterFactory.create())
            .build()

        vehicleRepository = VehicleRepository(retrofit.create(VehicleApi::class.java))
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                TasksViewModel(TasksRepository(retrofit.create(MaintenanceApi::class.java))) as T
        }
        viewModel = ViewModelProvider(this, factory)[TasksViewModel::class.java]
    }

    /**
     * Binds UI components to their view IDs
     * @param view The root view of the fragment
     */
    private fun initViews(view: View) {
        rvPhotos = view.findViewById(R.id.rvPhotos)
        llCustomFieldsContainer = view.findViewById(R.id.llCustomFieldsContainer)
        etTotalPrice = view.findViewById(R.id.etTotalPrice)
        etTitle = view.findViewById(R.id.etTitle)
        etDescription = view.findViewById(R.id.etDescription)
        etCategory = view.findViewById(R.id.etCategory)
        tilVehicleSelect = view.findViewById(R.id.tilVehicleSelect)
        actvVehicleSelect = view.findViewById(R.id.actvVehicleSelect)
        switchCompleted = view.findViewById(R.id.switchCompleted)
        etDateOrTarget = view.findViewById(R.id.etDate)
        etMileageOrTarget = view.findViewById(R.id.etMileage)
        etRepeatDistance = view.findViewById(R.id.etRepeatDistance)
        etRepeatTime = view.findViewById(R.id.etRepeatTime)
        actvRepeatTimeUnit = view.findViewById(R.id.actvRepeatTimeUnit)
        cbSaveAsTemplate = view.findViewById(R.id.cbSaveAsTemplate)
        btnFinalSave = view.findViewById(R.id.btnFinalSave)

        actvRepeatTimeUnit.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, arrayOf(getString(R.string.days), getString(R.string.months))))
        actvRepeatTimeUnit.setText(getString(R.string.months), false)
    }

    /**
     * Configures the RecyclerView and adapter for the photos
     */
    private fun setupPhotosAdapter() {
        photosAdapter = TaskPhotosAdapter(
            onAddClicked = { pickMultipleMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onPhotoClicked = { photo, index -> showFullscreenPhoto(photo, index) }
        )
        rvPhotos.adapter = photosAdapter
    }

    /**
     * Sets up click and switch listeners for UI components
     * @param view The root view
     */
    private fun setupListeners(view: View) {
        view.findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            if (isAdded) parentFragmentManager.popBackStack()
        }
        view.findViewById<MaterialButton>(R.id.btnAddField).setOnClickListener { addCustomField() }
        view.findViewById<MaterialButton>(R.id.btnLoadTemplate).setOnClickListener { showLoadTemplateDialog() }
        etCategory.setOnClickListener { showCategoryDialog() }
        btnFinalSave.setOnClickListener { onSaveClicked() }

        switchCompleted.setOnCheckedChangeListener { _, isCompleted -> updateDateAndMileageHints(view, isCompleted) }

        etDateOrTarget.setOnClickListener {
            val isCompleted = switchCompleted.isChecked
            val title = if (isCompleted) getString(R.string.execution_date) else getString(R.string.planned_date)
            showDatePicker(etDateOrTarget, title, restrictFuture = isCompleted)
        }
    }

    /**
     * Observes LiveData states from the ViewModel
     */
    private fun setupObservers() {
        viewModel.categories.observe(viewLifecycleOwner) { cats ->
            categoryMap = cats.associate { it.name to it.id }
            setInitialCategory(cats)
        }

        viewModel.categoryCreated.observe(viewLifecycleOwner) { newCat ->
            newCat?.let { etCategory.setText(it.name) }
        }

        viewModel.templates.observe(viewLifecycleOwner) { tpls ->
            loadedTemplates = tpls
            updateTemplateButtonVisibility()
        }

        viewModel.saveResult.observe(viewLifecycleOwner) { result ->
            handleSaveResult(result)
        }
    }

    /**
     * Updates field hints and sets default date depending on task completion status
     * @param view Root view
     * @param isCompleted True if the task is finished
     */
    private fun updateDateAndMileageHints(view: View, isCompleted: Boolean) {
        val tilDate = view.findViewById<TextInputLayout>(R.id.tilDate)
        val tilMileage = view.findViewById<TextInputLayout>(R.id.tilMileage)

        if (isCompleted) {
            tilDate.hint = getString(R.string.execution_date)
            tilMileage.hint = getString(R.string.execution_mileage)
            if (etDateOrTarget.text.isNullOrEmpty()) {
                etDateOrTarget.setText(SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date()))
            }
        } else {
            tilDate.hint = getString(R.string.planned_date)
            tilMileage.hint = getString(R.string.planned_mileage)
            if (editingEntryId == null) etDateOrTarget.setText("")
        }
    }

    /**
     * Pre-fills the category field if editing, or sets it to "Uncategorized"
     * @param cats List of available categories
     */
    private fun setInitialCategory(cats: List<CategoryResponse>) {
        if (editingEntryId != null) {
            val entryJson = arguments?.getString(ARG_ENTRY_JSON) ?: return
            val entry = Gson().fromJson(entryJson, TaskResponse::class.java)
            val catName = cats.find { it.id == entry.categoryId }?.name ?: getString(R.string.uncategorized)
            etCategory.setText(catName)
        } else if (etCategory.text.isNullOrEmpty()) {
            etCategory.setText(getString(R.string.uncategorized))
        }
    }

    /**
     * Appends a new custom dynamic field for parts/labor
     */
    private fun addCustomField() {
        val fieldView = LayoutInflater.from(requireContext()).inflate(R.layout.item_add_field_task, llCustomFieldsContainer, false)
        val etSubPrice = fieldView.findViewById<TextInputEditText>(R.id.etSubPrice)
        val btnRemove = fieldView.findViewById<ImageButton>(R.id.btnRemoveField)

        etSubPrice.doAfterTextChanged { calculateTotalSum() }
        btnRemove.setOnClickListener {
            llCustomFieldsContainer.removeView(fieldView)
            calculateTotalSum()
        }
        llCustomFieldsContainer.addView(fieldView)
    }

    /**
     * Recalculates the total price based on all added custom fields
     */
    private fun calculateTotalSum() {
        var total = 0.0
        for (i in 0 until llCustomFieldsContainer.childCount) {
            val fieldView = llCustomFieldsContainer.getChildAt(i)
            total += fieldView.findViewById<TextInputEditText>(R.id.etSubPrice).text.toString().toDoubleOrNull() ?: 0.0
        }
        if (total > 0) etTotalPrice.setText(if (total % 1 == 0.0) total.toInt().toString() else total.toString())
    }

    /**
     * Initializes the vehicle selector dropdown if enabled
     */
    private fun setupVehicleSelector() {
        tilVehicleSelect.visibility = if (arguments?.getBoolean(ARG_SHOW_VEHICLE_SELECTOR, false) == true) View.VISIBLE else View.GONE
        selectedVehicleId = arguments?.getInt(ARG_VEHICLE_ID)

        lifecycleScope.launch {
            val result = vehicleRepository.getVehicles()
            if (result is NetworkResult.Success) {
                vehiclesList = result.data ?: emptyList()
                vehiclesMap = vehiclesList.associate { "${it.make} ${it.model}" to it.id }

                actvVehicleSelect.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, vehiclesMap.keys.toList()))
                prefillSelectedVehicle()
            }
        }

        actvVehicleSelect.setOnItemClickListener { _, _, position, _ ->
            selectedVehicleId = vehiclesMap[actvVehicleSelect.adapter.getItem(position) as String]
            currentVehicle = vehiclesList.find { it.id == selectedVehicleId }
            tilVehicleSelect.error = null
            updateTemplateButtonVisibility()
        }
    }

    /**
     * Sets the default vehicle based on arguments
     */
    private fun prefillSelectedVehicle() {
        val currentId = selectedVehicleId ?: arguments?.getInt(ARG_VEHICLE_ID)
        if (currentId != null && currentId != 0) {
            val currentName = vehiclesMap.entries.find { it.value == currentId }?.key
            if (currentName != null) actvVehicleSelect.setText(currentName, false)
            selectedVehicleId = currentId
            currentVehicle = vehiclesList.find { it.id == currentId }
            updateTemplateButtonVisibility()
        }
    }

    /**
     * Configures the UI for editing if a task JSON was provided in arguments
     */
    private fun checkEditMode() {
        val entryJson = arguments?.getString(ARG_ENTRY_JSON) ?: return
        val entry = try { Gson().fromJson(entryJson, TaskResponse::class.java) } catch (e: Exception) { return }

        if (entry.id > 0) {
            editingEntryId = entry.id
            view?.findViewById<TextView>(R.id.tvScreenTitle)?.text = getString(R.string.edit_entry)
            btnFinalSave.text = getString(R.string.update_entry)
            cbSaveAsTemplate.visibility = View.GONE
        } else {
            editingEntryId = null
            view?.findViewById<TextView>(R.id.tvScreenTitle)?.text = getString(R.string.new_entry)
            btnFinalSave.text = getString(R.string.save_entry)
            cbSaveAsTemplate.visibility = View.VISIBLE
        }
        populateUiWithEntry(entry)
    }

    /**
     * Populates all inputs with data from the task being edited
     * @param entry The existing task data
     */
    private fun populateUiWithEntry(entry: TaskResponse) {
        etTitle.setText(entry.title)
        etDescription.setText(entry.description)
        if (entry.totalPrice > 0) etTotalPrice.setText(if (entry.totalPrice % 1 == 0.0) entry.totalPrice.toInt().toString() else entry.totalPrice.toString())

        switchCompleted.isChecked = entry.isCompleted
        if (entry.isCompleted) {
            entry.date?.let { etDateOrTarget.setText(formatIsoToDisplay(it)) }
            entry.mileage?.let { etMileageOrTarget.setText(it.toString()) }
        } else {
            entry.targetDate?.let { etDateOrTarget.setText(formatIsoToDisplay(it)) }
            entry.targetMileage?.let { etMileageOrTarget.setText(it.toString()) }
        }

        entry.repeatIntervalDistance?.let { etRepeatDistance.setText(it.toString()) }
        entry.repeatIntervalTime?.let { timeInDays ->
            if (timeInDays >= 30 && timeInDays % 30 == 0) {
                etRepeatTime.setText((timeInDays / 30).toString())
                actvRepeatTimeUnit.setText(getString(R.string.months), false)
            } else {
                etRepeatTime.setText(timeInDays.toString())
                actvRepeatTimeUnit.setText(getString(R.string.days), false)
            }
        }

        entry.customFields.forEach { subItem ->
            addCustomField()
            val lastView = llCustomFieldsContainer.getChildAt(llCustomFieldsContainer.childCount - 1)
            lastView.findViewById<TextInputEditText>(R.id.etSubName).setText(subItem.name)
            subItem.quantity?.let { lastView.findViewById<TextInputEditText>(R.id.etSubQuantity).setText(if (it % 1 == 0.0) it.toInt().toString() else it.toString()) }
            subItem.price?.let { lastView.findViewById<TextInputEditText>(R.id.etSubPrice).setText(if (it % 1 == 0.0) it.toInt().toString() else it.toString()) }
        }

        if (!entry.images.isNullOrEmpty()) {
            entry.images.forEach { imgDto -> photosAdapter.photos.add(TaskPhoto(remoteKey = imgDto.key, remoteUrl = imgDto.url)) }
            photosAdapter.notifyDataSetChanged()
        }
    }

    /**
     * Executes the main save flow when the save button is clicked
     */
    private fun onSaveClicked() {
        if (!validateInput()) return

        btnFinalSave.isEnabled = false
        val originalText = btnFinalSave.text
        btnFinalSave.text = getString(R.string.save)

        lifecycleScope.launch {
            try { uploadPhotosAndSave() }
            catch (e: Exception) { Toast.makeText(requireContext(), getString(R.string.error_occurred, e.message), Toast.LENGTH_SHORT).show() }
            finally {
                btnFinalSave.isEnabled = true
                btnFinalSave.text = originalText
            }
        }
    }

    /**
     * Validates required input fields before saving
     * @return True if inputs are valid, false otherwise
     */
    private fun validateInput(): Boolean {
        if (isEntrySavedLocally && editingEntryId == null) {
            Toast.makeText(requireContext(), getString(R.string.entry_already_saved), Toast.LENGTH_SHORT).show()
            return false
        }
        if (etTitle.text.toString().trim().isEmpty()) {
            etTitle.error = getString(R.string.enter_title)
            return false
        }
        if ((selectedVehicleId ?: arguments?.getInt(ARG_VEHICLE_ID) ?: 0) == 0) {
            tilVehicleSelect.error = getString(R.string.select_vehicle)
            return false
        }
        return true
    }

    /**
     * Handles uploading local photos and proceeding with the entry save
     */
    private suspend fun uploadPhotosAndSave() {
        val finalKeys = mutableListOf<String>()
        val localPhotos = photosAdapter.photos.filter { it.localUri != null }
        val remotePhotos = photosAdapter.photos.mapNotNull { it.remoteKey }

        finalKeys.addAll(remotePhotos)

        val uploadedKeys = uploadLocalPhotos(localPhotos)
        if (uploadedKeys == null) {
            Toast.makeText(requireContext(), getString(R.string.error_photo_upload), Toast.LENGTH_SHORT).show()
            return
        }

        finalKeys.addAll(uploadedKeys)
        startSaveFlow(finalKeys)
    }

    /**
     * Uploads local photos to S3 and collects their keys
     * @param localPhotos List of locally selected photos
     * @return List of generated remote S3 keys, or null if an error occurred
     */
    private suspend fun uploadLocalPhotos(localPhotos: List<TaskPhoto>): List<String>? {
        val uploadedKeys = mutableListOf<String>()
        for (photo in localPhotos) {
            val uploadDataResult = viewModel.getUploadUrl()
            if (uploadDataResult is NetworkResult.Success && uploadDataResult.data != null) {
                val success = uploadPhotoToS3(requireContext(), photo.localUri!!, uploadDataResult.data.uploadUrl)
                if (success) uploadedKeys.add(uploadDataResult.data.objectKey) else return null
            } else return null
        }
        return uploadedKeys
    }

    /**
     * Generates the API request object and determines whether to save as a template
     * @param finalS3Keys List of uploaded photo keys
     */
    private fun startSaveFlow(finalS3Keys: List<String>) {
        pendingTaskRequest = buildMaintenanceRequest(finalS3Keys)

        if (cbSaveAsTemplate.isChecked && editingEntryId == null) {
            val title = etTitle.text.toString().trim()
            val existingTemplate = getCompatibleTemplates().find { it.title.equals(title, ignoreCase = true) }

            if (existingTemplate != null) showTemplateConflictDialog(existingTemplate.id, title)
            else {
                saveTemplate(title, existingId = null)
                saveActualEntry()
            }
        } else {
            saveActualEntry()
        }
    }

    /**
     * Saves the final task entry via the ViewModel
     */
    private fun saveActualEntry() {
        val req = pendingTaskRequest ?: return
        if (editingEntryId != null) viewModel.updateEntry(editingEntryId!!, req)
        else viewModel.saveEntry(req)
    }

    /**
     * Processes the result of a save operation
     * @param result The network result response
     */
    private fun handleSaveResult(result: NetworkResult<Unit>) {
        when (result) {
            is NetworkResult.Success -> {
                Toast.makeText(requireContext(), getString(R.string.success_saved), Toast.LENGTH_SHORT).show()
                isEntrySavedLocally = true
                val req = pendingTaskRequest
                val hasIntervals = (req?.repeatIntervalTime != null || req?.repeatIntervalDistance != null)
                checkOdometerAndUpdateIfNeeded(req, hasIntervals)
            }
            is NetworkResult.Error -> Toast.makeText(requireContext(), getString(R.string.error_occurred, result.message), Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Compiles the UI fields into a structured TaskRequest
     * @param finalS3Keys Final list of remote image keys
     * @return Formatted TaskRequest object
     */
    private fun buildMaintenanceRequest(finalS3Keys: List<String>): TaskRequest {
        val isCompleted = switchCompleted.isChecked
        val isoDate = convertDateToIso(etDateOrTarget.text.toString())
        val mileageRaw = etMileageOrTarget.text.toString().toIntOrNull()

        val customFields = mutableListOf<AdditionalField>()
        for (i in 0 until llCustomFieldsContainer.childCount) {
            val fieldView = llCustomFieldsContainer.getChildAt(i)
            val name = fieldView.findViewById<TextInputEditText>(R.id.etSubName).text.toString().trim()
            val qty = fieldView.findViewById<TextInputEditText>(R.id.etSubQuantity).text.toString().toDoubleOrNull()
            val price = fieldView.findViewById<TextInputEditText>(R.id.etSubPrice).text.toString().toDoubleOrNull()
            if (name.isNotEmpty()) customFields.add(AdditionalField(name, qty, price))
        }

        val repeatTime = etRepeatTime.text.toString().toIntOrNull()?.let {
            if (actvRepeatTimeUnit.text.toString() == getString(R.string.months)) it * 30 else it
        }

        val selectedCat = etCategory.text.toString()
        val catId = if (selectedCat == getString(R.string.uncategorized)) null else categoryMap[selectedCat]

        return TaskRequest(
            vehicleId = selectedVehicleId ?: arguments?.getInt(ARG_VEHICLE_ID) ?: 0,
            categoryId = catId,
            title = etTitle.text.toString().trim(),
            description = etDescription.text.toString().trim().takeIf { it.isNotBlank() },
            totalPrice = etTotalPrice.text.toString().toDoubleOrNull() ?: 0.0,
            isCompleted = isCompleted,
            date = if (isCompleted) isoDate else null,
            mileage = if (isCompleted) mileageRaw else null,
            targetDate = if (!isCompleted) isoDate else null,
            targetMileage = if (!isCompleted) mileageRaw else null,
            repeatIntervalDistance = etRepeatDistance.text.toString().toIntOrNull(),
            repeatIntervalTime = repeatTime,
            customFields = customFields,
            images = finalS3Keys
        )
    }

    /**
     * Shows a dialog to select, add, or delete a category
     */
    private fun showCategoryDialog() {
        val catNames = mutableListOf(getString(R.string.uncategorized))
        catNames.addAll(categoryMap.keys)

        showSearchableDialog(
            title = getString(R.string.select_category),
            items = catNames,
            showAddBtn = true,
            onItemSelected = { selectedCat -> etCategory.setText(selectedCat) },
            onAddClicked = { showAddCategoryDialog() },
            onItemLongClicked = { catName, removeItemCallback ->
                if (catName != getString(R.string.uncategorized)) {
                    showDeleteCategoryDialog(catName, removeItemCallback)
                }
            }
        )
    }

    /**
     * Shows a dialog to pick an existing compatible template
     */
    private fun showLoadTemplateDialog() {
        val compatibleTpls = getCompatibleTemplates()
        if (compatibleTpls.isEmpty()) {
            Toast.makeText(requireContext(), getString(R.string.no_templates), Toast.LENGTH_SHORT).show()
            return
        }
        showSearchableDialog(
            title = getString(R.string.select_template),
            items = compatibleTpls.map { it.title },
            showAddBtn = false,
            onItemSelected = { selectedTitle -> compatibleTpls.find { it.title == selectedTitle }?.let { applyTemplate(it) } }
        )
    }

    /**
     * Reusable component to show a list of searchable items
     * @param title Title of the dialog
     * @param items List of strings to display
     * @param showAddBtn Whether to show the add new button
     * @param onItemSelected Callback when an item is selected
     * @param onAddClicked Callback when the add button is clicked
     * @param onItemLongClicked Callback when an item is long pressed
     */
    private fun showSearchableDialog(
        title: String, items: List<String>, showAddBtn: Boolean,
        onItemSelected: (String) -> Unit, onAddClicked: (() -> Unit)? = null,
        onItemLongClicked: ((String, (String) -> Unit) -> Unit)? = null
    ) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_searchable_list, null)
        val etSearchFilter = dialogView.findViewById<TextInputEditText>(R.id.etSearchFilter)
        val lvSearchable = dialogView.findViewById<ListView>(R.id.lvSearchable)
        val btnAddNewItem = dialogView.findViewById<MaterialButton>(R.id.btnAddNewItem)

        val mutableItems = items.toMutableList()
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, ArrayList(mutableItems))
        lvSearchable.adapter = adapter

        val primaryTextColor = requireContext().getColorFromAttr(R.attr.primaryTextColor)
        if (showAddBtn) {
            btnAddNewItem.visibility = View.VISIBLE
            btnAddNewItem.setTextColor(primaryTextColor)
            btnAddNewItem.iconTint = ColorStateList.valueOf(primaryTextColor)
        } else btnAddNewItem.visibility = View.GONE

        val customTitleView = TextView(requireContext()).apply {
            text = title
            typeface = ResourcesCompat.getFont(context, R.font.muli_bold)
            textSize = 20f
            setTextColor(primaryTextColor)
            setPadding(64, 64, 64, 16)
        }

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setCustomTitle(customTitleView)
            .setView(dialogView)
            .setNegativeButton(getString(R.string.cancel), null)
            .create()

        dialog.setOnShowListener { dialog.applyThemeColors(requireContext()) }

        etSearchFilter.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString()?.trim() ?: ""
                adapter.clear()
                if (query.isEmpty()) adapter.addAll(mutableItems) else adapter.addAll(mutableItems.filter { it.contains(query, ignoreCase = true) })
            }
        })

        lvSearchable.setOnItemClickListener { _, _, position, _ ->
            adapter.getItem(position)?.let {
                onItemSelected(it)
                dialog.dismiss()
            }
        }

        val removeItem: (String) -> Unit = { itemToRemove ->
            mutableItems.remove(itemToRemove)
            val query = etSearchFilter.text?.toString()?.trim() ?: ""
            adapter.clear()
            if (query.isEmpty()) adapter.addAll(mutableItems) else adapter.addAll(mutableItems.filter { it.contains(query, ignoreCase = true) })
        }

        lvSearchable.setOnItemLongClickListener { _, _, position, _ ->
            adapter.getItem(position)?.let { onItemLongClicked?.invoke(it, removeItem) }
            true
        }

        btnAddNewItem.setOnClickListener {
            dialog.dismiss()
            onAddClicked?.invoke()
        }

        dialog.show()
    }

    /**
     * Dialog to create a new category
     */
    private fun showAddCategoryDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_category_add, null)
        val til = dialogView.findViewById<TextInputLayout>(R.id.tilNewCategory)
        val et = dialogView.findViewById<TextInputEditText>(R.id.etNewCategory)

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.new_category))
            .setView(dialogView)
            .setPositiveButton(getString(R.string.create), null)
            .setNegativeButton(getString(R.string.cancel), null)
            .create()

        dialog.setOnShowListener {
            dialog.applyThemeColors(requireContext())
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val input = et.text.toString().trim()
                til.error = null
                if (input.isEmpty()) { til.error = getString(R.string.enter_title); return@setOnClickListener }
                if (categoryMap.keys.any { it.equals(input, ignoreCase = true) }) { til.error = getString(R.string.category_exists); return@setOnClickListener }

                viewModel.createCategory(input)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    /**
     * Confirms deletion of a specific category
     * @param categoryName The name of the category to delete
     * @param onCategoryDeleted Callback triggered upon deletion confirmation
     */
    private fun showDeleteCategoryDialog(categoryName: String, onCategoryDeleted: (String) -> Unit) {
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.deleting_a_category))
            .setMessage(getString(R.string.are_you_sure_delete, categoryName))
            .setPositiveButton(getString(R.string.delete)) { _, _ ->
                categoryMap[categoryName]?.let { id ->
                    viewModel.deleteCategory(id)
                    if (etCategory.text.toString() == categoryName) etCategory.setText(getString(R.string.uncategorized))
                    onCategoryDeleted(categoryName)
                }
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .create()

        dialog.setOnShowListener { dialog.applyThemeColors(requireContext()) }
        dialog.show()
    }

    /**
     * Shows conflict dialog if trying to save a template with an existing name
     * @param existingId ID of the template that already exists
     * @param conflictTitle The conflicting template name
     */
    private fun showTemplateConflictDialog(existingId: Int, conflictTitle: String) {
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.template_exists_title))
            .setMessage(getString(R.string.template_exists_message, conflictTitle))
            .setPositiveButton(getString(R.string.update)) { _, _ ->
                saveTemplate(conflictTitle, existingId = existingId)
                saveActualEntry()
            }
            .setNeutralButton(getString(R.string.new_name)) { _, _ -> showRenameTemplateDialog() }
            .setNegativeButton(getString(R.string.cancel), null)
            .create()

        dialog.setOnShowListener { dialog.applyThemeColors(requireContext()) }
        dialog.show()
    }

    /**
     * Prompts the user to rename the template before saving
     */
    private fun showRenameTemplateDialog() {
        val input = EditText(requireContext())
        input.hint = getString(R.string.enter_new_name)

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.new_name))
            .setView(input)
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isNotEmpty()) {
                    saveTemplate(newName)
                    saveActualEntry()
                } else Toast.makeText(requireContext(), getString(R.string.name_cannot_be_empty), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .create()

        dialog.setOnShowListener { dialog.applyThemeColors(requireContext()) }
        dialog.show()
    }

    /**
     * Dialog to automatically plan the next maintenance entry if intervals are set
     * @param req The completed task request containing interval data
     */
    private fun showAutoPlanDialog(req: TaskRequest) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_tasks_plan, null)
        val etPlanDate = dialogView.findViewById<TextInputEditText>(R.id.etPlanDate)
        val etPlanMileage = dialogView.findViewById<TextInputEditText>(R.id.etPlanMileage)

        if (req.date != null && req.repeatIntervalTime != null) {
            val sdfIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())
            sdfIso.parse(req.date)?.let {
                val cal = Calendar.getInstance().apply { time = it; add(Calendar.DAY_OF_YEAR, req.repeatIntervalTime) }
                etPlanDate.setText(SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(cal.time))
            }
        }
        if (req.mileage != null && req.repeatIntervalDistance != null) etPlanMileage.setText((req.mileage + req.repeatIntervalDistance).toString())

        etPlanDate.setOnClickListener { showDatePicker(etPlanDate, getString(R.string.planned_date)) }

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.plan_next_maintenance))
            .setView(dialogView)
            .setPositiveButton(getString(R.string.yes)) { _, _ ->
                val autoPlanReq = req.copy(
                    isCompleted = false, date = null, mileage = null,
                    targetDate = convertDateToIso(etPlanDate.text.toString()),
                    targetMileage = etPlanMileage.text.toString().toIntOrNull()
                )
                viewModel.saveEntry(autoPlanReq)
            }
            .setNegativeButton(getString(R.string.no)) { _, _ ->
                if (isAdded) parentFragmentManager.popBackStack()
            }
            .setNeutralButton(getString(R.string.cancel), null)
            .setCancelable(false)
            .create()

        dialog.setOnShowListener { dialog.applyThemeColors(requireContext()) }
        dialog.show()
    }

    /**
     * Suggests updating the vehicle's global odometer if the task mileage is higher
     * @param req The saved task request
     * @param hasIntervals Whether the task has repeat intervals set
     */
    private fun checkOdometerAndUpdateIfNeeded(req: TaskRequest?, hasIntervals: Boolean) {
        val enteredMileage = req?.mileage
        val currentOdometer = currentVehicle?.odometer ?: 0

        if (req != null && req.isCompleted && enteredMileage != null && enteredMileage > currentOdometer) {
            val dialog = MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.update_odometer_title))
                .setMessage(getString(R.string.update_odometer_message, enteredMileage, currentOdometer))
                .setPositiveButton(getString(R.string.yes)) { _, _ ->
                    lifecycleScope.launch {
                        vehicleRepository.updateOdometer(req.vehicleId, enteredMileage)
                        currentVehicle = currentVehicle?.copy(odometer = enteredMileage)
                        Toast.makeText(requireContext(), getString(R.string.odometer_updated), Toast.LENGTH_SHORT).show()
                        proceedToNextPostSaveStep(req, hasIntervals)
                    }
                }
                .setNegativeButton(getString(R.string.no)) { _, _ -> proceedToNextPostSaveStep(req, hasIntervals) }
                .setCancelable(false)
                .create()

            dialog.setOnShowListener { dialog.applyThemeColors(requireContext()) }
            dialog.show()
        } else proceedToNextPostSaveStep(req, hasIntervals)
    }

    private fun proceedToNextPostSaveStep(req: TaskRequest?, hasIntervals: Boolean) {
        if (req != null && req.isCompleted && hasIntervals && editingEntryId == null) {
            showAutoPlanDialog(req)
            pendingTaskRequest = null
        } else {
            if (isAdded) parentFragmentManager.popBackStack()
        }
    }

    /**
     * Opens a native DatePicker and populates the given input field with robust lifecycle checks
     */
    private fun showDatePicker(editText: TextInputEditText, title: String, restrictFuture: Boolean = false) {
        if (!isAdded || isDetached || host == null || isStateSaved) return
        if (childFragmentManager.findFragmentByTag("DATE_PICKER") != null) return

        val builder = MaterialDatePicker.Builder.datePicker()
            .setTitleText(title)
            .setSelection(MaterialDatePicker.todayInUtcMilliseconds())

        if (restrictFuture) {
            builder.setCalendarConstraints(CalendarConstraints.Builder().setValidator(DateValidatorPointBackward.now()).build())
        }

        builder.build().apply {
            addOnPositiveButtonClickListener { selection ->
                editText.setText(SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(selection)))
            }
            show(this@AddEditTaskFragment.childFragmentManager, "DATE_PICKER")
        }
    }

    /**
     * Displays a fullscreen view of a photo and handles photo deletion
     */
    private fun showFullscreenPhoto(photo: TaskPhoto, index: Int) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_fullscreen_photo, null)
        val fullscreenDialog = android.app.Dialog(requireContext(), android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        fullscreenDialog.setContentView(dialogView)

        val ivFullscreen = dialogView.findViewById<ImageView>(R.id.ivFullscreenPhoto)
        if (photo.localUri != null) Glide.with(requireContext()).load(photo.localUri).fitCenter().into(ivFullscreen)
        else if (photo.remoteUrl != null) Glide.with(requireContext()).load(photo.remoteUrl).fitCenter().into(ivFullscreen)

        dialogView.findViewById<ImageButton>(R.id.btnCloseFullscreen).setOnClickListener { fullscreenDialog.dismiss() }

        dialogView.findViewById<ImageButton>(R.id.btnDeletePhoto).setOnClickListener {
            val deleteDialog = MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.delete_photo_title))
                .setMessage(getString(R.string.delete_photo_message))
                .setPositiveButton(getString(R.string.delete)) { _, _ ->
                    photosAdapter.removePhoto(index)
                    fullscreenDialog.dismiss()
                }
                .setNegativeButton(getString(R.string.cancel), null)
                .create()

            deleteDialog.setOnShowListener { deleteDialog.applyThemeColors(requireContext()) }
            deleteDialog.show()
        }
        fullscreenDialog.show()
    }

    /**
     * Utility method to generate TemplateRequest and post it to ViewModel
     * @param templateTitle Name of the template
     * @param existingId Database ID if updating
     */
    private fun saveTemplate(templateTitle: String, existingId: Int? = null) {
        val selectedCat = etCategory.text.toString()
        val catId = if (selectedCat == getString(R.string.uncategorized)) null else categoryMap[selectedCat]

        val templateFields = pendingTaskRequest?.customFields?.map { AdditionalField(name = it.name, quantity = null, price = null) } ?: emptyList()

        val req = TemplateRequest(
            title = templateTitle,
            description = etDescription.text.toString().trim().takeIf { it.isNotBlank() },
            categoryId = catId,
            isCompleted = switchCompleted.isChecked,
            repeatIntervalDistance = etRepeatDistance.text.toString().toIntOrNull(),
            repeatIntervalTime = etRepeatTime.text.toString().toIntOrNull()?.let { if (actvRepeatTimeUnit.text.toString() == getString(R.string.months)) it * 30 else it },
            customFields = templateFields,
            compatibleTransports = emptyList(), compatibleFuels = emptyList(), compatibleTransmissions = emptyList()
        )

        if (existingId != null) viewModel.updateTemplate(existingId, req) else viewModel.saveTemplate(req)
    }

    private fun getCompatibleTemplates(): List<TemplateResponse> {
        val vehicle = currentVehicle ?: return emptyList()
        return loadedTemplates.filter { t ->
            val safeTransports = t.compatibleTransports ?: emptyList()
            val safeFuels = t.compatibleFuels ?: emptyList()
            val safeGears = t.compatibleTransmissions ?: emptyList()

            val transMatch = safeTransports.isEmpty() || safeTransports.contains(vehicle.transportTypeId)
            val fuelMatch = safeFuels.isEmpty() || safeFuels.contains(vehicle.fuelTypeId)
            val gearMatch = safeGears.isEmpty() || safeGears.contains(vehicle.transmissionTypeId)
            transMatch && fuelMatch && gearMatch
        }
    }

    private fun applyTemplate(template: TemplateResponse) {
        etTitle.setText(template.title)
        template.description?.let { etDescription.setText(it) }

        val categoryName = categoryMap.entries.find { it.value == template.categoryId }?.key ?: getString(R.string.uncategorized)
        etCategory.setText(categoryName)
        switchCompleted.isChecked = template.isCompleted

        template.repeatIntervalDistance?.let { etRepeatDistance.setText(it.toString()) }
        template.repeatIntervalTime?.let { timeInDays ->
            if (timeInDays >= 30 && timeInDays % 30 == 0) {
                etRepeatTime.setText((timeInDays / 30).toString())
                actvRepeatTimeUnit.setText(getString(R.string.months), false)
            } else {
                etRepeatTime.setText(timeInDays.toString())
                actvRepeatTimeUnit.setText(getString(R.string.days), false)
            }
        }

        llCustomFieldsContainer.removeAllViews()
        template.customFields?.forEach { subItem ->
            addCustomField()
            val lastView = llCustomFieldsContainer.getChildAt(llCustomFieldsContainer.childCount - 1)
            lastView.findViewById<TextInputEditText>(R.id.etSubName).setText(subItem.name)
            subItem.quantity?.let { lastView.findViewById<TextInputEditText>(R.id.etSubQuantity).setText(if (it % 1 == 0.0) it.toInt().toString() else it.toString()) }
            subItem.price?.let { lastView.findViewById<TextInputEditText>(R.id.etSubPrice).setText(if (it % 1 == 0.0) it.toInt().toString() else it.toString()) }
        }
        calculateTotalSum()
    }

    private fun updateTemplateButtonVisibility() {
        val btnLoadTemplate = view?.findViewById<MaterialButton>(R.id.btnLoadTemplate)
        if (getCompatibleTemplates().isNotEmpty() && editingEntryId == null) btnLoadTemplate?.visibility = View.VISIBLE
        else btnLoadTemplate?.visibility = View.GONE
    }

    private fun convertDateToIso(dateStr: String?): String? {
        if (dateStr.isNullOrBlank()) return null
        return try {
            val parsedDate = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).parse(dateStr.lowercase())
            parsedDate?.let { SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault()).format(it) }
        } catch (e: Exception) { null }
    }

    private fun formatIsoToDisplay(isoString: String): String {
        if (isoString.length >= 10) {
            return try {
                val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(isoString.take(10))
                date?.let { SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(it) } ?: isoString
            } catch (e: Exception) { isoString }
        }
        return isoString
    }

    private fun Context.getColorFromAttr(attr: Int): Int {
        val typedValue = TypedValue()
        theme.resolveAttribute(attr, typedValue, true)
        return typedValue.data
    }

    private fun AlertDialog.applyThemeColors(context: Context) {
        val bgColor = context.getColorFromAttr(R.attr.backgroundColor)
        val primaryTextColor = context.getColorFromAttr(R.attr.primaryTextColor)

        window?.decorView?.background?.setTint(bgColor)
        getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(primaryTextColor)
        getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(primaryTextColor)
        getButton(AlertDialog.BUTTON_NEUTRAL)?.setTextColor(primaryTextColor)
        findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.setTextColor(primaryTextColor)
        findViewById<TextView>(android.R.id.message)?.setTextColor(primaryTextColor)
    }

    companion object {
        private const val ARG_VEHICLE_ID = "vehicle_id"
        private const val ARG_ENTRY_JSON = "entry_json"
        private const val ARG_SHOW_VEHICLE_SELECTOR = "show_vehicle_selector"

        fun newInstance(vehicleId: Int, entryJson: String? = null, showVehicleSelector: Boolean = false): AddEditTaskFragment {
            return AddEditTaskFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_VEHICLE_ID, vehicleId)
                    putBoolean(ARG_SHOW_VEHICLE_SELECTOR, showVehicleSelector)
                    entryJson?.let { putString(ARG_ENTRY_JSON, it) }
                }
            }
        }
    }

}