package me.dmitritrofimov.reminder.ipc

import me.dmitritrofimov.reminder.ReminderAppGraph
import me.dmitritrofimov.reminder.shared.ipc.BaseReminderContentProvider
import me.dmitritrofimov.reminder.shared.ipc.ReminderIpcDispatcher

class PhoneReminderContentProvider : BaseReminderContentProvider() {
    override fun provideDispatcher(): ReminderIpcDispatcher {
        val ctx = requireNotNull(context) { "Provider context is null" }
        return ReminderAppGraph.get(ctx).ipcDispatcher
    }
}
