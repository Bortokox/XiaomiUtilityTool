package io.github.bortokox.xiaomiutilitytool

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import io.github.bortokox.xiaomiutilitytool.ui.AppTheme
import io.github.bortokox.xiaomiutilitytool.ui.MainScreen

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
