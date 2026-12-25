package com.bruceremote.desktop

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.bruceremote.desktop.ui.Cyber
import com.bruceremote.desktop.ui.FlashApp
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

fun main() = application {
    val controller = remember { FlashController() }
    val state = rememberWindowState(size = DpSize(760.dp, 820.dp))
    Window(onCloseRequest = ::exitApplication, state = state, title = "BBH Wifi Shark — Desktop") {
        MaterialTheme(colorScheme = darkColorScheme(primary = Cyber.Cyan, background = Cyber.Bg, surface = Cyber.Surface)) {
            FlashApp(controller, onBrowse = ::pickBinFile)
        }
    }
}

/** Native file chooser for a firmware .bin; returns null if the user cancels. */
private fun pickBinFile(): File? {
    val dialog = FileDialog(null as Frame?, "Pilih firmware .bin", FileDialog.LOAD)
    dialog.setFilenameFilter { _, name -> name.endsWith(".bin", ignoreCase = true) }
    dialog.isVisible = true
    val dir = dialog.directory ?: return null
    val file = dialog.file ?: return null
    return File(dir, file)
}
