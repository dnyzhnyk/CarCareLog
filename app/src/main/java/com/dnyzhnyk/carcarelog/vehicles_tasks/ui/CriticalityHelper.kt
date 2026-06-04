package com.dnyzhnyk.carcarelog.vehicles_tasks.ui

import android.content.Context
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskResponse
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Helper object to calculate the urgency level and formatted status messages for maintenance tasks.
 */
object CriticalityHelper {

    enum class Level(val colorRes: Int) {
        RED(android.R.color.holo_red_dark),
        YELLOW(android.R.color.holo_orange_dark),
        GREEN(android.R.color.holo_green_dark),
        GRAY(android.R.color.darker_gray)
    }

    data class TaskStatus(
        val level: Level,
        val message: String
    )

    /**
     * Calculates the urgency status and localized message based on time/mileage intervals.
     *
     * @param context Used to retrieve localized string resources.
     * @param entry The task data.
     * @param currentMileage The global odometer reading of the vehicle.
     * @return [TaskStatus] containing the severity level and a display-ready message.
     */
    fun calculateStatus(context: Context, entry: TaskResponse, currentMileage: Int = 0): TaskStatus {
        if (entry.isCompleted) {
            return TaskStatus(Level.GRAY, context.getString(R.string.status_completed_label))
        }

        if (entry.targetDate.isNullOrBlank() && entry.targetMileage == null) {
            return TaskStatus(Level.GREEN, context.getString(R.string.status_no_deadline))
        }

        val now = LocalDate.now()
        var daysLeft: Long? = null

        if (!entry.targetDate.isNullOrBlank() && entry.targetDate.length >= 10) {
            try {
                val dateOnly = entry.targetDate.take(10)
                val targetDate = LocalDate.parse(dateOnly, DateTimeFormatter.ISO_LOCAL_DATE)
                daysLeft = ChronoUnit.DAYS.between(now, targetDate)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        var mileageLeft: Int? = null
        if (entry.targetMileage != null && currentMileage > 0) {
            mileageLeft = entry.targetMileage - currentMileage
        }

        val textBuilder = StringBuilder()

        if (daysLeft != null) {
            when {
                daysLeft < 0 -> textBuilder.append(context.getString(R.string.status_overdue_days, abs(daysLeft)))
                daysLeft == 0L -> textBuilder.append(context.getString(R.string.status_due_today))
                else -> textBuilder.append(context.getString(R.string.status_days_left, daysLeft))
            }
        }

        if (mileageLeft != null) {
            if (textBuilder.isNotEmpty()) textBuilder.append(context.getString(R.string.status_or))
            when {
                mileageLeft < 0 -> textBuilder.append(context.getString(R.string.status_overrun_km, abs(mileageLeft)))
                else -> textBuilder.append(context.getString(R.string.status_km_left, mileageLeft))
            }
        }

        val displayMessage = textBuilder.toString().ifEmpty { context.getString(R.string.status_pending) }

        val repeatTime = entry.repeatIntervalTime
        val timeUrgency = if (daysLeft != null && repeatTime != null && repeatTime > 0) {
            (repeatTime - daysLeft.toDouble()) / repeatTime
        } else {
            0.0
        }

        val repeatDist = entry.repeatIntervalDistance
        val mileageUrgency = if (mileageLeft != null && repeatDist != null && repeatDist > 0 && currentMileage > 0) {
            (repeatDist - mileageLeft.toDouble()) / repeatDist
        } else {
            0.0
        }

        val maxUrgency = maxOf(timeUrgency, mileageUrgency)

        val level = if (maxUrgency == 0.0) {
            val dLeft = daysLeft ?: Long.MAX_VALUE
            val mLeft = mileageLeft ?: Int.MAX_VALUE

            when {
                dLeft <= 7 || mLeft <= 200 -> Level.RED
                dLeft in 8..21 || mLeft in 201..600 -> Level.YELLOW
                else -> Level.GREEN
            }
        } else {
            when {
                maxUrgency >= 0.95 -> Level.RED
                maxUrgency >= 0.85 -> Level.YELLOW
                else -> Level.GREEN
            }
        }

        return TaskStatus(level, displayMessage)
    }

}