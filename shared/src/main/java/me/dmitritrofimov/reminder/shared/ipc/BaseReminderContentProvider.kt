package me.dmitritrofimov.reminder.shared.ipc

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * Shared ContentProvider base for Phone and Wear OS.
 * Callers use [android.content.ContentResolver.call] with [ReminderIpcContract] method names
 * and JSON payload in `arg` (or `extras.getString("payload")`).
 */
abstract class BaseReminderContentProvider : ContentProvider() {

    protected abstract fun provideDispatcher(): ReminderIpcDispatcher

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val payload = arg ?: extras?.getString("payload")
        val result = runBlocking(Dispatchers.IO) {
            provideDispatcher().dispatch(method = method, argJson = payload)
        }
        return Bundle().apply {
            putInt(ReminderIpcContract.KEY_PROTOCOL_VERSION, ReminderIpcContract.PROTOCOL_VERSION)
            putBoolean(ReminderIpcContract.KEY_OK, result.ok)
            if (result.dataJson != null) {
                putString(ReminderIpcContract.KEY_DATA_JSON, result.dataJson)
            }
            if (result.errorCode != null) {
                putString(ReminderIpcContract.KEY_ERROR_CODE, result.errorCode)
            }
            if (result.errorMessage != null) {
                putString(ReminderIpcContract.KEY_ERROR_MESSAGE, result.errorMessage)
            }
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}
