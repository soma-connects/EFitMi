package app.efitmi.android.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Where the guide lines sit, as a fraction of the picture's height from the top.
 *
 * The person is asked to fit between them. A little room above the head and
 * below the feet matters: if any part of the body touches the edge of the
 * photo the measurement is refused, because the true top-to-toe height (the
 * scale of the whole photo) can no longer be read. Standing bigger in the frame
 * helps too, since the segmentation model sees a small fixed-size version of
 * the photo. These two numbers are a usability choice, not part of any result.
 */
private const val GUIDE_TOP = 0.05f
private const val GUIDE_BOTTOM = 0.95f

/** Seconds from pressing the timer to the photo, so the person can step back into the frame. */
private const val TIMER_SECONDS = 10

/**
 * Takes one photo with the back camera and hands it over as a file [Uri].
 *
 * What it controls, and why that matters more than the camera itself:
 *  - the phone must be level, because tilt skews the silhouette (see [MAX_TILT_DEGREES]);
 *  - guide lines show where head and feet should be, to avoid photos that get refused;
 *  - it uses the normal back camera at 1x, with no zoom, filters or portrait mode,
 *    which a gallery photo may have had applied.
 *
 * The photo is saved in the app's private cache folder, not the gallery, and
 * the caller deletes it once it has been read.
 */
@Composable
fun CameraScreen(title: String, onPhoto: (Uri) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val askForCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) askForCamera.launch(Manifest.permission.CAMERA) }

    Scaffold(containerColor = Color.Black) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (granted) {
                LiveCamera(title, onPhoto, onClose)
            } else {
                PermissionNeeded(onAsk = { askForCamera.launch(Manifest.permission.CAMERA) }, onClose = onClose)
            }
        }
    }
}

@Composable
private fun PermissionNeeded(onAsk: () -> Unit, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "EFitMi needs the camera to take your photos. They stay on your phone: " +
                "the app has no network access at all.",
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(16.dp))
        Button(onClick = onAsk) { Text("Allow camera") }
        TextButton(onClick = onClose) { Text("Not now, I'll pick photos instead") }
    }
}

@Composable
private fun LiveCamera(title: String, onPhoto: (Uri) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val tilt by rememberTilt()

    var message by remember { mutableStateOf<String?>(null) }
    var countdown by remember { mutableStateOf<Int?>(null) }
    var timerJob by remember { mutableStateOf<Job?>(null) }
    var saving by remember { mutableStateOf(false) }

    // 4:3 on both, so the preview and the saved photo show the same area and the guide lines mean the same thing.
    val selector = remember {
        ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setResolutionSelector(selector)
            .setFlashMode(ImageCapture.FLASH_MODE_OFF)
            .build()
    }
    val previewView = remember {
        PreviewView(context).apply {
            // Show the whole frame (no cropping), so nothing the photo will contain is hidden.
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    // Start the camera when this screen appears, and release it when it goes away.
    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                try {
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().setResolutionSelector(selector).build()
                    preview.setSurfaceProvider(previewView.surfaceProvider)
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                } catch (e: Exception) {
                    message = "The camera could not be started (${e.message ?: e::class.simpleName})."
                }
            },
            ContextCompat.getMainExecutor(context),
        )
        onDispose {
            if (providerFuture.isDone) runCatching { providerFuture.get().unbindAll() }
        }
    }

    /** True if a photo may be taken now. Explains why not if it may not. */
    fun levelEnough(): Boolean {
        val t = tilt
        // No sensor at all: we cannot check, so we do not block. The screen says so.
        if (t == null || t.isWithin(MAX_TILT_DEGREES)) return true
        message = "Not taken: the phone was not level. " + levelText(t)
        return false
    }

    fun takePhoto() {
        if (saving || !levelEnough()) return
        saving = true
        message = null
        val file = File.createTempFile("capture_", ".jpg", context.cacheDir)
        imageCapture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    saving = false
                    onPhoto(Uri.fromFile(file))
                }

                override fun onError(exception: ImageCaptureException) {
                    saving = false
                    file.delete()
                    message = "The photo could not be taken (${exception.message ?: "unknown error"})."
                }
            },
        )
    }

    fun cancelTimer() {
        timerJob?.cancel()
        timerJob = null
        countdown = null
    }

    fun startTimer() {
        message = null
        timerJob = scope.launch {
            for (second in TIMER_SECONDS downTo 1) {
                countdown = second
                delay(1000)
            }
            countdown = null
            timerJob = null
            takePhoto() // checks the level again: the phone may have been knocked while the person walked away
        }
    }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(12.dp))

        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f)) {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
            FramingGuide(Modifier.fillMaxSize())
            LevelBubble(tilt, Modifier.align(Alignment.TopEnd).padding(12.dp))
            countdown?.let {
                Text("$it", color = Color.White, fontSize = 96.sp, modifier = Modifier.align(Alignment.Center))
            }
        }

        Text(
            levelText(tilt),
            color = if (tilt == null || tilt?.isWithin(MAX_TILT_DEGREES) == true) Color(0xFFA5D6A7) else Color(0xFFFFCC80),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            textAlign = TextAlign.Center,
        )
        message?.let {
            Text(it, color = Color(0xFFFFCC80), modifier = Modifier.padding(horizontal = 16.dp), textAlign = TextAlign.Center)
        }

        Spacer(Modifier.weight(1f))

        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { cancelTimer(); onClose() }) { Text("Cancel") }
            Button(onClick = { takePhoto() }, enabled = !saving && timerJob == null) { Text("Take photo") }
            if (timerJob == null) {
                OutlinedButton(onClick = { startTimer() }, enabled = !saving) { Text("${TIMER_SECONDS} s timer") }
            } else {
                OutlinedButton(onClick = { cancelTimer() }) { Text("Stop timer") }
            }
        }
    }
}

/** Short instruction for the current tilt, in words the person can act on. */
private fun levelText(t: Tilt?): String = when {
    t == null -> "No level sensor on this phone, so the level cannot be checked. Hold it upright."
    t.isWithin(MAX_TILT_DEGREES) -> "Level. Fit your head and feet between the dashed lines."
    abs(t.pitchDeg) > MAX_TILT_DEGREES ->
        "The camera points ${if (t.pitchDeg < 0) "down" else "up"} by ${abs(t.pitchDeg).roundToInt()}°. Hold the phone upright."
    else -> "The phone is turned ${abs(t.rollDeg).roundToInt()}° to one side. Hold it straight."
}

/** Dashed lines where the top of the head and the soles of the feet should be. */
@Composable
private fun FramingGuide(modifier: Modifier) {
    BoxWithConstraints(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(24f, 16f))
            for (fraction in listOf(GUIDE_TOP, GUIDE_BOTTOM)) {
                val y = size.height * fraction
                drawLine(Color.White, Offset(0f, y), Offset(size.width, y), strokeWidth = 3f, pathEffect = dash)
            }
            // A faint centre line, to line the body up with.
            drawLine(
                Color.White.copy(alpha = 0.35f),
                Offset(size.width / 2, 0f),
                Offset(size.width / 2, size.height),
                strokeWidth = 2f,
            )
        }
        Text(
            "Top of head",
            color = Color.White,
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.TopStart).offset(x = 8.dp, y = maxHeight * GUIDE_TOP + 2.dp),
        )
        Text(
            "Soles of feet",
            color = Color.White,
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.TopStart).offset(x = 8.dp, y = maxHeight * GUIDE_BOTTOM - 18.dp),
        )
    }
}

/**
 * A bubble level. The bubble sits in the middle ring when the phone is within
 * [MAX_TILT_DEGREES]: it moves right when the phone is turned one way, and up
 * when the camera points up.
 */
@Composable
private fun LevelBubble(tilt: Tilt?, modifier: Modifier) {
    val ok = tilt?.isWithin(MAX_TILT_DEGREES) == true
    val bubbleColor = when {
        tilt == null -> Color.Gray
        ok -> Color(0xFF66BB6A)
        else -> Color(0xFFFFA726)
    }
    Canvas(modifier.size(72.dp)) {
        val radius = size.minDimension / 2
        drawCircle(Color.Black.copy(alpha = 0.45f), radius, center)
        drawCircle(Color.White, radius, center, style = Stroke(3f))
        // The target ring is exactly the allowed tilt; the outer ring is three times that.
        val pixelsPerDegree = radius / (3 * MAX_TILT_DEGREES.toFloat())
        drawCircle(Color.White, MAX_TILT_DEGREES.toFloat() * pixelsPerDegree, center, style = Stroke(2f))
        if (tilt != null) {
            val limit = radius * 0.85f
            val dx = (tilt.rollDeg.toFloat() * pixelsPerDegree).coerceIn(-limit, limit)
            val dy = (-tilt.pitchDeg.toFloat() * pixelsPerDegree).coerceIn(-limit, limit)
            drawCircle(bubbleColor, radius * 0.12f, Offset(center.x + dx, center.y + dy))
        }
    }
}

/** The phone's current tilt, updated live from the gravity sensor. Null until the first reading, or if there is no sensor. */
@Composable
private fun rememberTilt(): State<Tilt?> {
    val context = LocalContext.current
    val tilt = remember { mutableStateOf<Tilt?>(null) }
    DisposableEffect(Unit) {
        val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        // The gravity sensor is the accelerometer with the phone's own movement removed; fall back to the raw one.
        val sensor = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                tilt.value = tiltFromGravity(event.values[0], event.values[1], event.values[2])
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sensors.unregisterListener(listener) }
    }
    return tilt
}
