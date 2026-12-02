package de.sx4diag

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.sx4diag.ui.Sx4Theme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Sx4Theme {
                // Geruest; die Reiter Verbindung, Fahrzeug, Fehler, Werte und Log folgen in Einheit 5
                Scaffold(modifier = Modifier.fillMaxSize()) { inner ->
                    Column(Modifier.padding(inner).padding(16.dp)) {
                        Text("SX4 Diagnose", style = MaterialTheme.typography.headlineSmall)
                        Text("OBD-II über ELM327 (Bluetooth)", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
