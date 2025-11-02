package com.example.wasser

import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlowScreenBLE(
    ble: BleApi,
    onNavigateLevel: () -> Unit
) {
    var isConnected by remember { mutableStateOf(false) }
    var flowRate by remember { mutableStateOf(0.0) }
    var totalLife by remember { mutableStateOf(0.0) }
    var totalReset by remember { mutableStateOf(0.0) }
    var tankLeft by remember { mutableStateOf(0.0) }
    var message by remember { mutableStateOf("") }

    // --- Scan starten ---
    LaunchedEffect(Unit) {
        ble.startScan { device ->
            Log.d("BLE", "Gefunden: ${device.name}")
            if (device.name?.contains("ESP32", true) == true) {
                ble.connect(device)
            }
        }
    }

    // --- Callback für empfangene Daten ---
    LaunchedEffect(Unit) {
        ble.onDataReceived = { data: String ->
            message = data
            Log.d("BLE", "Empfangen: $data")
            try {
                val json = JSONObject(data)
                flowRate = json.optDouble("lmin", 0.0)
                totalLife = json.optDouble("t2", 0.0)
                totalReset = json.optDouble("t0", 0.0)
                tankLeft = json.optDouble("tankLeft", 0.0)
            } catch (e: Exception) {
                Log.e("BLE", "Fehler beim JSON-Parsing: ${e.message}")
            }
        }
    }

    // --- Verbindung überwachen ---
    LaunchedEffect(ble.isConnected) {
        isConnected = ble.isConnected
    }

    // --- Oberfläche ---
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ESP32 Flow Monitor") },
                actions = {
                    Text(
                        if (isConnected) "🟢 Verbunden" else "🔴 Getrennt",
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            )
        }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Live-Werte", fontSize = 22.sp)

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Durchfluss: ${"%.2f".format(flowRate)} L/min")
                    Text("Gesamt (Reset): ${"%.2f".format(totalReset)} L")
                    Text("Lebenszeit: ${"%.2f".format(totalLife)} L")
                    Text("Tank Rest: ${"%.1f".format(tankLeft)} L")
                }
            }

            Button(
                onClick = { ble.sendCommand("getMetrics") },
                enabled = isConnected
            ) {
                Text("Aktualisieren")
            }

            Button(
                onClick = onNavigateLevel,
                enabled = isConnected
            ) {
                Text("Level-Anzeige öffnen")
            }

            if (message.isNotEmpty()) {
                Text("Letzte Nachricht:\n$message", fontSize = 14.sp)
            }
        }
    }
}
