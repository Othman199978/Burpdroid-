package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.BurpDroidApp
import com.example.ui.MainViewModel
import com.example.ui.theme.BurpDroidTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val darkTheme by viewModel.darkAppTheme.collectAsStateWithLifecycle()
            BurpDroidTheme(darkTheme = darkTheme) {
                BurpDroidApp(viewModel)
            }
        }
    }
}
