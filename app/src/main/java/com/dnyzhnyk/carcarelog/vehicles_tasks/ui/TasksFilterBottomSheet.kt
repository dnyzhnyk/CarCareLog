package com.dnyzhnyk.carcarelog.vehicles_tasks.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import com.dnyzhnyk.carcarelog.R
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.checkbox.MaterialCheckBox

class TasksFilterBottomSheet(
    private val availableCategories: List<Pair<Int?, String>>,
    private val initiallySelectedIds: Set<Int?>?,
    private val onFilterApplied: (Set<Int?>) -> Unit
) : BottomSheetDialogFragment() {

    private val checkBoxes = mutableMapOf<Int?, MaterialCheckBox>()
    private var isUpdatingAll = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.dialog_tasks_filter, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val cbSelectAll = view.findViewById<MaterialCheckBox>(R.id.cbSelectAll)
        val llContainer = view.findViewById<LinearLayout>(R.id.llCategoriesContainer)
        val btnApply = view.findViewById<Button>(R.id.btnApplyFilter)

        availableCategories.forEach { (id, name) ->
            val checkBox = MaterialCheckBox(requireContext()).apply {
                text = name
                isChecked = initiallySelectedIds == null || initiallySelectedIds.contains(id)

                buttonTintList = ContextCompat.getColorStateList(requireContext(), R.color.checkbox_tint)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            checkBox.setOnCheckedChangeListener { _, _ ->
                if (!isUpdatingAll) {
                    val allChecked = checkBoxes.values.all { it.isChecked }
                    isUpdatingAll = true
                    cbSelectAll.isChecked = allChecked
                    isUpdatingAll = false
                }
            }

            llContainer.addView(checkBox)
            checkBoxes[id] = checkBox
        }

        cbSelectAll.isChecked = checkBoxes.values.all { it.isChecked }

        cbSelectAll.setOnCheckedChangeListener { _, isChecked ->
            if (!isUpdatingAll) {
                isUpdatingAll = true
                checkBoxes.values.forEach { it.isChecked = isChecked }
                isUpdatingAll = false
            }
        }

        btnApply.setOnClickListener {
            val selectedIds = checkBoxes.filterValues { it.isChecked }.keys.toSet()
            onFilterApplied(selectedIds)
            dismiss()
        }
    }

}