package com.ningyvu.mteam

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ningyvu.mteam.ui.MTeamApp
import com.ningyvu.mteam.ui.theme.MTeamTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as MTeamApplication).container
        setContent {
            MTeamTheme {
                MTeamApp(container = container)
            }
        }
    }
}
