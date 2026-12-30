package com.gitstore.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.gitstore.app.ui.navigation.GitStoreNavHost
import com.gitstore.app.ui.theme.GitStoreTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as GitStoreApp).container
        setContent {
            GitStoreTheme {
                GitStoreNavHost(container = appContainer)
            }
        }
    }
}
