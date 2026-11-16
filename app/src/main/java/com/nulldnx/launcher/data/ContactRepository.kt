package com.nulldnx.launcher.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.nulldnx.launcher.model.ContactInfo
import com.nulldnx.launcher.util.ClickToChatHelper
import java.util.Locale

class ContactRepository(private val context: Context) {

    fun hasPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun searchContacts(query: String, limit: Int = 8): List<ContactInfo> {
        if (!hasPermission()) return emptyList()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        val results = mutableListOf<ContactInfo>()
        val seenKeys = mutableSetOf<String>()

        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} LIKE ? OR ${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?"
        val selectionArgs = arrayOf("%$trimmed%", "%$trimmed%")
        val sortOrder = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"

        try {
            val cursor = context.contentResolver.query(
                uri,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )

            cursor?.use {
                val idIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                while (it.moveToNext() && results.size < limit) {
                    val id = if (idIdx >= 0) it.getLong(idIdx) else 0L
                    val name = if (nameIdx >= 0) it.getString(nameIdx) ?: "" else ""
                    val number = if (numIdx >= 0) it.getString(numIdx) ?: "" else ""

                    if (name.isNotBlank() && number.isNotBlank()) {
                        // Extract only digits to normalize regardless of spaces, dashes, (+58, 0414, 414, etc.)
                        val digits = number.filter { ch -> ch.isDigit() }
                        // The core subscriber number is typically the last 8 digits
                        val coreDigits = if (digits.length >= 8) digits.takeLast(8) else digits
                        val normName = name.trim().lowercase(Locale.ROOT)

                        // Deduplication key: Normalized Name + Core phone digits
                        val key = "$normName|$coreDigits"

                        if (seenKeys.add(key)) {
                            // Format number consistently and beautifully using ClickToChatHelper
                            val parsed = ClickToChatHelper.parsePhoneNumber(number)
                            results.add(
                                ContactInfo(
                                    id = id,
                                    name = name.trim(),
                                    phoneNumber = parsed.formattedDisplay
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Silently handle any Cursor exceptions
        }

        return results
    }
}
