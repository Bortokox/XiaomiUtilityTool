package io.github.cndebloater

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.cndebloater.shell.ShizukuShell
import io.github.cndebloater.ui.AppTheme
import io.github.cndebloater.ui.MainScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ShizukuShell.init()
        setContent { AppTheme { MainScreen() } }
    }

    override fun onResume() {
        super.onResume()
        // Re-check after the user returns from the Shizuku app.
        ShizukuShell.refresh()
    }
}
