package com.hanfastolfe.parked

import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.*
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

// Add regexes here to filter for specific license plate formats
val LICENSE_PLATE_REGEXS = listOf(
    Regex("^[A-ZQ012568]{3,4}\\s?[0-9IOSBZG]{3,4}$"), 
    Regex("^[A-ZQ012568]{3,4}-[0-9IOSBZG]{3,4}$"),
    Regex("^[0-9IOSBZG]{3,4}\\s?[A-ZQ012568]{3,4}$"),
    Regex("^(?=.*[A-Z])(?=.*[0-9])[A-Z0-9]{5,8}$")
)

val CONFUSABLES = listOf(
    '0' to "[O0]",
    '1' to "[I1]",
    '2' to "[Z2]",
    '5' to "[S5]",
    '6' to "[G6]",
    '8' to "[B8]",
    'O' to "[O0]",
    'I' to "[I1]",
    'Z' to "[Z2]",
    'S' to "[S5]",
    'G' to "[G6]",
    'B' to "[B8]",
    'H' to "[HM]",
    'M' to "[HM]"
)

fun String.toConfusableRegex(): String {
    var pattern = "^"
    this.forEach { char ->
        val confusable = CONFUSABLES.find { it.first == char }
        pattern += confusable?.second ?: char.toString()
    }
    return pattern + "$"
}

@OptIn(ExperimentalGetImage::class)
@Composable
fun LicensePlateReader(
    viewModel: ParkedViewModel,
    scope: String = "all", // "all" or "lot"
    targetOrgIndex: Int? = null,
    targetLotIndex: Int? = null,
    onPlateDetected: (String) -> Unit,
    onSearchResults: (List<MatchedPlate>) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val textRecognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val coroutineScope = rememberCoroutineScope()
    
    var detectedText by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                var lastAnalysisTime = 0L
                val cameraProviderFuture = androidx.camera.lifecycle.ProcessCameraProvider.getInstance(ctx)

                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }

                    val imageAnalyzer = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also {
                            it.setAnalyzer(cameraExecutor) { imageProxy ->
                                val currentTime = System.currentTimeMillis()
                                if (currentTime - lastAnalysisTime < 1000) {
                                    imageProxy.close()
                                    return@setAnalyzer
                                }

                                val mediaImage = imageProxy.image
                                if (mediaImage != null) {
                                    lastAnalysisTime = currentTime
                                    val rotation = imageProxy.imageInfo.rotationDegrees
                                    val w = imageProxy.width
                                    val h = imageProxy.height

                                    val image = InputImage.fromMediaImage(mediaImage, rotation)
                                    textRecognizer.process(image)
                                        .addOnSuccessListener { visionText ->
                                            var foundPlate: String? = null
                                            
                                            for (block in visionText.textBlocks) {
                                                for (line in block.lines) {
                                                    val lineText = line.text.trim().uppercase()
                                                    
                                                    var potentialPlate: String? = null
                                                    for (regex in LICENSE_PLATE_REGEXS) {
                                                        val match = regex.find(lineText)?.value
                                                        if (match != null) {
                                                            potentialPlate = match
                                                            break
                                                        }
                                                    }

                                                    if (potentialPlate != null) {
                                                        val lineBox = line.boundingBox
                                                        if (lineBox != null) {
                                                            val centerX = lineBox.centerX().toFloat() / w
                                                            val centerY = lineBox.centerY().toFloat() / h
                                                            
                                                            val isInBounds = if (rotation == 90 || rotation == 270) {
                                                                centerX > 0.35f && centerX < 0.65f && 
                                                                centerY > 0.05f && centerY < 0.95f
                                                            } else {
                                                                centerX > 0.05f && centerX < 0.95f && 
                                                                centerY > 0.35f && centerY < 0.65f
                                                            }

                                                            if (isInBounds) {
                                                                foundPlate = potentialPlate
                                                                break
                                                            }
                                                        }
                                                    }
                                                }
                                                if (foundPlate != null) break
                                            }

                                            detectedText = foundPlate ?: ""
                                            if (foundPlate != null) {
                                                onPlateDetected(foundPlate)
                                                
                                                val cleanPlate = foundPlate.replace(Regex("[^A-Z0-9]"), "")
                                                val confRegex = cleanPlate.toConfusableRegex()
                                                val searchRegex = confRegex.toRegex()
                                                
                                                coroutineScope.launch {
                                                    val results = mutableListOf<MatchedPlate>()
                                                    val orgsToSearch = if (scope == "lot" && targetOrgIndex != null) {
                                                        listOfNotNull(viewModel.organizations.getOrNull(targetOrgIndex))
                                                    } else {
                                                        viewModel.organizations.toList()
                                                    }
                                                    
                                                    withContext(Dispatchers.IO) {
                                                        orgsToSearch.forEach { org ->
                                                            val lotsToSearch = if (scope == "lot" && targetLotIndex != null) {
                                                                listOfNotNull(org.lots.getOrNull(targetLotIndex))
                                                            } else {
                                                                org.lots
                                                            }
                                                            
                                                            lotsToSearch.forEach { lot ->
                                                                val allowed = viewModel.fetchAllowedPlates(lot, org.site)
                                                                allowed.forEach { p ->
                                                                    val cleanP = p.plate.replace(Regex("[^A-Z0-9]"), "")
                                                                    if (searchRegex.matches(cleanP)) {
                                                                        results.add(MatchedPlate(p.plate, p.note, "Allowed", lot.name, org.name))
                                                                    }
                                                                }
                                                                
                                                                val visitors = viewModel.fetchVisitorPlates(lot, org.site)
                                                                visitors.forEach { p ->
                                                                    val cleanP = p.plate.replace(Regex("[^A-Z0-9]"), "")
                                                                    if (searchRegex.matches(cleanP)) {
                                                                        results.add(MatchedPlate(p.plate, p.note, "Visitor", lot.name, org.name))
                                                                    }
                                                                }
                                                                
                                                                val watched = viewModel.fetchWatchedPlates(lot, org.site)
                                                                watched.forEach { p ->
                                                                    val cleanP = p.plate.replace(Regex("[^A-Z0-9]"), "")
                                                                    if (searchRegex.matches(cleanP)) {
                                                                        results.add(MatchedPlate(p.plate, p.note, "Watched", lot.name, org.name))
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                    if (results.isNotEmpty()) {
                                                        onSearchResults(results)
                                                    }
                                                }
                                            }
                                        }
                                        .addOnCompleteListener {
                                            imageProxy.close()
                                        }
                                } else {
                                    imageProxy.close()
                                }
                            }
                        }

                    try {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageAnalyzer
                        )
                    } catch (exc: Exception) {
                        Log.e("Parked", "Use case binding failed", exc)
                    }
                }, androidx.core.content.ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val rectWidth = size.width * 0.8f
            val rectHeight = size.height * 0.2f
            val left = (size.width - rectWidth) / 2
            val top = (size.height - rectHeight) / 2
            
            drawRoundRect(
                color = Color.White,
                topLeft = androidx.compose.ui.geometry.Offset(left, top),
                size = androidx.compose.ui.geometry.Size(rectWidth, rectHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()),
                style = Stroke(width = 4.dp.toPx())
            )
        }

        Box(modifier = Modifier.fillMaxSize()) {
            val resources = LocalContext.current.resources
            val screenHeight = resources.displayMetrics.heightPixels
            val density = resources.displayMetrics.density
            val topOffset = (screenHeight * 0.6f / density) + 8
            
            if (detectedText.isNotBlank()) {
                Text(
                    text = detectedText,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 64.sp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topOffset.dp)
                )
            }
        }
    }
}
