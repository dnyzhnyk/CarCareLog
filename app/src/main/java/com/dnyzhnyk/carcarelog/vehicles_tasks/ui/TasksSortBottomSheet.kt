package com.dnyzhnyk.carcarelog.vehicles_tasks.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.RadioGroup
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_filter_sort.SortDirection
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_filter_sort.SortField
import com.google.android.material.bottomsheet.BottomSheetDialogFragment

/**
 * A bottom sheet dialog that allows users to select sorting criteria and direction
 * @property currentField The currently applied sorting field
 * @property currentDirection The currently applied sorting direction
 * @property onSortApplied Callback triggered when the user confirms their selection
 */
class TasksSortBottomSheet(
    private val currentField: SortField,
    private val currentDirection: SortDirection,
    private val onSortApplied: (SortField, SortDirection) -> Unit
) : BottomSheetDialogFragment() {

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.dialog_tasks_sort, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val rgField = view.findViewById<RadioGroup>(R.id.rgSortField)
        val rgDirection = view.findViewById<RadioGroup>(R.id.rgSortDirection)
        val btnApply = view.findViewById<Button>(R.id.btnApplySort)

        setupInitialSelection(rgField, rgDirection)

        btnApply.setOnClickListener {
            val selectedField = getSelectedField(rgField.checkedRadioButtonId)
            val selectedDirection = getSelectedDirection(rgDirection.checkedRadioButtonId)

            onSortApplied(selectedField, selectedDirection)
            dismiss()
        }
    }

    /**
     * Pre-selects the radio buttons based on the current sorting state
     */
    private fun setupInitialSelection(rgField: RadioGroup, rgDirection: RadioGroup) {
        val fieldId = when (currentField) {
            SortField.DATE -> R.id.rbSortDate
            SortField.URGENCY -> R.id.rbSortUrgency
            SortField.PRICE -> R.id.rbSortPrice
            SortField.NAME -> R.id.rbSortName
        }
        rgField.check(fieldId)

        val directionId = when (currentDirection) {
            SortDirection.ASC -> R.id.rbSortAsc
            SortDirection.DESC -> R.id.rbSortDesc
        }
        rgDirection.check(directionId)
    }

    /**
     * Maps the selected RadioButton ID to a [SortField]
     */
    private fun getSelectedField(checkedId: Int): SortField {
        return when (checkedId) {
            R.id.rbSortUrgency -> SortField.URGENCY
            R.id.rbSortPrice -> SortField.PRICE
            R.id.rbSortName -> SortField.NAME
            else -> SortField.DATE
        }
    }

    /**
     * Maps the selected RadioButton ID to a [SortDirection]
     */
    private fun getSelectedDirection(checkedId: Int): SortDirection {
        return if (checkedId == R.id.rbSortDesc) {
            SortDirection.DESC
        } else {
            SortDirection.ASC
        }
    }

}