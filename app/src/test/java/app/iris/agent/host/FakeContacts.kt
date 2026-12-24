package app.iris.agent.host

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone

/** The phone's address book: name, number and kind of number. Invented people. */
internal class FakeContacts(private vararg val people: Triple<String, String, Int>) : ReadOnlyProvider() {
    override fun query(uri: Uri, columns: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor =
        MatrixCursor(columns).apply {
            people.forEach { (name, number, type) ->
                addRow(columnNames.map { column ->
                    when (column) {
                        Phone.CONTACT_ID -> people.indexOfFirst { it.first == name }.toLong()
                        Phone.DISPLAY_NAME -> name
                        Phone.NUMBER -> number
                        Phone.TYPE -> type
                        else -> null
                    }
                }.toTypedArray<Any?>())
            }
        }
}

internal abstract class ReadOnlyProvider : ContentProvider() {
    override fun onCreate() = true
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
    override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
}
