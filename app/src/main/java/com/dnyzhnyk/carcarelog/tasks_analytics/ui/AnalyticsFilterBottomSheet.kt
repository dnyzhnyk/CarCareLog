package com.dnyzhnyk.carcarelog.tasks_analytics.ui

import android.content.Context
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.util.Pair
import androidx.lifecycle.ViewModelProvider
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.tasks_analytics.presentation.AnalyticsViewModel
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.datepicker.MaterialDatePicker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A bottom sheet dialog that allows users to filter analytics data by a specific date range and selected expense categories
 */
class AnalyticsFilterBottomSheet : BottomSheetDialogFragment() {

    private val viewModel: AnalyticsViewModel by lazy {
        ViewModelProvider(requireParentFragment())[AnalyticsViewModel::class.java]
    }

    private var selectedStartDate: Long? = null
    private var selectedEndDate: Long? = null

    private lateinit var tvSelectedDates: TextView
    private lateinit var btnClearDates: MaterialButton
    private lateinit var cgCategoriesFilter: ChipGroup

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.dialog_analytics_filter, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (view.parent as? View)?.setBackgroundColor(android.graphics.Color.TRANSPARENT)

        initViews(view)
        restoreCurrentFilterState()
        setupListeners(view)
    }

    /**
     * Binds UI components to their view references
     * @param view The root view of the bottom sheet
     */
    private fun initViews(view: View) {
        tvSelectedDates = view.findViewById(R.id.tvSelectedDates)
        btnClearDates = view.findViewById(R.id.btnClearDates)
        cgCategoriesFilter = view.findViewById(R.id.cgCategoriesFilter)
    }

    /**
     * Restores the previously applied filter parameters from the ViewModel and updates the UI accordingly
     */
    private fun restoreCurrentFilterState() {
        val currentFilter = viewModel.currentFilter.value
        selectedStartDate = currentFilter.dateFromMillis
        selectedEndDate = currentFilter.dateToMillis

        updateDateText()
        setupCategoryChips(currentFilter.selectedCategoryIds)
    }

    /**
     * Configures click listeners for user interaction elements
     * @param view The root view of the bottom sheet
     */
    private fun setupListeners(view: View) {
        view.findViewById<View>(R.id.btnSelectDates).setOnClickListener {
            openDateRangePicker()
        }

        btnClearDates.setOnClickListener {
            selectedStartDate = null
            selectedEndDate = null
            updateDateText()
        }

        view.findViewById<View>(R.id.btnApplyFilter).setOnClickListener {
            applyAndClose()
        }
    }

    /**
     * Dynamically generates and adds selectable chips for each available maintenance category
     * @param selectedCategoryIds The list of category IDs that were previously selected
     */
    private fun setupCategoryChips(selectedCategoryIds: List<Int>?) {
        val categories = viewModel.allCategories

        val selectedColor = requireContext().getColorFromAttr(R.attr.primaryColor)
        val unselectedColor = requireContext().getColorFromAttr(R.attr.backgroundColor)
        val strokeColor = requireContext().getColorFromAttr(R.attr.contrastTextColor)
        val textColor = requireContext().getColorFromAttr(R.attr.contrastTextColor)

        val chipStates = android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(selectedColor, unselectedColor)
        )

        categories.forEach { cat ->
            val chip = Chip(requireContext()).apply {
                ensureAccessibleTouchTarget(0)
                setTextColor(textColor)
                chipBackgroundColor = chipStates
                chipStrokeColor = android.content.res.ColorStateList.valueOf(strokeColor)
                chipStrokeWidth = 2f
                id = View.generateViewId()
                tag = cat.id
                text = cat.name
                isCheckable = true
                isChecked = selectedCategoryIds == null || selectedCategoryIds.contains(cat.id)
            }
            cgCategoriesFilter.addView(chip)
        }
    }

    /**
     * Opens the date range picker to allow the user to select a specific start and end date for filtering
     */
    private fun openDateRangePicker() {
        val builder = MaterialDatePicker.Builder.dateRangePicker()
            .setTitleText(getString(R.string.select_the_period))

        if (selectedStartDate != null && selectedEndDate != null) {
            builder.setSelection(Pair(selectedStartDate, selectedEndDate))
        }

        val picker = builder.build()
        picker.addOnPositiveButtonClickListener { selection ->
            selectedStartDate = selection.first
            selectedEndDate = selection.second
            updateDateText()
        }
        picker.show(childFragmentManager, "DATE_RANGE_PICKER")
    }

    /**
     * Constructs a new filter based on the current UI state and pushes it to the ViewModel
     */
    private fun applyAndClose() {
        val finalCategories = getSelectedCategoryIds()
        val currentFilter = viewModel.currentFilter.value

        val newFilter = currentFilter.copy(
            dateFromMillis = selectedStartDate,
            dateToMillis = selectedEndDate,
            selectedCategoryIds = finalCategories
        )

        viewModel.updateFilter(newFilter)
        dismiss()
    }

    /**
     * Parses the current ChipGroup state to determine which category IDs are selected
     * @return A list of selected category IDs, or null if all/none are selected
     */
    private fun getSelectedCategoryIds(): List<Int>? {
        val selectedCatIds = mutableListOf<Int>()

        for (id in cgCategoriesFilter.checkedChipIds) {
            val chip = cgCategoriesFilter.findViewById<Chip>(id)
            (chip?.tag as? Int)?.let { selectedCatIds.add(it) }
        }

        return if (selectedCatIds.isEmpty() || selectedCatIds.size == viewModel.allCategories.size) {
            null
        } else {
            selectedCatIds
        }
    }

    /**
     * Updates the date indicator text based on the currently selected start and end dates
     */
    private fun updateDateText() {
        if (selectedStartDate != null && selectedEndDate != null) {
            val sdf = SimpleDateFormat("dd.MM.yy", Locale.getDefault())
            val start = sdf.format(Date(selectedStartDate!!))
            val end = sdf.format(Date(selectedEndDate!!))

            tvSelectedDates.text = "$start - $end"
            btnClearDates.visibility = View.VISIBLE
        } else {
            tvSelectedDates.text = getString(R.string.all_history)
            btnClearDates.visibility = View.GONE
        }
    }

    /**
     * Extension function to easily resolve color attributes from the current theme
     * @param attr The theme attribute to resolve
     * @return The resolved color value as an Int
     */
    private fun Context.getColorFromAttr(attr: Int): Int {
        val typedValue = TypedValue()
        theme.resolveAttribute(attr, typedValue, true)
        return typedValue.data
    }

}