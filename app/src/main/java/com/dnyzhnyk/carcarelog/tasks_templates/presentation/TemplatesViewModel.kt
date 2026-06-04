package com.dnyzhnyk.carcarelog.tasks_templates.presentation

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.tasks_templates.data.repository.TemplateRepository
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.AdditionalField
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.CategoryResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateRequest
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateResponse
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/**
 * ViewModel managing states and business logic for Task Templates and Categories
 */
class TemplatesViewModel(private val repository: TemplateRepository) : ViewModel() {

    private val _templatesEvent = MutableSharedFlow<NetworkResult<List<TemplateResponse>>>()
    val templatesEvent = _templatesEvent.asSharedFlow()

    private val _uiEvent = MutableSharedFlow<TemplateUiEvent>()
    val uiEvent = _uiEvent.asSharedFlow()

    val isLoading = MutableLiveData(false)
    val categories = MutableLiveData<List<CategoryResponse>>()
    val categoryCreated = MutableLiveData<CategoryResponse?>()

    var cachedTemplates: List<TemplateResponse> = emptyList()
        private set

    /**
     * Loads the available categories from the repository
     */
    fun loadCategories() {
        viewModelScope.launch {
            val result = repository.getCategories()
            if (result is NetworkResult.Success) {
                categories.postValue(result.data)
            }
        }
    }

    /**
     * Creates a new category and refreshes the category list upon success
     */
    fun createCategory(name: String) {
        isLoading.postValue(true)
        viewModelScope.launch {
            when (val result = repository.createCategory(name)) {
                is NetworkResult.Success -> {
                    categoryCreated.postValue(result.data)
                    loadCategories()
                }
                is NetworkResult.Error -> _uiEvent.emit(TemplateUiEvent.ShowError(R.string.error_creating_category))
            }
            isLoading.postValue(false)
        }
    }

    /**
     * Deletes a category by ID and refreshes the list
     */
    fun deleteCategory(id: Int) {
        isLoading.postValue(true)
        viewModelScope.launch {
            if (repository.deleteCategory(id) is NetworkResult.Success) {
                loadCategories()
            } else {
                _uiEvent.emit(TemplateUiEvent.ShowError(R.string.error_deleting_category))
            }
            isLoading.postValue(false)
        }
    }

    /**
     * Loads the templates list and caches them for conflict resolution
     */
    fun loadTemplates() {
        isLoading.postValue(true)
        viewModelScope.launch {
            val result = repository.getTemplates()
            if (result is NetworkResult.Success) {
                cachedTemplates = result.data
            }
            _templatesEvent.emit(result)
            isLoading.postValue(false)
        }
    }

    /**
     * Deletes a template by ID
     */
    fun deleteTemplate(id: Int) {
        isLoading.postValue(true)
        viewModelScope.launch {
            if (repository.deleteTemplate(id) is NetworkResult.Success) {
                loadTemplates()
                _uiEvent.emit(TemplateUiEvent.NavigateBack)
            } else {
                _uiEvent.emit(TemplateUiEvent.ShowError(R.string.error_deleting_template))
            }
            isLoading.postValue(false)
        }
    }

    /**
     * Validates user input, checks for logical conflicts, and executes save or update
     */
    fun validateAndSaveTemplate(draft: TemplateDraft) {
        if (draft.title.isBlank()) {
            viewModelScope.launch { _uiEvent.emit(TemplateUiEvent.ShowTitleError(R.string.enter_the_name)) }
            return
        }

        if (hasConflict(draft)) {
            viewModelScope.launch { _uiEvent.emit(TemplateUiEvent.ShowConflictDialog) }
            return
        }

        val request = buildTemplateRequest(draft)
        executeSaveOrUpdate(draft.id, request)
    }

    private fun executeSaveOrUpdate(id: Int?, request: TemplateRequest) {
        isLoading.postValue(true)
        viewModelScope.launch {
            val result = if (id != null) {
                repository.updateTemplate(id, request)
            } else {
                repository.saveTemplate(request)
            }

            if (result is NetworkResult.Success) {
                loadTemplates()
                _uiEvent.emit(TemplateUiEvent.NavigateBack)
            } else {
                _uiEvent.emit(TemplateUiEvent.ShowError(R.string.error_saving_template))
            }
            isLoading.postValue(false)
        }
    }

    private fun buildTemplateRequest(draft: TemplateDraft): TemplateRequest {
        val repeatTimeDays = draft.repeatTime?.let {
            if (draft.isTimeUnitMonths) it * 30 else it
        }
        val customFields = draft.customFieldsNames.map { AdditionalField(it, null, null) }

        return TemplateRequest(
            title = draft.title,
            description = draft.description,
            categoryId = draft.categoryId,
            isCompleted = draft.isCompleted,
            repeatIntervalDistance = draft.repeatDistance,
            repeatIntervalTime = repeatTimeDays,
            customFields = customFields,
            compatibleTransports = draft.transports,
            compatibleFuels = draft.fuels,
            compatibleTransmissions = draft.transmissions
        )
    }

    private fun hasConflict(draft: TemplateDraft): Boolean {
        return cachedTemplates.any { existing ->
            if (existing.id == draft.id) return@any false

            val sameTitle = existing.title.equals(draft.title, ignoreCase = true)
            if (!sameTitle) return@any false

            val transConflict = intersects(existing.compatibleTransports, draft.transports)
            val fuelConflict = intersects(existing.compatibleFuels, draft.fuels)
            val gearConflict = intersects(existing.compatibleTransmissions, draft.transmissions)

            transConflict && fuelConflict && gearConflict
        }
    }

    private fun intersects(list1: List<Int>?, list2: List<Int>?): Boolean {
        val l1 = list1 ?: emptyList()
        val l2 = list2 ?: emptyList()
        if (l1.isEmpty() || l2.isEmpty()) return true
        return l1.intersect(l2.toSet()).isNotEmpty()
    }

}