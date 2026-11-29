
package com.example.chickenroadobserver

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.view.Gravity

class MainActivity : Activity() {

    private lateinit var progressText: TextView

    private var progress = 0.0f

    private val requestCapture = 4102

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {

            orientation = LinearLayout.VERTICAL

            setPadding(32, 48, 32, 32)

            gravity = Gravity.CENTER_HORIZONTAL
        }

        val title = TextView(this).apply {

            text = "Chicken Road Observer\nNext-lane scan only"

            textSize = 22f

            gravity = Gravity.CENTER
        }

        progressText = TextView(this).apply {

            textSize = 16f

            text = "Progress setting: 0%"
        }

        val seek = SeekBar(this).apply {

            max = 100

            progress = 0

            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {

                    override fun onProgressChanged(
                        sb: SeekBar?,
                        value: Int,
                        fromUser: Boolean
                    ) {

                        progress = value / 100f

                        progressText.text =
                            "Progress setting: $value% — " +
                            if (progress < 0.5f)
                                "Strategy 1"
                            else
                                "Strategy 2 (red only)"
                    }

                    override fun onStartTrackingTouch(
                        sb: SeekBar?
                    ) {}

                    override fun onStopTrackingTouch(
                        sb: SeekBar?
                    ) {}
                }
            )
        }

        val start = Button(this).apply {

            text = "Start screen observation"

            setOnClickListener {

                val mgr = getSystemService(
                    Context.MEDIA_PROJECTION_SERVICE
                ) as MediaProjectionManager

                startActivityForResult(
                    mgr.createScreenCaptureIntent(),
                    requestCapture
                )
            }
        }

        val note = TextView(this).apply {

            text = """
                
                Only scans the configured next-lane region.
                It does not tap, start rounds, or place bets.
                Keep progress setting updated manually.
            """.trimIndent()

            textSize = 14f
        }

        layout.addView(title)
        layout.addView(progressText)
        layout.addView(seek)
        layout.addView(start)
        layout.addView(note)

        setContentView(layout)
    }

    @Deprecated("Deprecated by Android API")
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

        if (
            requestCode == requestCapture &&
            resultCode == RESULT_OK &&
            data != null
        ) {

            val intent = Intent(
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
                    progress
                )
            }

            startForegroundService(intent)
        }
    }
}
