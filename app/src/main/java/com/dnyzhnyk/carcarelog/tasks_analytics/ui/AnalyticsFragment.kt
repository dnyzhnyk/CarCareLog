package com.dnyzhnyk.carcarelog.tasks_analytics.ui

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.dnyzhnyk.carcarelog.BuildConfig
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.tasks_analytics.data.AnalyticsData
import com.dnyzhnyk.carcarelog.tasks_analytics.presentation.AnalyticsViewModel
import com.dnyzhnyk.carcarelog.auth.data.repository.AuthRepository
import com.dnyzhnyk.carcarelog.vehicles_garage.data.network.VehicleApi
import com.dnyzhnyk.carcarelog.vehicles_garage.data.repository.VehicleRepository
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.network.MaintenanceApi
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.repository.TasksRepository
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.text.SimpleDateFormat
import java.util.Date
import androidx.core.content.ContextCompat
import java.util.Locale

/**
 * Fragment responsible for displaying maintenance analytics
 */
class AnalyticsFragment : Fragment(R.layout.fragment_analytics) {

    lateinit var viewModel: AnalyticsViewModel

    private lateinit var pieChart: PieChart
    private lateinit var barChart: BarChart
    private lateinit var tvTotalSpent: TextView
    private lateinit var tvAverageMonth: TextView
    private lateinit var actvVehicleSelect: AutoCompleteTextView
    private lateinit var tvPeriodLabel: TextView
    private lateinit var llTopEntriesContainer: LinearLayout

    /**
     * Resolves the selected currency symbol from SharedPreferences
     */
    private val currencySymbol: String by lazy {
        val prefs = requireContext().getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        val fullCurrencyString = prefs.getString("selected_currency", "UAH (₴)") ?: "UAH (₴)"
        fullCurrencyString.substringAfter("(").substringBefore(")")
    }

    private val chartColors by lazy {
        listOf(
            ContextCompat.getColor(requireContext(), R.color.material_green),
            ContextCompat.getColor(requireContext(), R.color.material_yellow),
            ContextCompat.getColor(requireContext(), R.color.material_red),
            ContextCompat.getColor(requireContext(), R.color.material_blue),
            ContextCompat.getColor(requireContext(), R.color.material_purple),
            ContextCompat.getColor(requireContext(), R.color.material_deep_orange)
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupViewModel()
        initViews(view)
        setupCharts()
        setupObservers()

        viewModel.loadInitialData()
    }

    /**
     * Initializes the ViewModel with its required repository dependencies
     */
    private fun setupViewModel() {
        val authRepository = AuthRepository(requireContext().applicationContext)
        val okHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
            val token = authRepository.getAccessToken()
            val req = chain.request().newBuilder()
            if (!token.isNullOrEmpty()) req.header("Authorization", "Bearer $token")
            chain.proceed(req.build())
        }.build()

        val retrofit = Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        val maintenanceApi = retrofit.create(MaintenanceApi::class.java)
        val vehicleApi = retrofit.create(VehicleApi::class.java)

        val maintenanceRepo = TasksRepository(maintenanceApi)
        val vehicleRepo = VehicleRepository(vehicleApi)

        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                AnalyticsViewModel(maintenanceRepo, vehicleRepo) as T
        }
        viewModel = ViewModelProvider(this, factory)[AnalyticsViewModel::class.java]
    }

    /**
     * Binds UI elements and sets up click listeners
     */
    private fun initViews(view: View) {
        pieChart = view.findViewById(R.id.pieChartCategories)
        barChart = view.findViewById(R.id.barChartMonths)
        tvTotalSpent = view.findViewById(R.id.tvTotalSpent)
        tvAverageMonth = view.findViewById(R.id.tvAverageMonth)
        actvVehicleSelect = view.findViewById(R.id.actvVehicleSelect)
        tvPeriodLabel = view.findViewById(R.id.tvPeriodLabel)
        llTopEntriesContainer = view.findViewById(R.id.llTopEntriesContainer)

        view.findViewById<View>(R.id.btnFilter).setOnClickListener {
            val bottomSheet = AnalyticsFilterBottomSheet()
            bottomSheet.show(childFragmentManager, "AnalyticsFilterBottomSheet")
        }

        actvVehicleSelect.setOnItemClickListener { _, _, position, _ ->
            val selectedVehicleId = if (position == 0) null else viewModel.allVehicles[position - 1].id
            val newFilter = viewModel.currentFilter.value.copy(vehicleId = selectedVehicleId)
            viewModel.updateFilter(newFilter)
        }
    }

    /**
     * Configures the visual appearance and behavior of both the Pie and Bar charts
     */
    private fun setupCharts() {
        val textColor = requireContext().getColorFromAttr(R.attr.primaryTextColor)
        val surfaceColor = requireContext().getColorFromAttr(R.attr.itemSurfaceColor)

        pieChart.apply {
            description.isEnabled = false
            setDrawEntryLabels(false)
            isDrawHoleEnabled = true
            setHoleColor(surfaceColor)
            setTransparentCircleAlpha(0)

            legend.apply {
                isEnabled = true
                verticalAlignment = com.github.mikephil.charting.components.Legend.LegendVerticalAlignment.BOTTOM
                horizontalAlignment = com.github.mikephil.charting.components.Legend.LegendHorizontalAlignment.LEFT
                orientation = com.github.mikephil.charting.components.Legend.LegendOrientation.HORIZONTAL
                isWordWrapEnabled = true
                setDrawInside(false)
                this.textColor = textColor
                textSize = 12f
                form = com.github.mikephil.charting.components.Legend.LegendForm.CIRCLE
                formSize = 12f
                formToTextSpace = 6f
                xEntrySpace = 16f
                yEntrySpace = 8f
            }
            extraBottomOffset = 15f
        }

        barChart.apply {
            description.isEnabled = false
            legend.isEnabled = false
            setDrawGridBackground(false)

            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                setDrawGridLines(false)
                this.textColor = textColor
                granularity = 1f
            }

            axisLeft.apply {
                this.textColor = textColor
                setDrawGridLines(true)
                axisMinimum = 0f
            }
            axisRight.isEnabled = false
        }
    }

    /**
     * Sets up coroutines to observe state changes from the ViewModel
     */
    private fun setupObservers() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {

                launch {
                    viewModel.analyticsData.collect { data ->
                        if (data != null) updateUI(data)
                    }
                }

                launch {
                    viewModel.currentFilter.collect { filter ->
                        if (filter.dateFromMillis != null && filter.dateToMillis != null) {
                            val sdf = SimpleDateFormat("dd.MM.yy", Locale.getDefault())
                            val start = sdf.format(Date(filter.dateFromMillis))
                            val end = sdf.format(Date(filter.dateToMillis))
                            tvPeriodLabel.text = getString(R.string.period_range, start, end)
                        } else {
                            tvPeriodLabel.text = getString(R.string.period_all_time)
                        }
                    }
                }

                launch {
                    viewModel.isLoading.collect { isLoading ->
                        if (!isLoading && actvVehicleSelect.adapter == null) {
                            val vehicleNames = mutableListOf(getString(R.string.all_vehicles))
                            vehicleNames.addAll(viewModel.allVehicles.map { it.name ?: "${it.make} ${it.model}" })

                            val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, vehicleNames)
                            actvVehicleSelect.setAdapter(adapter)
                        }
                    }
                }
            }
        }
    }

    /**
     * Master method to coordinate updating all UI sections when new analytics data arrives
     */
    private fun updateUI(data: AnalyticsData) {
        updateSummaryCards(data)
        updatePieChart(data)
        updateBarChart(data)
        updateTopEntries(data)
    }

    /**
     * Updates the top summary cards showing total spent and average per month
     */
    private fun updateSummaryCards(data: AnalyticsData) {
        tvTotalSpent.text = getString(R.string.currency_format, data.totalSpent.toInt().toString(), currencySymbol)
        tvAverageMonth.text = getString(R.string.currency_per_month_format, data.averagePerMonth.toInt().toString(), currencySymbol)
    }

    /**
     * Populates and animates the category expense Pie Chart
     */
    private fun updatePieChart(data: AnalyticsData) {
        val pieEntries = data.expensesByCategory.map { PieEntry(it.amount.toFloat(), it.categoryName) }

        val pieDataSet = PieDataSet(pieEntries, "").apply {
            colors = chartColors
            valueTextColor = Color.WHITE
            valueTextSize = 12f
            sliceSpace = 2f
            selectionShift = 5f
        }

        pieChart.data = PieData(pieDataSet)
        pieChart.centerText = getString(R.string.total_center_text, data.totalSpent.toInt().toString(), currencySymbol)
        pieChart.setCenterTextColor(requireContext().getColorFromAttr(R.attr.primaryTextColor))

        val legendEntries = data.expensesByCategory.mapIndexed { index, expense ->
            com.github.mikephil.charting.components.LegendEntry(
                expense.categoryName as String?,
                com.github.mikephil.charting.components.Legend.LegendForm.CIRCLE,
                12f,
                Float.NaN,
                null,
                chartColors[index % chartColors.size]
            )
        }

        pieChart.legend.setCustom(legendEntries)
        pieChart.notifyDataSetChanged()

        pieChart.animateY(1000)
        pieChart.invalidate()
    }

    /**
     * Populates and animates the monthly expense Bar Chart
     */
    private fun updateBarChart(data: AnalyticsData) {
        val barEntries = data.expensesByMonth.mapIndexed { index, expense ->
            BarEntry(index.toFloat(), expense.amount.toFloat())
        }

        val barDataSet = BarDataSet(barEntries, getString(R.string.expenses_label)).apply {
            color = requireContext().getColorFromAttr(R.attr.secondaryColor)
            valueTextColor = requireContext().getColorFromAttr(R.attr.primaryTextColor)
            valueTextSize = 10f
        }

        barChart.data = BarData(barDataSet)

        val monthNames = data.expensesByMonth.map { it.monthYear }
        barChart.xAxis.valueFormatter = IndexAxisValueFormatter(monthNames)

        barChart.animateY(1000)
        barChart.invalidate()
    }

    /**
     * Populates the list of the top 5 most expensive maintenance entries
     */
    private fun updateTopEntries(data: AnalyticsData) {
        llTopEntriesContainer.removeAllViews()
        if (data.topEntries.isEmpty()) return

        val inflater = LayoutInflater.from(requireContext())
        val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val displayFormat = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())

        data.topEntries.forEach { entry ->
            val itemView = inflater.inflate(R.layout.item_top_expense, llTopEntriesContainer, false)

            val tvTitle = itemView.findViewById<TextView>(R.id.tvEntryTitle)
            val tvDate = itemView.findViewById<TextView>(R.id.tvEntryDate)
            val tvPrice = itemView.findViewById<TextView>(R.id.tvEntryPrice)

            tvTitle.text = entry.title
            tvPrice.text = getString(R.string.currency_format, entry.totalPrice.toInt().toString(), currencySymbol)

            val dateStr = entry.date?.take(10)
            if (dateStr != null) {
                try {
                    val date = isoFormat.parse(dateStr)
                    tvDate.text = date?.let { displayFormat.format(it) } ?: dateStr
                } catch (e: Exception) {
                    tvDate.text = dateStr
                }
            } else {
                tvDate.text = getString(R.string.no_date)
            }

            itemView.setOnClickListener {
                val entryJsonStr = com.google.gson.Gson().toJson(entry)
                val fragment = com.dnyzhnyk.carcarelog.vehicles_tasks.ui.TaskDetailsFragment.newInstance(
                    vehicleId = entry.vehicleId,
                    entryJson = entryJsonStr,
                    currentMileage = 0
                )

                parentFragmentManager.beginTransaction()
                    .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out, android.R.anim.fade_in, android.R.anim.fade_out)
                    .replace((requireView().parent as View).id, fragment)
                    .addToBackStack(null)
                    .commit()
            }

            llTopEntriesContainer.addView(itemView)
        }
    }

    /**
     * Helper extension function to resolve theme attributes to actual color ints
     */
    private fun Context.getColorFromAttr(attr: Int): Int {
        val typedValue = TypedValue()
        theme.resolveAttribute(attr, typedValue, true)
        return typedValue.data
    }

}