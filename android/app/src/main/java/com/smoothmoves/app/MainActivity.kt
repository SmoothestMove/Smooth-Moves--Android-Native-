package com.smoothmoves.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.smoothmoves.app.ui.navigation.SmoothMovesAppRoot
import com.smoothmoves.app.ui.theme.SmoothMovesTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val appContainer = (application as SmoothMovesApp).container
        setContent {
            SmoothMovesTheme {
                SmoothMovesAppRoot(container = appContainer)
            }
        }
    }
}
