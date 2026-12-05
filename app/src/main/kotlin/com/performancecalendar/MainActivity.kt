package com.performancecalendar

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.performancecalendar.ui.MainViewModel
import com.performancecalendar.ui.PerformanceCalendarRoot
import com.performancecalendar.ui.theme.PerformanceCalendarTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        val app = application as PerformanceCalendarApp

        setContent {
            PerformanceCalendarTheme {
                val mainViewModel: MainViewModel = viewModel(
                    factory = MainViewModel.Factory(app.repository)
                )
                PerformanceCalendarRoot(viewModel = mainViewModel)
            }
        }
    }
}
