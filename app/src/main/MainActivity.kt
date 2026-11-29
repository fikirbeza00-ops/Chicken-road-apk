
package com.example.chickenroadobserver

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var progressText: TextView

    private var progressValue = 0f

    companion object {
        private const val REQUEST_CAPTURE = 4102
        private const val REQUEST_NOTIFICATION = 4103
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestNotificationPermission()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 32)
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val title = TextView(this).apply {
            text = "Chicken Road Observer\nAndroid 15"
            textSize = 23f
            gravity = Gravity.CENTER
        }

        progressText = TextView(this).apply {
            textSize = 17f
            text = "Progress: 0% - Strategy 1"
        }

        val seek = SeekBar(this).apply {
            max = 100

            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {

                    override fun onProgressChanged(
                        bar: SeekBar?,
                        value: Int,
                        fromUser: Boolean
                    ) {
                        progressValue = value / 100f

                        progressText.text =
                            "Progress: $value% - " +
                            if (value < 50)
                                "Strategy 1"
                            else
                                "Strategy 2 (Red only)"
                    }

                    override fun onStartTrackingTouch(
                        bar: SeekBar?
                    ) {}

                    override fun onStopTrackingTouch(
                        bar: SeekBar?
                    ) {}
                }
            )
        }

        val startButton = Button(this).apply {
            text = "START SCREEN OBSERVATION"

            setOnClickListener {
                requestScreenCapture()
            }
        }

        val info = TextView(this).apply {
            text = """
                
                Screen observation prototype.
                
                1. Grant screen capture permission.
                2. Open Chicken Road.
                3. Observe the next lane.
                
                This version does not automatically tap
                or play the game.
            """.trimIndent()

            textSize = 15f
        }

        layout.addView(title)
        layout.addView(progressText)
        layout.addView(seek)
        layout.addView(startButton)
        layout.addView(info)

        setContentView(layout)
    }

    private fun requestNotificationPermission() {

        if (Build.VERSION.SDK_INT >= 33) {

            if (
                checkSelfPermission(
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {

                requestPermissions(
                    arrayOf(
                        Manifest.permission.POST_NOTIFICATIONS
                    ),
                    REQUEST_NOTIFICATION
                )
            }
        }
    }

    private fun requestScreenCapture() {

        val manager = getSystemService(
            Context.MEDIA_PROJECTION_SERVICE
        ) as MediaProjectionManager

        val captureIntent =
            manager.createScreenCaptureIntent()

        startActivityForResult(
            captureIntent,
            REQUEST_CAPTURE
        )
    }

    @Deprecated("Use Activity Result API")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {

        super.onActivityResult(
            requestCode,
            resultCode,
            data
        )

        if (requestCode == REQUEST_CAPTURE) {

            if (resultCode != RESULT_OK || data == null) {

                Toast.makeText(
                    this,
                    "Screen capture permission denied",
                    Toast.LENGTH_LONG
                ).show()

                return
            }

            val serviceIntent = Intent(
                this,
                CaptureService::class.java
            ).apply {

                putExtra(
                    CaptureService.EXTRA_RESULT_CODE,
                    resultCode
                )

                putExtra(
                    CaptureService.EXTRA_DATA,
                    data
                )

                putExtra(
                    CaptureService.EXTRA_PROGRESS,
                    progressValue
                )
            }

            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }

            Toast.makeText(
                this,
                "Screen observation started",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
