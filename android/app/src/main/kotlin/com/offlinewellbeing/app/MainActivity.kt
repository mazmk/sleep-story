package com.offlinewellbeing.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.offlinewellbeing.features.WellbeingViewModel
import com.offlinewellbeing.ui.WellbeingTheme

class MainActivity : ComponentActivity() {
    private val model: WellbeingViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { WellbeingTheme { WellbeingNavigation(model) } }
    }

    override fun onStart() {
        super.onStart()
        model.refresh()
    }
}
