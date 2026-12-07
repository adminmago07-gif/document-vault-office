package com.example.documentvault.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.LocalActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavHostController
import com.example.documentvault.data.model.UserProfile
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.example.documentvault.ui.viewmodel.AppViewModel
import com.example.documentvault.ui.viewmodel.ScannerViewModel
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@Composable
fun DocumentScannerScreen(
    nav: NavHostController,
    vm: AppViewModel,
    svm: ScannerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val profiles by vm.profiles.collectAsState(initial = emptyList())
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var previewBytes by remember { mutableStateOf<ByteArray?>(null) }
    var profileId by remember { mutableStateOf(vm.settingsState.selectedProfileId) }
    var auto by remember { mutableStateOf(false) }
    val executor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(activity, vm.settingsState.preventScreenshots) {
        if (vm.settingsState.preventScreenshots) activity?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { activity?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }

    LaunchedEffect(profiles, vm.settingsState.selectedProfileId) {
        val savedSelection = vm.settingsState.selectedProfileId?.takeIf { id -> profiles.any { it.id == id } }
        val next = savedSelection ?: profileId?.takeIf { id -> profiles.any { it.id == id } } ?: profiles.firstOrNull()?.id
        if (profileId != next) profileId = next
        if (next != null && next != vm.settingsState.selectedProfileId) {
            vm.updateSettings(vm.settingsState.copy(selectedProfileId = next))
        }
    }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val smartScanner = remember {
        GmsDocumentScanning.getClient(
            GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(false)
                .setPageLimit(1)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build()
        )
    }
    val smartScannerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            runCatching {
                val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
                val uri = scanResult?.getPages()?.firstOrNull()?.getImageUri() ?: error("No scanned page")
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Cannot read scanned image")
                svm.assess(bytes)
                previewBytes = bytes
            }
        }
    }
    LaunchedEffect(Unit) { if (!granted) permissionLauncher.launch(Manifest.permission.CAMERA) }

    if (!granted) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Camera permission is required to scan documents.")
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Allow Camera") }
            }
        }
        return
    }

    fun handleCapture() {
        if (previewBytes != null || vm.isProcessing) return
        capture?.let { takePicture(it, executor) { bytes ->
            svm.assess(bytes)
            previewBytes = bytes
        } }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { nav.popBackStack() }) {
                Icon(Icons.Default.Close, contentDescription = "Back", tint = Color.White)
            }
            Text("Scan document", color = Color.White, style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Auto", color = Color.White, style = MaterialTheme.typography.labelLarge)
                Switch(checked = auto, onCheckedChange = { auto = it })
            }
        }

        Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp, vertical = 6.dp)) {
            CameraPreview(
                captureOnReady = { capture = it },
                autoCapture = auto,
                onAutoCapture = { handleCapture() },
                enabled = previewBytes == null && !vm.isProcessing
            )
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Color.Black.copy(alpha = .28f))
                val frameWidth = minOf(size.width * .90f, size.height * .80f * .72f)
                val frameHeight = frameWidth / .72f
                val left = (size.width - frameWidth) / 2f
                val top = (size.height - frameHeight) / 2f
                drawRoundRect(
                    color = Color.White,
                    topLeft = androidx.compose.ui.geometry.Offset(left, top),
                    size = androidx.compose.ui.geometry.Size(frameWidth, frameHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(22.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProfilePicker(profiles, profileId) { selectedId ->
                    profileId = selectedId
                    vm.updateSettings(vm.settingsState.copy(selectedProfileId = selectedId))
                }
                Text(
                    if (previewBytes == null) "Fit the whole document inside the frame."
                    else "Image captured. Review it before running OCR.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                if (previewBytes == null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { handleCapture() }, modifier = Modifier.weight(1f), enabled = !vm.isProcessing) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Capture")
                        }
                        OutlinedButton(
                            onClick = {
                                activity?.let { host ->
                                    smartScanner.getStartScanIntent(host)
                                        .addOnSuccessListener { sender -> smartScannerLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Smart scan") }
                    }
                    Text(
                        "Smart scan can crop and straighten the page automatically.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                vm.scanError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }

    if (previewBytes != null) {
        val bitmap = remember(previewBytes) { BitmapFactory.decodeByteArray(previewBytes, 0, previewBytes!!.size)?.asImageBitmap() }
        DisposableEffect(bitmap) { onDispose { bitmap?.asAndroidBitmap()?.recycle() } }
        AlertDialog(
            onDismissRequest = {
                previewBytes = null
            },
            title = { Text("Captured document") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    bitmap?.let { Image(it, "Captured document", modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)) }
                    val quality = svm.lastQuality
                    Text(quality?.message ?: "Review the image carefully.")
                    Text(if (quality?.good == true) "Image quality looks acceptable." else "Quality may be poor; retake if needed.")
                    vm.scanError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val bytes = previewBytes
                    val pid = profileId
                    if (bytes != null && pid != null) {
                        vm.processScan(bytes, pid) { id ->
                            previewBytes = null
                            nav.navigate("verify/$id")
                        }
                    }
                }, enabled = !vm.isProcessing && profileId != null) { Text(if (vm.isProcessing) "Processing…" else "Run OCR") }
            },
            dismissButton = {
            TextButton(onClick = { previewBytes = null }) { Text("Retake") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfilePicker(profiles: List<UserProfile>, selected: String?, onSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val name = profiles.firstOrNull { it.id == selected }?.name ?: "Select profile"
    androidx.compose.material3.ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        OutlinedTextField(
            value = name,
            onValueChange = {},
            readOnly = true,
            label = { Text("Save to profile") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedLabelColor = MaterialTheme.colorScheme.primary,
                unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = Modifier.menuAnchor().fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            profiles.forEach { profile ->
                DropdownMenuItem(text = { Text(profile.name) }, onClick = { onSelected(profile.id); expanded = false })
            }
        }
    }
}

private fun takePicture(
    capture: ImageCapture,
    executor: java.util.concurrent.Executor,
    onDone: (ByteArray) -> Unit
) {
    val output = ByteArrayOutputStream()
    capture.takePicture(
        ImageCapture.OutputFileOptions.Builder(output).build(),
        executor,
        object : ImageCapture.OnImageSavedCallback {
            override fun onError(exception: ImageCaptureException) { runCatching { output.close() } }
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                val bytes = output.toByteArray()
                runCatching { output.close() }
                Handler(Looper.getMainLooper()).post { onDone(bytes) }
            }
        }
    )
}

@Composable
private fun CameraPreview(
    captureOnReady: (ImageCapture) -> Unit,
    autoCapture: Boolean,
    onAutoCapture: () -> Unit,
    enabled: Boolean
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val config = remember { AtomicReference(CameraConfig(autoCapture, enabled, onAutoCapture)) }
    val cameraActive = remember { AtomicBoolean(true) }
    val providerRef = remember { AtomicReference<ProcessCameraProvider?>(null) }
    SideEffect { config.set(CameraConfig(autoCapture, enabled, onAutoCapture)) }
    DisposableEffect(Unit) {
        onDispose {
            cameraActive.set(false)
            providerRef.get()?.unbindAll()
            executor.shutdown()
        }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            PreviewView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(-1, -1)
                val future = ProcessCameraProvider.getInstance(ctx)
                future.addListener({
                    runCatching {
                        val provider = future.get()
                        if (!cameraActive.get()) return@runCatching
                        providerRef.set(provider)
                        val preview = Preview.Builder().build().also { it.surfaceProvider = surfaceProvider }
                        val imageCapture = ImageCapture.Builder().setJpegQuality(95).build()
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        var goodFrames = 0
                        analysis.setAnalyzer(executor) { image ->
                            val currentConfig = config.get()
                            if (currentConfig.autoCapture && currentConfig.enabled && frameLooksGood(image)) {
                                goodFrames++
                                if (goodFrames >= 5) {
                                    goodFrames = 0
                                    Handler(Looper.getMainLooper()).post { config.get().onAutoCapture() }
                                }
                            } else if (!frameLooksGood(image)) goodFrames = 0
                            image.close()
                        }
                        provider.unbindAll()
                        provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture, analysis)
                        captureOnReady(imageCapture)
                    }
                }, ContextCompat.getMainExecutor(ctx))
            }
        }
    )
}

private data class CameraConfig(val autoCapture: Boolean, val enabled: Boolean, val onAutoCapture: () -> Unit)

private fun frameLooksGood(image: ImageProxy): Boolean {
    val plane = image.planes.firstOrNull() ?: return false
    val buffer = plane.buffer.duplicate()
    val width = image.width
    val height = image.height
    val origin = buffer.position()
    val step = maxOf(2, minOf(width, height) / 80)
    var count = 0
    var brightness = 0L
    var brightPixels = 0
    var gradient = 0L
    for (y in 0 until height - step step step) {
        for (x in 0 until width - step step step) {
            val index = origin + y * plane.rowStride + x * plane.pixelStride
            val rightIndex = index + step * plane.pixelStride
            val downIndex = index + step * plane.rowStride
            if (index >= buffer.limit() || rightIndex >= buffer.limit() || downIndex >= buffer.limit()) continue
            val value = buffer.get(index).toInt() and 0xff
            val right = buffer.get(rightIndex).toInt() and 0xff
            val down = buffer.get(downIndex).toInt() and 0xff
            brightness += value
            if (value > 247) brightPixels++
            gradient += kotlin.math.abs(value - right) + kotlin.math.abs(value - down)
            count++
        }
    }
    if (count == 0) return false
    val average = brightness / count
    val glare = brightPixels.toDouble() / count
    val sharpness = gradient.toDouble() / (count * 2)
    return average in 55..235 && glare < .20 && sharpness >= 3.5
}
