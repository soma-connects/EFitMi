package app.efitmi.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import app.efitmi.core.GirthModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Loading the bundled model proves :core is wired in and that its
        // resource file made it into the app.
        val model = GirthModel.bundled()
        setContent {
            MaterialTheme {
                Text("EFitMi: ${model.targets.joinToString { it.name }}")
            }
        }
    }
}
