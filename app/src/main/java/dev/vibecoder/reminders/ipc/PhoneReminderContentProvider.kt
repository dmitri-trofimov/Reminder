package dev.vibecoder.reminders.ipc

import dev.vibecoder.reminders.ReminderAppGraph
import dev.vibecoder.reminders.shared.ipc.BaseReminderContentProvider
import dev.vibecoder.reminders.shared.ipc.ReminderIpcDispatcher

class PhoneReminderContentProvider : BaseReminderContentProvider() {
    override fun provideDispatcher(): ReminderIpcDispatcher {
        val ctx = requireNotNull(context) { "Provider context is null" }
        return ReminderAppGraph.get(ctx).ipcDispatcher
    }
}
