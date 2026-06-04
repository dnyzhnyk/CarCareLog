package com.dnyzhnyk.carcarelog.vehicles_tasks.ui

import android.content.Context
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.dnyzhnyk.carcarelog.BuildConfig
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.auth.data.repository.AuthRepository
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import com.dnyzhnyk.carcarelog.vehicles_garage.data.network.VehicleApi
import com.dnyzhnyk.carcarelog.vehicles_garage.data.repository.VehicleRepository
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_filter_sort.FilterState
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskRequest
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_filter_sort.SortDirection
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_filter_sort.SortField
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.AdditionalField
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.network.MaintenanceApi
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.repository.TasksRepository
import com.dnyzhnyk.carcarelog.vehicles_tasks.presentation.TasksViewModel
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.gson.Gson
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Fragment responsible for displaying, sorting, filtering, and managing maintenance tasks for a specific vehicle
 */
class TasksFragment : Fragment(R.layout.fragment_tasks_vehicle) {

    private lateinit var viewModel: TasksViewModel
    private lateinit var vehicleRepository: VehicleRepository

    private var allEntries = listOf<TaskResponse>()
    private var categoryMap = mapOf<Int, String>()

    private var currentSortField = SortField.URGENCY
    private var currentSortDirection = SortDirection.ASC
    private var currentFilter = FilterState()

    private var vehicleId: Int = 0
    private var currentMileage: Int = 0

    private lateinit var etSearch: TextInputEditText
    private lateinit var btnFilter: ImageButton
    private lateinit var btnSort: ImageButton
    private lateinit var btnAdd: ImageButton
    private lateinit var tvEmptyState: TextView

    private val adapter = AllTasksAdapter { entry, action ->
        when (action) {
            AllTasksAdapter.MenuItemType.DETAILS -> {
                val entryJson = Gson().toJson(entry)
                val fragment = TaskDetailsFragment.newInstance(vehicleId, entryJson, currentMileage)
                requireActivity().supportFragmentManager.beginTransaction()
                    .replace(R.id.main_fragment_container, fragment)
                    .addToBackStack(null)
                    .commit()
            }
            AllTasksAdapter.MenuItemType.EDIT -> {
                val entryJson = Gson().toJson(entry)
                val fragment = AddEditTaskFragment.newInstance(vehicleId, entryJson)
                requireActivity().supportFragmentManager.beginTransaction()
                    .replace(R.id.main_fragment_container, fragment)
                    .addToBackStack(null)
                    .commit()
            }
            AllTasksAdapter.MenuItemType.DELETE -> showDeleteConfirmDialog(entry)
            AllTasksAdapter.MenuItemType.COMPLETE -> showCompleteTaskDialog(entry)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        vehicleId = arguments?.getInt(ARG_VEHICLE_ID) ?: return
        currentMileage = arguments?.getInt(ARG_CURRENT_MILEAGE) ?: 0

        adapter.vehicleOdometerMap = mapOf(vehicleId to currentMileage)

        val recyclerView = view.findViewById<RecyclerView>(R.id.recyclerView)
        tvEmptyState = view.findViewById(R.id.tvEmptyState)
        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        recyclerView.adapter = adapter

        etSearch = view.findViewById(R.id.etSearch)
        btnFilter = view.findViewById(R.id.btnFilter)
        btnSort = view.findViewById(R.id.btnSort)
        btnAdd = view.findViewById(R.id.btnAdd)

        setupViewModel()
        setupListeners()

        viewModel.loadEntries(vehicleId)
    }

    private fun setupListeners() {
        viewModel.entries.observe(viewLifecycleOwner) { entries ->
            allEntries = entries.filter { !it.isCompleted }
            applyFiltersAndSort()
        }

        etSearch.addTextChangedListener { text ->
            currentFilter.searchQuery = text?.toString()?.trim() ?: ""
            applyFiltersAndSort()
        }

        btnSort.setOnClickListener { showSortDialog() }
        btnFilter.setOnClickListener { showFilterDialog() }

        btnAdd.setOnClickListener {
            val fragment = AddEditTaskFragment.newInstance(vehicleId)
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.main_fragment_container, fragment)
                .addToBackStack(null)
                .commit()
        }
    }

    /**
     * Dialog to mark a task as completed, capturing execution date and mileage
     */
    private fun showCompleteTaskDialog(entry: TaskResponse) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_tasks_complete, null)
        val etDate = dialogView.findViewById<TextInputEditText>(R.id.etCompleteDate)
        val etMileage = dialogView.findViewById<TextInputEditText>(R.id.etCompleteMileage)

        etDate.setText(SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date()))
        entry.targetMileage?.let { etMileage.setText(it.toString()) }

        etDate.setOnClickListener { showDatePicker(etDate, getString(R.string.execution_date)) }

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.complete_task_title))
            .setView(dialogView)
            .setPositiveButton(getString(R.string.complete), null)
            .setNegativeButton(getString(R.string.cancel), null)
            .create()

        dialog.setOnShowListener {
            dialog.applyThemeColors(requireContext())
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val dateStr = etDate.text.toString().trim()
                val mileageStr = etMileage.text.toString().trim()

                if (dateStr.isEmpty()) {
                    etDate.error = getString(R.string.required_field)
                    return@setOnClickListener
                }

                val mileage = mileageStr.toIntOrNull()

                if (mileage != null && mileage > currentMileage) {
                    showMileageUpdateDialog(entry, dateStr, mileage, dialog)
                } else {
                    completeTask(entry, dateStr, mileage)
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }

    /**
     * Dialog asking to update vehicle odometer if the task mileage is greater
     */
    private fun showMileageUpdateDialog(entry: TaskResponse, dateStr: String, mileage: Int, parentDialog: AlertDialog) {
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.update_odometer_title))
            .setMessage(getString(R.string.update_odometer_message_inline, mileage, currentMileage))
            .setPositiveButton(getString(R.string.yes)) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    vehicleRepository.updateOdometer(entry.vehicleId, mileage)
                    currentMileage = mileage
                    adapter.vehicleOdometerMap = mapOf(vehicleId to currentMileage)
                    completeTask(entry, dateStr, mileage)
                    parentDialog.dismiss()
                }
            }
            .setNegativeButton(getString(R.string.no)) { _, _ ->
                completeTask(entry, dateStr, mileage)
                parentDialog.dismiss()
            }
            .setNeutralButton(getString(R.string.cancel), null)
            .setCancelable(false)
            .create()

        dialog.setOnShowListener { dialog.applyThemeColors(requireContext()) }
        dialog.show()
    }

    /**
     * Dialog confirming the deletion of a specific task
     */
    private fun showDeleteConfirmDialog(entry: TaskResponse) {
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.delete_task_title))
            .setMessage(getString(R.string.delete_task_message, entry.title))
            .setPositiveButton(getString(R.string.delete)) { _, _ ->
                viewModel.deleteEntry(entry.id)
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .create()

        dialog.setOnShowListener { dialog.applyThemeColors(requireContext()) }
        dialog.show()
    }

    /**
     * Shows a standard date picker
     */
    private fun showDatePicker(editText: TextInputEditText, title: String) {
        val constraintsBuilder = CalendarConstraints.Builder()
            .setValidator(DateValidatorPointBackward.now())

        val datePicker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(title)
            .setSelection(MaterialDatePicker.todayInUtcMilliseconds())
            .setCalendarConstraints(constraintsBuilder.build())
            .build()

        datePicker.addOnPositiveButtonClickListener { selection ->
            val sdf = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
            editText.setText(sdf.format(Date(selection)))
            editText.error = null
        }
        datePicker.show(parentFragmentManager, "DATE_PICKER")
    }

    private fun completeTask(entry: TaskResponse, dateStr: String, mileage: Int?) {
        val isoDate = convertDateToIso(dateStr)

        val request = TaskRequest(
            vehicleId = entry.vehicleId,
            categoryId = entry.categoryId,
            title = entry.title,
            description = entry.description,
            totalPrice = entry.totalPrice,
            isCompleted = true,
            date = isoDate,
            mileage = mileage,
            targetDate = null,
            targetMileage = null,
            repeatIntervalDistance = entry.repeatIntervalDistance,
            repeatIntervalTime = entry.repeatIntervalTime,
            customFields = entry.customFields.map { AdditionalField(it.name, it.quantity, it.price) },
            images = entry.images?.map { it.key } ?: emptyList()
        )

        viewModel.updateEntry(entry.id, request)
    }

    private fun convertDateToIso(dateStr: String): String? {
        if (dateStr.isBlank()) return null
        return try {
            val inputFormat = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
            val parsedDate = inputFormat.parse(dateStr.lowercase())
            val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())
            parsedDate?.let { isoFormat.format(it) }
        } catch (e: Exception) {
            null
        }
    }

    private fun applyFiltersAndSort() {
        val query = currentFilter.searchQuery

        var processedList = allEntries.filter { entry ->
            val matchesSearch = query.isEmpty() ||
                    entry.title.contains(query, ignoreCase = true) ||
                    (entry.description?.contains(query, ignoreCase = true) == true) ||
                    entry.customFields.any { it.name.contains(query, ignoreCase = true) }

            val matchesCategory = currentFilter.selectedCategoryIds == null ||
                    currentFilter.selectedCategoryIds!!.contains(entry.categoryId)

            matchesSearch && matchesCategory
        }

        processedList = processedList.sortedWith(Comparator { a, b ->
            val result = when (currentSortField) {
                SortField.NAME -> a.title.compareTo(b.title, ignoreCase = true)
                SortField.PRICE -> a.totalPrice.compareTo(b.totalPrice)
                SortField.DATE -> {
                    val dateA = a.targetDate ?: a.date ?: ""
                    val dateB = b.targetDate ?: b.date ?: ""
                    dateA.compareTo(dateB)
                }
                SortField.URGENCY -> {
                    val urgencyA = calculateUrgency(a, currentMileage)
                    val urgencyB = calculateUrgency(b, currentMileage)
                    urgencyA.compareTo(urgencyB)
                }
            }
            if (currentSortDirection == SortDirection.DESC) -result else result
        })

        adapter.submitList(processedList)
        tvEmptyState.visibility = if (processedList.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun calculateUrgency(entry: TaskResponse, currentMileage: Int): Double {
        var daysRemaining = Double.MAX_VALUE
        var equivalentDaysFromMiles = Double.MAX_VALUE

        entry.targetDate?.let { dateIso ->
            try {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val targetTime = sdf.parse(dateIso.take(10))?.time ?: 0L
                val currentTime = System.currentTimeMillis()
                daysRemaining = (targetTime - currentTime) / (1000 * 60 * 60 * 24).toDouble()
            } catch (e: Exception) {}
        }

        if (entry.targetMileage != null && currentMileage > 0) {
            val milesLeft = (entry.targetMileage - currentMileage).toDouble()
            equivalentDaysFromMiles = milesLeft / 30.0
        }

        return minOf(daysRemaining, equivalentDaysFromMiles)
    }

    private fun showSortDialog() {
        val bottomSheet = TasksSortBottomSheet(
            currentField = currentSortField,
            currentDirection = currentSortDirection
        ) { field, direction ->
            currentSortField = field
            currentSortDirection = direction
            applyFiltersAndSort()
        }
        bottomSheet.show(parentFragmentManager, "SortBottomSheet")
    }

    private fun showFilterDialog() {
        val uniqueCategoryIdsInList = allEntries.map { it.categoryId }.toSet()

        val availableCategories = uniqueCategoryIdsInList.map { id ->
            if (id == null) {
                null to getString(R.string.uncategorized)
            } else {
                id to (categoryMap[id] ?: getString(R.string.category_id, id))
            }
        }.sortedBy { it.first != null }

        if (availableCategories.isEmpty()) return

        val bottomSheet = TasksFilterBottomSheet(
            availableCategories = availableCategories,
            initiallySelectedIds = currentFilter.selectedCategoryIds
        ) { selectedIds ->
            currentFilter.selectedCategoryIds = if (selectedIds.size == availableCategories.size) null else selectedIds
            applyFiltersAndSort()
        }
        bottomSheet.show(parentFragmentManager, "FilterBottomSheet")
    }

    private fun setupViewModel() {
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

        val repository = TasksRepository(retrofit.create(MaintenanceApi::class.java))
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                TasksViewModel(repository) as T
        }
        viewModel = ViewModelProvider(this, factory)[TasksViewModel::class.java]

        viewModel.categories.observe(viewLifecycleOwner) { cats ->
            categoryMap = cats.associate { it.id to it.name }
        }
        viewModel.loadCategoriesAndTemplates()

        viewModel.saveResult.observe(viewLifecycleOwner) { result ->
            if (result is NetworkResult.Success) {
                viewModel.loadAllEntries()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (vehicleId != 0) {
            viewModel.loadEntries(vehicleId)
        }
    }

    /**
     * Extension helper to resolve theme attribute colors safely
     */
    private fun Context.getColorFromAttr(attr: Int): Int {
        val typedValue = TypedValue()
        theme.resolveAttribute(attr, typedValue, true)
        return typedValue.data
    }

    /**
     * Applies custom theme colors to the AlertDialog components to match the app's dark/light modes
     */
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
        private const val ARG_CURRENT_MILEAGE = "current_mileage"

        fun newInstance(vehicleId: Int, currentMileage: Int): TasksFragment {
            return TasksFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_VEHICLE_ID, vehicleId)
                    putInt(ARG_CURRENT_MILEAGE, currentMileage)
                }
            }
        }
    }

}