package com.dnyzhnyk.carcarelog.tasks_templates.ui

import android.content.Context
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.res.ResourcesCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.tasks_templates.presentation.TemplateDraft
import com.dnyzhnyk.carcarelog.tasks_templates.presentation.TemplateUiEvent
import com.dnyzhnyk.carcarelog.tasks_templates.presentation.TemplatesViewModel
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types.FuelType
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types.TransmissionType
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types.TransportType
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateResponse
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.gson.Gson
import kotlinx.coroutines.launch

/**
 * Fragment responsible for creating and editing Task Templates
 */
class TemplateAddEditFragment : Fragment(R.layout.fragment_templates_add_edit) {

    private val viewModel: TemplatesViewModel by lazy {
        (requireActivity() as TemplatesActivity).viewModel
    }

    private var editingTemplate: TemplateResponse? = null
    private var categoryMap = mapOf<String, Int>()

    private lateinit var llCustomFieldsContainer: LinearLayout
    private lateinit var actvCategory: AutoCompleteTextView
    private lateinit var actvRepeatTimeUnit: AutoCompleteTextView
    private lateinit var etTemplateTitle: TextInputEditText
    private lateinit var cgTransports: ChipGroup
    private lateinit var cgFuels: ChipGroup
    private lateinit var cgTransmissions: ChipGroup

    companion object {
        private const val ARG_TEMPLATE = "arg_template"

        fun newInstance(template: TemplateResponse?): TemplateAddEditFragment {
            return TemplateAddEditFragment().apply {
                if (template != null) {
                    arguments = Bundle().apply { putString(ARG_TEMPLATE, Gson().toJson(template)) }
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initViews(view)
        setupTimeUnits()
        setupChips()
        handleArguments(view)
        setupObservers()

        view.findViewById<ImageButton>(R.id.btnBack).setOnClickListener { parentFragmentManager.popBackStack() }
        view.findViewById<View>(R.id.btnAddField).setOnClickListener { addCustomField() }
        actvCategory.setOnClickListener { showCategoryDialog() }
        view.findViewById<View>(R.id.btnSaveTemplate).setOnClickListener { sendDraftToViewModel(view) }
    }

    /**
     * Binds UI components to their respective layout IDs
     */
    private fun initViews(view: View) {
        llCustomFieldsContainer = view.findViewById(R.id.llCustomFieldsContainer)
        actvCategory = view.findViewById(R.id.actvCategory)
        actvRepeatTimeUnit = view.findViewById(R.id.actvRepeatTimeUnit)
        etTemplateTitle = view.findViewById(R.id.etTemplateTitle)
        cgTransports = view.findViewById(R.id.cgTransports)
        cgFuels = view.findViewById(R.id.cgFuels)
        cgTransmissions = view.findViewById(R.id.cgTransmissions)
    }

    /**
     * Parses incoming arguments to determine if the fragment is in edit or create mode
     */
    private fun handleArguments(view: View) {
        val json = arguments?.getString(ARG_TEMPLATE)
        if (json != null) {
            editingTemplate = Gson().fromJson(json, TemplateResponse::class.java)
            view.findViewById<TextView>(R.id.tvEditTitle).text = getString(R.string.editing_a_template)
            view.findViewById<ImageButton>(R.id.btnDeleteTemplate).apply {
                visibility = View.VISIBLE
                setOnClickListener { showDeleteConfirmationDialog() }
            }
            populateData(view)
        } else {
            view.findViewById<ImageButton>(R.id.btnDeleteTemplate).visibility = View.GONE
        }
    }

    /**
     * Sets up ViewModel observers for categories and one-time UI events
     */
    private fun setupObservers() {
        viewModel.categories.observe(viewLifecycleOwner) { cats ->
            categoryMap = cats.associate { it.name to it.id }
            editingTemplate?.categoryId?.let { id ->
                val name = cats.find { it.id == id }?.name
                if (name != null) actvCategory.setText(name, false)
            }
        }

        viewModel.categoryCreated.observe(viewLifecycleOwner) { newCat ->
            newCat?.let { actvCategory.setText(it.name, false) }
        }
        viewModel.loadCategories()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiEvent.collect { handleUiEvent(it) }
            }
        }
    }

    /**
     * Handles one-time navigation and error events from the ViewModel
     */
    private fun handleUiEvent(event: TemplateUiEvent) {
        when (event) {
            is TemplateUiEvent.NavigateBack -> parentFragmentManager.popBackStack()
            is TemplateUiEvent.ShowConflictDialog -> showConflictDialog()
            is TemplateUiEvent.ShowTitleError -> etTemplateTitle.error = getString(event.messageResId)
            is TemplateUiEvent.ShowError -> { }
        }
    }

    /**
     * Configures the dropdown for repeat time units
     */
    private fun setupTimeUnits() {
        val timeUnits = arrayOf(getString(R.string.days), getString(R.string.months))
        actvRepeatTimeUnit.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, timeUnits))
        actvRepeatTimeUnit.setText(getString(R.string.months), false)
    }

    /**
     * Generates and populates filter chips for transports, fuels, and transmissions
     */
    private fun setupChips() {
        val primaryColor = requireContext().getColorFromAttr(R.attr.primaryColor)
        val unselectedColor = requireContext().getColorFromAttr(R.attr.backgroundColor)
        val strokeColor = requireContext().getColorFromAttr(R.attr.primaryTextColor)
        val textColor = requireContext().getColorFromAttr(R.attr.primaryTextColor)

        val chipStates = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(primaryColor, unselectedColor)
        )

        TransportType.entries.forEach { type -> cgTransports.addView(createStyledChip(getString(type.nameResId), type.id, textColor, strokeColor, chipStates)) }
        FuelType.entries.filter { it.id != 9 }.forEach { type -> cgFuels.addView(createStyledChip(getString(type.nameResId), type.id, textColor, strokeColor, chipStates)) }
        TransmissionType.entries.forEach { type -> cgTransmissions.addView(createStyledChip(getString(type.nameResId), type.id, textColor, strokeColor, chipStates)) }
    }

    /**
     * Creates a styled Choice Chip dynamically
     * @return A styled [Chip] view
     */
    private fun createStyledChip(text: String, tagId: Int, textColor: Int, strokeColor: Int, chipStates: ColorStateList): Chip {
        return Chip(requireContext()).apply {
            ensureAccessibleTouchTarget(0)
            setTextColor(textColor)
            chipBackgroundColor = chipStates
            chipStrokeColor = ColorStateList.valueOf(strokeColor)
            chipStrokeWidth = 2f
            id = View.generateViewId()
            tag = tagId
            this.text = text
            isCheckable = true
        }
    }

    /**
     * Populates the UI fields with data from the existing template during edit mode
     */
    private fun populateData(view: View) {
        val template = editingTemplate ?: return
        etTemplateTitle.setText(template.title)
        template.description?.let { view.findViewById<TextInputEditText>(R.id.etTemplateDesc).setText(it) }
        view.findViewById<MaterialSwitch>(R.id.switchCompleted).isChecked = template.isCompleted

        template.repeatIntervalDistance?.let { view.findViewById<TextInputEditText>(R.id.etRepeatDistance).setText(it.toString()) }
        template.repeatIntervalTime?.let { timeInDays ->
            if (timeInDays >= 30 && timeInDays % 30 == 0) {
                view.findViewById<TextInputEditText>(R.id.etRepeatTime).setText((timeInDays / 30).toString())
                actvRepeatTimeUnit.setText(getString(R.string.months), false)
            } else {
                view.findViewById<TextInputEditText>(R.id.etRepeatTime).setText(timeInDays.toString())
                actvRepeatTimeUnit.setText(getString(R.string.days), false)
            }
        }

        template.customFields?.forEach { subItem -> addCustomField(subItem.name) }

        checkChipsByTags(cgTransports, template.compatibleTransports)
        checkChipsByTags(cgFuels, template.compatibleFuels)
        checkChipsByTags(cgTransmissions, template.compatibleTransmissions)
    }

    /**
     * Marks specific chips as checked based on a list of active tags
     */
    private fun checkChipsByTags(group: ChipGroup, tags: List<Int>?) {
        tags?.forEach { tagId ->
            for (i in 0 until group.childCount) {
                val chip = group.getChildAt(i) as? Chip
                if ((chip?.tag as? Int) == tagId) chip.isChecked = true
            }
        }
    }

    /**
     * Extracts a list of tag IDs from the currently checked chips in a group
     */
    private fun getCheckedTags(group: ChipGroup): List<Int> {
        return group.checkedChipIds.mapNotNull { id -> (group.findViewById<Chip>(id)?.tag as? Int) }
    }

    /**
     * Dynamically adds a new custom text field row to the UI
     * @param prefillName Optional text to pre-fill the field with
     */
    private fun addCustomField(prefillName: String = "") {
        val fieldView = layoutInflater.inflate(R.layout.item_add_field_template, llCustomFieldsContainer, false)
        fieldView.findViewById<TextInputEditText>(R.id.etSubName).setText(prefillName)
        fieldView.findViewById<ImageButton>(R.id.btnRemoveField).setOnClickListener {
            llCustomFieldsContainer.removeView(fieldView)
        }
        llCustomFieldsContainer.addView(fieldView)
    }

    /**
     * Gathers all user input into a [TemplateDraft] and sends it to the ViewModel for validation
     */
    private fun sendDraftToViewModel(view: View) {
        val selectedCatName = actvCategory.text.toString()
        val catId = if (selectedCatName == getString(R.string.uncategorized)) null else categoryMap[selectedCatName]

        val customFields = mutableListOf<String>()
        for (i in 0 until llCustomFieldsContainer.childCount) {
            val fieldView = llCustomFieldsContainer.getChildAt(i)
            val name = fieldView.findViewById<TextInputEditText>(R.id.etSubName).text.toString().trim()
            if (name.isNotEmpty()) customFields.add(name)
        }

        val draft = TemplateDraft(
            id = editingTemplate?.id,
            title = etTemplateTitle.text.toString().trim(),
            description = view.findViewById<TextInputEditText>(R.id.etTemplateDesc).text.toString().trim().takeIf { it.isNotBlank() },
            categoryId = catId,
            isCompleted = view.findViewById<MaterialSwitch>(R.id.switchCompleted).isChecked,
            repeatDistance = view.findViewById<TextInputEditText>(R.id.etRepeatDistance).text.toString().toIntOrNull(),
            repeatTime = view.findViewById<TextInputEditText>(R.id.etRepeatTime).text.toString().toIntOrNull(),
            isTimeUnitMonths = actvRepeatTimeUnit.text.toString() == getString(R.string.months),
            customFieldsNames = customFields,
            transports = getCheckedTags(cgTransports),
            fuels = getCheckedTags(cgFuels),
            transmissions = getCheckedTags(cgTransmissions)
        )

        viewModel.validateAndSaveTemplate(draft)
    }

    /**
     * Displays a dialog for selecting, adding, or deleting a category
     */
    private fun showCategoryDialog() {
        val catNames = mutableListOf(getString(R.string.uncategorized))
        catNames.addAll(categoryMap.keys)

        showSearchableDialog(
            title = getString(R.string.select_a_category),
            items = catNames,
            showAddBtn = true,
            onItemSelected = { selectedCat -> actvCategory.setText(selectedCat, false) },
            onAddClicked = { showAddCategoryDialog() },
            onItemLongClicked = { catName, removeItemCallback ->
                if (catName != getString(R.string.uncategorized)) {
                    showDeleteCategoryDialog(catName, removeItemCallback)
                }
            }
        )
    }

    /**
     * Reusable component to show a list of searchable items in an AlertDialog
     */
    private fun showSearchableDialog(
        title: String,
        items: MutableList<String>,
        showAddBtn: Boolean,
        onItemSelected: (String) -> Unit,
        onAddClicked: (() -> Unit)?,
        onItemLongClicked: ((String, (String) -> Unit) -> Unit)?
    ) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_searchable_list, null)
        val etSearchFilter = dialogView.findViewById<TextInputEditText>(R.id.etSearchFilter)
        val lvSearchable = dialogView.findViewById<ListView>(R.id.lvSearchable)
        val btnAddNewItem = dialogView.findViewById<MaterialButton>(R.id.btnAddNewItem)
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, items.toMutableList())
        lvSearchable.adapter = adapter

        val primaryTextColor = requireContext().getColorFromAttr(R.attr.primaryTextColor)

        if (showAddBtn) {
            btnAddNewItem.visibility = View.VISIBLE
            btnAddNewItem.setTextColor(primaryTextColor)
            btnAddNewItem.iconTint = ColorStateList.valueOf(primaryTextColor)
        } else {
            btnAddNewItem.visibility = View.GONE
        }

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
                if (query.isEmpty()) adapter.addAll(items)
                else adapter.addAll(items.filter { it.contains(query, ignoreCase = true) })
            }
        })

        lvSearchable.setOnItemClickListener { _, _, position, _ ->
            adapter.getItem(position)?.let {
                onItemSelected(it)
                dialog.dismiss()
            }
        }

        val removeItem: (String) -> Unit = { itemToRemove ->
            items.remove(itemToRemove)
            val query = etSearchFilter.text?.toString()?.trim() ?: ""
            adapter.clear()
            if (query.isEmpty()) adapter.addAll(items) else adapter.addAll(items.filter { it.contains(query, ignoreCase = true) })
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
     * Displays an input dialog to create a new category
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

                if (input.isEmpty()) {
                    til.error = getString(R.string.enter_the_name)
                    return@setOnClickListener
                }
                if (categoryMap.keys.any { it.equals(input, ignoreCase = true) }) {
                    til.error = getString(R.string.category_exists)
                    return@setOnClickListener
                }

                viewModel.createCategory(input)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    /**
     * Displays a confirmation dialog to delete a specific category
     */
    private fun showDeleteCategoryDialog(categoryName: String, onCategoryDeleted: (String) -> Unit) {
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.deleting_a_category))
            .setMessage(getString(R.string.are_you_sure_delete, categoryName))
            .setPositiveButton(getString(R.string.delete)) { _, _ ->
                categoryMap[categoryName]?.let { id ->
                    viewModel.deleteCategory(id)
                    if (actvCategory.text.toString() == categoryName) {
                        actvCategory.setText(getString(R.string.uncategorized), false)
                    }
                    onCategoryDeleted(categoryName)
                }
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .create()

        dialog.setOnShowListener { dialog.applyThemeColors(requireContext()) }
        dialog.show()
    }

    /**
     * Shows a warning dialog if the user attempts to create a duplicate template
     */
    private fun showConflictDialog() {
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.template_conflict))
            .setMessage(getString(R.string.template_exists))
            .setPositiveButton(getString(R.string.ok), null)
            .create()

        dialog.setOnShowListener { dialog.applyThemeColors(requireContext()) }
        dialog.show()
    }

    /**
     * Displays a confirmation dialog before deleting the currently edited template
     */
    private fun showDeleteConfirmationDialog() {
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.deleting_a_template))
            .setMessage(getString(R.string.delete_templeta_question))
            .setPositiveButton(getString(R.string.delete)) { _, _ ->
                editingTemplate?.id?.let { viewModel.deleteTemplate(it) }
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .create()

        dialog.setOnShowListener { dialog.applyThemeColors(requireContext()) }
        dialog.show()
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

}