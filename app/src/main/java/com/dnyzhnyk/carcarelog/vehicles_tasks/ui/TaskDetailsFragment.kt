package com.dnyzhnyk.carcarelog.vehicles_tasks.ui

import android.content.Context
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import coil.load
import com.bumptech.glide.Glide
import com.dnyzhnyk.carcarelog.BuildConfig
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.auth.data.repository.AuthRepository
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.network.MaintenanceApi
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.repository.TasksRepository
import com.dnyzhnyk.carcarelog.vehicles_tasks.presentation.TasksViewModel
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.imageview.ShapeableImageView
import com.google.gson.Gson
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Fragment responsible for displaying detailed information about a specific maintenance task
 */
class TaskDetailsFragment : Fragment(R.layout.fragment_tasks_details) {

    private lateinit var viewModel: TasksViewModel

    override fun onStart() {
        super.onStart()
        requireActivity().findViewById<View>(R.id.bottomNavigation)?.visibility = View.GONE
    }

    override fun onResume() {
        super.onResume()
        requireActivity().findViewById<View>(R.id.bottomNavigation)?.visibility = View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        requireActivity().findViewById<View>(R.id.bottomNavigation)?.visibility = View.VISIBLE
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupViewModel()

        val currentMileage = arguments?.getInt(ARG_CURRENT_MILEAGE) ?: 0
        val vehicleId = arguments?.getInt(ARG_VEHICLE_ID) ?: return
        val entryJson = arguments?.getString(ARG_ENTRY_JSON) ?: return

        val entry = try {
            Gson().fromJson(entryJson, TaskResponse::class.java)
        } catch (e: Exception) {
            return
        }

        val currencySymbol = getCurrencySymbol()

        setupToolbar(view, entry, entryJson, vehicleId)
        bindHeader(view, entry, currencySymbol)
        bindAlertBox(view, entry, currentMileage)
        bindStatusAndInfo(view, entry)
        bindDescription(view, entry)
        bindSubItems(view, entry, currencySymbol)
        bindPhotos(view, entry)
    }

    /**
     * Retrieves the configured currency symbol from SharedPreferences
     */
    private fun getCurrencySymbol(): String {
        val prefs = requireContext().getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        val fullCurrency = prefs.getString("selected_currency", "UAH (₴)") ?: "UAH (₴)"
        return if (fullCurrency.contains("(")) {
            fullCurrency.substringAfter("(").substringBefore(")")
        } else "₴"
    }

    /**
     * Sets up the top navigation buttons
     */
    private fun setupToolbar(view: View, entry: TaskResponse, entryJson: String, vehicleId: Int) {
        view.findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        view.findViewById<ImageButton>(R.id.btnEdit).setOnClickListener {
            val fragment = AddEditTaskFragment.newInstance(vehicleId, entryJson)
            parentFragmentManager.beginTransaction()
                .replace(R.id.main_fragment_container, fragment)
                .addToBackStack(null)
                .commit()
        }

        view.findViewById<ImageButton>(R.id.btnDelete).setOnClickListener {
            showDeleteConfirmDialog(entry)
        }
    }

    /**
     * Binds the main title and total price logic
     */
    private fun bindHeader(view: View, entry: TaskResponse, currencySymbol: String) {
        view.findViewById<TextView>(R.id.tvTitle).text = entry.title

        val tvTotalPrice = view.findViewById<TextView>(R.id.tvTotalPrice)
        if (entry.totalPrice > 0) {
            val priceStr = if (entry.totalPrice % 1 == 0.0) entry.totalPrice.toInt().toString() else entry.totalPrice.toString()
            tvTotalPrice.text = "$priceStr $currencySymbol"
            tvTotalPrice.visibility = View.VISIBLE
        } else {
            tvTotalPrice.visibility = View.GONE
        }
    }

    /**
     * Displays a colored warning box if the task is overdue or urgent
     */
    private fun bindAlertBox(view: View, entry: TaskResponse, currentMileage: Int) {
        val cvAlertBox = view.findViewById<MaterialCardView>(R.id.cvAlertBox)
        val tvAlertText = view.findViewById<TextView>(R.id.tvAlertText)

        if (!entry.isCompleted) {
            val status = CriticalityHelper.calculateStatus(requireContext(), entry, currentMileage)

            if (status.level != CriticalityHelper.Level.GRAY) {
                cvAlertBox.visibility = View.VISIBLE
                tvAlertText.text = status.message
                cvAlertBox.setCardBackgroundColor(ContextCompat.getColor(requireContext(), status.level.colorRes))
            } else {
                cvAlertBox.visibility = View.GONE
            }
        } else {
            cvAlertBox.visibility = View.GONE
        }
    }

    /**
     * Builds and displays the status block and corresponding dates/mileage
     */
    private fun bindStatusAndInfo(view: View, entry: TaskResponse) {
        val tvStatus = view.findViewById<TextView>(R.id.tvStatus)
        val tvInfo = view.findViewById<TextView>(R.id.tvInfo)
        val infoBuilder = StringBuilder()

        if (entry.isCompleted) {
            tvStatus.text = getString(R.string.status_completed)
            tvStatus.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.holo_green_dark))

            entry.date?.let { infoBuilder.append(getString(R.string.detail_date_format, formatIsoToDisplay(it))) }
            entry.mileage?.let { infoBuilder.append(getString(R.string.detail_mileage_format, it.toString())) }
        } else {
            tvStatus.text = getString(R.string.status_planned)
            tvStatus.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.holo_orange_dark))

            entry.targetDate?.let { infoBuilder.append(getString(R.string.detail_planned_date_format, formatIsoToDisplay(it))) }
            entry.targetMileage?.let { infoBuilder.append(getString(R.string.detail_planned_mileage_format, it.toString())) }

            if (entry.repeatIntervalDistance != null || entry.repeatIntervalTime != null) {
                infoBuilder.append(getString(R.string.repeat_every_header))
                entry.repeatIntervalDistance?.let { infoBuilder.append(getString(R.string.repeat_distance_format, it.toString())) }
                entry.repeatIntervalTime?.let { infoBuilder.append(getString(R.string.repeat_time_format, it.toString())) }
            }
        }

        tvInfo.text = infoBuilder.toString().trim()
    }

    /**
     * Binds the notes/description section if available
     */
    private fun bindDescription(view: View, entry: TaskResponse) {
        val cvDescription = view.findViewById<MaterialCardView>(R.id.cvDescription)
        val tvDescription = view.findViewById<TextView>(R.id.tvDescription)

        if (!entry.description.isNullOrBlank()) {
            cvDescription.visibility = View.VISIBLE
            tvDescription.text = entry.description
        } else {
            cvDescription.visibility = View.GONE
        }
    }

    /**
     * Dynamically renders custom sub-items (parts/labor) with their quantities and prices
     */
    private fun bindSubItems(view: View, entry: TaskResponse, currencySymbol: String) {
        val cvSubItems = view.findViewById<MaterialCardView>(R.id.cvSubItems)
        val llSubItemsContainer = view.findViewById<LinearLayout>(R.id.llSubItemsContainer)

        if (entry.customFields.isNotEmpty()) {
            cvSubItems.visibility = View.VISIBLE
            llSubItemsContainer.removeAllViews()

            val primaryTextColor = MaterialColors.getColor(view, R.attr.primaryTextColor)

            entry.customFields.forEach { item ->
                val row = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 8, 0, 8)
                }

                val nameAndQty = TextView(requireContext()).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    val qtyText = if (item.quantity != null && item.quantity > 0) " (x${if (item.quantity % 1 == 0.0) item.quantity.toInt() else item.quantity})" else ""
                    text = "${item.name}$qtyText"
                    textSize = 16f
                    setTextColor(primaryTextColor)
                }

                val price = TextView(requireContext()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    val priceVal = item.price ?: 0.0
                    text = if (priceVal > 0) {
                        val priceStr = if (priceVal % 1 == 0.0) priceVal.toInt().toString() else priceVal.toString()
                        "$priceStr $currencySymbol"
                    } else ""
                    textSize = 16f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(primaryTextColor)
                }

                row.addView(nameAndQty)
                row.addView(price)
                llSubItemsContainer.addView(row)
            }
        } else {
            cvSubItems.visibility = View.GONE
        }
    }

    /**
     * Dynamically renders the horizontal scroll view containing attached images
     */
    private fun bindPhotos(view: View, entry: TaskResponse) {
        val hsvPhotos = view.findViewById<HorizontalScrollView>(R.id.hsvPhotos)
        val llPhotosContainer = view.findViewById<LinearLayout>(R.id.llPhotosContainer)

        val photos = entry.images

        if (!photos.isNullOrEmpty()) {
            hsvPhotos.visibility = View.VISIBLE
            llPhotosContainer.removeAllViews()

            val sizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 120f, resources.displayMetrics).toInt()
            val marginPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 8f, resources.displayMetrics).toInt()

            photos.forEach { photoObj ->
                val imageUrl = photoObj.url

                val imageView = ShapeableImageView(requireContext()).apply {
                    layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                        marginEnd = marginPx
                    }
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    shapeAppearanceModel = shapeAppearanceModel.toBuilder()
                        .setAllCornerSizes(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 12f, resources.displayMetrics))
                        .build()
                }

                imageView.load(imageUrl) { crossfade(true) }
                imageView.setOnClickListener { showFullscreenPhoto(imageUrl) }

                llPhotosContainer.addView(imageView)
            }
        } else {
            hsvPhotos.visibility = View.GONE
        }
    }

    /**
     * Opens a fullscreen dialog to view an attached image
     */
    private fun showFullscreenPhoto(imageUrl: String?) {
        if (imageUrl == null) return

        val dialogView = layoutInflater.inflate(R.layout.dialog_fullscreen_photo, null)
        val dialog = android.app.Dialog(requireContext(), android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.setContentView(dialogView)

        val ivFullscreen = dialogView.findViewById<ImageView>(R.id.ivFullscreenPhoto)

        Glide.with(requireContext())
            .load(imageUrl)
            .fitCenter()
            .into(ivFullscreen)

        dialogView.findViewById<ImageButton>(R.id.btnCloseFullscreen).setOnClickListener { dialog.dismiss() }

        dialogView.findViewById<ImageButton>(R.id.btnDeletePhoto).visibility = View.GONE

        dialog.show()
    }

    /**
     * Prompts the user to confirm deletion of the task
     */
    private fun showDeleteConfirmDialog(entry: TaskResponse) {
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.delete_task_title))
            .setMessage(getString(R.string.delete_task_message, entry.title))
            .setPositiveButton(getString(R.string.delete)) { _, _ ->
                viewModel.deleteEntry(entry.id)
                parentFragmentManager.popBackStack()
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .create()

        dialog.setOnShowListener { dialog.applyThemeColors(requireContext()) }
        dialog.show()
    }

    private fun formatIsoToDisplay(isoString: String): String {
        if (isoString.length >= 10) {
            return try {
                val dateOnly = isoString.take(10)
                val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val displayFormat = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
                val date = isoFormat.parse(dateOnly)
                date?.let { displayFormat.format(it) } ?: isoString
            } catch (e: Exception) {
                isoString
            }
        }
        return isoString
    }

    private fun setupViewModel() {
        val authRepository = AuthRepository(requireContext().applicationContext)
        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val token = authRepository.getAccessToken()
                val requestBuilder = chain.request().newBuilder()
                if (!token.isNullOrEmpty()) requestBuilder.header("Authorization", "Bearer $token")
                chain.proceed(requestBuilder.build())
            }.build()

        val retrofit = Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        val repository = TasksRepository(retrofit.create(MaintenanceApi::class.java))
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                TasksViewModel(repository) as T
        }
        viewModel = ViewModelProvider(this, factory)[TasksViewModel::class.java]
    }

    private fun Context.getColorFromAttr(attr: Int): Int {
        val typedValue = TypedValue()
        theme.resolveAttribute(attr, typedValue, true)
        return typedValue.data
    }

    private fun AlertDialog.applyThemeColors(context: Context) {
        val bgColor = context.getColorFromAttr(R.attr.backgroundColor)
        val primaryTextColor = context.getColorFromAttr(R.attr.primaryTextColor)

        window?.decorView?.background?.setTint(bgColor)
        getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(primaryTextColor)
        getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(primaryTextColor)
        getButton(AlertDialog.BUTTON_NEUTRAL)?.setTextColor(primaryTextColor)
        findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.setTextColor(primaryTextColor)
        findViewById<TextView>(android.R.id.message)?.setTextColor(primaryTextColor)
    }

    companion object {
        private const val ARG_VEHICLE_ID = "vehicle_id"
        private const val ARG_ENTRY_JSON = "entry_json"
        private const val ARG_CURRENT_MILEAGE = "current_mileage"

        fun newInstance(vehicleId: Int, entryJson: String, currentMileage: Int): TaskDetailsFragment {
            return TaskDetailsFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_VEHICLE_ID, vehicleId)
                    putString(ARG_ENTRY_JSON, entryJson)
                    putInt(ARG_CURRENT_MILEAGE, currentMileage)
                }
            }
        }
    }

}