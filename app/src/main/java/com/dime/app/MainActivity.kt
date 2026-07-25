package com.dime.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.work.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    UploadScreen(onUploadRequested = { uri, token ->
                        startUploadChain(uri, token)
                    })
                }
            }
        }
    }

    private fun startUploadChain(uri: Uri, token: String) {
        val workManager = WorkManager.getInstance(this)

        val ffmpegInputData = Data.Builder()
            .putString("FILE_URI", uri.toString())
            .putString("TOKEN", token)
            .build()

        val ffmpegWork = OneTimeWorkRequestBuilder<FFmpegWorker>()
            .setInputData(ffmpegInputData)
            .build()

        val uploadWork = OneTimeWorkRequestBuilder<UploadWorker>().build()

        workManager.beginWith(ffmpegWork)
            .then(uploadWork)
            .enqueue()
    }
}

@Composable
fun UploadScreen(onUploadRequested: (Uri, String) -> Unit) {
    var token by remember { mutableStateOf("") }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? -> selectedUri = uri }

    Column(modifier = Modifier.padding(16.dp).fillMaxSize()) {
        Text(text = "DIME - FFmpeg Segmenter", style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = token,
            onValueChange = { token = it },
            label = { Text("Token de Acceso") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))

        Button(onClick = { filePickerLauncher.launch("video/*") }, modifier = Modifier.fillMaxWidth()) {
            Text(if (selectedUri == null) "Seleccionar Video Original" else "Video Listo para Procesar")
        }
        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { selectedUri?.let { onUploadRequested(it, token) } },
            enabled = selectedUri != null && token.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Procesar y Subir")
        }
    }
}
