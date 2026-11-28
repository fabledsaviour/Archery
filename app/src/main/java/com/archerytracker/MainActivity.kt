package com.archerytracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.archerytracker.ui.ArcheryNavHost
import com.archerytracker.ui.ArcheryTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val dao = (application as ArcheryApp).dao
        setContent {
            ArcheryTheme {
                ArcheryNavHost(dao)
            }
        }
    }
}
