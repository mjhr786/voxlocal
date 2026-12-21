package app.voxlocal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.voxlocal.ui.AppNavHost
import app.voxlocal.ui.theme.VoxLocalTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val factory = VoxLocalViewModelFactory((application as VoxLocalApp).appGraph)
        setContent {
            VoxLocalTheme {
                AppNavHost(factory)
            }
        }
    }
}
