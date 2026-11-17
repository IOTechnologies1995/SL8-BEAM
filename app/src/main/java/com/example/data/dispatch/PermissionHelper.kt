package com.example.data.dispatch

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import androidx.core.content.ContextCompat

data class BeamPermissionStatus(
    val notificationsGranted: Boolean,
    val sendSmsGranted: Boolean,
    val readSmsGranted: Boolean,
    val receiveSmsGranted: Boolean,
    val receiveMmsGranted: Boolean,
    val readPhoneStateGranted: Boolean,
    val readContactsGranted: Boolean = false,
    val isDefaultSmsApp: Boolean
) {
    val allCoreSmsGranted: Boolean
        get() = sendSmsGranted && readSmsGranted && receiveSmsGranted && receiveMmsGranted
}

object PermissionHelper {

    val requiredSmsPermissions: Array<String>
        get() = buildList {
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.READ_SMS)
            add(Manifest.permission.RECEIVE_SMS)
            add(Manifest.permission.RECEIVE_MMS)
            add(Manifest.permission.RECEIVE_WAP_PUSH)
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.READ_CONTACTS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()

    fun isDefaultSmsApp(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            roleManager?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            runCatching {
                Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
            }.getOrDefault(false)
        }
    }

    fun buildSetDefaultSmsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS)
            } else {
                Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                    putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
                }
            }
        } else {
            Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
            }
        }
    }

    fun inspectStatus(context: Context): BeamPermissionStatus {
        fun has(perm: String): Boolean =
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            has(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

        return BeamPermissionStatus(
            notificationsGranted = notifications,
            sendSmsGranted = has(Manifest.permission.SEND_SMS),
            readSmsGranted = has(Manifest.permission.READ_SMS),
            receiveSmsGranted = has(Manifest.permission.RECEIVE_SMS),
            receiveMmsGranted = has(Manifest.permission.RECEIVE_MMS),
            readPhoneStateGranted = has(Manifest.permission.READ_PHONE_STATE),
            readContactsGranted = has(Manifest.permission.READ_CONTACTS),
            isDefaultSmsApp = isDefaultSmsApp(context)
        )
    }
}
