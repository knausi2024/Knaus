package com.example.wasser
import java.util.UUID

object BleIds {
    val SERVICE = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
    // ESP32 RX (App WRITE → ESP32 empfängt)
    val RX_WRITE = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
    // ESP32 TX (ESP32 NOTIFY → App empfängt)
    val TX_NOTIFY = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
}
