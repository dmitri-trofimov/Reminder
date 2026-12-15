package dev.vibecoder.reminders.wear.ipc

import dev.vibecoder.reminders.shared.ipc.BaseReminderContentProvider
import dev.vibecoder.reminders.shared.ipc.ReminderIpcDispatcher
import dev.vibecoder.reminders.wear.WearAppGraph

class WearReminderContentProvider : BaseReminderContentProvider() {
    override fun provideDispatcher(): ReminderIpcDispatcher {
        val ctx = requireNotNull(context) { "Provider context is null" }
        return WearAppGraph.get(ctx).ipcDispatcher
    }
}
