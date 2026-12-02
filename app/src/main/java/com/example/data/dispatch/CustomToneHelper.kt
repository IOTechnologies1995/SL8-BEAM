package com.example.data.dispatch

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID

data class ImportedTone(
    val uriString: String,
    val title: String,
    val storedInMediaStore: Boolean
)

data class DiscoveredAudioApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val action: String,
    val isSknMatch: Boolean
)

data class IncomingToneRequest(
    val uri: Uri,
    val title: String?,
    val sourceLabel: String?
)

object CustomToneHelper {

    const val ACTION_SET_NOTIFICATION_TONE = "com.beam.action.SET_NOTIFICATION_TONE"
    const val EXTRA_TONE_TITLE = "tone_title"
    const val EXTRA_TONE_URI = "tone_uri"
    const val EXTRA_SOURCE_APP = "source_app"
    private const val MAX_TONE_BYTES = 15L * 1024L * 1024L

    private val mediaPlayerLock = Any()
    private var activePreviewPlayer: MediaPlayer? = null

    fun importAudioToneFromUri(
        context: Context,
        sourceUri: Uri,
        preferredTitle: String? = null
    ): Result<ImportedTone> = runCatching {
        val resolver = context.contentResolver
        val rawDisplayName = queryDisplayName(context, sourceUri)
            ?: sourceUri.lastPathSegment?.substringAfterLast('/')
            ?: "custom_tone.mp3"

        val mimeType = resolveAudioMimeType(context, sourceUri, rawDisplayName)
        val extension = resolveAudioExtension(mimeType, rawDisplayName)
        val cleanTitle = preferredTitle?.trim()?.takeIf { it.isNotBlank() }
            ?: cleanToneTitle(rawDisplayName)

        val audioBytes = readBoundedBytes(resolver, sourceUri)
            ?: throw IllegalStateException("Could not read selected audio file.")

        if (audioBytes.isEmpty()) {
            throw IllegalStateException("Selected audio file is empty.")
        }

        // Primary path (Android 10+): publish into Notifications/BEAM via MediaStore
        // Requires ZERO storage permissions on API 29+ and produces a globally readable URI
        // that SystemUI / NotificationManager can always play reliably across reboots.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val mediaStoreUri = saveToNotificationsMediaStore(
                context = context,
                title = cleanTitle,
                mimeType = mimeType,
                extension = extension,
                audioBytes = audioBytes
            )
            if (mediaStoreUri != null) {
                return@runCatching ImportedTone(
                    uriString = mediaStoreUri.toString(),
                    title = cleanTitle,
                    storedInMediaStore = true
                )
            }
        }

        // Fallback path (API < 29 or restricted profiles / Robolectric):
        // persist into app filesDir and expose via FileProvider with explicit SystemUI read grants.
        val tonesDir = File(context.filesDir, "notification_tones").apply { mkdirs() }
        tonesDir.listFiles()?.forEach { old -> runCatching { old.delete() } }

        val shortId = UUID.randomUUID().toString().take(8)
        val safeStem = cleanTitle
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "beam_tone" }
        val destFile = File(tonesDir, "${safeStem}_$shortId.$extension")
        destFile.writeBytes(audioBytes)

        val providerUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            destFile
        )
        grantSystemUiReadPermission(context, providerUri)

        ImportedTone(
            uriString = providerUri.toString(),
            title = cleanTitle,
            storedInMediaStore = false
        )
    }

    fun grantSystemUiReadPermission(context: Context, uri: Uri) {
        val targets = listOf(
            "com.android.systemui",
            "android",
            "com.android.providers.media",
            "com.android.providers.media.module"
        )
        targets.forEach { pkg ->
            runCatching {
                context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    fun extractIncomingToneIntent(intent: Intent?): IncomingToneRequest? {
        if (intent == null) return null
        val action = intent.action.orEmpty()
        val mime = intent.type.orEmpty().lowercase(Locale.US)

        return when {
            action == ACTION_SET_NOTIFICATION_TONE -> {
                val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                    ?: intent.data
                    ?: intent.getStringExtra(EXTRA_TONE_URI)?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                    ?: return null
                val title = intent.getStringExtra(EXTRA_TONE_TITLE)
                    ?: intent.getStringExtra(Intent.EXTRA_TITLE)
                    ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
                val source = intent.getStringExtra(EXTRA_SOURCE_APP)
                IncomingToneRequest(uri = uri, title = title?.trim()?.takeIf { it.isNotBlank() }, sourceLabel = source)
            }

            action == Intent.ACTION_SEND && mime.startsWith("audio/") -> {
                val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                    ?: return null
                val title = intent.getStringExtra(EXTRA_TONE_TITLE)
                    ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
                    ?: intent.getStringExtra(Intent.EXTRA_TITLE)
                val source = intent.getStringExtra(EXTRA_SOURCE_APP)
                IncomingToneRequest(uri = uri, title = title?.trim()?.takeIf { it.isNotBlank() }, sourceLabel = source)
            }

            action == Intent.ACTION_VIEW &&
                intent.data?.scheme.equals("beam", ignoreCase = true) &&
                intent.data?.host.equals("set-tone", ignoreCase = true) -> {
                val uriParam = intent.data?.getQueryParameter("uri")
                val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                    ?: uriParam?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                    ?: return null
                val title = intent.data?.getQueryParameter("title")
                    ?: intent.getStringExtra(EXTRA_TONE_TITLE)
                val source = intent.data?.getQueryParameter("source")
                    ?: intent.getStringExtra(EXTRA_SOURCE_APP)
                IncomingToneRequest(uri = uri, title = title?.trim()?.takeIf { it.isNotBlank() }, sourceLabel = source)
            }

            else -> null
        }
    }

    fun discoverAudioPickerApps(
        context: Context,
        savedSknPackage: String? = null
    ): List<DiscoveredAudioApp> {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val normalizedSaved = savedSknPackage?.trim()?.lowercase(Locale.US)
        val probeIntents = listOf(
            Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "audio/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            },
            Intent(Intent.ACTION_PICK).apply {
                type = "audio/*"
            },
            Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
            }
        )

        val discovered = linkedMapOf<String, DiscoveredAudioApp>()
        probeIntents.forEach { probe ->
            val resolved = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(
                        probe,
                        PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
                }
            }.getOrDefault(emptyList())

            resolved.forEach { info ->
                val actInfo = info.activityInfo ?: return@forEach
                val pkg = actInfo.packageName ?: return@forEach
                if (pkg == selfPkg || discovered.containsKey(pkg)) return@forEach
                val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
                    .ifBlank { pkg }
                val isSkn = (normalizedSaved != null && pkg.lowercase(Locale.US) == normalizedSaved) ||
                    label.contains("skn", ignoreCase = true) ||
                    pkg.contains("skn", ignoreCase = true)
                discovered[pkg] = DiscoveredAudioApp(
                    packageName = pkg,
                    activityName = actInfo.name,
                    label = label,
                    action = probe.action ?: Intent.ACTION_GET_CONTENT,
                    isSknMatch = isSkn
                )
            }
        }

        return discovered.values.sortedWith(
            compareByDescending<DiscoveredAudioApp> { it.isSknMatch }
                .thenBy { it.label.lowercase(Locale.US) }
        )
    }

    fun buildDirectAppPickerIntent(app: DiscoveredAudioApp): Intent {
        return when (app.action) {
            RingtoneManager.ACTION_RINGTONE_PICKER -> Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                setClassName(app.packageName, app.activityName)
                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select BEAM Tone from ${app.label}")
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
            }

            Intent.ACTION_PICK -> Intent(Intent.ACTION_PICK).apply {
                setClassName(app.packageName, app.activityName)
                type = "audio/*"
            }

            else -> Intent(Intent.ACTION_GET_CONTENT).apply {
                setClassName(app.packageName, app.activityName)
                type = "audio/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
        }
    }

    fun buildPackageAudioPickerIntent(packageName: String): Intent {
        return Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "audio/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            setPackage(packageName.trim())
        }
    }

    fun buildAudioAppChooserIntent(): Intent {
        val base = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "audio/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        return Intent.createChooser(base, "Select Tone from SKN or Audio App")
    }

    fun buildPackageLaunchIntent(context: Context, packageName: String): Intent? {
        val clean = packageName.trim()
        if (clean.isEmpty()) return null
        return runCatching {
            context.packageManager.getLaunchIntentForPackage(clean)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }.getOrNull()
    }

    fun sknDirectIntegrationSpec(): String = buildString {
        appendLine("BEAM Direct Tone Intent Contract (for SKN):")
        appendLine("Action: $ACTION_SET_NOTIFICATION_TONE")
        appendLine("MIME Type: audio/*")
        appendLine("Extra (Uri): android.intent.extra.STREAM (content:// FileProvider audio URI)")
        appendLine("Extra (String, optional): $EXTRA_TONE_TITLE")
        appendLine("Extra (String, optional): $EXTRA_SOURCE_APP = \"SKN\"")
        appendLine("Flags: Intent.FLAG_GRANT_READ_URI_PERMISSION")
        append("Fallback: Any standard Android Share (ACTION_SEND, audio/*) shows \"Set as BEAM Tone\".")
    }

    fun previewTone(context: Context, uriString: String?): Result<Unit> = runCatching {
        val clean = uriString?.trim().orEmpty()
        require(clean.isNotEmpty()) { "No custom notification tone is active." }
        val parsed = Uri.parse(clean)
        stopPreview()
        val player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            setDataSource(context, parsed)
            setOnCompletionListener { mp ->
                synchronized(mediaPlayerLock) {
                    if (activePreviewPlayer === mp) activePreviewPlayer = null
                }
                runCatching { mp.release() }
            }
            setOnErrorListener { mp, _, _ ->
                synchronized(mediaPlayerLock) {
                    if (activePreviewPlayer === mp) activePreviewPlayer = null
                }
                runCatching { mp.release() }
                true
            }
            prepare()
            start()
        }
        synchronized(mediaPlayerLock) {
            activePreviewPlayer = player
        }
    }

    fun stopPreview() {
        synchronized(mediaPlayerLock) {
            activePreviewPlayer?.let { mp ->
                runCatching {
                    if (mp.isPlaying) mp.stop()
                }
                runCatching { mp.release() }
            }
            activePreviewPlayer = null
        }
    }

    private fun saveToNotificationsMediaStore(
        context: Context,
        title: String,
        mimeType: String,
        extension: String,
        audioBytes: ByteArray
    ): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val resolver = context.contentResolver
            val shortId = UUID.randomUUID().toString().take(8)
            val safeStem = title
                .lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(28)
                .ifBlank { "beam_tone" }
            val fileName = "${safeStem}_$shortId.$extension"

            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.TITLE, title)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_NOTIFICATIONS}/BEAM")
                put(MediaStore.Audio.Media.IS_NOTIFICATION, 1)
                put(MediaStore.Audio.Media.IS_RINGTONE, 0)
                put(MediaStore.Audio.Media.IS_ALARM, 0)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }

            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val inserted = resolver.insert(collection, values) ?: return null
            val wroteOk = runCatching {
                resolver.openOutputStream(inserted)?.use { out ->
                    out.write(audioBytes)
                    out.flush()
                } ?: throw IllegalStateException("MediaStore stream null")
                val finalizeValues = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                resolver.update(inserted, finalizeValues, null, null)
                resolver.openAssetFileDescriptor(inserted, "r")?.use { fd ->
                    fd.length != 0L
                } ?: false
            }.getOrDefault(false)

            if (!wroteOk) {
                runCatching { resolver.delete(inserted, null, null) }
                null
            } else {
                inserted
            }
        }.getOrNull()
    }

    private fun readBoundedBytes(
        resolver: android.content.ContentResolver,
        uri: Uri
    ): ByteArray? {
        return resolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > MAX_TONE_BYTES) {
                    throw IllegalArgumentException("Audio file is too large (max 15 MB for notification tones).")
                }
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "file") {
            return uri.path?.let { File(it).name }
        }
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private fun resolveAudioMimeType(context: Context, uri: Uri, displayName: String): String {
        val fromResolver = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (!fromResolver.isNullOrBlank() && fromResolver.startsWith("audio/")) {
            return fromResolver
        }
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "mp3" -> "audio/mpeg"
            "ogg", "oga" -> "audio/ogg"
            "wav" -> "audio/wav"
            "m4a", "mp4", "aac" -> "audio/mp4"
            "flac" -> "audio/flac"
            "opus" -> "audio/opus"
            "amr" -> "audio/amr"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?.takeIf { it.startsWith("audio/") }
                ?: "audio/mpeg"
        }
    }

    private fun resolveAudioExtension(mimeType: String, displayName: String): String {
        val nameExt = displayName.substringAfterLast('.', "").lowercase(Locale.US)
            .takeIf { it in setOf("mp3", "ogg", "oga", "wav", "m4a", "aac", "flac", "opus", "amr") }
        if (nameExt != null) return nameExt
        return when (mimeType.lowercase(Locale.US)) {
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/ogg", "application/ogg" -> "ogg"
            "audio/wav", "audio/x-wav", "audio/vnd.wave" -> "wav"
            "audio/mp4", "audio/m4a", "audio/aac" -> "m4a"
            "audio/flac", "audio/x-flac" -> "flac"
            "audio/opus" -> "opus"
            "audio/amr" -> "amr"
            else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "mp3"
        }
    }

    internal fun cleanToneTitle(rawName: String): String {
        val decoded = Uri.decode(rawName).substringAfterLast('/')
        val noExt = decoded.substringBeforeLast('.', decoded)
        val cleaned = noExt
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.ifBlank { "Custom Storage Tone" }
    }
}
