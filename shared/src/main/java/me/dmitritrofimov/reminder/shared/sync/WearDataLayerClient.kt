package me.dmitritrofimov.reminder.shared.sync

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.Json
import me.dmitritrofimov.reminder.shared.model.Reminder

class WearDataLayerClient(
    private val context: Context,
    private val json: Json = DefaultJson,
) {
    private val dataClient by lazy { Wearable.getDataClient(context) }
    private val messageClient by lazy { Wearable.getMessageClient(context) }
    private val nodeClient by lazy { Wearable.getNodeClient(context) }

    suspend fun pushSnapshot(reminders: List<Reminder>, nowMillis: Long = System.currentTimeMillis()) {
        runCatching {
            val payload = json.encodeToString(
                ReminderSnapshotPayload.serializer(),
                ReminderSnapshotPayload(
                    version = 1,
                    sentAtEpochMillis = nowMillis,
                    reminders = reminders,
                ),
            )
            val request = PutDataMapRequest.create(WearSyncProtocol.PATH_SNAPSHOT).apply {
                dataMap.putString(WearSyncProtocol.KEY_SNAPSHOT_JSON, payload)
                dataMap.putLong(WearSyncProtocol.KEY_SENT_AT_MILLIS, nowMillis)
            }.asPutDataRequest().setUrgent()
            dataClient.putDataItem(request).await()
        }.onFailure { err ->
            Log.w(TAG, "Failed to push reminder snapshot to Wear Data Layer", err)
        }
    }

    suspend fun fetchSnapshots(): List<List<Reminder>> {
        return runCatching {
            val uri = Uri.Builder()
                .scheme("wear")
                .path(WearSyncProtocol.PATH_SNAPSHOT)
                .build()
            val buffer = dataClient.getDataItems(uri).await()
            val result = mutableListOf<List<Reminder>>()
            try {
                for (item in buffer) {
                    val dataMap = DataMapItem.fromDataItem(item).dataMap
                    val raw = dataMap.getString(WearSyncProtocol.KEY_SNAPSHOT_JSON) ?: continue
                    val decoded = runCatching {
                        json.decodeFromString(ReminderSnapshotPayload.serializer(), raw)
                    }.getOrNull()
                    if (decoded != null) {
                        result += decoded.reminders
                    }
                }
            } finally {
                buffer.release()
            }
            result
        }.getOrElse { err ->
            Log.w(TAG, "Failed to fetch snapshots from Wear Data Layer", err)
            emptyList()
        }
    }

    suspend fun sendRingEvent(event: RingEventPayload) {
        runCatching {
            val nodes = nodeClient.connectedNodes.await()
            if (nodes.isEmpty()) return
            val bytes = json.encodeToString(RingEventPayload.serializer(), event).toByteArray(Charsets.UTF_8)
            for (node in nodes) {
                runCatching {
                    messageClient.sendMessage(node.id, WearSyncProtocol.PATH_RING_EVENT, bytes).await()
                }.onFailure { err ->
                    Log.w(TAG, "Failed to send ring event to node ${node.id}", err)
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to list connected Wear nodes", err)
        }
    }

    suspend fun getConnectedNodeNames(): List<String> {
        return runCatching {
            nodeClient.connectedNodes.await().map { it.displayName }
        }.getOrElse { emptyList() }
    }

    fun decodeRingEvent(bytes: ByteArray): RingEventPayload? {
        return runCatching {
            json.decodeFromString(RingEventPayload.serializer(), bytes.toString(Charsets.UTF_8))
        }.getOrNull()
    }

    fun decodeSnapshotJson(raw: String): List<Reminder>? {
        return runCatching {
            json.decodeFromString(ReminderSnapshotPayload.serializer(), raw).reminders
        }.getOrNull()
    }

    companion object {
        private const val TAG = "WearDataLayerClient"
        val DefaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
