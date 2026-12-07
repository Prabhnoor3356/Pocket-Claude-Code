package com.pocketforge.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.pocketforge.app.ui.navigation.PocketForgeApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as PocketForgeApplication).container
        setContent {
            PocketForgeApp(viewModelFactory = appContainer.viewModelFactory)
        }
    }
}
