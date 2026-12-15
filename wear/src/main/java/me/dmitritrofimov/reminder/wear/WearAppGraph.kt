package me.dmitritrofimov.reminder.wear

import android.app.Application
import android.content.Context
import android.content.Intent
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import me.dmitritrofimov.reminder.shared.alarm.AlarmTriggerIntentFactory
import me.dmitritrofimov.reminder.shared.alarm.ReminderAlarmScheduler
import me.dmitritrofimov.reminder.shared.alarm.ReminderCoordinator
import me.dmitritrofimov.reminder.shared.alarm.ReminderNotificationChannels
import me.dmitritrofimov.reminder.shared.ipc.ReminderIpcDispatcher
import me.dmitritrofimov.reminder.shared.repository.ReminderRepository
import me.dmitritrofimov.reminder.shared.storage.AtomicFileReminderStore
import me.dmitritrofimov.reminder.shared.sync.WearDataLayerClient
import me.dmitritrofimov.reminder.wear.alarm.WearAlarmReceiver
import me.dmitritrofimov.reminder.wear.alarm.WearPlatformBridge
import me.dmitritrofimov.reminder.wear.ui.WearMainActivity

class WearAppGraph(private val appContext: Context) {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val wearClient: WearDataLayerClient = WearDataLayerClient(appContext)

    val scheduler: ReminderAlarmScheduler = ReminderAlarmScheduler(
        context = appContext,
        intentFactory = object : AlarmTriggerIntentFactory {
            override fun createAlarmReceiverIntent(context: Context): Intent {
                return Intent(context, WearAlarmReceiver::class.java).apply {
                    action = WearAlarmReceiver.ACTION_FIRE_ALARM
                }
            }

            override fun createShowAlarmIntent(context: Context): Intent {
                return Intent(context, WearMainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            }
        },
    )

    val platformBridge = WearPlatformBridge(appContext)

    lateinit var coordinator: ReminderCoordinator
        private set

    val repository: ReminderRepository = ReminderRepository(
        store = AtomicFileReminderStore(File(appContext.filesDir, "reminders_wear_v1.json")),
        onLocalMutation = { snapshot ->
            coordinator.onLocalRepositoryChanged(snapshot)
        },
    )

    val ipcDispatcher: ReminderIpcDispatcher = ReminderIpcDispatcher(repository = repository)

    init {
        coordinator = ReminderCoordinator(
            repository = repository,
            scheduler = scheduler,
            wearClient = wearClient,
            platformBridge = platformBridge,
            scope = appScope,
        )
        ReminderNotificationChannels.ensureCreated(
            context = appContext,
            standardName = appContext.getString(R.string.channel_standard_name),
            standardDesc = appContext.getString(R.string.channel_standard_desc),
            urgentName = appContext.getString(R.string.channel_urgent_name),
            urgentDesc = appContext.getString(R.string.channel_urgent_desc),
            alarmOngoingName = appContext.getString(R.string.channel_alarm_ongoing_name),
            alarmOngoingDesc = appContext.getString(R.string.channel_alarm_ongoing_desc),
            criticalName = appContext.getString(R.string.channel_critical_name),
            criticalDesc = appContext.getString(R.string.channel_critical_desc),
            missedName = appContext.getString(R.string.channel_missed_name),
            missedDesc = appContext.getString(R.string.channel_missed_desc),
        )
        wearClient.registerLiveListeners(
            onSnapshot = { snapshot ->
                appScope.launch { coordinator.onRemoteSnapshotReceived(snapshot) }
            },
            onRingEvent = { event ->
                appScope.launch { coordinator.onRemoteRingEvent(event) }
            },
        )
        appScope.launch {
            coordinator.initializeAndSync()
        }
    }

    companion object {
        @Volatile
        private var instance: WearAppGraph? = null

        fun get(context: Context): WearAppGraph {
            return instance ?: synchronized(this) {
                instance ?: WearAppGraph(context.applicationContext).also { instance = it }
            }
        }
    }
}

class WearReminderApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        WearAppGraph.get(this)
    }
}
