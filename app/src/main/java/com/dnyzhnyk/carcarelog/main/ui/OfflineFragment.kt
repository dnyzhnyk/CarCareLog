package com.dnyzhnyk.carcarelog.main.ui

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.animation.doOnEnd
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.settings.ui.SettingsActivity
import com.dnyzhnyk.carcarelog.main.presentation.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Fragment displayed when the app detects no internet connection
 */
class OfflineFragment : Fragment(R.layout.fragment_no_internet) {

    /**
     * Shared ViewModel scoped to the parent Activity
     */
    private lateinit var viewModel: MainViewModel
    /**
     * Reference to the flickering animator
     */
    private var glowAnimator: AnimatorSet? = null

    /**
     * Standard lifecycle method used to initialize the shared ViewModel
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel = ViewModelProvider(requireActivity())[MainViewModel::class.java]
        setupRetryLogic(view)

        val vGlowLight = view.findViewById<View>(R.id.vGlowLight)
        viewLifecycleOwner.lifecycleScope.launch {
            delay(2000)
            if (isAdded) {
                startFlickerAnimation(vGlowLight)
            }
        }

        val animationRotate = AnimationUtils.loadAnimation(context, R.anim.rotate_settings)

        view.findViewById<ImageButton>(R.id.btnSettings).setOnClickListener { btn ->
            btn.startAnimation(animationRotate)
            startActivity(Intent(context, SettingsActivity::class.java))
        }
    }

    /**
     * Configures the click listener for the retry button
     */
    private fun setupRetryLogic(view: View) {
        val btnRetry = view.findViewById<LinearLayout>(R.id.btnRetry)
        val ivRetryIcon = view.findViewById<ImageView>(R.id.ivRetryIcon)

        btnRetry.setOnClickListener {
            val animation = AnimationUtils.loadAnimation(context, R.anim.rotate_retry)
            ivRetryIcon.startAnimation(animation)
            viewModel.checkConnection()
        }
    }

    /**
     * Starts a flickering animation
     */
    private fun startFlickerAnimation(glowView: View) {

        val fadeIn = ObjectAnimator.ofFloat(glowView, View.ALPHA, 0f, 1f).apply {
            duration = 300
            repeatMode = ValueAnimator.REVERSE
            repeatCount = 5
        }

        fadeIn.doOnEnd {
            glowView.postDelayed({ if (isAdded) startFlickerAnimation(glowView) }, 3000)
        }

        fadeIn.start()
    }

    /**
     * Cleans up the animator and pending tasks
     */
    override fun onDestroyView() {
        super.onDestroyView()
        glowAnimator?.cancel()
    }

}