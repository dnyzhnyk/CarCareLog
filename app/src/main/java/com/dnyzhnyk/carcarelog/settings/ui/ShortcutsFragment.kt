package com.dnyzhnyk.carcarelog.settings.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.View
import android.widget.ArrayAdapter
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.main.ui.MainActivity
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateResponse
import com.dnyzhnyk.carcarelog.settings.presentation.SettingsViewModel
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.gson.Gson
import kotlinx.coroutines.launch

/**
 * Fragment responsible for managing and creating Android home screen shortcuts
 */
class ShortcutsFragment : Fragment(R.layout.fragment_shortcuts) {

    /**
     * Constants defining intent actions and extra keys for shortcut routing
     */
    companion object {
        const val ACTION_UPDATE_ODOMETER = "com.dnyzhnyk.carcarelog.ACTION_UPDATE_ODOMETER"
        const val ACTION_QUICK_TEMPLATE = "com.dnyzhnyk.carcarelog.ACTION_QUICK_TEMPLATE"
        const val EXTRA_TEMPLATE_JSON = "extra_template_json"
    }

    private val viewModel: SettingsViewModel by lazy {
        (requireActivity() as SettingsActivity).viewModel
    }

    private lateinit var pbTemplatesLoading: ProgressBar
    private lateinit var ivTemplateAddIcon: ImageView

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initViews(view)
        setupObservers()
        setupListeners(view)
    }

    /**
     * Binds UI elements to their respective view references
     * @param view The root view of the fragment
     */
    private fun initViews(view: View) {
        pbTemplatesLoading = view.findViewById(R.id.pbTemplatesLoading)
        ivTemplateAddIcon = view.findViewById(R.id.ivTemplateAddIcon)
    }

    /**
     * Configures click listeners for the shortcut creation cards and navigation buttons
     * @param view The root view of the fragment
     */
    private fun setupListeners(view: View) {
        view.findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        view.findViewById<View>(R.id.cardOdometerShortcut).setOnClickListener {
            createOdometerShortcut()
        }

        view.findViewById<View>(R.id.cardTemplateShortcut).setOnClickListener {
            viewModel.loadTemplates()
        }
    }

    /**
     * Sets up lifecycle-aware observers to handle network results and loading states when fetching templates from the server
     */
    private fun setupObservers() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.templatesEvent.collect { result ->
                    toggleLoadingState(false)

                    when (result) {
                        is NetworkResult.Success -> {
                            val templates = result.data
                            if (templates.isEmpty()) {
                                Toast.makeText(requireContext(), getString(R.string.you_don_t_have_any_templates_yet), Toast.LENGTH_SHORT).show()
                            } else {
                                showTemplateSelectionDialog(templates)
                            }
                        }
                        is NetworkResult.Error -> {
                            Toast.makeText(requireContext(), result.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }

        viewModel.isUpdating.observe(viewLifecycleOwner) { isUpdating ->
            toggleLoadingState(isUpdating)
        }
    }

    /**
     * Toggles the visibility of the loading progress bar versus the standard add icon on the template shortcut card
     * @param isLoading Boolean indicating whether the loading spinner should be visible.
     */
    private fun toggleLoadingState(isLoading: Boolean) {
        pbTemplatesLoading.visibility = if (isLoading) View.VISIBLE else View.GONE
        ivTemplateAddIcon.visibility = if (isLoading) View.GONE else View.VISIBLE
    }

    /**
     * Requests the Android OS to pin a quick-access shortcut to the home screen for updating the vehicle's odometer
     */
    private fun createOdometerShortcut() {
        val context = requireContext()
        if (ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_UPDATE_ODOMETER
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }

            val shortcutInfo = ShortcutInfoCompat.Builder(context, "shortcut_odometer")
                .setShortLabel(getString(R.string.mileage))
                .setLongLabel(getString(R.string.update_mileage_text))
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_odometer))
                .setIntent(intent)
                .build()

            ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
        } else {
            Toast.makeText(context,
                getString(R.string.shortcuts_are_not_supported_on_this_device), Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Displays an interactive dialog allowing the user to search through and select
     * a specific maintenance template to create a shortcut for
     * @param templates The list of available templates retrieved from the server.
     */
    private fun showTemplateSelectionDialog(templates: List<TemplateResponse>) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_searchable_list, null)
        val etSearch = dialogView.findViewById<TextInputEditText>(R.id.etSearchFilter)
        val listView = dialogView.findViewById<ListView>(R.id.lvSearchable)

        dialogView.findViewById<MaterialButton>(R.id.btnAddNewItem).visibility = View.GONE

        val typedValue = TypedValue()
        requireContext().theme.resolveAttribute(R.attr.contrastTextColor, typedValue, true)
        val contrastColor = typedValue.data

        requireContext().theme.resolveAttribute(R.attr.backgroundColor, typedValue, true)
        val bgColor = typedValue.data

        val customTitleView = TextView(requireContext()).apply {
            text = context.getString(R.string.select_a_template)
            typeface = ResourcesCompat.getFont(context, R.font.muli_bold)
            textSize = 20f
            setTextColor(contrastColor)
            setPadding(64, 64, 64, 16)
        }

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setCustomTitle(customTitleView)
            .setView(dialogView)
            .setNegativeButton(getString(R.string.cancel), null)
            .create()

        dialog.setOnShowListener {
            dialog.window?.decorView?.background?.setTint(bgColor)
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).apply {
                typeface = ResourcesCompat.getFont(requireContext(), R.font.muli_bold)
                textSize = 16f
                setTextColor(contrastColor)
            }
        }

        var filteredTemplates = templates.toList()
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, filteredTemplates.map { it.title })
        listView.adapter = adapter

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString()?.trim()?.lowercase() ?: ""
                filteredTemplates = if (query.isEmpty()) templates.toList() else templates.filter { it.title.lowercase().contains(query) }

                adapter.clear()
                adapter.addAll(filteredTemplates.map { it.title })
                adapter.notifyDataSetChanged()
            }
        })

        listView.setOnItemClickListener { _, _, position, _ ->
            createTemplateShortcut(filteredTemplates[position])
            dialog.dismiss()
        }

        dialog.show()
    }

    /**
     * Requests the Android OS to pin a shortcut to the home screen for instantly applying a selected maintenance template
     * @param template The specific maintenance template chosen by the user.
     */
    private fun createTemplateShortcut(template: TemplateResponse) {
        val context = requireContext()
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            Toast.makeText(context, getString(R.string.shortcuts_are_not_supported_on_this_device), Toast.LENGTH_SHORT).show()
            return
        }

        val mappedEntry = TaskResponse(
            id = 0,
            vehicleId = 0,
            categoryId = template.categoryId,
            title = template.title,
            description = template.description,
            totalPrice = 0.0,
            isCompleted = template.isCompleted,
            date = null,
            mileage = null,
            targetDate = null,
            targetMileage = null,
            repeatIntervalDistance = template.repeatIntervalDistance,
            repeatIntervalTime = template.repeatIntervalTime,
            customFields = template.customFields
        )

        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_QUICK_TEMPLATE
            putExtra(EXTRA_TEMPLATE_JSON, Gson().toJson(mappedEntry))
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }

        val safeTitle = template.title.takeIf { it.isNotBlank() } ?: "Template"
        val shortcutInfo = ShortcutInfoCompat.Builder(context, "shortcut_template_${template.id}")
            .setShortLabel(safeTitle.take(10))
            .setLongLabel(safeTitle)
            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_car))
            .setIntent(intent)
            .build()

        ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
    }

}