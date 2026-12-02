package com.rifat.ytdownloader

import android.Manifest
import android.app.DownloadManager
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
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
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val processId = "yt_dl_active"

    private lateinit var urlInput: TextInputEditText
    private lateinit var pasteBtn: MaterialButton
    private lateinit var fetchInfoBtn: MaterialButton
    private lateinit var clearBtn: MaterialButton
    private lateinit var infoCard: MaterialCardView
    private lateinit var infoTitle: TextView
    private lateinit var infoMeta: TextView
    private lateinit var modeGroup: ChipGroup
    private lateinit var qualityGroup: ChipGroup
    private lateinit var qualityLabel: TextView
    private lateinit var audioQualityGroup: ChipGroup
    private lateinit var audioQualityLabel: TextView
    private lateinit var playlistSwitch: MaterialSwitch
    private lateinit var subtitleSwitch: MaterialSwitch
    private lateinit var downloadBtn: MaterialButton
    private lateinit var cancelBtn: MaterialButton
    private lateinit var updateBtn: MaterialButton
    private lateinit var openFolderBtn: MaterialButton
    private lateinit var progressBar: ProgressBar
    private lateinit var statusText: TextView
    private lateinit var recentListText: TextView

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
        pasteBtn = findViewById(R.id.pasteBtn)
        fetchInfoBtn = findViewById(R.id.fetchInfoBtn)
        clearBtn = findViewById(R.id.clearBtn)
        infoCard = findViewById(R.id.infoCard)
        infoTitle = findViewById(R.id.infoTitle)
        infoMeta = findViewById(R.id.infoMeta)
        modeGroup = findViewById(R.id.modeGroup)
        qualityGroup = findViewById(R.id.qualityGroup)
        qualityLabel = findViewById(R.id.qualityLabel)
        audioQualityGroup = findViewById(R.id.audioQualityGroup)
        audioQualityLabel = findViewById(R.id.audioQualityLabel)
        playlistSwitch = findViewById(R.id.playlistSwitch)
        subtitleSwitch = findViewById(R.id.subtitleSwitch)
        downloadBtn = findViewById(R.id.downloadBtn)
        cancelBtn = findViewById(R.id.cancelBtn)
        updateBtn = findViewById(R.id.updateBtn)
        openFolderBtn = findViewById(R.id.openFolderBtn)
        progressBar = findViewById(R.id.progressBar)
        statusText = findViewById(R.id.statusText)
        recentListText = findViewById(R.id.recentListText)

        handleShareIntent(intent)
        refreshRecentDownloads()
        checkForAppUpdate()

        modeGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            val isAudio = checkedIds.contains(R.id.chipAudio) || checkedIds.contains(R.id.chipM4a)
            qualityGroup.visibility = if (isAudio) View.GONE else View.VISIBLE
            qualityLabel.visibility = if (isAudio) View.GONE else View.VISIBLE
            subtitleSwitch.visibility = if (isAudio) View.GONE else View.VISIBLE
            audioQualityGroup.visibility = if (isAudio) View.VISIBLE else View.GONE
            audioQualityLabel.visibility = if (isAudio) View.VISIBLE else View.GONE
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

        clearBtn.setOnClickListener {
            urlInput.setText("")
            infoCard.visibility = View.GONE
            statusText.text = "Ready. Files save to Downloads/YTDownloader"
        }

        fetchInfoBtn.setOnClickListener {
            fetchVideoInfo()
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

        openFolderBtn.setOnClickListener {
            try {
                startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
            } catch (e: Exception) {
                Toast.makeText(this, "Saved in Downloads/YTDownloader", Toast.LENGTH_LONG).show()
            }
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
        fetchInfoBtn.isEnabled = !active
        cancelBtn.visibility = if (active) View.VISIBLE else View.GONE
        progressBar.visibility = if (active) View.VISIBLE else View.GONE
    }

    private fun fetchVideoInfo() {
        val url = urlInput.text?.toString()?.trim().orEmpty()
        if (url.isEmpty() || (!url.startsWith("http://") && !url.startsWith("https://"))) {
            Toast.makeText(this, "Please paste a valid YouTube link.", Toast.LENGTH_SHORT).show()
            return
        }

        fetchInfoBtn.isEnabled = false
        statusText.text = "Fetching video info..."
        scope.launch {
            try {
                val info = withContext(Dispatchers.IO) {
                    YoutubeDL.getInstance().getInfo(url)
                }
                val title = info.title ?: "Unknown Title"
                val uploader = info.uploader ?: "YouTube"
                val durSec = info.duration
                val durationStr = if (durSec > 0) {
                    val m = durSec / 60
                    val s = durSec % 60
                    String.format("%d:%02d", m, s)
                } else "Live/Playlist"

                infoTitle.text = title
                infoMeta.text = "$uploader • $durationStr"
                infoCard.visibility = View.VISIBLE
                statusText.text = "Ready to download."
            } catch (e: Exception) {
                infoCard.visibility = View.GONE
                statusText.text = "Preview failed: ${e.message ?: "Check URL"}"
            } finally {
                fetchInfoBtn.isEnabled = true
            }
        }
    }

    private fun startDownload() {
        val url = urlInput.text?.toString()?.trim().orEmpty()
        if (url.isEmpty() || (!url.startsWith("http://") && !url.startsWith("https://"))) {
            Toast.makeText(this, "Please paste a valid YouTube link.", Toast.LENGTH_SHORT).show()
            return
        }

        val checkedMode = modeGroup.checkedChipId
        val isMp3 = checkedMode == R.id.chipAudio
        val isM4a = checkedMode == R.id.chipM4a
        val isAudio = isMp3 || isM4a

        val quality = when (qualityGroup.checkedChipId) {
            R.id.chip2160 -> "2160"
            R.id.chip1440 -> "1440"
            R.id.chip1080 -> "1080"
            R.id.chip720 -> "720"
            R.id.chip480 -> "480"
            R.id.chip360 -> "360"
            else -> "best"
        }

        val audioBitrate = when (audioQualityGroup.checkedChipId) {
            R.id.chip320k -> "320K"
            R.id.chip128k -> "128K"
            else -> "192K"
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
                    if (playlistSwitch.isChecked) {
                        request.addOption("--yes-playlist")
                    } else {
                        request.addOption("--no-playlist")
                    }
                    request.addOption("-o", "${downloadDir.absolutePath}/%(title).100B [%(id)s].%(ext)s")

                    if (isAudio) {
                        request.addOption("-x")
                        request.addOption("--audio-format", if (isM4a) "m4a" else "mp3")
                        request.addOption("--audio-quality", audioBitrate)
                    } else {
                        val fmt = if (quality == "best") {
                            "bestvideo[ext=mp4]+bestaudio[ext=m4a]/bestvideo+bestaudio/best"
                        } else {
                            "bestvideo[height<=$quality][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=$quality]+bestaudio/best[height<=$quality]/best"
                        }
                        request.addOption("-f", fmt)
                        request.addOption("--merge-output-format", "mp4")

                        if (subtitleSwitch.isChecked) {
                            request.addOption("--write-subs")
                            request.addOption("--write-auto-subs")
                            request.addOption("--sub-langs", "en,bn")
                            request.addOption("--embed-subs")
                        }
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
                refreshRecentDownloads()
                Toast.makeText(this@MainActivity, "Download complete!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                statusText.text = "Error: ${e.message ?: "Download failed"}"
            } finally {
                setDownloadingState(false)
            }
        }
    }

    private fun refreshRecentDownloads() {
        val downloadDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "YTDownloader"
        )
        val files = downloadDir.listFiles()
            ?.filter { it.isFile }
            ?.sortedByDescending { it.lastModified() }
            ?.take(5)
            .orEmpty()

        if (files.isEmpty()) {
            recentListText.text = "No downloads yet."
        } else {
            recentListText.text = files.joinToString("\n") { file ->
                val mb = file.length() / (1024.0 * 1024.0)
                "• ${file.name} (${String.format("%.1f", mb)} MB)"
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

    private fun checkForAppUpdate() {
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val conn = URL("https://api.github.com/repos/M0hammadRifat/YTD/releases/latest")
                        .openConnection() as HttpURLConnection
                    conn.requestMethod = "GET"
                    conn.setRequestProperty("Accept", "application/vnd.github.v3+json")
                    conn.connectTimeout = 5000
                    conn.readTimeout = 5000
                    if (conn.responseCode == 200) {
                        conn.inputStream.bufferedReader().use { it.readText() }
                    } else null
                } ?: return@launch

                val json = JSONObject(result)
                val tag = json.optString("tag_name", "")
                val latestVer = tag.removePrefix("v").substringBefore("-")
                val currentVer = packageManager.getPackageInfo(packageName, 0).versionName ?: "1.2.0"

                if (latestVer.isNotEmpty() && latestVer != currentVer) {
                    var downloadUrl = json.optString("html_url", "https://github.com/M0hammadRifat/YTD/releases")
                    val assets = json.optJSONArray("assets")
                    if (assets != null && assets.length() > 0) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.getJSONObject(i)
                            val assetUrl = asset.optString("browser_download_url", "")
                            if (assetUrl.endsWith(".apk")) {
                                downloadUrl = assetUrl
                                break
                            }
                        }
                    }

                    if (!isFinishing && !isDestroyed) {
                        MaterialAlertDialogBuilder(this@MainActivity)
                            .setTitle("New Update Available (v$latestVer)")
                            .setMessage("A newer version of YTDownloader is available on GitHub. You can update now or continue using the current version.")
                            .setPositiveButton("Update Now") { _, _ ->
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)))
                            }
                            .setNegativeButton("Later", null)
                            .show()
                    }
                }
            } catch (_: Exception) {
                // Silent fail if offline or rate-limited
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
