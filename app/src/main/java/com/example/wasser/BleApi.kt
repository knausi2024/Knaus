package com.example.wasser

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat

@SuppressLint("MissingPermission")
class BleApi(private val context: Context) {

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager.adapter
    private var bluetoothGatt: BluetoothGatt? = null
    private var txCharacteristic: BluetoothGattCharacteristic? = null
    private var rxCharacteristic: BluetoothGattCharacteristic? = null

    private var scanner: BluetoothLeScanner? = bluetoothAdapter?.bluetoothLeScanner
    var isConnected = false
        private set

    // Callback für FlowScreenBLE
    var onDataReceived: ((String) -> Unit)? = null

    private val serviceUUID = BleIds.SERVICE
    private val txUUID = BleIds.TX_NOTIFY
    private val rxUUID = BleIds.RX_WRITE

    // --- Scan starten ---
    fun startScan(onDeviceFound: (BluetoothDevice) -> Unit) {
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled || ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
            Log.e("BLE", "Bluetooth nicht aktiviert")
            return
        }
        scanner = bluetoothAdapter.bluetoothLeScanner
        scanner?.startScan(object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device
                if (device.name != null) {
                    Log.d("BLE", "Gefunden: ${device.name}")
                    onDeviceFound(device)
                }
            }

            override fun onScanFailed(errorCode: Int) {
                Log.e("BLE", "Scan fehlgeschlagen: $errorCode")
            }
        })
    }

    fun stopScan() {
        scanner?.stopScan(object : ScanCallback() {})
    }

    // --- Verbindung herstellen ---
    fun connect(device: BluetoothDevice) {
        Log.d("BLE", "Verbinde mit ${device.name}")
        bluetoothGatt = device.connectGatt(context, false, gattCallback)
    }

    // --- Senden von Kommandos ---
    fun sendCommand(cmd: String) {
        if (isConnected && txCharacteristic != null) {
            txCharacteristic?.value = cmd.toByteArray()
            bluetoothGatt?.writeCharacteristic(txCharacteristic)
            Log.d("BLE", "Gesendet: $cmd")
        } else {
            Log.e("BLE", "Nicht verbunden oder TX-Charakteristik null")
        }
    }

    // --- BLE Callback ---
    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    Log.i("BLE", "Verbunden mit GATT-Server")
                    isConnected = true
                    bluetoothGatt = gatt
                    gatt.discoverServices()
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    Log.w("BLE", "Verbindung getrennt")
                    isConnected = false
                    bluetoothGatt = null
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val service = gatt.getService(serviceUUID)
                txCharacteristic = service?.getCharacteristic(txUUID)
                rxCharacteristic = service?.getCharacteristic(rxUUID)

                rxCharacteristic?.let { characteristic ->
                    gatt.setCharacteristicNotification(characteristic, true)
                    val descriptor =
                        characteristic.getDescriptor(
                            java.util.UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
                        )
                    descriptor?.let {
                        it.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        gatt.writeDescriptor(it)
                    }
                    Log.d("BLE", "Notifications aktiviert")
                }
            } else {
                Log.e("BLE", "Service discovery failed mit status $status")
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            val data = characteristic.value?.decodeToString() ?: return
            Log.d("BLE", "Empfangen: $data")
            onDataReceived?.invoke(data)
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val data = characteristic.value?.decodeToString() ?: return
                Log.d("BLE", "Gelesen: $data")
                onDataReceived?.invoke(data)
            }
        }
    }

    fun disconnect() {
        bluetoothGatt?.close()
        bluetoothGatt = null
        isConnected = false
    }
}
