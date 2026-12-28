package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import com.example.data.remote.SupabaseConfig
import com.example.ui.screens.MainAppContainer
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.SurveillanceViewModel
import io.github.jan.supabase.auth.handleDeeplinks

class MainActivity : ComponentActivity() {
  private val viewModel: SurveillanceViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE)
    )
    WindowCompat.getInsetsController(window, window.decorView).apply {
      isAppearanceLightStatusBars = true
      isAppearanceLightNavigationBars = true
    }
    handleAuthDeepLink(intent)
    setContent {
      MyApplicationTheme {
        Scaffold(
          modifier = Modifier.fillMaxSize(),
          containerColor = MaterialTheme.colorScheme.background,
          contentWindowInsets = WindowInsets.safeDrawing
        ) { innerPadding ->
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(innerPadding)
          ) {
            MainAppContainer(viewModel = viewModel)
          }
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleAuthDeepLink(intent)
  }

  private fun handleAuthDeepLink(intent: Intent?) {
    val data = intent?.data ?: return
    if (data.scheme != SupabaseConfig.OAUTH_SCHEME || data.host != SupabaseConfig.OAUTH_HOST) return

    val callbackError = data.getQueryParameter("error_description") ?: data.getQueryParameter("error")
    if (!callbackError.isNullOrBlank()) {
      viewModel.onOAuthCallbackError(callbackError)
      return
    }

    val client = SupabaseConfig.clientOrNull()
    if (client == null) {
      viewModel.onOAuthCallbackError(
        SupabaseConfig.configurationErrorMessage ?: "Supabase não está configurado."
      )
      return
    }

    try {
      client.handleDeeplinks(intent) { session ->
        viewModel.onOAuthSessionEstablished(session.user?.email)
      }
    } catch (e: Exception) {
      viewModel.onOAuthCallbackError(e.message ?: "Erro ao processar o retorno de autenticação Google.")
    }
  }
}
