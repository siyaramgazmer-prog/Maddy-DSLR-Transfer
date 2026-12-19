package com.maddy.dslrtransfer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Gold = Color(0xFFD4AF37)
private val Black = Color(0xFF090909)
private val Panel = Color(0xFF191919)
private val Muted = Color(0xFFAAAAAA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaddyApp() }
    }
}

@Composable
fun MaddyApp() {
    var screen by remember { mutableStateOf("Home") }
    var connection by remember { mutableStateOf("Not connected") }
    var selected by remember { mutableIntStateOf(0) }
    MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Black, surface = Panel)) {
        Scaffold(
            containerColor = Black,
            bottomBar = {
                NavigationBar(containerColor = Panel, contentColor = Gold) {
                    listOf("Home", "Gallery", "History", "Settings").forEach { item ->
                        NavigationBarItem(
                            selected = screen == item,
                            onClick = { screen = item },
                            icon = { Icon(when(item) {
                                "Home" -> Icons.Default.Home
                                "Gallery" -> Icons.Default.PhotoLibrary
                                "History" -> Icons.Default.History
                                else -> Icons.Default.Settings
                            }, contentDescription = item) },
                            label = { Text(item) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = Gold, selectedTextColor = Gold, indicatorColor = Color(0xFF39301A), unselectedIconColor = Muted, unselectedTextColor = Muted)
                        )
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().background(Black).padding(padding).padding(20.dp)) {
                when (screen) {
                    "Home" -> HomeScreen(connection,
                        onConnect = { screen = "Connect" },
                        onGallery = { screen = "Gallery" })
                    "Connect" -> ConnectScreen(connection) { connection = it }
                    "Gallery" -> GalleryScreen { screen = "Preview" }
                    "Preview" -> PreviewScreen { screen = "Transfer" }
                    "Transfer" -> TransferScreen { screen = "History" }
                    "History" -> HistoryScreen()
                    "Settings" -> SettingsScreen()
                }
            }
        }
    }
}

@Composable
fun Header(title: String, subtitle: String? = null) {
    Text(title, color = Gold, fontSize = 27.sp, fontWeight = FontWeight.Bold)
    if (subtitle != null) Text(subtitle, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp))
    Spacer(Modifier.height(22.dp))
}

@Composable
fun HomeScreen(connection: String, onConnect: () -> Unit, onGallery: () -> Unit) {
    Header("MADDY DSLR", "Your camera. Your memories. Your phone.")
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Icon(Icons.Default.CameraAlt, null, tint = Gold, modifier = Modifier.size(42.dp))
            Spacer(Modifier.height(12.dp))
            Text("Camera connection", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(connection, color = Muted, modifier = Modifier.padding(vertical = 8.dp))
            Button(onClick = onConnect, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Black)) { Text("CONNECT CAMERA", fontWeight = FontWeight.Bold) }
        }
    }
    Spacer(Modifier.height(16.dp))
    Text("TRANSFER OPTIONS", color = Gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    Spacer(Modifier.height(10.dp))
    OptionCard("USB OTG", "Connect your DSLR using a USB cable", Icons.Default.Usb, onConnect)
    OptionCard("Wi-Fi Transfer", "Use a supported camera Wi-Fi connection", Icons.Default.Wifi, onConnect)
    OptionCard("SD Card Reader", "Browse files from an SD card reader", Icons.Default.SdCard, onConnect)
    Spacer(Modifier.height(8.dp))
    OutlinedButton(onClick = onGallery, modifier = Modifier.fillMaxWidth()) { Text("OPEN GALLERY", color = Gold) }
}

@Composable
fun OptionCard(title: String, detail: String, icon: androidx.compose.ui.graphics.vector.ImageVector, click: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable { click() }) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Gold, modifier = Modifier.size(27.dp))
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
                Text(detail, color = Muted, fontSize = 12.sp)
            }
            Icon(Icons.Default.ChevronRight, null, tint = Gold)
        }
    }
}

@Composable
fun ConnectScreen(connection: String, onSet: (String) -> Unit) {
    Header("Connect Camera", "Choose how you want to connect.")
    Text("Connection status: $connection", color = Muted)
    Spacer(Modifier.height(18.dp))
    OptionCard("USB OTG", "Connect Canon DSLR with a compatible OTG cable", Icons.Default.Usb) { onSet("USB selected. Connect the camera and grant USB access.") }
    OptionCard("Wi-Fi", "Pair with a supported camera Wi-Fi network", Icons.Default.Wifi) { onSet("Wi-Fi selected. Join your camera's Wi-Fi network in Android settings.") }
    OptionCard("SD Card Reader", "Connect a USB-C SD card reader", Icons.Default.SdCard) { onSet("SD card reader selected. Browse the card using Android file picker.") }
    Spacer(Modifier.height(14.dp))
    Text("Note: connection selection is ready. Camera file browsing and direct transfer need device-specific USB/PTP integration.", color = Muted, fontSize = 12.sp)
}

@Composable
fun GalleryScreen(openPreview: () -> Unit) {
    Header("Photo Gallery", "Camera files will appear here after connection.")
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilterChip(selected = true, onClick = {}, label = { Text("Photos") })
        Spacer(Modifier.width(8.dp))
        FilterChip(selected = false, onClick = {}, label = { Text("Videos") })
    }
    Spacer(Modifier.height(16.dp))
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth().clickable { openPreview() }) {
        Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Collections, null, tint = Gold, modifier = Modifier.size(48.dp))
            Text("No camera media loaded", color = Color.White, fontWeight = FontWeight.SemiBold)
            Text("Connect a camera or SD card to browse files.", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            Text("OPEN SAMPLE PREVIEW", color = Gold, fontSize = 12.sp)
        }
    }
}

@Composable
fun PreviewScreen(goTransfer: () -> Unit) {
    Header("Photo Preview", "Preview screen")
    Box(Modifier.fillMaxWidth().height(400.dp).background(Panel, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Image, null, tint = Gold, modifier = Modifier.size(90.dp))
    }
    Spacer(Modifier.height(16.dp))
    Button(onClick = goTransfer, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Black)) { Text("TRANSFER SELECTED FILES") }
}

@Composable
fun TransferScreen(done: () -> Unit) {
    Header("Transfer Files", "Transfer status")
    var progress by remember { mutableFloatStateOf(0.35f) }
    Text("Demo transfer progress", color = Color.White)
    Spacer(Modifier.height(12.dp))
    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Gold, trackColor = Panel)
    Text("${(progress * 100).toInt()}%", color = Gold, modifier = Modifier.padding(top = 8.dp))
    Text("This is a UI demo. Actual file transfer will be enabled after camera and storage integration.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 18.dp))
    Button(onClick = { progress = 1f; done() }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Black)) { Text("FINISH DEMO") }
}

@Composable
fun HistoryScreen() {
    Header("Transfer History", "Your recent transfers")
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.History, null, tint = Gold)
            Text("No transfers yet", color = Color.White, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

@Composable
fun SettingsScreen() {
    Header("Settings", "Manage your app preferences")
    listOf("Auto-save transferred files", "Keep original file quality", "Wi-Fi transfer help", "About Maddy DSLR Transfer").forEach {
        var checked by remember { mutableStateOf(true) }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(it, color = Color.White, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = { value -> checked = value }, colors = SwitchDefaults.colors(checkedThumbColor = Gold, checkedTrackColor = Color(0xFF66551E)))
        }
    }
    Text("Version 1.0.0 • Built for Android", color = Muted, fontSize = 11.sp)
}
