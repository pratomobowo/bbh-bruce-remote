package com.bruceremote.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bruceremote.BruceViewModel
import com.bruceremote.LinkStatus
import com.bruceremote.ui.components.ActivityLed
import com.bruceremote.ui.components.CyberBackground
import com.bruceremote.ui.components.GlitchTitle
import com.bruceremote.ui.components.NeonButton
import com.bruceremote.ui.components.StatusDot
import com.bruceremote.ui.components.rememberChamfer
import com.bruceremote.ui.screens.FlashScreen
import com.bruceremote.ui.screens.LinkScreen
import com.bruceremote.ui.screens.RemoteScreen
import com.bruceremote.ui.screens.TerminalScreen
import com.bruceremote.ui.screens.ToolsScreen
import com.bruceremote.ui.theme.Cyber
import com.bruceremote.ui.theme.CyberType

enum class Tab(val label: String, val icon: ImageVector) {
    LINK("Link", Icons.Filled.Settings),
    REMOTE("Remote", Icons.Filled.Home),
    TOOLS("Tools", Icons.Filled.Construction),
    FLASH("Flash", Icons.Filled.Build),
    TERMINAL("Term", Icons.AutoMirrored.Filled.List),
}

@Composable
fun BruceApp(vm: BruceViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.REMOTE) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }

    CyberBackground {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val wide = maxWidth >= 720.dp
            val content: @Composable (Modifier) -> Unit = { m ->
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    modifier = m,
                    label = "tab",
                ) { t ->
                    when (t) {
                        Tab.LINK -> LinkScreen(vm, wide)
                        Tab.REMOTE -> RemoteScreen(vm, wide, onOpenLink = { tab = Tab.LINK })
                        Tab.TOOLS -> ToolsScreen(vm, wide)
                        Tab.FLASH -> FlashScreen(vm, wide)
                        Tab.TERMINAL -> TerminalScreen(vm)
                    }
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    SideRail(tab) { tab = it }
                    Column(Modifier.fillMaxSize().padding(end = 16.dp)) {
                        TopBar(vm, onOpenLink = { tab = Tab.LINK })
                        content(Modifier.fillMaxSize().padding(bottom = 16.dp))
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    TopBar(vm, onOpenLink = { tab = Tab.LINK }, compact = true)
                    content(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp))
                    BottomBar(tab) { tab = it }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp)) { data ->
                Snackbar(
                    containerColor = Cyber.SurfaceHi,
                    contentColor = Cyber.Text,
                    shape = rememberChamfer(8.dp),
                    modifier = Modifier.border(1.dp, Cyber.Magenta.copy(alpha = 0.7f), rememberChamfer(8.dp)),
                ) { Text(data.visuals.message, style = CyberType.Small) }
            }
        }
    }
}

@Composable
private fun TopBar(vm: BruceViewModel, onOpenLink: () -> Unit, compact: Boolean = false) {
    val link by vm.linkState.collectAsStateWithLifecycle()
    val devices by vm.devices.collectAsStateWithLifecycle()
    val rx by vm.rxPulse.collectAsStateWithLifecycle()
    val tx by vm.txPulse.collectAsStateWithLifecycle()

    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (compact) 14.dp else 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            GlitchTitle("BRUCE//REMOTE")
            Text("ESP32 CONTROL DECK", style = CyberType.Tiny, color = Cyber.TextDim)
        }
        if (!compact) {
            ActivityLed("RX", rx, Cyber.Lime)
            Spacer(Modifier.width(10.dp))
            ActivityLed("TX", tx, Cyber.Magenta)
            Spacer(Modifier.width(14.dp))
        }
        val (color, label) = when (link.status) {
            LinkStatus.ONLINE -> Cyber.Lime to "ONLINE"
            LinkStatus.CONNECTING -> Cyber.Amber to "LINKING"
            LinkStatus.FLASHING -> Cyber.Magenta to "FLASHING"
            LinkStatus.OFFLINE -> Cyber.Red to "OFFLINE"
        }
        if (link.status == LinkStatus.OFFLINE && devices.isNotEmpty()) {
            NeonButton("Connect", onClick = { vm.connect(devices.first()) }, compact = true, accent = Cyber.Lime)
        } else {
            StatusPill(color, label, link.device?.chip, pulsing = link.status != LinkStatus.OFFLINE, onClick = onOpenLink)
        }
    }
}

@Composable
private fun StatusPill(color: Color, label: String, detail: String?, pulsing: Boolean, onClick: () -> Unit) {
    val shape = rememberChamfer(8.dp)
    Row(
        Modifier
            .clip(shape)
            .background(color.copy(alpha = 0.08f))
            .border(1.dp, color.copy(alpha = 0.6f), shape)
            .clickable(onClick = onClick)
            .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(color, pulsing, size = 8.dp)
        Column {
            Text(label, style = CyberType.Label, color = color)
            if (detail != null) Text(detail, style = CyberType.Tiny, color = Cyber.TextDim)
        }
    }
}

@Composable
private fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clip(rememberChamfer(12.dp))
            .background(Cyber.Surface.copy(alpha = 0.95f))
            .border(1.dp, Cyber.Line, rememberChamfer(12.dp))
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        Tab.entries.forEach { t ->
            NavItem(t, t == current, Modifier.weight(1f)) { onSelect(t) }
        }
    }
}

@Composable
private fun SideRail(current: Tab, onSelect: (Tab) -> Unit) {
    Column(
        Modifier
            .fillMaxHeight()
            .width(96.dp)
            .padding(12.dp)
            .clip(rememberChamfer(14.dp))
            .background(Cyber.Surface.copy(alpha = 0.95f))
            .border(1.dp, Cyber.Line, rememberChamfer(14.dp))
            .padding(vertical = 16.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Tab.entries.forEach { t -> NavItem(t, t == current, Modifier.fillMaxWidth()) { onSelect(t) } }
    }
}

@Composable
private fun NavItem(tab: Tab, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = if (selected) Cyber.Cyan else Cyber.TextDim
    val shape = rememberChamfer(8.dp)
    Column(
        modifier
            .clip(shape)
            .background(
                if (selected) Brush.verticalGradient(listOf(Cyber.Cyan.copy(alpha = 0.18f), Cyber.Cyan.copy(alpha = 0.04f)))
                else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(tab.icon, tab.label, tint = color, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(tab.label.uppercase(), style = CyberType.Tiny, color = color)
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.width(if (selected) 22.dp else 0.dp).height(2.dp)
                .background(if (selected) Cyber.Cyan else Color.Transparent)
        )
    }
}
