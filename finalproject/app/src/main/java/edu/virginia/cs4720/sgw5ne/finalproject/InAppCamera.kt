package edu.virginia.cs4720.sgw5ne.finalproject

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import java.io.File

/** Files the in-app camera saves photos into (the app's cache), before they're sent. */
object MediaCapture {
    fun authority(context: Context) = "${context.packageName}.fileprovider"

    fun newFile(context: Context): File {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        return File.createTempFile("capture_", ".jpg", dir)
    }

    /** A content:// Uri for [file], which the uploader reads like any picked file. */
    fun uriFor(context: Context, file: File): Uri = FileProvider.getUriForFile(context, authority(context), file)

    fun hasCamera(context: Context) =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun canUseCamera(context: Context) = granted(context, Manifest.permission.CAMERA)
}

/**
 * A full-screen camera inside the app (CameraX): a live preview, a shutter, and front/back
 * switching. After a shot you review it and choose Retake or Use; [onCaptured] then gets the
 * file. Asks for camera permission first. [startWithFront] opens on the front (selfie) camera.
 */
@Composable
fun InAppCamera(
    onCaptured: (Uri) -> Unit,
    onDismiss: () -> Unit,
    startWithFront: Boolean = false,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var hasCamera by remember { mutableStateOf(MediaCapture.canUseCamera(context)) }
    var askedCamera by rememberSaveable { mutableStateOf(false) }
    // After "Don't allow" twice (or "don't ask again"), Android won't show the prompt any more:
    // then the only way is the app's page in Settings.
    var cameraBlocked by rememberSaveable { mutableStateOf(false) }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasCamera = it
        askedCamera = true
        cameraBlocked = !it && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
    }
    // Coming back from Settings: pick up a permission granted there.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasCamera = MediaCapture.canUseCamera(context)
    }
    // Ask straight away the first time; after a "no", explain and offer to ask again.
    DisposableEffect(Unit) {
        if (!hasCamera && !askedCamera) cameraPermission.launch(Manifest.permission.CAMERA)
        onDispose { }
    }

    // What was just captured, waiting for Retake / Use. Kept across rotation.
    var capturedPath by rememberSaveable { mutableStateOf<String?>(null) }
    fun discardCapture() {
        capturedPath?.let { File(it).delete() }
        capturedPath = null
    }

    Dialog(
        onDismissRequest = { discardCapture(); onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(color = Color.Black, contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
            val path = capturedPath
            when {
                path != null -> CaptureReview(
                    file = File(path),
                    onRetake = { discardCapture() },
                    onUse = {
                        capturedPath = null
                        onCaptured(MediaCapture.uriFor(context, File(path)))
                    }
                )
                !hasCamera -> PermissionNeeded(
                    blocked = cameraBlocked,
                    onAsk = {
                        if (cameraBlocked) {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } else {
                            cameraPermission.launch(Manifest.permission.CAMERA)
                        }
                    },
                    onClose = onDismiss
                )
                else -> CameraViewfinder(
                    startWithFront = startWithFront,
                    onCaptured = { file -> capturedPath = file.absolutePath },
                    onClose = onDismiss
                )
            }
        }
    }
}

@Composable
private fun PermissionNeeded(blocked: Boolean, onAsk: () -> Unit, onClose: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        modifier = Modifier.fillMaxSize().padding(32.dp)
    ) {
        Text(
            stringResource(if (blocked) R.string.camera_permission_blocked else R.string.camera_permission_needed),
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White
        )
        Button(onClick = onAsk, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(if (blocked) R.string.action_open_settings else R.string.camera_allow))
        }
        OutlinedButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.action_cancel), color = Color.White)
        }
    }
}

@Composable
private fun CameraViewfinder(
    startWithFront: Boolean,
    onCaptured: (File) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var useFront by rememberSaveable { mutableStateOf(startWithFront) }
    var isTakingPhoto by remember { mutableStateOf(false) }
    var errorRes by remember { mutableStateOf<Int?>(null) }

    val controller = remember {
        LifecycleCameraController(context).apply { setEnabledUseCases(CameraController.IMAGE_CAPTURE) }
    }
    DisposableEffect(lifecycleOwner) {
        controller.bindToLifecycle(lifecycleOwner)
        onDispose { controller.unbind() }
    }
    // CameraX starts up asynchronously; asking which cameras exist before then throws
    // ("Camera not initialized"), so wait for it.
    var isReady by remember { mutableStateOf(false) }
    var canFlip by remember { mutableStateOf(false) }
    DisposableEffect(controller) {
        var active = true
        val future = controller.initializationFuture
        future.addListener({
            if (active && runCatching { future.get() }.isSuccess) {
                canFlip = runCatching {
                    controller.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) &&
                        controller.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                }.getOrDefault(false)
                isReady = true
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { active = false }
    }
    DisposableEffect(useFront, isReady) {
        if (isReady) {
            val wanted = if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            // Fall back to whichever camera the device has (e.g. an emulator with only one).
            val selector = listOf(wanted, CameraSelector.DEFAULT_BACK_CAMERA, CameraSelector.DEFAULT_FRONT_CAMERA)
                .firstOrNull { runCatching { controller.hasCamera(it) }.getOrDefault(false) }
            if (selector != null) controller.cameraSelector = selector
            else errorRes = R.string.camera_unavailable
        }
        onDispose { }
    }

    fun takePhoto() {
        if (isTakingPhoto || !isReady) return
        isTakingPhoto = true
        errorRes = null
        val file = MediaCapture.newFile(context)
        controller.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    isTakingPhoto = false
                    onCaptured(file)
                }

                override fun onError(exception: ImageCaptureException) {
                    isTakingPhoto = false
                    file.delete()
                    errorRes = R.string.camera_failed
                }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                PreviewView(it).apply {
                    // TextureView-based, so it draws correctly inside a dialog window.
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    this.controller = controller
                }
            },
            modifier = Modifier.fillMaxSize().semantics { contentDescription = context.getString(R.string.camera_preview) }
        )

        IconButton(
            onClick = onClose,
            colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
            modifier = Modifier.statusBarsPadding().padding(8.dp)
        ) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_cancel)) }

        // Bottom: shutter, and front/back switching.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f))
                .navigationBarsPadding()
                .padding(vertical = 16.dp)
        ) {
            errorRes?.let {
                Text(stringResource(it), color = Color.White, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                ShutterButton(enabled = isReady && !isTakingPhoto, onClick = ::takePhoto)
                if (canFlip) IconButton(
                    onClick = { useFront = !useFront },
                    colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 24.dp)
                ) { Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.camera_flip)) }
            }
        }
    }
}

/** A white ring with a white dot. */
@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.camera_take_photo)
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(76.dp)
            .border(4.dp, Color.White, CircleShape)
            .padding(8.dp)
            .semantics { contentDescription = label }
    ) {
        Box(modifier = Modifier.size(56.dp).clip(CircleShape).background(Color.White))
    }
}

/** The photo you just took: look at it, then Retake or Use. */
@Composable
private fun CaptureReview(file: File, onRetake: () -> Unit, onUse: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = file,
            contentDescription = stringResource(R.string.camera_review_photo),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f))
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            FilledTonalButton(onClick = onRetake, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.camera_retake))
            }
            Button(onClick = onUse, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.camera_use_photo))
            }
        }
    }
}
