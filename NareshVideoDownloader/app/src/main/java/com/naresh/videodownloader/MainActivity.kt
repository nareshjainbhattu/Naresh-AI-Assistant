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
        val uri = Uri.parse(raw)
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if ((scheme != "https" && scheme != "http") || uri.host.isNullOrBlank()) {
            status.text = "Please paste a valid public URL."
            return
        }
        status.text = "Checking public page for downloadable media…"
        Thread {
            try {
                val connection = (URL(raw).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15000
                    readTimeout = 20000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
                    setRequestProperty("Accept", "text/html,application/xhtml+xml,video/*,image/*,*/*;q=0.8")
                }
                connection.connect()
                val type = connection.contentType?.lowercase(Locale.ROOT) ?: ""
                val mediaUrls = mutableListOf<Pair<String,String>>()
                if (type.startsWith("video/") || type.startsWith("image/")) {
                    mediaUrls.add(raw to type)
                } else {
                    val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(5_000_000) }
                    val metaTags = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(html).map { it.value }.toList()
                    for (tag in metaTags) {
                        val key = Regex("(?:property|name)\\s*=\\s*[\"']([^\\"']+)[\"']", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1)?.lowercase(Locale.ROOT) ?: continue
                        if (key !in listOf("og:video","og:video:url","og:video:secure_url","og:image","og:image:url","twitter:player:stream","twitter:image")) continue
                        val value = Regex("content\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1) ?: continue
                        val candidate = Uri.parse(value.replace("&amp;","&"))
                        val mediaScheme = candidate.scheme?.lowercase(Locale.ROOT)
                        if ((mediaScheme == "https" || mediaScheme == "http") && !candidate.host.isNullOrBlank()) {
                            val mediaType = if (key.contains("video") || key.contains("stream")) "video/*" else "image/*"
                            mediaUrls.add(candidate.toString() to mediaType)
                        }
                    }
                    val jsonMedia = Regex("(?i)[\\\"'](?:contentUrl|video_url|display_url|image_url)[\\\"']\\s*:\\s*[\\\"'](https?://[^\\\"']+)[\\\"']").findAll(html)
                    for (match in jsonMedia) {
                        val candidate = match.groupValues[1].replace("\\u0026","&").replace("\\/", "/")
                        val lower = candidate.substringBefore("?").lowercase(Locale.ROOT)
                        val mediaType = if (listOf(".mp4",".webm",".mov",".m4v").any { lower.endsWith(it) }) "video/*" else if (listOf(".jpg",".jpeg",".png",".webp").any { lower.endsWith(it) }) "image/*" else continue
                        mediaUrls.add(candidate to mediaType)
                    }
                }
                connection.disconnect()
                val unique = mediaUrls.distinctBy { it.first }.take(20)
                runOnUiThread {
                    if (unique.isEmpty()) {
                        status.text = "No public media URL was exposed by this page. This platform may require its official export/download method or may not expose media to third-party apps."
                    } else {
                        unique.forEachIndexed { index, item -> enqueueMedia(item.first, item.second, index + 1) }
                        status.text = "Found ${unique.size} public media item(s). Download started in Downloads/Naresh Downloader."
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Could not read public page: ${e.message ?: "network or platform restriction"}" }
            }
        }.start()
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
