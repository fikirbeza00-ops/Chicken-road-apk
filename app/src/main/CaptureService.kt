
package com.example.chickenroadobserver

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.util.DisplayMetrics
import android.view.WindowManager

class CaptureService : Service() {

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "capture_data"
        const val EXTRA_PROGRESS = "progress"

        private const val CHANNEL = "screen_observer"
        private const val NOTIFICATION_ID = 17
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null

    private val handler = Handler(Looper.getMainLooper())
    private val analyzer = FrameAnalyzer()

    private var progress = 0f
    private var lastRun = 0L

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        createChannel()

        startForeground(
            NOTIFICATION_ID,
            notification("Screen observation active")
        )

        progress = intent?.getFloatExtra(
            EXTRA_PROGRESS, 0f
        ) ?: 0f

        val resultCode = intent?.getIntExtra(
            EXTRA_RESULT_CODE,
            Activity.RESULT_CANCELED
        ) ?: Activity.RESULT_CANCELED

        val data: Intent? =
            if (Build.VERSION.SDK_INT >= 33) {
                intent?.getParcelableExtra(
                    EXTRA_DATA,
                    Intent::class.java
                )
            } else {
                @Suppress("DEPRECATION")
                intent?.getParcelableExtra(EXTRA_DATA)
            }

        if (resultCode != Activity.RESULT_OK || data == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val mgr = getSystemService(
            Context.MEDIA_PROJECTION_SERVICE
        ) as MediaProjectionManager

        projection = mgr.getMediaProjection(resultCode, data)

        val metrics = DisplayMetrics()

        @Suppress("DEPRECATION")
        (getSystemService(Context.WINDOW_SERVICE)
                as WindowManager)
            .defaultDisplay.getRealMetrics(metrics)

        val width = metrics.widthPixels
        val height = metrics.heightPixels

        reader = ImageReader.newInstance(
            width,
            height,
            android.graphics.PixelFormat.RGBA_8888,
            2
        )

        reader?.setOnImageAvailableListener(
            { imageReader ->

                val now = SystemClock.elapsedRealtime()

                if (now - lastRun < 80L) {
                    imageReader.acquireLatestImage()?.close()
                    return@setOnImageAvailableListener
                }

                lastRun = now

                val image =
                    imageReader.acquireLatestImage()
                        ?: return@setOnImageAvailableListener

                try {

                    val bitmap = imageToBitmap(image)

                    val result = analyzer.analyze(
                        bitmap,
                        progress
                    )

                    updateNotification(
                        "${result.message} (${result.processingMs} ms)"
                    )

                    bitmap.recycle()

                } catch (_: Exception) {

                    updateNotification(
                        "Frame analysis error — check ROI/calibration"
                    )

                } finally {
                    image.close()
                }

            },
            handler
        )

        virtualDisplay = projection?.createVirtualDisplay(
            "ChickenRoadObserver",
            width,
            height,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader?.surface,
            null,
            handler
        )

        projection?.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    stopSelf()
                }
            },
            handler
        )

        return START_NOT_STICKY
    }

    private fun imageToBitmap(image: Image): Bitmap {

        val plane = image.planes[0]
        val buffer = plane.buffer

        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride

        val rowPadding =
            rowStride - pixelStride * image.width

        val padded = Bitmap.createBitmap(
            image.width + rowPadding / pixelStride,
            image.height,
            Bitmap.Config.ARGB_8888
        )

        padded.copyPixelsFromBuffer(buffer)

        val cropped = Bitmap.createBitmap(
            padded,
            0,
            0,
            image.width,
            image.height
        )

        padded.recycle()

        return cropped
    }

    private fun createChannel() {

        if (Build.VERSION.SDK_INT >= 26) {

            val channel = NotificationChannel(
                CHANNEL,
                "Screen observer",
                NotificationManager.IMPORTANCE_LOW
            )

            getSystemService(
                NotificationManager::class.java
            ).createNotificationChannel(channel)
        }
    }

    private fun notification(message: String): Notification {

        val builder =
            if (Build.VERSION.SDK_INT >= 26) {
                Notification.Builder(this, CHANNEL)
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

    private fun updateNotification(message: String) {

        getSystemService(
            NotificationManager::class.java
        ).notify(
            NOTIFICATION_ID,
            notification(message)
        )
    }

    override fun onDestroy() {

        virtualDisplay?.release()
        reader?.close()
        projection?.stop()

        super.onDestroy()
    }
}
