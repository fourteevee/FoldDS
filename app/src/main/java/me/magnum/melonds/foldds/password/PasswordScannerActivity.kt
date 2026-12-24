package me.magnum.melonds.foldds.password

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.Size
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.magnum.melonds.R
import me.magnum.melonds.foldds.TurnedLayout
import me.magnum.melonds.ui.theme.MelonTheme
import java.util.concurrent.Executors

/** Reads a password with the camera, or from an existing photo. Finishes on its own as soon as it's sure. */
class PasswordScannerActivity : AppCompatActivity() {

    /** Takes how far the screen must be turned from the phone's upright position, or null if the system takes care of it. Returns the password, or null if there's none. */
    class Contract : ActivityResultContract<Int?, String?>() {
        override fun createIntent(context: Context, input: Int?): Intent {
            return Intent(context, PasswordScannerActivity::class.java).apply {
                input?.let { putExtra(KEY_TURN, it) }
            }
        }

        override fun parseResult(resultCode: Int, intent: Intent?): String? {
            return intent?.getStringExtra(KEY_PASSWORD).takeIf { resultCode == Activity.RESULT_OK }
        }
    }

    private lateinit var turnedLayout: TurnedLayout
    private lateinit var previewView: PreviewView
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val reader = PasswordReader()
    private var analysis: ImageAnalysis? = null
    private var preview: Preview? = null
    private var cameraProvider: ProcessCameraProvider? = null

    private val hint = mutableStateOf(R.string.password_point_camera)
    // The best try so far in which something was misread
    private val unsureReading = mutableStateOf<PasswordReading?>(null)
    private val editedReading = mutableStateOf<PasswordReading?>(null)
    private val isReadingPhoto = mutableStateOf(false)

    // Only used by the camera's thread
    private var lastPassword: String? = null
    private var frames = 0
    @Volatile
    private var quarterTurns = 0

    private val cameraPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        if (isGranted) startCamera() else hint.value = R.string.password_camera_denied
    }
    private val photoLauncher = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(::readPhoto)
    }
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) = updateTurn()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        previewView = PreviewView(this).apply {
            // Views can be placed on top of it, and it can be drawn at any rotation
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
        turnedLayout = TurnedLayout(this).apply {
            addView(ComposeView(context).apply {
                setContent {
                    MelonTheme {
                        val reading = editedReading.value
                        if (reading == null) {
                            CameraOverlay(
                                hint = if (isReadingPhoto.value) R.string.password_reading_photo else hint.value,
                                canFixByHand = unsureReading.value != null,
                                onChoosePhoto = { photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                onFixByHand = { edit(unsureReading.value) },
                                onCancel = ::finish,
                            )
                        } else {
                            BackHandler { edit(null) }
                            PasswordEditor(reading, onDone = ::finishWith, onBack = { edit(null) })
                        }
                    }
                }
            })
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(previewView)
            addView(turnedLayout)
        })
        updateTurn()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else if (savedInstanceState == null) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onStart() {
        super.onStart()
        getSystemService<DisplayManager>()?.registerDisplayListener(displayListener, null)
        updateTurn()
    }

    override fun onStop() {
        super.onStop()
        getSystemService<DisplayManager>()?.unregisterDisplayListener(displayListener)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateTurn()
    }

    override fun onDestroy() {
        super.onDestroy()
        // The game may be using the camera too, so other uses must be left alone
        cameraProvider?.unbind(*listOfNotNull(preview, analysis).toTypedArray())
        analysis?.clearAnalyzer()
        cameraExecutor.shutdown()
    }

    /** Only the texts and buttons are turned. The camera's picture always has to match what's behind the phone. */
    private fun updateTurn() {
        val displayRotation = ContextCompat.getDisplayOrDefault(this).rotation
        val turnOnPhone = intent.getIntExtra(KEY_TURN, displayRotation)
        val isUnfolded = resources.configuration.smallestScreenWidthDp >= MIN_UNFOLDED_WIDTH_DP
        quarterTurns = if (isUnfolded) Math.floorMod(turnOnPhone - displayRotation, 4) else 0
        turnedLayout.quarterTurns = quarterTurns
        analysis?.targetRotation = displayRotation
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (isDestroyed) return@addListener
            try {
                bindCamera(future.get())
            } catch (e: Exception) {
                Log.w(TAG, "Can't use the camera", e)
                hint.value = R.string.password_camera_failed
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun bindCamera(provider: ProcessCameraProvider) {
        fun select(size: Size?) = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .apply { size?.let { setResolutionStrategy(ResolutionStrategy(it, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)) } }
            .build()

        val preview = Preview.Builder().setResolutionSelector(select(null)).build()
        preview.surfaceProvider = previewView.surfaceProvider
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(select(Size(1600, 1200)))
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .setOutputImageRotationEnabled(true)
            .setTargetRotation(ContextCompat.getDisplayOrDefault(this).rotation)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(cameraExecutor, ::readFrame)

        val camera = if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
        provider.bindToLifecycle(this, camera, preview, analysis)
        this.cameraProvider = provider
        this.preview = preview
        this.analysis = analysis
    }

    private fun readFrame(frame: ImageProxy) {
        val image = frame.use {
            if (editedReading.value != null || isReadingPhoto.value) return
            val plane = it.planes[0]
            GrayImage.fromRgba(it.width, it.height, plane.buffer, plane.rowStride)
        }
        // It's most likely the right way up for the person who holds the phone. Try one of the other directions too, in case it's not
        val upright = Math.floorMod(-quarterTurns, 4)
        val reading = reader.readTurned(image, listOf(upright, (upright + 1 + frames++ % 3) % 4))

        // A second look makes sure that it was right
        val password = reading?.password?.text
        if (password != null && password == lastPassword) {
            runOnUiThread { finishWith(password) }
        } else {
            runOnUiThread { onFrameRead(reading) }
        }
        lastPassword = password ?: lastPassword
    }

    private fun onFrameRead(reading: PasswordReading?) {
        if (reading == null) {
            hint.value = R.string.password_point_camera
            return
        }
        hint.value = R.string.password_come_closer
        val best = unsureReading.value
        if (reading.quality > MIN_EDITABLE_QUALITY && (best == null || reading.quality > best.quality)) {
            unsureReading.value = reading
        }
    }

    private fun readPhoto(uri: Uri) {
        isReadingPhoto.value = true
        lifecycleScope.launch {
            val reading = withContext(Dispatchers.Default) {
                try {
                    loadPhoto(uri)?.let(reader::readTurned)
                } catch (e: Exception) {
                    Log.w(TAG, "Can't read the photo", e)
                    null
                }
            }
            isReadingPhoto.value = false
            when {
                reading == null -> hint.value = R.string.password_not_in_photo
                reading.password != null -> finishWith(reading.text)
                else -> edit(reading)
            }
        }
    }

    private fun loadPhoto(uri: Uri): GrayImage? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        options.inJustDecodeBounds = false
        options.inPreferredConfig = Bitmap.Config.ARGB_8888
        options.inSampleSize = 1
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > MAX_PHOTO_SIZE) options.inSampleSize *= 2

        val bitmap = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return GrayImage.fromArgb(bitmap.width, bitmap.height, pixels).also { bitmap.recycle() }
    }

    private fun edit(reading: PasswordReading?) {
        editedReading.value = reading
        unsureReading.value = null
        if (reading == null) hint.value = R.string.password_point_camera
    }

    private fun finishWith(password: String) {
        if (isFinishing) return
        window.decorView.performHapticFeedback(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
        setResult(RESULT_OK, Intent().putExtra(KEY_PASSWORD, password))
        finish()
    }

    private companion object {
        const val TAG = "PasswordScanner"
        const val KEY_TURN = "turn"
        const val KEY_PASSWORD = "password"
        const val MIN_UNFOLDED_WIDTH_DP = 600
        const val MAX_PHOTO_SIZE = 4200
        const val MIN_EDITABLE_QUALITY = 0.6f
    }
}
