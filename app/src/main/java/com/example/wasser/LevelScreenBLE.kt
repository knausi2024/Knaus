package com.example.wasser

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LevelScreenBLE(
    ble: BleApi,
    onNavigateBack: () -> Unit = {}
) {
    var pitch by remember { mutableStateOf(0.0) }
    var roll by remember { mutableStateOf(0.0) }
    var connected by remember { mutableStateOf(false) }

    // Verbindung prüfen
    LaunchedEffect(Unit) {
        connected = ble.isConnected
        if (connected) {
            ble.sendCommand("GETLEVEL")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Level-Anzeige", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(20.dp))

        Text("Pitch: ${"%.2f".format(pitch)}°")
        Text("Roll: ${"%.2f".format(roll)}°")

        Spacer(Modifier.height(40.dp))

        Button(onClick = { ble.sendCommand("LEVELZERO") }) {
            Text("Kalibrieren")
        }

        Spacer(Modifier.height(20.dp))

        Button(onClick = onNavigateBack) {
            Text("Zurück")
        }
    }
}
