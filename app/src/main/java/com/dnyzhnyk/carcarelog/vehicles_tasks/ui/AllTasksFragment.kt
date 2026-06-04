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
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.TextInputEditText
import com.google.gson.Gson
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Fragment responsible for displaying all tasks across all vehicles
 */
class AllTasksFragment : Fragment(R.layout.fragment_tasks_all) {

    private lateinit var viewModel: TasksViewModel
    private lateinit var vehicleRepository: VehicleRepository

    private var allEntriesFromServer = listOf<TaskResponse>()
    private var categoryMap = mapOf<Int, String>()
    private var vehicleOdometerMap = mutableMapOf<Int, Int>()

    private var isShowingHistory = false

    private var currentSortField = SortField.URGENCY
    private var currentSortDirection = SortDirection.ASC
    private var currentFilter = FilterState()

    private lateinit var etSearch: TextInputEditText
    private lateinit var tvEmptyState: TextView

    private val adapter = AllTasksAdapter { entry, action ->
        when (action) {
            AllTasksAdapter.MenuItemType.EDIT -> openEditTaskFragment(entry)
            AllTasksAdapter.MenuItemType.DETAILS -> openTaskDetailsFragment(entry)
            AllTasksAdapter.MenuItemType.DELETE -> showDeleteConfirmDialog(entry)
            AllTasksAdapter.MenuItemType.COMPLETE -> showCompleteTaskDialog(entry)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initViews(view)
        setupViewModel()
        setupTabLayout(view)
        setupListeners(view)
    }

    override fun onResume() {
        super.onResume()
        loadVehiclesAndTasks()
    }

    /**
     * Binds UI components and configures the RecyclerView
     */
    private fun initViews(view: View) {
        val recyclerView = view.findViewById<RecyclerView>(R.id.recyclerView)
        tvEmptyState = view.findViewById(R.id.tvEmptyState)
        etSearch = view.findViewById(R.id.etSearch)

        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        recyclerView.adapter = adapter
    }

    /**
     * Initializes view listeners and observers for UI elements
     */
    private fun setupListeners(view: View) {
        etSearch.addTextChangedListener { text ->
            currentFilter.searchQuery = text?.toString()?.trim() ?: ""
            applyFiltersAndSort()
        }

        view.findViewById<ImageButton>(R.id.btnSort).setOnClickListener { showSortDialog() }
        view.findViewById<ImageButton>(R.id.btnFilter).setOnClickListener { showFilterDialog() }

        view.findViewById<ImageButton>(R.id.btnAdd).setOnClickListener {
            val fragment = AddEditTaskFragment.newInstance(0, null, showVehicleSelector = true)
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.main_fragment_container, fragment)
                .addToBackStack(null)
                .commit()
        }

        viewModel.entries.observe(viewLifecycleOwner) { entries ->
            allEntriesFromServer = entries
            applyFiltersAndSort()
        }
    }

    /**
     * Configures the tab layout and forces visual synchronization
     */
    private fun setupTabLayout(view: View) {
        val tabLayout = view.findViewById<TabLayout>(R.id.tabLayout)
        val targetTabPosition = if (isShowingHistory) 1 else 0
        if (tabLayout.selectedTabPosition != targetTabPosition) {
            tabLayout.getTabAt(targetTabPosition)?.select()
        }

        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                isShowingHistory = (tab?.position == 1)

                if (isShowingHistory) {
                    currentSortField = SortField.DATE
                    currentSortDirection = SortDirection.DESC
                } else {
                    currentSortField = SortField.URGENCY
                    currentSortDirection = SortDirection.ASC
                }
                applyFiltersAndSort()
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })
    }

    /**
     * Fetches the user's vehicles to map their names and odometers, then loads the tasks
     */
    private fun loadVehiclesAndTasks() {
        viewLifecycleOwner.lifecycleScope.launch {
            val result = vehicleRepository.getVehicles()
            if (result is NetworkResult.Success) {
                val vehicles = result.data

                val namesMap = vehicles.associate { it.id to (it.name ?: "${it.make} ${it.model}") }
                adapter.vehiclesMap = namesMap

                vehicles.forEach { vehicle -> vehicleOdometerMap[vehicle.id] = vehicle.odometer }
                adapter.vehicleOdometerMap = vehicleOdometerMap

                viewModel.loadAllEntries()
            }
        }
    }

    /**
     * Applies the current search query, category filters, and sorting preferences to the displayed list
     */
    private fun applyFiltersAndSort() {
        val query = currentFilter.searchQuery

        val tabEntries = allEntriesFromServer.filter { it.isCompleted == isShowingHistory }

        var processedList = tabEntries.filter { entry ->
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
                    val dateA = (if (isShowingHistory) a.date else a.targetDate) ?: ""
                    val dateB = (if (isShowingHistory) b.date else b.targetDate) ?: ""
                    dateA.compareTo(dateB)
                }
                SortField.URGENCY -> {
                    val urgencyA = calculateUrgency(a)
                    val urgencyB = calculateUrgency(b)
                    urgencyA.compareTo(urgencyB)
                }
            }
            if (currentSortDirection == SortDirection.DESC) -result else result
        })

        adapter.submitList(processedList)
        tvEmptyState.visibility = if (processedList.isEmpty()) View.VISIBLE else View.GONE
    }

    /**
     * Computes a task's urgency based on either remaining days or remaining mileage
     */
    private fun calculateUrgency(entry: TaskResponse): Double {
        var daysRemaining = Double.MAX_VALUE
        var equivalentDaysFromMiles = Double.MAX_VALUE

        entry.targetDate?.let { dateIso ->
            try {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val targetTime = sdf.parse(dateIso.take(10))?.time ?: 0L
                daysRemaining = (targetTime - System.currentTimeMillis()) / (1000 * 60 * 60 * 24).toDouble()
            } catch (e: Exception) {}
        }

        val currentMileage = vehicleOdometerMap[entry.vehicleId] ?: 0
        if (entry.targetMileage != null && currentMileage > 0) {
            val milesLeft = (entry.targetMileage - currentMileage).toDouble()
            equivalentDaysFromMiles = milesLeft / 30.0
        }

        return minOf(daysRemaining, equivalentDaysFromMiles)
    }

    private fun openEditTaskFragment(entry: TaskResponse) {
        val entryJson = Gson().toJson(entry)
        val fragment = AddEditTaskFragment.newInstance(entry.vehicleId, entryJson)
        requireActivity().supportFragmentManager.beginTransaction()
            .replace(R.id.main_fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }

    private fun openTaskDetailsFragment(entry: TaskResponse) {
        val entryJsonStr = Gson().toJson(entry)
        val vehicleMileage = vehicleOdometerMap[entry.vehicleId] ?: 0

        val fragment = TaskDetailsFragment.newInstance(
            vehicleId = entry.vehicleId,
            entryJson = entryJsonStr,
            currentMileage = vehicleMileage
        )

        requireActivity().supportFragmentManager.beginTransaction()
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out, android.R.anim.fade_in, android.R.anim.fade_out)
            .replace(R.id.main_fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }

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
        val uniqueCategoryIdsInList = allEntriesFromServer.filter { it.isCompleted == isShowingHistory }.map { it.categoryId }.toSet()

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

    /**
     * Initiates the task completion process, prompting the user for execution date and mileage
     */
    private fun showCompleteTaskDialog(entry: TaskResponse) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_tasks_complete, null)
        val etDate = dialogView.findViewById<TextInputEditText>(R.id.etCompleteDate)
        val etMileage = dialogView.findViewById<TextInputEditText>(R.id.etCompleteMileage)

        val sdf = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
        etDate.setText(sdf.format(Date()))
        entry.targetMileage?.let { etMileage.setText(it.toString()) }

        etDate.setOnClickListener {
            if (!isAdded || isDetached || host == null || isStateSaved) return@setOnClickListener
            if (childFragmentManager.findFragmentByTag("DATE_PICKER") != null) return@setOnClickListener

            val constraintsBuilder = CalendarConstraints.Builder().setValidator(DateValidatorPointBackward.now())
            val datePicker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(getString(R.string.execution_date))
                .setSelection(MaterialDatePicker.todayInUtcMilliseconds())
                .setCalendarConstraints(constraintsBuilder.build())
                .build()

            datePicker.addOnPositiveButtonClickListener { selection ->
                etDate.setText(sdf.format(Date(selection)))
                etDate.error = null
            }
            datePicker.show(childFragmentManager, "DATE_PICKER")
        }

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
                val currentOdometer = vehicleOdometerMap[entry.vehicleId] ?: 0

                if (mileage != null && mileage > currentOdometer) {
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
     * Secondary dialog checking if the vehicle's odometer should be updated based on the newly entered task mileage
     */
    private fun showMileageUpdateDialog(entry: TaskResponse, dateStr: String, mileage: Int, parentDialog: AlertDialog) {
        val currentOdometer = vehicleOdometerMap[entry.vehicleId] ?: 0
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.update_odometer_title))
            .setMessage(getString(R.string.update_odometer_message_inline, mileage, currentOdometer))
            .setPositiveButton(getString(R.string.yes)) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    vehicleRepository.updateOdometer(entry.vehicleId, mileage)
                    vehicleOdometerMap[entry.vehicleId] = mileage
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
     * Modifies the TaskRequest to flag it as completed, mapping necessary custom fields
     */
    private fun completeTask(entry: TaskResponse, dateStr: String, mileage: Int?) {
        val isoDate = try {
            val inputFormat = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
            val parsedDate = inputFormat.parse(dateStr.lowercase())
            val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())
            parsedDate?.let { isoFormat.format(it) }
        } catch (e: Exception) { null }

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

    /**
     * Bootstraps the required ViewModels and Repositories via Retrofit OkHttp clients
     */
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
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T = TasksViewModel(repository) as T
        }
        viewModel = ViewModelProvider(this, factory)[TasksViewModel::class.java]

        viewModel.categories.observe(viewLifecycleOwner) { cats ->
            categoryMap = cats.associate { it.id to it.name }
        }
        viewModel.loadCategoriesAndTemplates()

        viewModel.saveResult.observe(viewLifecycleOwner) { result ->
            if (result is NetworkResult.Success) {
                loadVehiclesAndTasks()
            }
        }
    }

    /**
     * Resolves the desired theme color attribute
     */
    private fun Context.getColorFromAttr(attr: Int): Int {
        val typedValue = TypedValue()
        theme.resolveAttribute(attr, typedValue, true)
        return typedValue.data
    }

    /**
     * Restyles material dialogs dynamically with theme colors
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

}