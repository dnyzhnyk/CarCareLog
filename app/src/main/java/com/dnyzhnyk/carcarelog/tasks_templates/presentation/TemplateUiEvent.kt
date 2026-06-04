package com.dnyzhnyk.carcarelog.tasks_templates.presentation

sealed class TemplateUiEvent {
    object NavigateBack : TemplateUiEvent()
    object ShowConflictDialog : TemplateUiEvent()
    class ShowTitleError(val messageResId: Int) : TemplateUiEvent()
    class ShowError(val messageResId: Int) : TemplateUiEvent()
}