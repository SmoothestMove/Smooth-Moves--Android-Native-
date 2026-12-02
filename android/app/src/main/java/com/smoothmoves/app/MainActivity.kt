package com.smoothmoves.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.smoothmoves.app.ui.navigation.SmoothMovesNavHost
import com.smoothmoves.app.ui.theme.SmoothMovesTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            SmoothMovesTheme {
                SmoothMovesNavHost()
            }
        }
    }
}
