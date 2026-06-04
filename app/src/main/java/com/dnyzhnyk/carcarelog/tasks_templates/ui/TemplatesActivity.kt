package com.dnyzhnyk.carcarelog.tasks_templates.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import com.dnyzhnyk.carcarelog.BuildConfig
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.auth.data.repository.AuthRepository
import com.dnyzhnyk.carcarelog.tasks_templates.data.network.TemplateApi
import com.dnyzhnyk.carcarelog.tasks_templates.data.repository.TemplateRepository
import com.dnyzhnyk.carcarelog.tasks_templates.presentation.TemplatesViewModel
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Host activity for the Task Templates feature
 */
class TemplatesActivity : AppCompatActivity() {

    lateinit var viewModel: TemplatesViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_templates)

        setupViewModel()
        setupEdgeToEdge()

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.templates_fragment_container, TemplatesFragment())
                .commit()
        }
    }

    /**
     * Configures edge-to-edge display to ensure content isn't obscured by system bars
     */
    private fun setupEdgeToEdge() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.templates_fragment_container)) { view, insets ->
            val insetsType = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            val safeInsets = insets.getInsets(insetsType)
            view.setPadding(safeInsets.left, safeInsets.top, safeInsets.right, safeInsets.bottom)
            insets
        }
    }

    /**
     * Manually constructs the dependency graph and initializes the [TemplatesViewModel]
     */
    private fun setupViewModel() {
        val authRepository = AuthRepository(this)

        val okHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
            val token = authRepository.getAccessToken()
            val req = chain.request().newBuilder()
            if (!token.isNullOrEmpty()) {
                req.header("Authorization", "Bearer $token")
            }
            chain.proceed(req.build())
        }.build()

        val retrofit = Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        val api = retrofit.create(TemplateApi::class.java)
        val repository = TemplateRepository(api)

        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return TemplatesViewModel(repository) as T
            }
        }

        viewModel = ViewModelProvider(this, factory)[TemplatesViewModel::class.java]
    }

}