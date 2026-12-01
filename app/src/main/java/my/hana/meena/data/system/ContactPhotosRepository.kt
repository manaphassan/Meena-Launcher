package my.hana.meena.data.system

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ContactPhoto(
    val contactId: Long,
    val name: String,
    val photo: ImageBitmap,
    val lookupKey: String
)

/**
 * Reads contact photos for the People tile mosaic. Only contacts with a photo are
 * included. Requires READ_CONTACTS at runtime; without it the list stays empty.
 * Photos are loaded once and cached; call [refresh] to reload after a contact changes.
 */
object ContactPhotosRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _photos = MutableStateFlow<List<ContactPhoto>>(emptyList())
    val photos: StateFlow<List<ContactPhoto>> = _photos.asStateFlow()

    @Volatile
    private var loaded = false

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun load(context: Context) {
        if (loaded || !hasPermission(context)) return
        scope.launch {
            val list = readContactsWithPhotos(context)
            _photos.value = list.shuffled()
            loaded = true
        }
    }

    fun refresh(context: Context) {
        loaded = false
        load(context)
    }

    /** Shuffles the existing photos without re-reading from the provider. */
    fun shuffle() {
        val current = _photos.value
        if (current.size > 1) _photos.value = current.shuffled()
    }

    private fun readContactsWithPhotos(context: Context): List<ContactPhoto> {
        val result = mutableListOf<ContactPhoto>()
        val resolver = context.contentResolver
        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.Contacts.PHOTO_ID,
            ContactsContract.Contacts.LOOKUP_KEY
        )
        val selection = "${ContactsContract.Contacts.PHOTO_ID} IS NOT NULL"
        val cursor = resolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            projection,
            selection,
            null,
            "${ContactsContract.Contacts.STARRED} DESC, ${ContactsContract.Contacts.TIMES_CONTACTED} DESC"
        ) ?: return emptyList()

        cursor.use {
            val idCol = it.getColumnIndexOrThrow(ContactsContract.Contacts._ID)
            val nameCol = it.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
            val lookupCol = it.getColumnIndexOrThrow(ContactsContract.Contacts.LOOKUP_KEY)

            while (it.moveToNext() && result.size < 30) {
                val id = it.getLong(idCol)
                val name = it.getString(nameCol) ?: continue
                val lookupKey = it.getString(lookupCol) ?: ""
                val photoUri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)
                try {
                    val stream = ContactsContract.Contacts.openContactPhotoInputStream(
                        resolver, photoUri, true
                    ) ?: continue
                    val bitmap = android.graphics.BitmapFactory.decodeStream(stream)
                    stream.close()
                    if (bitmap != null) {
                        result += ContactPhoto(id, name, bitmap.asImageBitmap(), lookupKey)
                    }
                } catch (_: Exception) {
                    // Skip contacts whose photos can't be read
                }
            }
        }
        return result
    }

    /** Opens the contact's detail page in the system contacts app. */
    fun openContact(context: Context, photo: ContactPhoto) {
        try {
            val uri = ContactsContract.Contacts.getLookupUri(photo.contactId, photo.lookupKey)
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {}
    }
}
