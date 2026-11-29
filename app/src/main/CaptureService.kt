
package com.example.chickenroadobserver

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager

class CaptureService : Service() {

    companion object {

        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "capture_data"
        const val EXTRA_PROGRESS = "progress"

        private const val CHANNEL_ID = "chicken_observer"
        private const val NOTIFICATION_ID = 1001
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private var projectionCallback:
        MediaProjection.Callback? = null

    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null

    private val analyzer = FrameAnalyzer()

    private var progress = 0f
    private var lastFrameTime = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent.getIntExtra(
            EXTRA_RESULT_CODE,
            Activity.RESULT_CANCELED
        )

        val data = getCaptureIntent(intent)

        if (resultCode != Activity.RESULT_OK || data == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        progress = intent.getFloatExtra(
            EXTRA_PROGRESS,
            0f
        )

        try {

            createNotificationChannel()

            // Android 10+ requires the MediaProjection
            // foreground service type.

            if (Build.VERSION.SDK_INT >= 29) {

                startForeground(
                    NOTIFICATION_ID,
                    buildNotification("Preparing screen observation"),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )

            } else {

                startForeground(
                    NOTIFICATION_ID,
                    buildNotification("Preparing screen observation")
                )
            }

            startCapture(resultCode, data)

        } catch (e: Exception) {

            updateNotification(
                "Capture failed: ${e.javaClass.simpleName}"
            )

            stopSelf()
        }

        return START_NOT_STICKY
    }

    private fun getCaptureIntent(
        intent: Intent
    ): Intent? {

        return if (Build.VERSION.SDK_INT >= 33) {

            intent.getParcelableExtra(
                EXTRA_DATA,
                Intent::class.java
            )

        } else {

            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_DATA)
        }
    }

    private fun startCapture(
        resultCode: Int,
        data: Intent
    ) {

        val manager = getSystemService(
            Context.MEDIA_PROJECTION_SERVICE
        ) as MediaProjectionManager

        // Get the projection only after starting
        // the foreground service.

        projection = manager.getMediaProjection(
            resultCode,
            data
        ) ?: throw IllegalStateException(
            "MediaProjection unavailable"
        )

        workerThread = HandlerThread(
            "ChickenRoadScanner"
        ).apply {
            start()
        }

        workerHandler = Handler(
            workerThread!!.looper
        )

        val metrics = DisplayMetrics()

        @Suppress("DEPRECATION")
        val windowManager =
            getSystemService(Context.WINDOW_SERVICE)
                as WindowManager

        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)

        val width = metrics.widthPixels
        val height = metrics.heightPixels

        imageReader = ImageReader.newInstance(
            width,
            height,
            android.graphics.PixelFormat.RGBA_8888,
            2
        )

        // Register callback BEFORE createVirtualDisplay.

        projectionCallback =
            object : MediaProjection.Callback() {

                override fun onStop() {

                    releaseCapture(false)

                    stopSelf()
                }
            }

        projection!!.registerCallback(
            projectionCallback!!,
            workerHandler!!
        )

        imageReader!!.setOnImageAvailableListener(
            { reader ->

                processFrame(reader)

            },
            workerHandler
        )

        virtualDisplay = projection!!.createVirtualDisplay(
            "ChickenRoadObserver",
            width,
            height,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader!!.surface,
            null,
            workerHandler
        ) ?: throw IllegalStateException(
            "VirtualDisplay could not be created"
        )

        updateNotification(
            "Screen observation active"
        )
    }

    private fun processFrame(
        reader: ImageReader
    ) {

        val now = SystemClock.elapsedRealtime()

        // Limit processing to approximately 10 frames/sec.

        if (now - lastFrameTime < 100L) {

            reader.acquireLatestImage()?.close()

            return
        }

        lastFrameTime = now

        val image: Image =
            reader.acquireLatestImage() ?: return

        var bitmap: Bitmap? = null

        try {

            bitmap = imageToBitmap(image)

            val result = analyzer.analyze(
                bitmap,
                progress
            )

            updateNotification(
                "${result.message} | ${result.processingMs} ms"
            )

        } catch (e: Exception) {

            updateNotification(
                "Frame error: ${e.javaClass.simpleName}"
            )

        } finally {

            bitmap?.recycle()

            image.close()
        }
    }

    private fun imageToBitmap(
        image: Image
    ): Bitmap {

        val plane = image.planes[0]

        val buffer = plane.buffer

        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride

        val rowPadding =
            rowStride - pixelStride * image.width

        val paddedWidth =
            image.width + rowPadding / pixelStride

        val paddedBitmap = Bitmap.createBitmap(
            paddedWidth,
            image.height,
            Bitmap.Config.ARGB_8888
        )

        buffer.rewind()

        paddedBitmap.copyPixelsFromBuffer(buffer)

        val result = Bitmap.createBitmap(
            paddedBitmap,
            0,
            0,
            image.width,
            image.height
        )

        paddedBitmap.recycle()

        return result
    }

    private fun createNotificationChannel() {

        if (Build.VERSION.SDK_INT >= 26) {

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Chicken Road Screen Observation",
                NotificationManager.IMPORTANCE_LOW
            )

            val manager = getSystemService(
                NotificationManager::class.java
            )

            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(
        message: String
    ): Notification {

        val builder =
            if (Build.VERSION.SDK_INT >= 26) {

                Notification.Builder(
                    this,
                    CHANNEL_ID
                )

            } else {

                @Suppress("DEPRECATION")
                Notification.Builder(this)
            }

        return builder
            .setContentTitle("Chicken Road Observer")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(
        message: String
    ) {

        val manager = getSystemService(
            NotificationManager::class.java
        )

        manager.notify(
            NOTIFICATION_ID,
            buildNotification(message)
        )
    }

    private fun releaseCapture(
        stopProjection: Boolean
    ) {

        virtualDisplay?.release()
        virtualDisplay = null

        imageReader?.setOnImageAvailableListener(
            null,
            null
        )

        imageReader?.close()
        imageReader = null

        val oldProjection = projection
        projection = null

        if (stopProjection && oldProjection != null) {

            projectionCallback?.let {
                oldProjection.unregisterCallback(it)
            }

            oldProjection.stop()
        }

        projectionCallback = null

        workerThread?.quitSafely()
        workerThread = null
        workerHandler = null
    }

    override fun onDestroy() {

        releaseCapture(true)

        super.onDestroy()
    }
}
