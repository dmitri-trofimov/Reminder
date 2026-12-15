package me.dmitritrofimov.reminder.shared.sync

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageClient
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

    @Volatile
    private var liveListenersRegistered = false

    fun registerLiveListeners(
        onSnapshot: (List<Reminder>) -> Unit,
        onRingEvent: (RingEventPayload) -> Unit,
    ) {
        synchronized(this) {
            if (liveListenersRegistered) return
            liveListenersRegistered = true
        }
        runCatching {
            val msgListener = MessageClient.OnMessageReceivedListener { messageEvent ->
                if (messageEvent.path != WearSyncProtocol.PATH_RING_EVENT) return@OnMessageReceivedListener
                val payload = decodeRingEvent(messageEvent.data) ?: return@OnMessageReceivedListener
                Log.i(TAG, "Live MessageClient received ${payload.type} instance=${payload.instanceId}")
                onRingEvent(payload)
            }
            val dataListener = DataClient.OnDataChangedListener { dataEvents ->
                val snapshots = mutableListOf<List<Reminder>>()
                val ringEvents = mutableListOf<RingEventPayload>()
                try {
                    for (event in dataEvents) {
                        if (event.type != DataEvent.TYPE_CHANGED) continue
                        val path = event.dataItem.uri.path
                        val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                        when (path) {
                            WearSyncProtocol.PATH_SNAPSHOT -> {
                                val raw = dataMap.getString(WearSyncProtocol.KEY_SNAPSHOT_JSON) ?: continue
                                decodeSnapshotJson(raw)?.let { snapshots += it }
                            }
                            WearSyncProtocol.PATH_RING_EVENT -> {
                                val raw = dataMap.getString(WearSyncProtocol.KEY_RING_EVENT_JSON) ?: continue
                                decodeRingEventJson(raw)?.let { ringEvents += it }
                            }
                        }
                    }
                } finally {
                    dataEvents.release()
                }
                snapshots.forEach(onSnapshot)
                ringEvents.forEach { payload ->
                    Log.i(TAG, "Live DataClient received ${payload.type} instance=${payload.instanceId}")
                    onRingEvent(payload)
                }
            }
            messageClient.addListener(msgListener)
            dataClient.addListener(dataListener)
            Log.i(TAG, "Registered live Wear DataLayer listeners")
        }.onFailure { err ->
            Log.w(TAG, "Failed to register live Wear DataLayer listeners", err)
        }
    }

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
        val rawJson = json.encodeToString(RingEventPayload.serializer(), event)
        val bytes = rawJson.toByteArray(Charsets.UTF_8)

        // 1. Low-latency direct MessageClient delivery to all connected nodes
        runCatching {
            val nodes = nodeClient.connectedNodes.await()
            Log.i(TAG, "Sending ${event.type} instance=${event.instanceId} to ${nodes.size} node(s)")
            for (node in nodes) {
                runCatching {
                    messageClient.sendMessage(node.id, WearSyncProtocol.PATH_RING_EVENT, bytes).await()
                }.onFailure { err ->
                    Log.w(TAG, "Failed to send ${event.type} message to node ${node.id}", err)
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to list connected Wear nodes for ${event.type}", err)
        }

        // 2. Guaranteed urgent DataItem mirror for DISMISS/SNOOZE so peer silencing never gets lost
        if (event.type == RingEventType.DISMISS || event.type == RingEventType.SNOOZE) {
            runCatching {
                val request = PutDataMapRequest.create(WearSyncProtocol.PATH_RING_EVENT).apply {
                    dataMap.putString(WearSyncProtocol.KEY_RING_EVENT_JSON, rawJson)
                    dataMap.putLong(WearSyncProtocol.KEY_SENT_AT_MILLIS, event.sentAtEpochMillis)
                }.asPutDataRequest().setUrgent()
                dataClient.putDataItem(request).await()
                Log.i(TAG, "Pushed urgent DataItem for ${event.type} instance=${event.instanceId}")
            }.onFailure { err ->
                Log.w(TAG, "Failed to push urgent DataItem for ${event.type}", err)
            }
        }
    }

    suspend fun getConnectedNodeNames(): List<String> {
        return runCatching {
            nodeClient.connectedNodes.await().map { it.displayName }
        }.getOrElse { emptyList() }
    }

    /**
     * Returns true when a paired peer (e.g. phone) is actively reachable over nearby Bluetooth,
     * distinguishing direct local connectivity from distant cloud-only links.
     */
    suspend fun hasNearbyConnectedPeer(): Boolean {
        return runCatching {
            nodeClient.connectedNodes.await().any { it.isNearby }
        }.getOrDefault(false)
    }

    fun decodeRingEvent(bytes: ByteArray): RingEventPayload? {
        return decodeRingEventJson(bytes.toString(Charsets.UTF_8))
    }

    fun decodeRingEventJson(raw: String): RingEventPayload? {
        return runCatching {
            json.decodeFromString(RingEventPayload.serializer(), raw)
        }.getOrNull()
    }

    fun decodeSnapshotJson(raw: String): List<Reminder>? {
        return runCatching {
            json.decodeFromString(ReminderSnapshotPayload.serializer(), raw).reminders
        }.getOrNull()
    }

    companion object {
        private const val TAG = "ReminderSync"
        val DefaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
