package me.dmitritrofimov.reminder.shared.storage

import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.dmitritrofimov.reminder.shared.model.Reminder

interface ReminderStore {
    suspend fun readAll(): List<Reminder>
    suspend fun writeAll(reminders: List<Reminder>)
}

@Serializable
private data class ReminderStoreEnvelope(
    val version: Int = 1,
    val reminders: List<Reminder> = emptyList(),
)

class AtomicFileReminderStore(
    private val file: File,
    private val json: Json = DefaultJson,
) : ReminderStore {

    private val mutex = Mutex()

    override suspend fun readAll(): List<Reminder> = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext emptyList()
            val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return@withContext emptyList()
            if (text.isBlank()) return@withContext emptyList()
            runCatching {
                json.decodeFromString<ReminderStoreEnvelope>(text).reminders
            }.getOrElse { emptyList() }
        }
    }

    override suspend fun writeAll(reminders: List<Reminder>) = mutex.withLock {
        withContext(Dispatchers.IO) {
            file.parentFile?.mkdirs()
            val payload = json.encodeToString(
                ReminderStoreEnvelope.serializer(),
                ReminderStoreEnvelope(version = 1, reminders = reminders),
            )
            val tmpFile = File(file.parentFile, "${file.name}.tmp")
            FileOutputStream(tmpFile).use { fos ->
                fos.write(payload.toByteArray(Charsets.UTF_8))
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (!tmpFile.renameTo(file)) {
                if (file.exists()) {
                    file.delete()
                }
                if (!tmpFile.renameTo(file)) {
                    file.writeText(payload, Charsets.UTF_8)
                    tmpFile.delete()
                }
            }
        }
    }

    companion object {
        val DefaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = false
        }
    }
}

class InMemoryReminderStore(initial: List<Reminder> = emptyList()) : ReminderStore {
    private val mutex = Mutex()
    private var items: List<Reminder> = initial

    override suspend fun readAll(): List<Reminder> = mutex.withLock { items }

    override suspend fun writeAll(reminders: List<Reminder>) = mutex.withLock {
        items = reminders.toList()
    }
}
