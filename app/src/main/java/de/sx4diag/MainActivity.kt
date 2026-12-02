package de.sx4diag

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import de.sx4diag.ui.AppScreen
import de.sx4diag.ui.Sx4Theme

class MainActivity : ComponentActivity() {

    private val vm: DiagViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Sx4Theme {
                AppScreen(vm)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Nach dem Koppeln in den Einstellungen oder dem Einschalten von Bluetooth
        vm.refreshBluetooth()
    }
}
