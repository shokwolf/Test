package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.GoldSilverCalculatorScreen
import com.example.viewmodel.GoldSilverViewModel

class MainActivity : ComponentActivity() {

  private val viewModel: GoldSilverViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    setContent {
      GoldSilverCalculatorScreen(viewModel = viewModel)
    }
  }

  override fun onResume() {
    super.onResume()
    viewModel.onLifecycleResume()
  }

  override fun onPause() {
    viewModel.onLifecyclePause()
    super.onPause()
  }
}
