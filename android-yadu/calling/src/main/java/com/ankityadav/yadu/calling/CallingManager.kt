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
    val phoneNumber: String
)

/**
 * Complete Android Contacts & Voice Calling Manager.
 * Respects READ_CONTACTS & CALL_PHONE runtime permissions, checks SIM state,
 * disambiguates duplicate names, and opens Dialer safely if direct call permission is absent.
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

    fun searchContacts(query: String): List<ContactMatch> {
        if (!hasContactsPermission() || query.isBlank()) return emptyList()
        val results = mutableListOf<ContactMatch>()
        val cleanQuery = query.trim()

        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$cleanQuery%"),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
        )

        cursor?.use {
            val idIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            if (nameIdx < 0 || numIdx < 0) return emptyList()
            val seen = mutableSetOf<String>()
            while (it.moveToNext() && results.size < 10) {
                val name = it.getString(nameIdx) ?: continue
                val number = it.getString(numIdx)?.replace("\\s+".toRegex(), "") ?: continue
                val contactId = if (idIdx >= 0) it.getString(idIdx) ?: "" else ""
                val key = "$name|$number"
                if (seen.add(key)) {
                    results.add(ContactMatch(contactId, name, number))
                }
            }
        }
        return results
    }

    fun placeCallOrOpenDialer(phoneNumber: String): Boolean {
        val uri = Uri.parse("tel:${Uri.encode(phoneNumber)}")
        return try {
            if (hasCallPhonePermission() && isSimReady()) {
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
