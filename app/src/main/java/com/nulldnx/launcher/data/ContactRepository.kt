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

    @Volatile
    private var cachedContacts: List<ContactInfo>? = null

    fun hasPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun invalidateCache() {
        cachedContacts = null
    }

    private fun loadAllContacts(): List<ContactInfo> {
        if (!hasPermission()) return emptyList()
        val results = mutableListOf<ContactInfo>()
        val seenKeys = mutableSetOf<String>()

        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val sortOrder = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"

        try {
            val cursor = context.contentResolver.query(
                uri,
                projection,
                null,
                null,
                sortOrder
            )

            cursor?.use {
                val idIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                while (it.moveToNext()) {
                    val id = if (idIdx >= 0) it.getLong(idIdx) else 0L
                    val name = if (nameIdx >= 0) it.getString(nameIdx) ?: "" else ""
                    val number = if (numIdx >= 0) it.getString(numIdx) ?: "" else ""

                    if (name.isNotBlank() && number.isNotBlank()) {
                        val digits = number.filter { ch -> ch.isDigit() }
                        val coreDigits = if (digits.length >= 8) digits.takeLast(8) else digits
                        val normName = name.trim().lowercase(Locale.ROOT)
                        val key = "$normName|$coreDigits"

                        if (seenKeys.add(key)) {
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

    fun searchContacts(query: String, limit: Int = 8): List<ContactInfo> {
        if (!hasPermission()) return emptyList()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        if (cachedContacts == null) {
            cachedContacts = loadAllContacts()
        }

        val all = cachedContacts ?: emptyList()
        val lowerQuery = trimmed.lowercase(Locale.ROOT)
        val queryDigits = trimmed.filter { it.isDigit() }

        val matches = mutableListOf<ContactInfo>()
        for (contact in all) {
            val nameMatch = contact.name.lowercase(Locale.ROOT).contains(lowerQuery)
            val phoneMatch = queryDigits.isNotEmpty() && contact.phoneNumber.filter { it.isDigit() }.contains(queryDigits)
            if (nameMatch || phoneMatch) {
                matches.add(contact)
                if (matches.size >= limit) break
            }
        }
        return matches
    }
}
