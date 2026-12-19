package com.maddy.dslrtransfer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
fun CameraTestScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf("Abhi test nahi hua") }

    Column(Modifier.padding(16.dp)) {
        Button(onClick = {
            result = "Testing..."
            scope.launch {
                result = withContext(Dispatchers.IO) { CameraConnection.testConnection(context) }
            }
        }) { Text("CAMERA TEST") }
        Text(result, modifier = Modifier.padding(top = 12.dp))
    }
}
