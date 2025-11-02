package com.example.wasser

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreenBLE(ble: BleApi, onNavigateBack: () -> Unit) {

    var password by remember { mutableStateOf("") }
    var tolGreen by remember { mutableStateOf("1.0") }
    var tolYellow by remember { mutableStateOf("2.0") }

    Surface(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("⚙️ Einstellungen", fontWeight = FontWeight.Bold, fontSize = 22.sp)

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Passwort") }
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = tolGreen,
                onValueChange = { tolGreen = it },
                label = { Text("Toleranz Grün (°)") }
            )

            OutlinedTextField(
                value = tolYellow,
                onValueChange = { tolYellow = it },
                label = { Text("Toleranz Gelb (°)") }
            )

            Spacer(modifier = Modifier.height(12.dp))

            Button(onClick = {
                if (password == "1234") {
                    ble.sendCommand("SET_TOL,$tolGreen,$tolYellow")
                }
            }) {
                Text("Toleranz speichern")
            }

            Button(onClick = {
                if (password == "1234") {
                    ble.sendCommand("RESET_LIFE")
                }
            }) {
                Text("Lebenszeit zurücksetzen")
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(onClick = onNavigateBack) {
                Text("Zurück")
            }
        }
    }
}
