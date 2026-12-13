package me.dmitritrofimov.reminder.wear.ipc

import me.dmitritrofimov.reminder.shared.ipc.BaseReminderContentProvider
import me.dmitritrofimov.reminder.shared.ipc.ReminderIpcDispatcher
import me.dmitritrofimov.reminder.wear.WearAppGraph

class WearReminderContentProvider : BaseReminderContentProvider() {
    override fun provideDispatcher(): ReminderIpcDispatcher {
        val ctx = requireNotNull(context) { "Provider context is null" }
        return WearAppGraph.get(ctx).ipcDispatcher
    }
}
