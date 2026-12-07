package com.spendwise.ai

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spendwise.ai.ui.AppViewModel
import com.spendwise.ai.ui.theme.SpendWiseTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Financial screens must not appear in screenshots or the recent-apps preview (release builds only,
        // so developers can still take screenshots while building).
        if (!BuildConfig.DEBUG) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        val container = (application as SpendWiseApplication).container
        setContent {
            SpendWiseTheme {
                val vm: AppViewModel = viewModel(factory = AppViewModel.factory(container))
                SpendWiseApp(vm)
            }
        }
    }
}
