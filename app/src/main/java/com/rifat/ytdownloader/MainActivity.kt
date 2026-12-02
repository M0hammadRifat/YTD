package com.rifat.ytdownloader

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.TextInputEditText
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val processId = "yt_dl_active"

    private lateinit var urlInput: TextInputEditText
    private lateinit var modeGroup: ChipGroup
    private lateinit var qualityGroup: ChipGroup
    private lateinit var qualityLabel: TextView
    private lateinit var downloadBtn: MaterialButton
    private lateinit var cancelBtn: MaterialButton
    private lateinit var pasteBtn: MaterialButton
    private lateinit var updateBtn: MaterialButton
    private lateinit var progressBar: ProgressBar
    private lateinit var statusText: TextView

    private var isDownloading = false

    private val storagePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                startDownload()
            } else {
                Toast.makeText(this, "Storage permission is needed to save files.", Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        urlInput = findViewById(R.id.urlInput)
        modeGroup = findViewById(R.id.modeGroup)
        qualityGroup = findViewById(R.id.qualityGroup)
        qualityLabel = findViewById(R.id.qualityLabel)
        downloadBtn = findViewById(R.id.downloadBtn)
        cancelBtn = findViewById(R.id.cancelBtn)
        pasteBtn = findViewById(R.id.pasteBtn)
        updateBtn = findViewById(R.id.updateBtn)
        progressBar = findViewById(R.id.progressBar)
        statusText = findViewById(R.id.statusText)

        handleShareIntent(intent)

        modeGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            val isAudio = checkedIds.contains(R.id.chipAudio)
            qualityGroup.visibility = if (isAudio) View.GONE else View.VISIBLE
            qualityLabel.visibility = if (isAudio) View.GONE else View.VISIBLE
        }

        pasteBtn.setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
            if (!text.isNullOrEmpty()) {
                urlInput.setText(text)
            } else {
                Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show()
            }
        }

        downloadBtn.setOnClickListener {
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED
            ) {
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                startDownload()
            }
        }

        cancelBtn.setOnClickListener {
            if (isDownloading) {
                YoutubeDL.getInstance().destroyProcessById(processId)
                statusText.text = "Download cancelled."
                setDownloadingState(false)
            }
        }

        updateBtn.setOnClickListener {
            updateYtDlp()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            if (!shared.isNullOrEmpty()) {
                val urlMatch = Regex("https?://\\S+").find(shared)?.value ?: shared
                urlInput.setText(urlMatch)
            }
        }
    }

    private fun setDownloadingState(active: Boolean) {
        isDownloading = active
        downloadBtn.isEnabled = !active
        updateBtn.isEnabled = !active
        cancelBtn.visibility = if (active) View.VISIBLE else View.GONE
        progressBar.visibility = if (active) View.VISIBLE else View.GONE
    }

    private fun startDownload() {
        val url = urlInput.text?.toString()?.trim().orEmpty()
        if (url.isEmpty() || (!url.startsWith("http://") && !url.startsWith("https://"))) {
            Toast.makeText(this, "Please paste a valid YouTube link.", Toast.LENGTH_SHORT).show()
            return
        }

        val isAudio = modeGroup.checkedChipId == R.id.chipAudio
        val quality = when (qualityGroup.checkedChipId) {
            R.id.chip1080 -> "1080"
            R.id.chip720 -> "720"
            R.id.chip480 -> "480"
            R.id.chip360 -> "360"
            else -> "best"
        }

        val downloadDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "YTDownloader"
        )
        if (!downloadDir.exists()) downloadDir.mkdirs()

        setDownloadingState(true)
        progressBar.isIndeterminate = true
        statusText.text = "Starting download..."

        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val request = YoutubeDLRequest(url)
                    request.addOption("--no-playlist")
                    request.addOption("-o", "${downloadDir.absolutePath}/%(title).100B [%(id)s].%(ext)s")

                    if (isAudio) {
                        request.addOption("-x")
                        request.addOption("--audio-format", "mp3")
                        request.addOption("--audio-quality", "192K")
                    } else {
                        val fmt = if (quality == "best") {
                            "bestvideo[ext=mp4]+bestaudio[ext=m4a]/bestvideo+bestaudio/best"
                        } else {
                            "bestvideo[height<=$quality][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=$quality]+bestaudio/best[height<=$quality]/best"
                        }
                        request.addOption("-f", fmt)
                        request.addOption("--merge-output-format", "mp4")
                    }

                    YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
                        runOnUiThread {
                            if (progress >= 0f) {
                                progressBar.isIndeterminate = false
                                progressBar.progress = progress.toInt().coerceIn(0, 100)
                                val etaText = if (etaInSeconds >= 0) " • ETA ${etaInSeconds}s" else ""
                                statusText.text = "Downloading: ${"%.1f".format(progress)}%$etaText"
                            } else if (!line.isNullOrBlank()) {
                                statusText.text = line.take(80)
                            }
                        }
                    }

                    downloadDir.listFiles()?.forEach { file ->
                        MediaScannerConnection.scanFile(
                            applicationContext,
                            arrayOf(file.absolutePath),
                            null,
                            null
                        )
                    }
                }
                statusText.text = "Saved to Downloads/YTDownloader"
                Toast.makeText(this@MainActivity, "Download complete!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                statusText.text = "Error: ${e.message ?: "Download failed"}"
            } finally {
                setDownloadingState(false)
            }
        }
    }

    private fun updateYtDlp() {
        updateBtn.isEnabled = false
        statusText.text = "Updating yt-dlp engine..."
        scope.launch {
            try {
                val status = withContext(Dispatchers.IO) {
                    YoutubeDL.getInstance().updateYoutubeDL(
                        applicationContext,
                        YoutubeDL.UpdateChannel.STABLE
                    )
                }
                statusText.text = "yt-dlp update: ${status?.name ?: "Up to date"}"
            } catch (e: Exception) {
                statusText.text = "Update failed: ${e.message}"
            } finally {
                updateBtn.isEnabled = true
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
