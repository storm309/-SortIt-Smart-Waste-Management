package com.sortit.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.google.firebase.firestore.FirebaseFirestore
import com.sortit.app.data.local.SessionManager
import com.sortit.app.data.local.SortItDatabase
import com.sortit.app.ui.screens.SortItMainScreen
import com.sortit.app.ui.screens.SplashScreen
import com.sortit.app.ui.theme.SortItTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            SortItTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    var isSplashActive by remember { mutableStateOf(true) }

                    Crossfade(
                        targetState = isSplashActive,
                        animationSpec = tween(durationMillis = 500),
                        label = "SplashToMainCrossfade"
                    ) { showSplash ->
                        if (showSplash) {
                            SplashScreen(
                                onSplashComplete = { isSplashActive = false }
                            )
                        } else {
                            SortItMainScreen()
                        }
                    }
                }
            }
        }
    }
}