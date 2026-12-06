package com.example.wakeonlan.data

import android.content.Context
import com.example.wakeonlan.domain.ActivityLogEntry
import com.example.wakeonlan.domain.ActivityLogEvent
import com.example.wakeonlan.domain.TargetLogAction
import com.example.wakeonlan.domain.WakeError
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

interface ActivityLogCodec {
    fun encode(entries: List<ActivityLogEntry>): String
    fun decode(rawJson: String): List<ActivityLogEntry>?
}

object OrgJsonActivityLogCodec : ActivityLogCodec {
    override fun encode(entries: List<ActivityLogEntry>): String {
        val array = JSONArray()
        for (entry in entries) {
            val eventObj = encodeEvent(entry.event)
            val obj = JSONObject().apply {
                put(KEY_ID, entry.id)
                put(KEY_TIMESTAMP, entry.timestamp)
                put(KEY_EVENT, eventObj)
            }
            array.put(obj)
        }
        return array.toString()
    }

    override fun decode(rawJson: String): List<ActivityLogEntry>? {
        return try {
            val array = JSONArray(rawJson)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString(KEY_ID).ifBlank { continue }
                    val timestamp = obj.optString(KEY_TIMESTAMP).ifBlank { continue }
                    val eventObj = obj.optJSONObject(KEY_EVENT) ?: continue
                    val event = decodeEvent(eventObj) ?: continue
                    add(
                        ActivityLogEntry(
                            id = id,
                            timestamp = timestamp,
                            event = event,
                        ),
                    )
                }
            }
        } catch (_: JSONException) {
            null
        }
    }

    private fun encodeEvent(event: ActivityLogEvent): JSONObject = JSONObject().apply {
        when (event) {
            is ActivityLogEvent.MagicPacketSent -> {
                put(KEY_TYPE, TYPE_MAGIC_PACKET_SENT)
                put(KEY_TARGET_NAME, event.targetName)
                put(KEY_MAC_ADDRESS, event.macAddress)
                put(KEY_BROADCAST_IP, event.broadcastIp)
                put(KEY_PORT, event.port)
            }

            is ActivityLogEvent.MagicPacketFailed -> {
                put(KEY_TYPE, TYPE_MAGIC_PACKET_FAILED)
                put(KEY_TARGET_NAME, event.targetName)
                put(KEY_MAC_ADDRESS, event.macAddress)
                put(KEY_BROADCAST_IP, event.broadcastIp)
                put(KEY_ERROR, event.error.name)
                if (event.detail.isNotBlank()) {
                    put(KEY_DETAIL, event.detail)
                }
            }

            is ActivityLogEvent.BootVerificationStarted -> {
                put(KEY_TYPE, TYPE_BOOT_VERIFICATION_STARTED)
                put(KEY_TARGET_NAME, event.targetName)
                put(KEY_SERVER_IP, event.serverIp)
                put(KEY_PROBE_PORT, event.probePort)
                put(KEY_TIMEOUT_SECONDS, event.timeoutSeconds)
            }

            is ActivityLogEvent.HealthCheckAttempt -> {
                put(KEY_TYPE, TYPE_HEALTH_CHECK_ATTEMPT)
                put(KEY_TARGET_NAME, event.targetName)
                put(KEY_SERVER_IP, event.serverIp)
                put(KEY_PROBE_PORT, event.probePort)
                put(KEY_ATTEMPT_NUMBER, event.attemptNumber)
                put(KEY_IS_OPEN, event.isOpen)
            }

            is ActivityLogEvent.ServerOnline -> {
                put(KEY_TYPE, TYPE_SERVER_ONLINE)
                put(KEY_TARGET_NAME, event.targetName)
                put(KEY_SERVER_IP, event.serverIp)
                put(KEY_PROBE_PORT, event.probePort)
                put(KEY_ELAPSED_MS, event.elapsedMs)
            }

            is ActivityLogEvent.BootVerificationTimedOut -> {
                put(KEY_TYPE, TYPE_BOOT_VERIFICATION_TIMED_OUT)
                put(KEY_TARGET_NAME, event.targetName)
                put(KEY_SERVER_IP, event.serverIp)
                put(KEY_PROBE_PORT, event.probePort)
                put(KEY_ELAPSED_MS, event.elapsedMs)
            }

            is ActivityLogEvent.TargetSelected -> {
                put(KEY_TYPE, TYPE_TARGET_SELECTED)
                put(KEY_TARGET_NAME, event.targetName)
                put(KEY_MAC_ADDRESS, event.macAddress)
            }

            is ActivityLogEvent.TargetUpdated -> {
                put(KEY_TYPE, TYPE_TARGET_UPDATED)
                put(KEY_TARGET_NAME, event.targetName)
                put(KEY_MAC_ADDRESS, event.macAddress)
                put(KEY_ACTION, event.action.name)
            }

            ActivityLogEvent.EnteredSleepMode -> {
                put(KEY_TYPE, TYPE_ENTERED_SLEEP_MODE)
            }
        }
    }

    private fun decodeEvent(obj: JSONObject): ActivityLogEvent? {
        return when (obj.optString(KEY_TYPE)) {
            TYPE_MAGIC_PACKET_SENT -> ActivityLogEvent.MagicPacketSent(
                targetName = obj.optString(KEY_TARGET_NAME),
                macAddress = obj.optString(KEY_MAC_ADDRESS),
                broadcastIp = obj.optString(KEY_BROADCAST_IP),
                port = obj.optInt(KEY_PORT),
            )

            TYPE_MAGIC_PACKET_FAILED -> {
                val errorName = obj.optString(KEY_ERROR)
                val error = WakeError.entries.firstOrNull { it.name == errorName } ?: WakeError.UNKNOWN
                ActivityLogEvent.MagicPacketFailed(
                    targetName = obj.optString(KEY_TARGET_NAME),
                    macAddress = obj.optString(KEY_MAC_ADDRESS),
                    broadcastIp = obj.optString(KEY_BROADCAST_IP),
                    error = error,
                    detail = obj.optString(KEY_DETAIL, ""),
                )
            }

            TYPE_BOOT_VERIFICATION_STARTED -> ActivityLogEvent.BootVerificationStarted(
                targetName = obj.optString(KEY_TARGET_NAME),
                serverIp = obj.optString(KEY_SERVER_IP),
                probePort = obj.optInt(KEY_PROBE_PORT),
                timeoutSeconds = obj.optInt(KEY_TIMEOUT_SECONDS),
            )

            TYPE_HEALTH_CHECK_ATTEMPT -> ActivityLogEvent.HealthCheckAttempt(
                targetName = obj.optString(KEY_TARGET_NAME),
                serverIp = obj.optString(KEY_SERVER_IP),
                probePort = obj.optInt(KEY_PROBE_PORT),
                attemptNumber = obj.optInt(KEY_ATTEMPT_NUMBER),
                isOpen = obj.optBoolean(KEY_IS_OPEN),
            )

            TYPE_SERVER_ONLINE -> ActivityLogEvent.ServerOnline(
                targetName = obj.optString(KEY_TARGET_NAME),
                serverIp = obj.optString(KEY_SERVER_IP),
                probePort = obj.optInt(KEY_PROBE_PORT),
                elapsedMs = obj.optLong(KEY_ELAPSED_MS),
            )

            TYPE_BOOT_VERIFICATION_TIMED_OUT -> ActivityLogEvent.BootVerificationTimedOut(
                targetName = obj.optString(KEY_TARGET_NAME),
                serverIp = obj.optString(KEY_SERVER_IP),
                probePort = obj.optInt(KEY_PROBE_PORT),
                elapsedMs = obj.optLong(KEY_ELAPSED_MS),
            )

            TYPE_TARGET_SELECTED -> ActivityLogEvent.TargetSelected(
                targetName = obj.optString(KEY_TARGET_NAME),
                macAddress = obj.optString(KEY_MAC_ADDRESS),
            )

            TYPE_TARGET_UPDATED -> {
                val actionName = obj.optString(KEY_ACTION)
                val action = TargetLogAction.entries.firstOrNull { it.name == actionName }
                    ?: return null
                ActivityLogEvent.TargetUpdated(
                    targetName = obj.optString(KEY_TARGET_NAME),
                    macAddress = obj.optString(KEY_MAC_ADDRESS),
                    action = action,
                )
            }

            TYPE_ENTERED_SLEEP_MODE -> ActivityLogEvent.EnteredSleepMode
            else -> null
        }
    }

    private const val KEY_ID = "id"
    private const val KEY_TIMESTAMP = "timestamp"
    private const val KEY_EVENT = "event"
    private const val KEY_TYPE = "type"
    private const val KEY_TARGET_NAME = "targetName"
    private const val KEY_MAC_ADDRESS = "macAddress"
    private const val KEY_BROADCAST_IP = "broadcastIp"
    private const val KEY_PORT = "port"
    private const val KEY_ERROR = "error"
    private const val KEY_DETAIL = "detail"
    private const val KEY_SERVER_IP = "serverIp"
    private const val KEY_PROBE_PORT = "probePort"
    private const val KEY_TIMEOUT_SECONDS = "timeoutSeconds"
    private const val KEY_ATTEMPT_NUMBER = "attemptNumber"
    private const val KEY_IS_OPEN = "isOpen"
    private const val KEY_ELAPSED_MS = "elapsedMs"
    private const val KEY_ACTION = "action"

    private const val TYPE_MAGIC_PACKET_SENT = "magic_packet_sent"
    private const val TYPE_MAGIC_PACKET_FAILED = "magic_packet_failed"
    private const val TYPE_BOOT_VERIFICATION_STARTED = "boot_verification_started"
    private const val TYPE_HEALTH_CHECK_ATTEMPT = "health_check_attempt"
    private const val TYPE_SERVER_ONLINE = "server_online"
    private const val TYPE_BOOT_VERIFICATION_TIMED_OUT = "boot_verification_timed_out"
    private const val TYPE_TARGET_SELECTED = "target_selected"
    private const val TYPE_TARGET_UPDATED = "target_updated"
    private const val TYPE_ENTERED_SLEEP_MODE = "entered_sleep_mode"
}

class JsonActivityLogRepository(
    private val logsFile: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val codec: ActivityLogCodec = OrgJsonActivityLogCodec,
    private val maxEntries: Int = ActivityLogRepository.MAX_LOG_ENTRIES,
) : ActivityLogRepository {

    constructor(
        context: Context,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : this(
        logsFile = File(context.applicationContext.filesDir, FILE_NAME),
        ioDispatcher = ioDispatcher,
    )

    private val mutex = Mutex()
    private var cachedLogs: MutableList<ActivityLogEntry>? = null

    override suspend fun loadLogs(): List<ActivityLogEntry> = withContext(ioDispatcher) {
        mutex.withLock {
            val current = ensureLoadedLocked()
            if (current.size >= maxEntries) {
                current.clear()
                writeEntriesLocked(current)
            }
            current.toList()
        }
    }

    override suspend fun appendLog(entry: ActivityLogEntry): List<ActivityLogEntry> =
        withContext(ioDispatcher) {
            mutex.withLock {
                val current = ensureLoadedLocked()
                current.add(entry)
                if (current.size >= maxEntries) {
                    current.clear()
                }
                writeEntriesLocked(current)
                current.toList()
            }
        }

    override suspend fun clearLogs() {
        withContext(ioDispatcher) {
            mutex.withLock {
                val current = ensureLoadedLocked()
                current.clear()
                writeEntriesLocked(current)
            }
        }
    }

    private fun ensureLoadedLocked(): MutableList<ActivityLogEntry> {
        cachedLogs?.let { return it }

        val loaded = if (logsFile.exists()) {
            try {
                if (logsFile.length() > MAX_FILE_BYTES) {
                    // Guard against an oversized/corrupted file exhausting RAM on load
                    mutableListOf()
                } else {
                    val raw = logsFile.readText()
                    if (raw.isBlank()) {
                        mutableListOf()
                    } else {
                        codec.decode(raw)?.toMutableList() ?: mutableListOf()
                    }
                }
            } catch (_: IOException) {
                mutableListOf()
            } catch (_: SecurityException) {
                mutableListOf()
            }
        } else {
            mutableListOf()
        }

        cachedLogs = loaded
        return loaded
    }

    private fun writeEntriesLocked(entries: List<ActivityLogEntry>) {
        try {
            val parent = logsFile.parentFile
            if ((parent != null) && !parent.exists()) {
                parent.mkdirs()
            }
            val encoded = codec.encode(entries)
            val tempFile = File(parent, "${logsFile.name}.tmp")
            tempFile.writeText(encoded)
            if (!tempFile.renameTo(logsFile)) {
                logsFile.writeText(encoded)
                tempFile.delete()
            }
        } catch (_: IOException) {
            // Keep in-memory state intact if storage temporarily fails
        } catch (_: SecurityException) {
            // Keep in-memory state intact if storage access is denied
        }
    }

    companion object {
        const val FILE_NAME = "activity_logs.json"

        // 1,000 entries are ~250 KB; anything far above that is treated as corrupt
        private const val MAX_FILE_BYTES = 2L * 1024L * 1024L
    }
}
