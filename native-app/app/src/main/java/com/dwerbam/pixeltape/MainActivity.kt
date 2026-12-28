package com.dwerbam.pixeltape

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.dwerbam.pixeltape.ui.AppViewModel
import com.dwerbam.pixeltape.ui.PixelBg
import com.dwerbam.pixeltape.ui.PixelTapeApp
import com.dwerbam.pixeltape.ui.PixelTapeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val vm = AppViewModel(applicationContext)
        setContent {
            PixelTapeTheme {
                Surface(modifier = Modifier.fillMaxSize().background(PixelBg), color = PixelBg) {
                    PixelTapeApp(vm)
                }
            }
        }
    }
}
