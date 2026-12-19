package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.theme.PocketTheme

/**
 * Normalizes a phone number picked from the Android address book by stripping
 * whitespace, dashes, parentheses, and other formatting symbols while preserving
 * an optional leading '+'.
 */
fun cleanPickedPhoneNumber(raw: String): String {
    val trimmed = raw.trim()
    val hasLeadingPlus = trimmed.startsWith("+")
    val digitsOnly = trimmed.filter { it.isDigit() }
    return if (hasLeadingPlus && digitsOnly.isNotEmpty()) "+$digitsOnly" else digitsOnly
}

private fun queryContactFromPhoneUri(context: Context, uri: Uri): Pair<String, String>? {
    return try {
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                val rawPhone = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                name to cleanPickedPhoneNumber(rawPhone)
            } else {
                null
            }
        }
    } catch (_: Exception) {
        null
    }
}

private fun queryContactFromContactUri(context: Context, contactUri: Uri): Pair<String, String>? {
    return try {
        val idProj = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.DISPLAY_NAME,
            ContactsContract.Contacts.HAS_PHONE_NUMBER
        )
        context.contentResolver.query(contactUri, idProj, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return null
            val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
            val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
            val hasPhoneIdx = cursor.getColumnIndex(ContactsContract.Contacts.HAS_PHONE_NUMBER)
            val contactId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
            val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
            val hasPhone = if (hasPhoneIdx >= 0) cursor.getInt(hasPhoneIdx) > 0 else false
            if (!hasPhone || contactId.isBlank()) return displayName to ""

            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                arrayOf(contactId),
                null
            )?.use { phoneCursor ->
                val num = if (phoneCursor.moveToFirst()) {
                    val pIdx = phoneCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    if (pIdx >= 0) phoneCursor.getString(pIdx).orEmpty() else ""
                } else ""
                displayName to cleanPickedPhoneNumber(num)
            } ?: (displayName to "")
        }
    } catch (_: Exception) {
        null
    }
}

/**
 * Reusable Android phonebook contact picker launcher with runtime READ_CONTACTS handling.
 * Returns a lambda that opens the native phone contact picker and delivers (name, cleanedPhone).
 */
@Composable
fun rememberContactPickerLauncher(
    onContactPicked: (name: String, phone: String) -> Unit
): () -> Unit {
    val context = LocalContext.current

    val phonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data ?: return@rememberLauncherForActivityResult
            val picked = queryContactFromPhoneUri(context, uri)
                ?: queryContactFromContactUri(context, uri)
            if (picked != null) {
                val (name, phone) = picked
                if (phone.isNotBlank() || name.isNotBlank()) {
                    onContactPicked(name, phone)
                } else {
                    Toast.makeText(context, "Selected contact has no phone number", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(context, "Could not read selected contact", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val legacyPickContactLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { uri ->
        if (uri != null) {
            val picked = queryContactFromContactUri(context, uri)
                ?: queryContactFromPhoneUri(context, uri)
            if (picked != null) {
                onContactPicked(picked.first, picked.second)
            }
        }
    }

    fun launchPicker() {
        try {
            val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
            phonePickerLauncher.launch(intent)
        } catch (_: Exception) {
            try {
                legacyPickContactLauncher.launch(null)
            } catch (_: Exception) {
                Toast.makeText(context, "No contacts app available", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchPicker()
        } else {
            // Still try opening the system phone picker gracefully, or notify user
            try {
                val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
                phonePickerLauncher.launch(intent)
            } catch (_: Exception) {
                Toast.makeText(context, "Contacts permission denied", Toast.LENGTH_SHORT).show()
            }
        }
    }

    return {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            launchPicker()
        } else {
            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }
}

/**
 * Compact trailing icon button (preserving 48dp minimum interactive touch target)
 * for launching the native Android contact picker inside phone input fields.
 */
@Composable
fun ContactPickerIconButton(
    onClick: () -> Unit,
    testTag: String = "pick_contact_button",
    contentDescription: String = "Pick from phone contacts"
) {
    val c = PocketTheme.colors
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Icon(
            imageVector = Icons.Rounded.Contacts,
            contentDescription = contentDescription,
            tint = if (c.isDark) androidx.compose.ui.graphics.Color(0xFF52E0A1) else c.brand600,
            modifier = Modifier.size(20.dp)
        )
    }
}
