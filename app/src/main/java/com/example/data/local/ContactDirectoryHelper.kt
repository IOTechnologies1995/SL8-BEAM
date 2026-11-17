package com.example.data.local

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

object ContactDirectoryHelper {

    fun normalizePhoneKey(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.contains("@") || trimmed.any { it.isLetter() }) {
            return trimmed.lowercase()
        }
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return trimmed.lowercase()
        return if (digits.length >= 7) digits.takeLast(10) else digits
    }

    fun isMeaningfulContactName(candidate: String, address: String): Boolean {
        val clean = candidate.trim()
        if (clean.isEmpty()) return false
        if (clean.equals("Unknown", ignoreCase = true) || clean.equals("MMS Carrier", ignoreCase = true)) {
            return false
        }
        val candKey = normalizePhoneKey(clean)
        val addrKey = normalizePhoneKey(address)
        if (candKey.isNotEmpty() && candKey == addrKey) {
            // If candidate has no letters (just phone digits/formatting), treat it as raw number, not a contact name.
            if (clean.none { it.isLetter() }) return false
        }
        return true
    }

    fun lookupSystemContactName(context: Context, address: String): String? {
        val trimmed = address.trim()
        if (trimmed.isBlank()) return null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        return runCatching {
            val lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(trimmed)
            )
            context.contentResolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.trim()?.takeIf { it.isNotBlank() } else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    suspend fun rememberContactLink(
        contactLinkDao: ContactLinkDao,
        address: String,
        displayName: String
    ) {
        val key = normalizePhoneKey(address)
        if (key.isBlank() || !isMeaningfulContactName(displayName, address)) return
        contactLinkDao.upsertLink(
            ContactLinkEntity(
                phoneKey = key,
                displayName = displayName.trim(),
                rawPhone = address.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun resolveAndCacheContactName(
        context: Context,
        contactLinkDao: ContactLinkDao,
        address: String,
        preferredName: String? = null
    ): String {
        val cleanAddress = address.trim()
        if (cleanAddress.isBlank()) return preferredName?.trim().orEmpty()
        val key = normalizePhoneKey(cleanAddress)

        if (!preferredName.isNullOrBlank() && isMeaningfulContactName(preferredName, cleanAddress)) {
            rememberContactLink(contactLinkDao, cleanAddress, preferredName)
            return preferredName.trim()
        }

        val systemName = lookupSystemContactName(context, cleanAddress)
        if (!systemName.isNullOrBlank() && isMeaningfulContactName(systemName, cleanAddress)) {
            rememberContactLink(contactLinkDao, cleanAddress, systemName)
            return systemName
        }

        if (key.isNotBlank()) {
            val cached = contactLinkDao.getByKey(key)?.displayName
            if (!cached.isNullOrBlank() && isMeaningfulContactName(cached, cleanAddress)) {
                return cached
            }
        }

        return cleanAddress
    }
}
