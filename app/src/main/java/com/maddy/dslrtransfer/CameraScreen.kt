package com.maddy.dslrtransfer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CameraScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember { CanonPtpIp(context) }
    var status by remember { mutableStateOf("Camera se connect nahi hai") }
    var files by remember { mutableStateOf<List<PtpObject>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { client.close() }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(status)

        Button(
            onClick = {
                busy = true
                status = "Camera se connect ho raha hai..."
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            client.connect()
                            client.listFiles()
                        }
                    }
                    busy = false
                    result.onSuccess {
                        files = it
                        status = "Connected. ${it.size} files mili. Kisi file par tap karke phone mein save kariye."
                    }.onFailure {
                        status = "Error: ${it.message}"
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text("CAMERA SE CONNECT KARO") }

        LazyColumn(Modifier.padding(top = 12.dp)) {
            items(files, key = { it.handle }) { f ->
                Text(
                    "${f.name}  (${f.size / 1024} KB)",
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !busy) {
                            busy = true
                            status = "Download ho raha hai: ${f.name}"
                            scope.launch {
                                val r = withContext(Dispatchers.IO) {
                                    runCatching { saveToDownloads(context, f.name, client.download(f.handle)) }
                                }
                                busy = false
                                r.onSuccess {
                                    status = "Saved: Download/DSLRTransfer/${f.name}"
                                }.onFailure {
                                    status = "Download error: ${it.message}"
                                }
                            }
                        }
                        .padding(vertical = 10.dp)
                )
            }
        }
    }
}
