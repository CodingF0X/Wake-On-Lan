package com.example.wakeonlan

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.example.wakeonlan.ui.theme.WakeOnLanTheme
import com.example.wakeonlan.ui.wol.WolScreen
import com.example.wakeonlan.ui.wol.WolViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.minutes

class MainActivity : ComponentActivity() {
    private val wolViewModel: WolViewModel by viewModels {
        WolViewModel.factory(applicationContext)
    }

    private var idleSleepJob: Job? = null
    private var isInForeground = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            WakeOnLanTheme {
                WolScreen(viewModel = wolViewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        isInForeground = true
        resetIdleSleepTimer()
    }

    override fun onStop() {
        super.onStop()
        isInForeground = false
        resetIdleSleepTimer()
    }

    override fun onDestroy() {
        idleSleepJob?.cancel()
        idleSleepJob = null
        super.onDestroy()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        if (isInForeground) {
            resetIdleSleepTimer()
        }
    }

    private fun resetIdleSleepTimer() {
        idleSleepJob?.cancel()
        idleSleepJob = lifecycleScope.launch {
            delay(IDLE_SLEEP_TIMEOUT)
            wolViewModel.enterSleepMode()
            if (isInForeground) {
                moveTaskToBack(true)
            } else if (!isChangingConfigurations && !isFinishing) {
                finish()
            }
        }
    }

    private companion object {
        val IDLE_SLEEP_TIMEOUT = 5.minutes
    }
}
