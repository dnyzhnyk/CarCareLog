package com.dnyzhnyk.carcarelog.vehicles_tasks.presentation

import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.CategoryResponse

/**
 * Represents one-time UI events triggered by the [TasksViewModel]
 */
sealed class TasksUiEvent {
    object NavigateBack : TasksUiEvent()
    class ShowError(val messageResId: Int) : TasksUiEvent()
    class CategoryCreated(val category: CategoryResponse) : TasksUiEvent()
}
