package com.naresh.videodownloader

import android.app.Activity
import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.widget.*
import java.net.URLDecoder
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import dev.ffmpegkit_maintained.ytdlp.YtDlp
import dev.ffmpegkit_maintained.ytdlp.YtDlpRequest

class MainActivity : Activity() {
    private lateinit var link: EditText
    private lateinit var status: TextView
    private var cookiesFile: java.io.File? = null
    private val pickCookiesRequest = 4102

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        try { YtDlp.init(this); status.text = "Updated download engine ready." } catch (e: Exception) { status.text = "Engine setup: ${e.message}" }
        acceptShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptShare(intent)
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP
            setPadding(28, 38, 28, 24)
            setBackgroundColor(0xFF0B1220.toInt())
        }
        val title = TextView(this).apply {
            text = "NARESH VIDEO DOWNLOADER"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(0xFF75E2B7.toInt())
        }
        val subtitle = TextView(this).apply {
            text = "Public media • Shared links • Photos & videos"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(0xFFB7C5D8.toInt())
            setPadding(0, 10, 0, 24)
        }
        link = EditText(this).apply {
            hint = "Paste a permitted direct video URL"
            setTextColor(-1)
            setHintTextColor(0xFF91A1B6.toInt())
            setPadding(16, 14, 16, 14)
            setBackgroundColor(0xFF19283E.toInt())
            minLines = 2
        }
        val download = Button(this).apply {
            text = "Download video"
            setOnClickListener { downloadLink(link.text.toString().trim()) }
        }
        val settings = Button(this).apply { text = "Settings"; setOnClickListener { showNetworkSettings() } }
        val paste = Button(this).apply {
            text = "Paste link"
            setOnClickListener {
                val clip = (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip
                if (clip != null && clip.itemCount > 0) link.setText(clip.getItemAt(0).coerceToText(this@MainActivity))
            }
        }
        status = TextView(this).apply {
            text = "Share a public post or video to this app from another app."
            textSize = 14f
            setTextColor(0xFF75E2B7.toInt())
            setPadding(0, 20, 0, 0)
        }
        root.addView(title)
        root.addView(subtitle)
        root.addView(link, LinearLayout.LayoutParams(-1, -2))
        root.addView(download, LinearLayout.LayoutParams(-1, -2))
        root.addView(paste, LinearLayout.LayoutParams(-1, -2))
        root.addView(settings, LinearLayout.LayoutParams(-1, -2))
        root.addView(status)
        setContentView(root)
    }

    private fun showNetworkSettings() {\n        android.app.AlertDialog.Builder(this)\n            .setTitle("Network settings")\n            .setMessage("Downloads are attempted without cookies first. Import cookies only if a site requires you to sign in or blocks anonymous requests.")\n            .setPositiveButton("Import cookies.txt") { _, _ ->\n                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "text/*" }\n                startActivityForResult(pick, pickCookiesRequest)\n            }\n            .setNegativeButton("Close", null)\n            .show()\n    }\n\n    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) { super.onActivityResult(requestCode, resultCode, data); if (requestCode == pickCookiesRequest && resultCode == RESULT_OK) { val uri = data?.data ?: return; try { val target = java.io.File(filesDir, "site-cookies.txt"); contentResolver.openInputStream(uri).use { input -> target.outputStream().use { output -> if (input == null) throw java.io.IOException("No file selected"); input.copyTo(output) } }; cookiesFile = target; status.text = "Cookies imported privately. Keep them secure; they act like your login." } catch (e: Exception) { status.text = "Cookie import failed: ${e.message}" } } }

    private fun acceptShare(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim()
                val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (!text.isNullOrBlank()) {
                    link.setText(text)
                    status.text = "Shared link received. Tap Download video if it is a direct permitted media URL."
                } else if (uri != null) {
                    saveSharedUri(uri)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val items = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                if (!items.isNullOrEmpty()) {
                    var saved = 0
                    items.forEach { if (saveSharedUri(it, false)) saved++ }
                    status.text = "Saved $saved shared media item(s) to Downloads."
                }
            }
        }
    }

    private fun saveSharedUri(uri: Uri, updateStatus: Boolean = true): Boolean {
        return try {
            val mime = contentResolver.getType(uri) ?: "application/octet-stream"
            if (!mime.startsWith("image/") && !mime.startsWith("video/")) {
                status.text = "The shared item is not a photo or video."
                return false
            }
            val ext = when {
                mime.contains("jpeg") -> ".jpg"
                mime.contains("png") -> ".png"
                mime.contains("webp") -> ".webp"
                mime.contains("mp4") -> ".mp4"
                mime.contains("quicktime") -> ".mov"
                mime.contains("webm") -> ".webm"
                else -> if (mime.startsWith("image/")) ".jpg" else ".mp4"
            }
            val name = "Naresh_media_" + System.currentTimeMillis() + ext
            val values = android.content.ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Naresh Downloader")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = if (mime.startsWith("image/")) MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) else MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val dest = contentResolver.insert(collection, values) ?: return false
            contentResolver.openInputStream(uri).use { input ->
                contentResolver.openOutputStream(dest).use { output ->
                    if (input == null || output == null) return false
                    input.copyTo(output)
                }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            contentResolver.update(dest, values, null, null)
            if (updateStatus) status.text = "Shared media saved in Downloads/Naresh Downloader."
            true
        } catch (e: Exception) {
            if (updateStatus) status.text = "Could not save shared media: " + (e.message ?: "unknown error")
            false
        }
    }

    private fun downloadLink(raw: String) {
        val uri = Uri.parse(raw)
        if ((uri.scheme != "https" && uri.scheme != "http") || uri.host.isNullOrBlank()) { status.text = "Please paste a valid public URL."; return }
        status.text = "Analyzing with updated yt-dlp…"
        Thread {
            try {
                val dir = java.io.File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "completed").apply { mkdirs() }
                val before = dir.listFiles()?.map { it.absolutePath }?.toSet() ?: emptySet()
                val req = YtDlpRequest(raw).setOutputTemplate(dir.absolutePath + "/%(title).150B [%(id)s].%(ext)s")
                req.addOption("--no-mtime").addOption("--no-playlist").addOption("-f", "best[ext=mp4]/best")
                cookiesFile?.let { if (it.exists()) req.addOption("--cookies", it.absolutePath) }
                val response = YtDlp.execute(req) { progress, eta, line -> runOnUiThread { status.text = "Downloading ${progress.toInt()}% · ETA ${eta}s" } }
                val outputs = dir.listFiles()?.filter { it.isFile && it.length() > 0 && it.absolutePath !in before } ?: emptyList()
                var saved = 0
                outputs.forEach { file -> if (copyToDownloads(file)) saved++ }
                runOnUiThread { status.text = if (response.isSuccess() && saved > 0) "Success: $saved file(s) saved in Downloads/Naresh Downloader." else "Download did not produce a saved file. ${response.getErrorOutput().take(700)}" }
            } catch (e: Exception) { runOnUiThread { status.text = "Download failed: ${e.message ?: "unsupported or restricted post"}" } }
        }.start()
    }
    private fun copyToDownloads(file: java.io.File): Boolean {
        return try {
            val mime = when (file.extension.lowercase(Locale.ROOT)) { "mp4","m4v" -> "video/mp4"; "webm" -> "video/webm"; "mkv" -> "video/x-matroska"; "mp3" -> "audio/mpeg"; "m4a" -> "audio/mp4"; "jpg","jpeg" -> "image/jpeg"; "png" -> "image/png"; "webp" -> "image/webp"; else -> "application/octet-stream" }
            val values = android.content.ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, file.name); put(MediaStore.MediaColumns.MIME_TYPE, mime); put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Naresh Downloader"); put(MediaStore.MediaColumns.IS_PENDING, 1) }
            val collection = if (mime.startsWith("video/")) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) else if (mime.startsWith("image/")) MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) else MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val dest = contentResolver.insert(collection, values) ?: return false
            contentResolver.openOutputStream(dest).use { out -> if (out == null) return false; file.inputStream().use { it.copyTo(out) } }
            values.clear(); values.put(MediaStore.MediaColumns.IS_PENDING, 0); contentResolver.update(dest, values, null, null); true
        } catch (_: Exception) { false }
    }
    private fun enqueueMedia(rawUrl: String, mime: String, index: Int) {
        try {
            val uri = Uri.parse(rawUrl)
            val pathName = uri.lastPathSegment?.substringBefore("?") ?: ""
            val clean = URLDecoder.decode(pathName, "UTF-8").replace(Regex("[^A-Za-z0-9._-]"), "_")
            val fallback = if (mime.startsWith("image/")) "image_${index}.jpg" else "video_${index}.mp4"
            val fileName = if (clean.contains(".")) clean else fallback
            val request = DownloadManager.Request(uri)
                .setTitle(fileName)
                .setDescription("Downloading publicly exposed media")
                .setMimeType(mime)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Naresh Downloader/$fileName")
            (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
        } catch (_: Exception) {
        }
    }
}
