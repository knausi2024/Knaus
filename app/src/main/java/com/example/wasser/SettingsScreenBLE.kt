@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.wasser

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONObject

// ---------- DataStore (lokale Persistenz) ----------
val Context.settingsDataStore by preferencesDataStore(name = "settings")

private object PrefKeys {
    val TOL_GREEN = doublePreferencesKey("tol_green")
    val TOL_YELLOW = doublePreferencesKey("tol_yellow")
    val TANK_CAP  = doublePreferencesKey("tank_cap")
}

private class SettingsRepo(private val context: Context) {
    val tolGreenFlow = context.settingsDataStore.data.map { it[PrefKeys.TOL_GREEN] ?: 0.5 }
    val tolYellowFlow = context.settingsDataStore.data.map { it[PrefKeys.TOL_YELLOW] ?: 1.5 }
    val tankCapFlow  = context.settingsDataStore.data.map { it[PrefKeys.TANK_CAP]  ?: 100.0 }

    suspend fun saveTol(g: Double, y: Double) {
        context.settingsDataStore.edit {
            it[PrefKeys.TOL_GREEN] = g
            it[PrefKeys.TOL_YELLOW] = y
        }
    }
    suspend fun saveTankCap(cap: Double) {
        context.settingsDataStore.edit {
            it[PrefKeys.TANK_CAP] = cap
        }
    }
}

// ---------- UI ----------
@Composable
fun SettingsScreenBLE(
    ble: BleApi,
    onNavigateBack: () -> Unit
) {
    val ctx = LocalContext.current
    val repo = remember { SettingsRepo(ctx) }
    val scope = rememberCoroutineScope()

    // Toleranzen (lokal)
    val tolGreenSaved by repo.tolGreenFlow.collectAsState(initial = 0.5)
    val tolYellowSaved by repo.tolYellowFlow.collectAsState(initial = 1.5)
    var tolGreen by remember { mutableStateOf(tolGreenSaved.toString()) }
    var tolYellow by remember { mutableStateOf(tolYellowSaved.toString()) }
    var tolMsg by remember { mutableStateOf("") }

    // Tank
    val tankCapSaved by repo.tankCapFlow.collectAsState(initial = 100.0)
    var tankCap by remember { mutableStateOf(tankCapSaved.toString()) }
    var tankMsg by remember { mutableStateOf("") }

    // Kalibrierung (vom ESP32)
    var kSlowOld by remember { mutableStateOf<Double?>(null) }
    var kFastOld by remember { mutableStateOf<Double?>(null) }
    var appSlow by remember { mutableStateOf("") }
    var scaleSlow by remember { mutableStateOf("") }
    var appFast by remember { mutableStateOf("") }
    var scaleFast by remember { mutableStateOf("") }
    var previewSlow by remember { mutableStateOf<Double?>(null) }
    var previewFast by remember { mutableStateOf<Double?>(null) }
    var calMsg by remember { mutableStateOf("") }

    // Handler setzen / zurücksetzen + beim Eintritt GET_CAL senden
    DisposableEffect(Unit) {
        val previous = ble.onDataReceived
        ble.onDataReceived = { data ->
            try {
                val json = JSONObject(data)
                if (json.has("kslow") && json.has("kfast")) {
                    kSlowOld = json.optDouble("kslow")
                    kFastOld = json.optDouble("kfast")
                }
                if (json.has("ok"))  calMsg = json.getString("ok")
                if (json.has("err")) calMsg = "Fehler: ${json.getString("err")}"
            } catch (_: Exception) { /* andere JSONs ignorieren */ }
        }
        ble.sendCommand("GET_CAL")
        onDispose { ble.onDataReceived = previous }
    }

    fun parseDouble(s: String): Double? =
        s.trim().replace(',', '.').toDoubleOrNull()

    fun computeNewK(old: Double?, appLiters: String, scaleLiters: String): Double? {
        val a = parseDouble(appLiters)
        val s = parseDouble(scaleLiters)
        if (old == null || a == null || s == null || s <= 0.0) return null
        // K_neu = K_alt * (AppLiter / WaageLiter)
        return old * (a / s)
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Einstellungen") }) }
    ) { inner ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ---------- Toleranz ----------
            item {
                Text("Toleranz (lokal)", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = tolGreen,
                    onValueChange = { tolGreen = it },
                    label = { Text("Toleranz Grün (°)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tolYellow,
                    onValueChange = { tolYellow = it },
                    label = { Text("Toleranz Gelb (°)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        val g = parseDouble(tolGreen)
                        val y = parseDouble(tolYellow)
                        if (g != null && y != null) {
                            scope.launch {
                                repo.saveTol(g, y)
                                tolMsg = "Toleranz gespeichert (lokal)"
                                // Wenn Firmware SET_TOL unterstützt:
                                // ble.sendCommand("SET_TOL,$g,$y")
                            }
                        } else {
                            tolMsg = "Bitte gültige Zahlen eingeben"
                        }
                    }
                ) { Text("Toleranz speichern") }

                if (tolMsg.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(tolMsg, color = MaterialTheme.colorScheme.onSurface)
                }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))
            }

            // ---------- Tank ----------
            item {
                Text("Tank", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = tankCap,
                    onValueChange = { tankCap = it },
                    label = { Text("Tankgröße (Liter)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val cap = parseDouble(tankCap)
                        if (cap != null && cap > 0) {
                            scope.launch { repo.saveTankCap(cap) }
                            ble.sendCommand("SET_TANK,${"%.1f".format(cap)}")
                            tankMsg = "Tankgröße gespeichert"
                        } else {
                            tankMsg = "Bitte gültige Tankgröße eingeben"
                        }
                    }) { Text("Tankgröße speichern") }

                    Button(onClick = { ble.sendCommand("RESET_TOTAL") }) { Text("Gesamt zurücksetzen") }
                    Button(onClick = { ble.sendCommand("RESET_LIFE") }) { Text("Lebenszeit zurücksetzen") }
                }

                if (tankMsg.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(tankMsg, color = MaterialTheme.colorScheme.onSurface)
                }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))
            }

            // ---------- Kalibrierung ----------
            item {
                Text("Kalibrierung (Pulses/Liter)", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("K_slow alt: ${kSlowOld?.let { "%.3f".format(it) } ?: "—"}")
                    Text("K_fast alt: ${kFastOld?.let { "%.3f".format(it) } ?: "—"}")
                }

                Spacer(Modifier.height(10.dp))
                Text("Langsamer Durchfluss (unter P_slow)")
                OutlinedTextField(
                    value = appSlow,
                    onValueChange = { appSlow = it },
                    label = { Text("App-Liter (Langsam)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = scaleSlow,
                    onValueChange = { scaleSlow = it },
                    label = { Text("Waage-Liter (Langsam)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))
                Text("Schneller Durchfluss (über P_fast)")
                OutlinedTextField(
                    value = appFast,
                    onValueChange = { appFast = it },
                    label = { Text("App-Liter (Schnell)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = scaleFast,
                    onValueChange = { scaleFast = it },
                    label = { Text("Waage-Liter (Schnell)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        previewSlow = computeNewK(kSlowOld, appSlow, scaleSlow)
                        previewFast = computeNewK(kFastOld, appFast, scaleFast)
                    }) { Text("Vorschau berechnen") }

                    Button(onClick = {
                        val ks = previewSlow ?: computeNewK(kSlowOld, appSlow, scaleSlow)
                        val kf = previewFast ?: computeNewK(kFastOld, appFast, scaleFast)

                        val finalKs = ks ?: kSlowOld
                        val finalKf = when {
                            kf != null -> kf
                            ks != null && kSlowOld != null && kFastOld != null ->
                                kFastOld!! * (ks / kSlowOld!!)
                            else -> kFastOld
                        }

                        if (finalKs != null && finalKf != null) {
                            ble.sendCommand("SET_CAL,${"%.3f".format(finalKs)},${"%.3f".format(finalKf)}")
                            calMsg = "Kalibrierung gesendet"
                        } else {
                            calMsg = "Eingaben unvollständig"
                        }
                    }) { Text("Anwenden & Speichern") }
                }

                if (previewSlow != null || previewFast != null) {
                    Spacer(Modifier.height(8.dp))
                    if (previewSlow != null) Text("K_slow neu: ${"%.3f".format(previewSlow)}")
                    if (previewFast != null) Text("K_fast neu: ${"%.3f".format(previewFast)}")
                }

                if (calMsg.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(calMsg, color = MaterialTheme.colorScheme.onSurface)
                }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))
            }

            // ---------- Zurück ----------
            item {
                Button(onClick = onNavigateBack) { Text("Zurück") }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
