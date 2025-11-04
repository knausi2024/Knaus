@file:Suppress("DEPRECATION")


package com.example.wasser

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import java.util.UUID

@SuppressLint("MissingPermission")
class BleApi(private val context: Context) {

    // --- Nordic UART Service UUIDs ---
    private val NUS_SERVICE_UUID: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
    private val NUS_RX_CHAR_UUID: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E") // App -> ESP32 (WRITE)
    private val NUS_TX_CHAR_UUID: UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E") // ESP32 -> App (NOTIFY)
    private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    // --- State ---
    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val btAdapter: BluetoothAdapter? get() = btManager.adapter
    private val scanner: BluetoothLeScanner? get() = btAdapter?.bluetoothLeScanner

    private var scanning = false
    private var bluetoothGatt: BluetoothGatt? = null
    private var txCharacteristic: BluetoothGattCharacteristic? = null
    private var rxCharacteristic: BluetoothGattCharacteristic? = null

    var isConnected: Boolean = false
        private set

    /** Setze hier deinen Handler, um empfangene Textdaten zu bekommen. */
    var onDataReceived: ((String) -> Unit)? = null

    // --- Permissions helper ---
    private fun hasBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            // Pre-S: Location wird fürs Scannen benötigt
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    // --- Scan ---
    fun startScan(onDeviceFound: (BluetoothDevice) -> Unit) {
        if (!hasBlePermissions()) {
            Log.w("BLE", "startScan: fehlende Berechtigungen")
            return
        }
        if (scanning) return
        val sc = scanner ?: run {
            Log.e("BLE", "startScan: kein Scanner verfügbar")
            return
        }
        scanning = true
        sc.startScan(scanCallback(onDeviceFound))
        Log.d("BLE", "Scan gestartet")
    }

    fun stopScan() {
        if (!scanning) return
        val sc = scanner ?: return
        // Wir können keinen neuen Callback-Instanz geben; daher halten wir ihn in einem Feld.
        sc.stopScan(_scanCb)
        scanning = false
        Log.d("BLE", "Scan gestoppt")
    }

    // Wir halten eine Instanz, damit stopScan funktioniert.
    private var _scanCb: ScanCallback? = null
    private fun scanCallback(onDeviceFound: (BluetoothDevice) -> Unit): ScanCallback {
        if (_scanCb != null) return _scanCb!!
        _scanCb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device
                // Optionaler Filter: nur Geräte mit "ESP32" im Namen
                if (device.name?.contains("ESP32", ignoreCase = true) == true) {
                    onDeviceFound(device)
                }
            }
            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { r ->
                    val d = r.device
                    if (d.name?.contains("ESP32", ignoreCase = true) == true) {
                        onDeviceFound(d)
                    }
                }
            }
            override fun onScanFailed(errorCode: Int) {
                Log.e("BLE", "Scan fehlgeschlagen: $errorCode")
            }
        }
        return _scanCb!!
    }

    // --- Connect ---
    fun connect(device: BluetoothDevice) {
        if (!hasBlePermissions()) {
            Log.w("BLE", "connect: fehlende Berechtigungen")
            return
        }
        try {
            stopScan()
        } catch (_: Exception) {}
        disconnect() // alte Verbindung schließen

        Log.d("BLE", "Verbinde zu ${device.name} (${device.address}) …")
        // autoConnect=false, transport LE
        bluetoothGatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } else {
            device.connectGatt(context, false, gattCallback)
        }
    }

    // --- Write Command (modern) ---
    fun sendCommand(cmd: String) {
        val data = cmd.toByteArray()
        val ch = txCharacteristic
        if (!isConnected || bluetoothGatt == null || ch == null) {
            Log.e("BLE", "sendCommand: nicht verbunden oder TX null")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // API 33+: neue Overload
            val status = bluetoothGatt!!.writeCharacteristic(
                ch,
                data,
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            )
            Log.d("BLE", "Gesendet (API33+): $cmd, status=$status")
        } else {
            @Suppress("DEPRECATION")
            run {
                ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                ch.value = data
                val ok = bluetoothGatt!!.writeCharacteristic(ch)
                Log.d("BLE", "Gesendet (legacy): $cmd, ok=$ok")
            }
        }
    }

    fun disconnect() {
        try {
            bluetoothGatt?.close()
        } catch (_: Exception) {}
        bluetoothGatt = null
        txCharacteristic = null
        rxCharacteristic = null
        isConnected = false
        Log.d("BLE", "Getrennt")
    }

    // --- GATT Callback ---
    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            Log.d("BLE", "onConnectionStateChange: status=$status state=$newState")
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.e("BLE", "Verbindungsfehler, schließe GATT")
                isConnected = false
                gatt.close()
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    isConnected = true
                    Log.d("BLE", "Verbunden – Services werden entdeckt …")
                    gatt.discoverServices()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    isConnected = false
                    Log.d("BLE", "Getrennt")
                    gatt.close()
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.e("BLE", "Service discovery fehlgeschlagen: $status")
                return
            }

            // (Optional) Logging aller Services/Chars zur Diagnose
            gatt.services.forEach { s ->
                Log.d("BLE", "Service: ${s.uuid}")
                s.characteristics.forEach { c ->
                    Log.d("BLE", "  Char: ${c.uuid} props=${c.properties}")
                }
            }

            val service = gatt.getService(NUS_SERVICE_UUID)
            if (service == null) {
                Log.e("BLE", "NUS Service nicht gefunden")
                return
            }

            txCharacteristic = service.getCharacteristic(NUS_RX_CHAR_UUID) // WRITE
            rxCharacteristic = service.getCharacteristic(NUS_TX_CHAR_UUID) // NOTIFY

            val rx = rxCharacteristic
            if (rx == null) {
                Log.e("BLE", "RX (NOTIFY) Char nicht gefunden")
                return
            }

            // Notifications aktivieren
            val ok = gatt.setCharacteristicNotification(rx, true)
            Log.d("BLE", "setCharacteristicNotification=${ok}")

            val cccd = rx.getDescriptor(CCCD_UUID)
            if (cccd != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val status = gatt.writeDescriptor(
                        cccd,
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    )
                    Log.d("BLE", "writeDescriptor(API33+): $status")
                } else {
                    @Suppress("DEPRECATION")
                    run {
                        cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        val written = gatt.writeDescriptor(cccd)
                        Log.d("BLE", "writeDescriptor(legacy): $written")
                    }
                }
            } else {
                Log.w("BLE", "CCCD nicht gefunden (${CCCD_UUID}) – Notifications evtl. nicht aktiv")
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (characteristic.uuid == NUS_TX_CHAR_UUID) {
                val bytes = characteristic.value ?: return
                val data = bytes.decodeToString()
                Log.d("BLE", "Empfangen: $data")
                onDataReceived?.invoke(data)
            }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == NUS_TX_CHAR_UUID) {
                val bytes = characteristic.value ?: return
                val data = bytes.decodeToString()
                Log.d("BLE", "Gelesen: $data")
                onDataReceived?.invoke(data)
            }
        }
    }
}
