package com.example.data.dispatch

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.OpenableColumns
import android.provider.Settings
import android.provider.Telephony
import android.telephony.CarrierConfigManager
import android.telephony.TelephonyManager
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import com.example.model.AttachmentItem
import com.example.model.CarrierRcsDiagnostics
import com.example.model.ChannelType
import com.example.model.RecipientInfo

object SystemDispatchHelper {

    private const val GOOGLE_MESSAGES_PKG = "com.google.android.apps.messaging"
    private const val DISCORD_PKG = "com.discord"
    private const val MESSENGER_PKG = "com.facebook.orca"

    fun inspectCarrierRcs(context: Context): CarrierRcsDiagnostics {
        val pm = context.packageManager
        val hasTelephony = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        val defaultSms = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
        val isDefault = PermissionHelper.isDefaultSmsApp(context)

        val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val carrierName = runCatching {
            telephonyManager?.networkOperatorName?.takeIf { it.isNotBlank() }
                ?: telephonyManager?.simOperatorName?.takeIf { it.isNotBlank() }
                ?: "No Active SIM"
        }.getOrDefault("Unavailable")

        val rcsSupported = runCatching {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                val cfgMgr = context.getSystemService(Context.CARRIER_CONFIG_SERVICE) as? CarrierConfigManager
                val bundle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    @Suppress("DEPRECATION")
                    cfgMgr?.config
                } else null
                @Suppress("DEPRECATION")
                bundle?.getBoolean(CarrierConfigManager.KEY_USE_RCS_PRESENCE_BOOL) == true || hasTelephony
            } else {
                hasTelephony
            }
        }.getOrDefault(hasTelephony)

        return CarrierRcsDiagnostics(
            hasTelephony = hasTelephony,
            isDefaultSmsApp = isDefault,
            defaultSmsPackage = defaultSms,
            carrierName = carrierName,
            rcsCarrierSupported = rcsSupported,
            isGoogleMessagesInstalled = isPackageInstalled(pm, GOOGLE_MESSAGES_PKG),
            isDiscordAppInstalled = isPackageInstalled(pm, DISCORD_PKG),
            isMessengerAppInstalled = isPackageInstalled(pm, MESSENGER_PKG)
        )
    }

    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean {
        return runCatching {
            pm.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }

    fun dispatchSystemMessaging(
        context: Context,
        channelType: ChannelType,
        recipients: List<RecipientInfo>,
        body: String,
        attachments: List<AttachmentItem>,
        preferGoogleMessages: Boolean
    ): Result<String> = runCatching {
        val addresses = recipients.map { it.address.trim() }.filter { it.isNotBlank() }
        val joinedAddresses = addresses.joinToString(",")
        val googleMessagesInstalled = isPackageInstalled(context.packageManager, GOOGLE_MESSAGES_PKG)

        if (attachments.isEmpty()) {
            val smsUri = Uri.parse("smsto:${Uri.encode(joinedAddresses, ",")}")
            val intent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
                putExtra("sms_body", body)
                putExtra(Intent.EXTRA_TEXT, body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (preferGoogleMessages && googleMessagesInstalled) {
                intent.`package` = GOOGLE_MESSAGES_PKG
                if (intent.resolveActivity(context.packageManager) == null) {
                    intent.`package` = null
                }
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                val targetLabel = if (intent.`package` == GOOGLE_MESSAGES_PKG) {
                    "Google Messages (${channelType.protocolTag})"
                } else {
                    "system carrier app"
                }
                "Dispatched ${channelType.protocolTag} to $targetLabel"
            } else {
                launchShareSheet(context, body, attachments, null)
                "Opened Android share sheet (${channelType.protocolTag} fallback)"
            }
        } else {
            val uris = ArrayList(attachments.map { Uri.parse(it.uriString) })
            val primaryMime = if (attachments.size == 1) {
                attachments.first().mimeType.ifBlank { "*/*" }
            } else {
                "*/*"
            }
            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = primaryMime
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = primaryMime
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                }
            }
            intent.apply {
                if (joinedAddresses.isNotBlank()) {
                    putExtra("address", joinedAddresses)
                }
                if (body.isNotBlank()) {
                    putExtra(Intent.EXTRA_TEXT, body)
                    putExtra("sms_body", body)
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            val preferredPkg = when {
                preferGoogleMessages && googleMessagesInstalled -> GOOGLE_MESSAGES_PKG
                else -> runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
                    ?.takeIf { it != context.packageName }
            }
            if (!preferredPkg.isNullOrBlank()) {
                intent.`package` = preferredPkg
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    val targetLabel = if (preferredPkg == GOOGLE_MESSAGES_PKG) {
                        "Google Messages"
                    } else {
                        "carrier MMS app"
                    }
                    return@runCatching "Handed ${attachments.size} attachment(s) to $targetLabel"
                } else {
                    intent.`package` = null
                }
            }
            val chooser = Intent.createChooser(intent, "Beam via ${channelType.displayName}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            "Handed ${attachments.size} attachment(s) to ${channelType.protocolTag} chooser"
        }
    }

    fun dispatchEmailIntentFallback(
        context: Context,
        recipients: List<RecipientInfo>,
        subject: String,
        body: String,
        attachments: List<AttachmentItem>
    ): Result<String> = runCatching {
        val addresses = recipients.map { it.address.trim() }.filter { it.contains("@") }.toTypedArray()
        val intent = if (attachments.isEmpty()) {
            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                if (addresses.isNotEmpty()) putExtra(Intent.EXTRA_EMAIL, addresses)
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            val uris = ArrayList(attachments.map { Uri.parse(it.uriString) })
            if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = attachments.first().mimeType.ifBlank { "*/*" }
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "*/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                }
            }.apply {
                if (addresses.isNotEmpty()) putExtra(Intent.EXTRA_EMAIL, addresses)
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val chooser = Intent.createChooser(intent, "Send Email via Beam").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        "Handed email draft to installed mail client"
    }

    fun dispatchMessengerShareOrDeepLink(
        context: Context,
        handleOrTarget: String,
        body: String,
        attachments: List<AttachmentItem>
    ): Result<String> = runCatching {
        val cleanHandle = handleOrTarget.trim().removePrefix("@")
        if (attachments.isEmpty() && cleanHandle.isNotBlank() && !cleanHandle.all { it.isDigit() }) {
            if (body.isNotBlank()) {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("BEAM Message", body))
            }
            val url = if (cleanHandle.startsWith("http")) cleanHandle else "https://m.me/$cleanHandle"
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
            if (body.isNotBlank()) {
                "Opened m.me/$cleanHandle (message copied to clipboard)"
            } else {
                "Opened m.me/$cleanHandle"
            }
        } else {
            val targetPkg = if (isPackageInstalled(context.packageManager, MESSENGER_PKG)) {
                MESSENGER_PKG
            } else {
                null
            }
            launchShareSheet(context, body, attachments, targetPkg)
            if (targetPkg != null) {
                "Handed transmission to Facebook Messenger"
            } else {
                "Opened system share sheet for Messenger"
            }
        }
    }

    fun openGoogleMessages(context: Context): Result<Unit> = runCatching {
        val launch = context.packageManager.getLaunchIntentForPackage(GOOGLE_MESSAGES_PKG)
            ?: throw IllegalStateException("Google Messages is not installed on this device.")
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
    }

    fun openDefaultAppsSettings(context: Context): Result<Unit> = runCatching {
        val defaultAppsIntent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (defaultAppsIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(defaultAppsIntent)
        } else {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }

    fun openAttachment(context: Context, item: AttachmentItem): Result<Unit> = runCatching {
        val uri = Uri.parse(item.uriString)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, item.displayName).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun launchShareSheet(
        context: Context,
        body: String,
        attachments: List<AttachmentItem>,
        preferredPackage: String?
    ) {
        val uris = ArrayList(attachments.map { Uri.parse(it.uriString) })
        val intent = when {
            uris.size > 1 -> Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            uris.size == 1 -> Intent(Intent.ACTION_SEND).apply {
                type = attachments.first().mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uris.first())
                if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            else -> Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, body)
            }
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!preferredPackage.isNullOrBlank()) {
                `package` = preferredPackage
                if (resolveActivity(context.packageManager) == null) {
                    `package` = null
                }
            }
        }
        val chooser = Intent.createChooser(intent, "Transmit via Beam").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun resolveAttachment(context: Context, uri: Uri): AttachmentItem {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        var displayName = "attachment"
        var sizeBytes = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
            }
        }
        val detectedMime = context.contentResolver.getType(uri)
            ?: MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(displayName.substringAfterLast('.', "").lowercase())
            ?: "application/octet-stream"

        return AttachmentItem(
            uriString = uri.toString(),
            displayName = displayName,
            mimeType = detectedMime,
            sizeBytes = sizeBytes
        )
    }

    fun resolveContactFromUri(context: Context, contactUri: Uri): RecipientInfo? {
        return runCatching {
            context.contentResolver.query(
                contactUri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    val num = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                    if (num.isNotBlank()) {
                        RecipientInfo(name = name.ifBlank { num }, address = num.trim())
                    } else null
                } else null
            }
        }.getOrNull()
    }
}
