package com.kafkasl.phonewhisper

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class RecordingActivity : AppCompatActivity() {
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it == null) finish() else transcribe(it)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action == Intent.ACTION_SEND) {
            transcribe(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?: intent.clipData?.getItemAt(0)?.uri)
        } else if (savedInstanceState == null) {
            picker.launch(arrayOf("audio/*"))
        } else {
            savedInstanceState.getString("uri")?.let { transcribe(Uri.parse(it)) }
        }
    }

    private var recording: Uri? = null

    override fun onSaveInstanceState(outState: Bundle) {
        recording?.let { outState.putString("uri", it.toString()) }
        super.onSaveInstanceState(outState)
    }

    private fun transcribe(uri: Uri?) {
        if (uri == null || uri.scheme != "content") {
            Toast.makeText(this, R.string.recording_error, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        recording = uri
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (24 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
            keepScreenOn = true
        }
        val title = TextView(this).apply {
            textSize = 22f
            setText(R.string.recording_title)
        }
        val body = TextView(this).apply {
            textSize = 18f
            setText(R.string.ime_transcribing)
        }
        val close = Button(this).apply {
            setText(android.R.string.cancel)
            setOnClickListener { finish() }
        }
        val actions = LinearLayout(this).apply { visibility = View.GONE }
        root.addView(title)
        root.addView(ScrollView(this).apply { addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(actions)
        root.addView(close)
        setContentView(root)
        lifecycleScope.launch {
            try {
                val text = DictationEngine.transcribeRecording(applicationContext, uri) { seconds ->
                    runOnUiThread { body.text = getString(R.string.recording_progress, seconds / 60, seconds % 60) }
                }
                title.setText(R.string.recording_result)
                body.text = text
                body.setTextIsSelectable(true)
                actions.addView(Button(this@RecordingActivity).apply {
                    setText(android.R.string.copy)
                    setOnClickListener {
                        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Phone Whisper", body.text))
                        Toast.makeText(context, R.string.recording_copied, Toast.LENGTH_SHORT).show()
                    }
                })
                actions.addView(Button(this@RecordingActivity).apply {
                    setText(R.string.recording_share)
                    setOnClickListener {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body.text.toString())
                        startActivity(Intent.createChooser(send, null))
                    }
                })
                actions.visibility = View.VISIBLE
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                body.setText(when (e) {
                    is RecordingError.TooLong -> R.string.recording_too_long
                    is RecordingError.NoModel -> R.string.recording_no_model
                    is RecordingError.Busy -> R.string.ime_busy
                    is RecordingError.NoSpeech -> R.string.recording_no_speech
                    else -> R.string.recording_error
                })
            } finally {
                root.keepScreenOn = false
                close.setText(android.R.string.ok)
            }
        }
    }
}
