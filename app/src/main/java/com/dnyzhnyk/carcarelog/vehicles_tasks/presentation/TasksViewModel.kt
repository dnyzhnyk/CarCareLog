package com.dnyzhnyk.carcarelog.vehicles_tasks.presentation

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.CategoryResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskRequest
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.UploadUrlResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateRequest
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.repository.TasksRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/**
 * ViewModel managing states and business logic for vehicle maintenance tasks, categories, and templates
 */
class TasksViewModel(private val repository: TasksRepository) : ViewModel() {

    private val _uiEvent = MutableSharedFlow<TasksUiEvent>()
    val uiEvent = _uiEvent.asSharedFlow()

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> get() = _isLoading

    private val _entries = MutableLiveData<List<TaskResponse>>()
    val entries: LiveData<List<TaskResponse>> get() = _entries

    private val _categories = MutableLiveData<List<CategoryResponse>>()
    val categories: LiveData<List<CategoryResponse>> get() = _categories

    private val _templates = MutableLiveData<List<TemplateResponse>>()
    val templates: LiveData<List<TemplateResponse>> get() = _templates

    private val _categoryCreated = MutableLiveData<CategoryResponse?>()
    val categoryCreated: LiveData<CategoryResponse?> get() = _categoryCreated

    private val _saveResult = MutableLiveData<NetworkResult<Unit>>()
    val saveResult: LiveData<NetworkResult<Unit>> get() = _saveResult

    /**
     * Loads maintenance entries for a specific vehicle
     */
    fun loadEntries(vehicleId: Int) {
        _isLoading.value = true
        viewModelScope.launch {
            when (val result = repository.getEntries(vehicleId)) {
                is NetworkResult.Success -> _entries.postValue(result.data)
                is NetworkResult.Error -> _uiEvent.emit(TasksUiEvent.ShowError(R.string.error_loading_entries))
            }
            _isLoading.postValue(false)
        }
    }

    /**
     * Loads all maintenance entries across all vehicles
     */
    fun loadAllEntries() {
        _isLoading.value = true
        viewModelScope.launch {
            when (val result = repository.getAllEntries()) {
                is NetworkResult.Success -> _entries.postValue(result.data)
                is NetworkResult.Error -> _uiEvent.emit(TasksUiEvent.ShowError(R.string.error_loading_entries))
            }
            _isLoading.postValue(false)
        }
    }

    /**
     * Loads available categories and templates concurrently
     */
    fun loadCategoriesAndTemplates() {
        viewModelScope.launch {
            val catsResult = repository.getCategories()
            if (catsResult is NetworkResult.Success) {
                _categories.postValue(catsResult.data)
            }

            val tplsResult = repository.getTemplates()
            if (tplsResult is NetworkResult.Success) {
                _templates.postValue(tplsResult.data)
            }
        }
    }

    /**
     * Creates a new maintenance entry
     */
    fun saveEntry(request: TaskRequest) {
        viewModelScope.launch {
            _saveResult.value = repository.addEntry(request)
        }
    }

    /**
     * Updates an existing maintenance entry
     */
    fun updateEntry(id: Int, request: TaskRequest) {
        viewModelScope.launch {
            _saveResult.value = repository.updateEntry(id, request)
        }
    }

    /**
     * Deletes a maintenance entry by its ID
     */
    fun deleteEntry(id: Int) {
        _isLoading.value = true
        viewModelScope.launch {
            when (repository.deleteEntry(id)) {
                is NetworkResult.Success -> _uiEvent.emit(TasksUiEvent.NavigateBack)
                is NetworkResult.Error -> _uiEvent.emit(TasksUiEvent.ShowError(R.string.error_deleting_entry))
            }
            _isLoading.postValue(false)
        }
    }
    /**
     * Creates a new maintenance category and triggers a UI event on success
     */
    fun createCategory(name: String) {
        viewModelScope.launch {
            when (val result = repository.createCategory(mapOf("name" to name))) {
                is NetworkResult.Success -> {
                    _categoryCreated.postValue(result.data)
                    loadCategoriesAndTemplates()
                }
                is NetworkResult.Error -> { }
            }
        }
    }

    /**
     * Saves a new task template
     */
    fun saveTemplate(request: TemplateRequest) {
        viewModelScope.launch {
            when (repository.createTemplate(request)) {
                is NetworkResult.Success -> loadCategoriesAndTemplates()
                is NetworkResult.Error -> _uiEvent.emit(TasksUiEvent.ShowError(R.string.error_saving_template))
            }
        }
    }

    /**
     * Updates an existing task template
     */
    fun updateTemplate(id: Int, request: TemplateRequest) {
        viewModelScope.launch {
            when (repository.updateTemplate(id, request)) {
                is NetworkResult.Success -> loadCategoriesAndTemplates()
                is NetworkResult.Error -> _uiEvent.emit(TasksUiEvent.ShowError(R.string.error_saving_template))
            }
        }
    }

    /**
     * Fetches a secure URL for uploading files associated with maintenance entries
     */
    suspend fun getUploadUrl(): NetworkResult<UploadUrlResponse> {
        return repository.getUploadUrl()
    }

    /**
     * Deletes a maintenance category by its ID and refreshes the list on success
     * @param id The unique identifier of the category
     */
    fun deleteCategory(id: Int) {
        viewModelScope.launch {
            when (repository.deleteCategory(id)) {
                is NetworkResult.Success -> {
                    loadCategoriesAndTemplates()
                }
                is NetworkResult.Error -> { }
            }
        }
    }

}