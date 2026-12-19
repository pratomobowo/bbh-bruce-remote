package com.bruceremote.desktop

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.fazecast.jSerialComm.SerialPort

/** Spike entry point: proves Compose Desktop + jSerialComm resolve and compile in this toolchain. */
fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Bruce Remote") {
        MaterialTheme {
            val ports = remember { SerialPort.getCommPorts().joinToString(", ") { it.systemPortName } }
            Text("Bruce Remote desktop spike. Ports: [$ports]")
        }
    }
}
