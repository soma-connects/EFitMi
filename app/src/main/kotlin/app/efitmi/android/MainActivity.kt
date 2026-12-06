package app.efitmi.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import app.efitmi.android.ui.MeasureScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Draw under the system bars; the screen's Scaffold keeps content clear of them.
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                MeasureScreen()
            }
        }
    }
}
