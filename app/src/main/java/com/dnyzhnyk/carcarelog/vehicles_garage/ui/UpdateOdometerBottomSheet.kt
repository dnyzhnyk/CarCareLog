package com.dnyzhnyk.carcarelog.vehicles_garage.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.ProgressBar
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.VehicleResponse
import com.dnyzhnyk.carcarelog.vehicles_garage.data.repository.VehicleRepository
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch

/**
 * Bottom sheet dialog for updating the odometer reading of a selected vehicle
 * @property repository Repository for vehicle data operations
 * @property preselectedVehicleId Optional ID to automatically select a vehicle upon opening
 * @property isAfterCreation Flag indicating if the sheet was opened immediately after creating a new vehicle
 */
class UpdateOdometerBottomSheet(
    private val repository: VehicleRepository,
    private val preselectedVehicleId: Int? = null,
    private val isAfterCreation: Boolean = false
) : BottomSheetDialogFragment() {

    private var vehiclesList: List<VehicleResponse> = emptyList()
    private var selectedVehicle: VehicleResponse? = null

    private lateinit var actvSelect: AutoCompleteTextView
    private lateinit var etOld: TextInputEditText
    private lateinit var etNew: TextInputEditText
    private lateinit var tilNew: TextInputLayout
    private lateinit var btnSave: MaterialButton
    private lateinit var pb: ProgressBar

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.dialog_vehicles_odometer, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initViews(view)
        setupListeners()
        loadVehicles()
    }

    /**
     * Initializes UI component references
     * @param view The root view of the bottom sheet
     */
    private fun initViews(view: View) {
        actvSelect = view.findViewById(R.id.actvVehicleSelect)
        etOld = view.findViewById(R.id.etOldOdometer)
        etNew = view.findViewById(R.id.etNewOdometer)
        tilNew = view.findViewById(R.id.tilNewOdometer)
        btnSave = view.findViewById(R.id.btnSaveOdometer)
        pb = view.findViewById(R.id.pbOdometerLoading)
    }

    /**
     * Sets up click and item selection listeners for the UI components
     */
    private fun setupListeners() {
        actvSelect.setOnItemClickListener { _, _, position, _ ->
            selectedVehicle = vehiclesList[position]
            etOld.setText(selectedVehicle?.odometer.toString())
            etNew.setText(selectedVehicle?.odometer.toString())
            tilNew.error = null
        }

        btnSave.setOnClickListener {
            validateAndSave()
        }
    }

    /**
     * Fetches the list of vehicles from the repository and populates the dropdown
     */
    private fun loadVehicles() {
        viewLifecycleOwner.lifecycleScope.launch {
            setLoadingState(true)

            val result = repository.getVehicles()
            setLoadingState(false)

            if (result is NetworkResult.Success) {
                vehiclesList = result.data
                populateDropdown()
                applyPreselection()
            }
        }
    }

    /**
     * Toggles the UI loading state, enabling or disabling the save button
     * @param isLoading True if data is currently loading, false otherwise
     */
    private fun setLoadingState(isLoading: Boolean) {
        pb.visibility = if (isLoading) View.VISIBLE else View.GONE
        btnSave.isEnabled = !isLoading
    }

    /**
     * Populates the AutoCompleteTextView with the retrieved vehicle names
     */
    private fun populateDropdown() {
        val carNames = vehiclesList.map { "${it.make} ${it.model}" }
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, carNames)
        actvSelect.setAdapter(adapter)
    }

    /**
     * Automatically selects a vehicle based on the constructor parameters
     */
    private fun applyPreselection() {
        if (vehiclesList.isEmpty()) return

        val targetVehicle = when {
            isAfterCreation -> vehiclesList.maxByOrNull { it.id }
            preselectedVehicleId != null -> vehiclesList.find { it.id == preselectedVehicleId }
            else -> null
        }

        targetVehicle?.let { vehicle ->
            selectedVehicle = vehicle
            actvSelect.setText("${vehicle.make} ${vehicle.model}", false)
            etOld.setText(vehicle.odometer.toString())
            etNew.setText(vehicle.odometer.toString())
        }
    }

    /**
     * Validates user input and proceeds with the update or displays warnings/errors
     */
    private fun validateAndSave() {
        val vehicle = selectedVehicle
        if (vehicle == null) {
            Toast.makeText(context, getString(R.string.error_select_vehicle), Toast.LENGTH_SHORT).show()
            return
        }

        val newOdoStr = etNew.text.toString().trim()
        if (newOdoStr.isEmpty()) {
            tilNew.error = getString(R.string.error_enter_odometer)
            return
        }

        val newOdo = newOdoStr.toInt()
        val oldOdo = vehicle.odometer

        if (newOdo < oldOdo) {
            showWarningDialog(vehicle.id, newOdo)
        } else {
            updateOdometerRequest(vehicle.id, newOdo)
        }
    }

    /**
     * Shows a warning dialog if the user attempts to enter an odometer value lower than the current one
     * @param vehicleId The ID of the selected vehicle
     * @param newOdo The newly inputted odometer value
     */
    private fun showWarningDialog(vehicleId: Int, newOdo: Int) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.dialog_title_warning))
            .setMessage(getString(R.string.dialog_message_odometer_lower, newOdo))
            .setPositiveButton(getString(R.string.btn_yes_update)) { _, _ ->
                updateOdometerRequest(vehicleId, newOdo)
            }
            .setNegativeButton(getString(R.string.btn_cancel)) { dialog, _ ->
                dialog.dismiss()
            }
            .show()
    }

    /**
     * Executes the network request to update the vehicle's odometer reading
     * @param vehicleId The ID of the target vehicle
     * @param newOdometer The new odometer value to be saved
     */
    private fun updateOdometerRequest(vehicleId: Int, newOdometer: Int) {
        viewLifecycleOwner.lifecycleScope.launch {
            setLoadingState(true)

            val result = repository.updateOdometer(vehicleId, newOdometer)
            setLoadingState(false)

            when (result) {
                is NetworkResult.Success -> {
                    Toast.makeText(requireContext(), getString(R.string.msg_odometer_updated), Toast.LENGTH_SHORT).show()
                    parentFragmentManager.setFragmentResult("odometer_updated", Bundle())
                    dismiss()
                }
                is NetworkResult.Error -> {
                    Toast.makeText(requireContext(), getString(R.string.error_prefix, result.message), Toast.LENGTH_LONG).show()
                }
            }
        }
    }

}