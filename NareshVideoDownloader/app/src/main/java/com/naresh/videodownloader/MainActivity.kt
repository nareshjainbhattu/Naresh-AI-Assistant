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
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var link: EditText
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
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
        root.addView(status)
        setContentView(root)
    }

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
        try {
            val uri = Uri.parse(raw)
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            if ((scheme != "https" && scheme != "http") || uri.host.isNullOrBlank()) {
                status.text = "Please paste a valid public URL."
                return
            }
            val path = uri.path?.lowercase(Locale.ROOT) ?: ""
            if (!listOf(".mp4", ".webm", ".mov", ".m4v").any { path.endsWith(it) }) {
                status.text = "This is a platform post page, not a direct media file. Use the platform's official download/export option. Protected or private streams are not bypassed."
                return
            }
            val fileName = (uri.lastPathSegment ?: "video.mp4").let { URLDecoder.decode(it, "UTF-8") }.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val request = DownloadManager.Request(uri)
                .setTitle(fileName)
                .setDescription("Downloading permitted public video")
                .setMimeType("video/*")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Naresh Downloader/$fileName")
            val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            status.text = "Download started. Check Downloads/Naresh Downloader."
        } catch (e: Exception) {
            status.text = "Download failed: " + (e.message ?: "Please check the link.")
        }
    }
}
