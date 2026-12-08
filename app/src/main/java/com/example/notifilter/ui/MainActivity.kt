package com.example.notifilter.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableIntStateOf

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_TAB = "tab"
        const val TAB_RULES = 0
        const val TAB_HISTORY = 1
        const val TAB_SETTINGS = 2
    }

    private val requestedTab = mutableIntStateOf(-1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestedTab.intValue = intent.getIntExtra(EXTRA_TAB, -1)
        setContent {
            NotiFilterTheme {
                AppRoot(requestedTab = requestedTab.intValue, onTabConsumed = { requestedTab.intValue = -1 })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requestedTab.intValue = intent.getIntExtra(EXTRA_TAB, -1)
    }
}
