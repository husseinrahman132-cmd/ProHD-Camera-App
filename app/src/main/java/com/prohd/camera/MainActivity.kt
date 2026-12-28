package com.prohd.camera

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.widget.SeekBar
import android.os.Handler
import android.os.Looper
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var status: TextView
    private lateinit var captureButton: Button
    private lateinit var recordButton: Button
    private lateinit var cameraExecutor: ExecutorService
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var camera: Camera? = null
    private var recording: Recording? = null
    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var videoMode = false
    private var torchOn = false
    private var gridEnabled = false
    private var timerEnabled = false
    private var manualSensorSupported = false
    private var isoMinimum = 100
    private var isoMaximum = 800
    private var currentIso = 100
    private var awbModeIndex = 0
    private val awbModes = intArrayOf(
        CaptureRequest.CONTROL_AWB_MODE_AUTO,
        CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT,
        CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,
        CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT,
        CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
    )
    private lateinit var gridOverlay: RuleOfThirdsView
    private val mainHandler = Handler(Looper.getMainLooper())

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result[Manifest.permission.CAMERA] == true) startCamera()
        else toast("يلزم السماح باستخدام الكاميرا لتشغيل التطبيق")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cameraExecutor = Executors.newSingleThreadExecutor()
        buildInterface()
        if (hasCameraPermission()) startCamera() else permissionLauncher.launch(
            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        )
    }

    private fun hasCameraPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    private fun buildInterface() {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        previewView = PreviewView(this).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
        root.addView(previewView, FrameLayout.LayoutParams(-1, -1))
        gridOverlay = RuleOfThirdsView(this).apply { visibility = View.GONE }
        root.addView(gridOverlay, FrameLayout.LayoutParams(-1, -1))
        previewView.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_UP) focusAt(event.x, event.y)
            true
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 28, 18, 12)
            setBackgroundColor(0x99000000.toInt())
        }
        val title = label("كاميرا Pro HD", 21f, Color.WHITE)
        title.gravity = Gravity.CENTER
        top.addView(title)
  ة
status = label("الوضع التلقائي • جارٍ تهيئة الكاميرا", 13f, 0xFFE5A93B.toInt()) 0xFFE5A93 0xFFE5A93B.toInt())
        status.gravity = Gravity.CENTER
        top.addView(status)
        root.addView(top, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(14, 12, 14, 24)
            setBackgroundColor(0xCC080A0D.toInt())
        }
        val modeRow = LinearLayout(this).apply { gravity = Gravity.CENTER }
        val photoMode = button("صورة") { setVideoMode(false) }
        val videoModeButton = button("فيديو") { setVideoMode(true) }
        modeRow.addView(photoMode); modeRow.addView(videoModeButton)
        bottom.addView(modeRow)

        val actionRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, 10, 0, 0)
        }
        actionRow.addView(button("تبديل") { switchCamera() })
        captureButton = button("● التقاط") { takePhoto() }
        actionRow.addView(captureButton)
        recordButton = button("بدء التسجيل") { toggleRecording() }
        recordButton.visibility = View.GONE
        actionRow.addView(recordButton)
        actionRow.addView(button("فلاش") { toggleTorch() })
        bottom.addView(actionRow)

        val tools = LinearLayout(this).apply { gravity = Gravity.CENTER }
        tools.addView(button("تقريب +") { changeZoom(1.25f) })
        tools.addView(button("تقريب −") { changeZoom(0.8f) })
        tools.addView(button("المعرض") { openGallery() })
        bottom.addView(tools)

        val manualRow = LinearLayout(this).apply { gravity = Gravity.CENTER }
        manualRow.addView(button("EV −") { adjustExposure(-1) })
        manualRow.addView(button("EV +") { adjustExposure(1) })
        manualRow.addView(button("مؤقت 3ث") { timerEnabled = !timerEnabled; toast(if (timerEnabled) "تم تفعيل مؤقت 3 ثوانٍ" else "تم إيقاف المؤقت") })
        manualRow.addView(button("شبكة") { gridEnabled = !gridEnabled; gridOverlay.visibility = if (gridEnabled) View.VISIBLE else View.GONE })
        bottom.addView(manualRow)

        val advancedRow = LinearLayout(this).apply { gravity = Gravity.CENTER }
        advancedRow.addView(button("ISO −") { adjustIso(-100) })
        advancedRow.addView(button("ISO +") { adjustIso(100) })
        advancedRow.addView(button("توازن البياض") { cycleWhiteBalance() })
        advancedRow.addView(button("تلقائي") { restoreAutoExposure() })
        bottom.addView(advancedRow)

        root.addView(bottom, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        setContentView(root)
    }

    private fun label(text: String, size: Float, color: Int) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color)
    }

    private fun button(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 13f
        setTextColor(Color.WHITE)
        setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF252A32.toInt()))
        setOnClickListener { action() }
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val provider = providerFuture.get()
            val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()
            val recorder = Recorder.Builder()
                .setQualitySelector(QualitySelector.from(
                    Quality.FHD, androidx.camera.video.FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                )).build()
            videoCapture = VideoCapture.withOutput(recorder)
            try {
                provider.unbindAll()
                camera = provider.bindToLifecycle(
                    this, selector, preview, imageCapture, videoCapture
                )
                inspectManualSensorSupport()
                status.text = "تلقائي • لمس للتركيز • ISO وتوازن البياض حسب دعم الجهاز"
            } catch (e: Exception) {
                toast("تعذر تشغيل هذه الكاميرا: ${e.localizedMessage ?: "خطأ غير معروف"}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun takePhoto() {
        if (timerEnabled) {
            timerEnabled = false
            status.text = "التقاط بعد 3 ثوانٍ..."
            mainHandler.postDelayed({ status.text = "التقاط الصورة"; savePhotoNow() }, 3000)
            return
        }
        savePhotoNow()
    }

    private fun savePhotoNow() {
        val capture = imageCapture ?: return
        val name = "ProHD_${stamp()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29)
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ProHD")
        }
        val output = ImageCapture.OutputFileOptions.Builder(
            contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ).build()
        capture.takePicture(output, ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                    toast("تم حفظ الصورة في معرض الهاتف")
                }
                override fun onError(exception: ImageCaptureException) {
                    toast("فشل التصوير: ${exception.message}")
                }
            })
    }


    private fun focusAt(x: Float, y: Float) {
        val c = camera ?: return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point)
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        c.cameraControl.startFocusAndMetering(action)
        status.text = "ضبط التركيز على موضع اللمس"
    }

    private fun adjustExposure(direction: Int) {
        val c = camera ?: return
        val state = c.cameraInfo.exposureState
        if (!state.isExposureCompensationSupported) {
            toast("التحكم بالتعريض غير مدعوم في هذه الكاميرا")
            return
        }
        val range = state.exposureCompensationRange
        val next = (state.exposureCompensationIndex + direction).coerceIn(range.lower, range.upper)
        c.cameraControl.setExposureCompensationIndex(next)
        status.text = "تعويض التعريض: $next"
    }


    private fun inspectManualSensorSupport() {
        val c = camera ?: return
        try {
            val info = Camera2CameraInfo.from(c.cameraInfo)
            val capabilities = info.getCameraCharacteristic(
                CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES
            ) ?: intArrayOf()
            manualSensorSupported = capabilities.contains(
                CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR
            )
            val range = info.getCameraCharacteristic(
                CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE
            )
            if (range != null) {
                isoMinimum = range.lower
                isoMaximum = range.upper
                currentIso = isoMinimum.coerceAtLeast(100).coerceAtMost(isoMaximum)
            }
        } catch (_: Exception) {
            manualSensorSupported = false
        }
    }

    private fun adjustIso(delta: Int) {
        val c = camera ?: return
        if (!manualSensorSupported) {
            toast("التحكم اليدوي بـ ISO غير مدعوم في هذه الكاميرا")
            return
        }
        currentIso = (currentIso + delta).coerceIn(isoMinimum, isoMaximum)
        try {
            val options = CaptureRequestOptions.Builder()
                .setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_OFF)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                .setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, currentIso)
                .setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, 16_666_667L)
                .build()
            Camera2CameraControl.from(c.cameraControl).setCaptureRequestOptions(options)
            status.text = "ISO يدوي: $currentIso • غالق 1/60"
        } catch (e: Exception) {
            toast("تعذر تطبيق ISO على هذا الجهاز")
        }
    }

    private fun cycleWhiteBalance() {
        val c = camera ?: return
        awbModeIndex = (awbModeIndex + 1) % awbModes.size
        val names = arrayOf("تلقائي", "ضوء النهار", "غائم", "متوهج", "فلورسنت")
        try {
            val options = CaptureRequestOptions.Builder()
                .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, awbModes[awbModeIndex])
                .build()
            Camera2CameraControl.from(c.cameraControl).setCaptureRequestOptions(options)
            status.text = "توازن البياض: ${names[awbModeIndex]}"
        } catch (_: Exception) {
            toast("تعذر تغيير توازن البياض في هذه الكاميرا")
        }
    }

    private fun restoreAutoExposure() {
        val c = camera ?: return
        try {
            val options = CaptureRequestOptions.Builder()
                .setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
                .build()
            Camera2CameraControl.from(c.cameraControl).setCaptureRequestOptions(options)
            awbModeIndex = 0
            currentIso = isoMinimum.coerceAtLeast(100).coerceAtMost(isoMaximum)
            status.text = "تمت استعادة التعريض وتوازن البياض التلقائي"
        } catch (_: Exception) {
            toast("تعذر استعادة الوضع التلقائي")
        }
    }

    private fun toggleRecording() {
        val current = recording
        if (current != null) {
            current.stop()
            recording = null
            recordButton.text = "بدء التسجيل"
            return
        }
        val capture = videoCapture ?: return
        val name = "ProHD_${stamp()}.mp4"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29)
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/ProHD")
        }
        val output = MediaStoreOutputOptions.Builder(
            contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(values).build()
        var pending = capture.output.prepareRecording(this, output)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED) pending = pending.withAudioEnabled()
        recording = pending.start(ContextCompat.getMainExecutor(this)) { event ->
            if (event is VideoRecordEvent.Start) {
                recordButton.text = "إيقاف التسجيل"
                toast("بدأ تسجيل الفيديو")
            } else if (event is VideoRecordEvent.Finalize) {
                recording = null
                recordButton.text = "بدء التسجيل"
                if (event.hasError()) toast("تعذر إكمال التسجيل")
                else toast("تم حفظ الفيديو في معرض الهاتف")
            }
        }
    }

    private fun setVideoMode(enabled: Boolean) {
        videoMode = enabled
        captureButton.visibility = if (enabled) View.GONE else View.VISIBLE
        recordButton.visibility = if (enabled) View.VISIBLE else View.GONE
        status.text = if (enabled) "وضع الفيديو • الدقة حسب دعم الجهاز" else "وضع الصورة • تلقائي"
    }

    private fun switchCamera() {
        if (recording != null) { toast("أوقف التسجيل قبل تبديل الكاميرا"); return }
        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
            CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
        startCamera()
    }

    private fun toggleTorch() {
        val c = camera ?: return
        if (!c.cameraInfo.hasFlashUnit()) {
            toast("الفلاش غير متوفر في هذه الكاميرا"); return
        }
        torchOn = !torchOn
        c.cameraControl.enableTorch(torchOn)
        toast(if (torchOn) "الفلاش يعمل" else "تم إيقاف الفلاش")
    }

    private fun changeZoom(factor: Float) {
        val c = camera ?: return
        val state = c.cameraInfo.zoomState.value ?: return
        val next = (state.zoomRatio * factor).coerceIn(
            state.minZoomRatio, state.maxZoomRatio
        )
        c.cameraControl.setZoomRatio(next)
        status.text = "تقريب ${"%.1f".format(Locale.US, next)}x"
    }

    private fun openGallery() {
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try { startActivity(intent) } catch (_: Exception) {
            toast("لم يتم العثور على تطبيق معرض")
        }
    }

    private fun stamp() = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}


private class RuleOfThirdsView(context: android.content.Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x99FFFFFF.toInt()
        strokeWidth = 1.5f
        style = Paint.Style.STROKE
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawLine(w / 3f, 0f, w / 3f, h, paint)
        canvas.drawLine(2f * w / 3f, 0f, 2f * w / 3f, h, paint)
        canvas.drawLine(0f, h / 3f, w, h / 3f, paint)
        canvas.drawLine(0f, 2f * h / 3f, w, 2f * h / 3f, paint)
    }
}
