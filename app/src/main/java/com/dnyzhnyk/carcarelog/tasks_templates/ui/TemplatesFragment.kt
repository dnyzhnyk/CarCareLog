package com.dnyzhnyk.carcarelog.tasks_templates.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.tasks_templates.presentation.TemplatesViewModel
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateResponse
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch

/**
 * Fragment responsible for displaying the main list of templates
 */
class TemplatesFragment : Fragment(R.layout.fragment_templates_all) {

    private val viewModel: TemplatesViewModel by lazy {
        (requireActivity() as TemplatesActivity).viewModel
    }

    private lateinit var adapter: TemplatesAdapter
    private lateinit var tvEmptyState: TextView

    private var allTemplates: List<TemplateResponse> = emptyList()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initViews(view)
        setupObservers(view)

        viewModel.loadTemplates()
        viewModel.loadCategories()
    }

    /**
     * Initializes UI components, RecyclerView, and generic event listeners
     */
    private fun initViews(view: View) {
        val rvTemplates = view.findViewById<RecyclerView>(R.id.rvTemplates)
        val etSearch = view.findViewById<TextInputEditText>(R.id.etSearchTemplates)
        tvEmptyState = view.findViewById(R.id.tvEmptyState)

        adapter = TemplatesAdapter { template -> openEditFragment(template) }
        rvTemplates.layoutManager = LinearLayoutManager(requireContext())
        rvTemplates.adapter = adapter

        view.findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            requireActivity().finish()
        }

        view.findViewById<ImageButton>(R.id.btnAddTemplate).setOnClickListener {
            openEditFragment(null)
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filterTemplates(s?.toString() ?: "")
            }
        })
    }

    /**
     * Sets up ViewModel observers for loading states and data events
     */
    private fun setupObservers(view: View) {
        val pbLoading = view.findViewById<ProgressBar>(R.id.pbTemplatesLoading)
        val etSearch = view.findViewById<TextInputEditText>(R.id.etSearchTemplates)

        viewModel.isLoading.observe(viewLifecycleOwner) { isLoading ->
            pbLoading.visibility = if (isLoading) View.VISIBLE else View.GONE
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.templatesEvent.collect { result ->
                    when (result) {
                        is NetworkResult.Success -> {
                            allTemplates = result.data ?: emptyList()
                            filterTemplates(etSearch.text.toString())
                        }
                        is NetworkResult.Error -> {
                            Toast.makeText(requireContext(), result.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    /**
     * Filters the currently cached list of templates based on the user's search query
     * @param query The text to search for within template titles
     */
    private fun filterTemplates(query: String) {
        val q = query.lowercase().trim()
        val filtered = if (q.isEmpty()) {
            allTemplates
        } else {
            allTemplates.filter { it.title.lowercase().contains(q) }
        }

        adapter.submitList(filtered)
        tvEmptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    /**
     * Navigates to the TemplateEditFragment
     * @param template The template to edit, or null if creating a new template
     */
    private fun openEditFragment(template: TemplateResponse?) {
        val fragment = TemplateAddEditFragment.newInstance(template)
        parentFragmentManager.beginTransaction()
            .setCustomAnimations(
                android.R.anim.fade_in,
                android.R.anim.fade_out,
                android.R.anim.fade_in,
                android.R.anim.fade_out
            )
            .replace(R.id.templates_fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }
}