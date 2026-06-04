package com.dnyzhnyk.carcarelog.vehicles_tasks.ui

import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter

class TasksPagerAdapter(
    fragment: Fragment,
    private val vehicleId: Int,
    private val currentMileage: Int
) : FragmentStateAdapter(fragment) {

    override fun getItemCount(): Int = 2

    override fun createFragment(position: Int): Fragment {
        return when (position) {
            0 -> TasksFragment.newInstance(vehicleId, currentMileage)
            1 -> HistoryFragment.newInstance(vehicleId, currentMileage)
            else -> throw IllegalArgumentException("Invalid position $position")
        }
    }

}