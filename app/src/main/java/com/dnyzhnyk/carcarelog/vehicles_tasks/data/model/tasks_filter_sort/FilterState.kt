package com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_filter_sort

data class FilterState(
    var searchQuery: String = "",
    var selectedCategoryIds: Set<Int?>? = null,
    var dateFromIso: String? = null,
    var dateToIso: String? = null
)