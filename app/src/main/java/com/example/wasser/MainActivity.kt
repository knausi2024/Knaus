package com.example.wasser

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.wasser.ui.theme.WasserTheme

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    private lateinit var ble: BleApi

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ble = BleApi(this) // ✅ Eine Instanz für alle Screens

        setContent {
            WasserTheme {
                var currentScreen by remember { mutableStateOf("flow") }
                val context = this

                RequestPermissions(
                    context = context,
                )

                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    when (currentScreen) {
                                        "flow" -> "ESP32 Flow Monitor"
                                        "level" -> "Level Sensor"
                                        "settings" -> "Einstellungen"
                                        else -> "ESP32 Flow Monitor"
                                    }
                                )
                            },
                            actions = {
                                if (currentScreen != "settings") {
                                    IconButton(onClick = { currentScreen = "settings" }) {
                                        Icon(Icons.Default.Settings, contentDescription = "Einstellungen")
                                    }
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    Box(Modifier.padding(innerPadding)) {
                        when (currentScreen) {
                            "flow" -> FlowScreenBLE(ble = ble, onNavigateLevel = { currentScreen = "level" })
                            "level" -> LevelScreenBLE(ble = ble, onNavigateBack = { currentScreen = "flow" })
                            "settings" -> SettingsScreenBLE(ble = ble, onNavigateBack = { currentScreen = "flow" })
                        }
                    }
                }
            }
        }
    }
}
