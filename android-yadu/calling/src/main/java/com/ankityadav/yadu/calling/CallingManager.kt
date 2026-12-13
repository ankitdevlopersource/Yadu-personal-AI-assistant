package com.ankityadav.yadu.calling

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

data class ContactMatch(
    val id: String,
    val displayName: String,
    val phoneNumber: String,
    val nickname: String = "",
    val fromTrustedList: Boolean = false
)

/**
 * Complete Android Contacts & Voice Calling Manager.
 * Merges user-curated Trusted Contacts with device address book contacts,
 * handles Android Contact Picker results, enforces runtime permissions,
 * detects duplicates for voice clarification, and falls back safely to Dialer.
 */
class CallingManager(private val context: Context) {

    fun hasContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun hasCallPhonePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED

    fun isSimReady(): Boolean {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            ?: return false
        return tm.simState == TelephonyManager.SIM_STATE_READY
    }

    fun parsePickedContact(contactUri: Uri): ContactMatch? {
        if (!hasContactsPermission()) return null
        var contactId: String? = null
        var displayName: String? = null

        context.contentResolver.query(
            contactUri,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                if (idIdx >= 0) contactId = cursor.getString(idIdx)
                if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
            }
        }
        val cid = contactId ?: return null
        var phone: String? = null
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
            arrayOf(cid),
            null
        )?.use { phoneCursor ->
            if (phoneCursor.moveToFirst()) {
                val pIdx = phoneCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (pIdx >= 0) phone = phoneCursor.getString(pIdx)?.replace("\\s+".toRegex(), "")
            }
        }
        val num = phone?.takeIf { it.isNotBlank() } ?: return null
        return ContactMatch(
            id = "picked-$cid",
            displayName = displayName?.takeIf { it.isNotBlank() } ?: num,
            phoneNumber = num,
            fromTrustedList = true
        )
    }

    fun searchContacts(query: String, trustedList: List<ContactMatch> = emptyList()): List<ContactMatch> {
        if (query.isBlank()) return emptyList()
        val cleanQuery = query.trim().lowercase()
        val combined = mutableListOf<ContactMatch>()
        val seen = mutableSetOf<String>()

        // 1. Search enabled Trusted Contacts (name, nickname, or phone)
        for (tc in trustedList) {
            val matches = tc.displayName.lowercase().contains(cleanQuery) ||
                (tc.nickname.isNotBlank() && tc.nickname.lowercase().contains(cleanQuery)) ||
                tc.phoneNumber.contains(cleanQuery)
            if (matches) {
                val key = "${tc.displayName.lowercase()}|${tc.phoneNumber}"
                if (seen.add(key)) combined.add(tc)
            }
        }

        // 2. Search Android ContactsContract if permitted
        if (hasContactsPermission()) {
            val cursor = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%${query.trim()}%"),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )

            cursor?.use {
                val idIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (nameIdx >= 0 && numIdx >= 0) {
                    while (it.moveToNext() && combined.size < 10) {
                        val name = it.getString(nameIdx) ?: continue
                        val number = it.getString(numIdx)?.replace("\\s+".toRegex(), "") ?: continue
                        val contactId = if (idIdx >= 0) it.getString(idIdx) ?: "" else ""
                        val key = "${name.lowercase()}|$number"
                        if (seen.add(key)) {
                            combined.add(ContactMatch(contactId, name, number))
                        }
                    }
                }
            }
        }

        return combined
    }

    fun placeCallOrOpenDialer(phoneNumber: String): Boolean {
        val uri = Uri.parse("tel:${Uri.encode(phoneNumber)}")
        return try {
            val callPermitted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CALL_PHONE
            ) == PackageManager.PERMISSION_GRANTED
            if (callPermitted && isSimReady()) {
                val intent = Intent(Intent.ACTION_CALL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            } else {
                val intent = Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                false
            }
        } catch (_: Exception) {
            false
        }
    }
}
