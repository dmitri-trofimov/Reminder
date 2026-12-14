package me.dmitritrofimov.reminder.sync

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.launch
import me.dmitritrofimov.reminder.ReminderAppGraph
import me.dmitritrofimov.reminder.shared.sync.WearSyncProtocol

class PhoneWearListenerService : WearableListenerService() {

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val graph = ReminderAppGraph.get(applicationContext)
        val decodedLists = mutableListOf<List<me.dmitritrofimov.reminder.shared.model.Reminder>>()
        val decodedRingEvents = mutableListOf<me.dmitritrofimov.reminder.shared.sync.RingEventPayload>()
        try {
            for (event in dataEvents) {
                if (event.type != DataEvent.TYPE_CHANGED) continue
                val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                when (event.dataItem.uri.path) {
                    WearSyncProtocol.PATH_SNAPSHOT -> {
                        val raw = dataMap.getString(WearSyncProtocol.KEY_SNAPSHOT_JSON) ?: continue
                        graph.wearClient.decodeSnapshotJson(raw)?.let { decodedLists += it }
                    }
                    WearSyncProtocol.PATH_RING_EVENT -> {
                        val raw = dataMap.getString(WearSyncProtocol.KEY_RING_EVENT_JSON) ?: continue
                        graph.wearClient.decodeRingEventJson(raw)?.let { decodedRingEvents += it }
                    }
                }
            }
        } finally {
            dataEvents.release()
        }
        if (decodedLists.isNotEmpty() || decodedRingEvents.isNotEmpty()) {
            graph.appScope.launch {
                for (snapshot in decodedLists) {
                    graph.coordinator.onRemoteSnapshotReceived(snapshot)
                }
                for (ringEvent in decodedRingEvents) {
                    graph.coordinator.onRemoteRingEvent(ringEvent)
                }
            }
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path != WearSyncProtocol.PATH_RING_EVENT) return
        val graph = ReminderAppGraph.get(applicationContext)
        val payload = graph.wearClient.decodeRingEvent(messageEvent.data) ?: return
        graph.appScope.launch {
            graph.coordinator.onRemoteRingEvent(payload)
        }
    }
}
