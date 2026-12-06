package com.example.wakeonlan.data

import android.content.Context
import androidx.core.content.edit
import com.example.wakeonlan.domain.BootVerificationConfig
import com.example.wakeonlan.domain.SavedTarget
import com.example.wakeonlan.domain.TargetStore
import com.example.wakeonlan.domain.WolTarget
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class TargetPreferencesRepository(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : TargetRepository {
    private val appContext = context.applicationContext
    private val prefs by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val mutex = Mutex()

    @Volatile
    private var cachedStore: TargetStore? = null

    override suspend fun loadStore(): TargetStore = withContext(ioDispatcher) {
        mutex.withLock {
            cachedStore?.let { return@withLock it }

            val rawJson = prefs.getString(KEY_TARGETS_JSON, null)
            val targets = if (rawJson != null) {
                parseTargetsJson(rawJson) ?: emptyList()
            } else {
                listOfNotNull(loadLegacyTargetIfPresent())
            }

            val savedSelectedId = prefs.getString(KEY_SELECTED_ID, null)
            val validSelectedId = targets.firstOrNull { it.id == savedSelectedId }?.id
                ?: targets.firstOrNull()?.id.orEmpty()

            TargetStore(
                targets = targets,
                selectedTargetId = validSelectedId,
            ).also { cachedStore = it }
        }
    }

    override suspend fun saveStore(store: TargetStore) {
        val normalized = normalizeStore(store)
        withContext(ioDispatcher) {
            mutex.withLock {
                if (normalized == cachedStore) return@withLock
                val serializedTargets = serializeTargets(normalized.targets)
                prefs.edit(commit = true) {
                    putString(KEY_TARGETS_JSON, serializedTargets)
                    putString(KEY_SELECTED_ID, normalized.selectedTargetId)
                }
                cachedStore = normalized
            }
        }
    }

    override suspend fun resetToDefault(): TargetStore {
        val defaultStore = TargetStore()
        saveStore(defaultStore)
        return defaultStore
    }

    private fun loadLegacyTargetIfPresent(): SavedTarget? {
        if (!prefs.contains(KEY_MAC) && !prefs.contains(KEY_IP)) {
            return null
        }
        val target = WolTarget(
            name = prefs.getString(KEY_NAME, WolTarget.DEFAULT_NAME) ?: WolTarget.DEFAULT_NAME,
            macAddress = prefs.getString(KEY_MAC, "").orEmpty(),
            broadcastIp = prefs.getString(KEY_IP, "").orEmpty(),
            port = prefs.getInt(KEY_PORT, WolTarget.DEFAULT_PORT),
        )
        val bootConfig = BootVerificationConfig(
            serverIp = prefs.getString(KEY_SERVER_IP, BootVerificationConfig.DEFAULT_SERVER_IP)
                ?: BootVerificationConfig.DEFAULT_SERVER_IP,
            probePort = prefs.getInt(KEY_PROBE_PORT, BootVerificationConfig.DEFAULT_PROBE_PORT),
            timeoutSeconds = prefs.getInt(
                KEY_PROBE_TIMEOUT_SECONDS,
                BootVerificationConfig.DEFAULT_TIMEOUT_SECONDS,
            ),
        )
        return SavedTarget(
            id = SavedTarget.DEFAULT_ID,
            target = target,
            bootConfig = bootConfig,
        )
    }

    private fun normalizeStore(store: TargetStore): TargetStore {
        val normalizedTargets = store.targets.map { item ->
            item.copy(
                target = item.target.copy(
                    name = item.target.name.trim().ifBlank { WolTarget.DEFAULT_NAME },
                    macAddress = item.target.macAddress.trim(),
                    broadcastIp = item.target.broadcastIp.trim(),
                ),
                bootConfig = item.bootConfig.copy(
                    serverIp = item.bootConfig.serverIp.trim(),
                ),
            )
        }

        val validSelectedId = normalizedTargets.firstOrNull { it.id == store.selectedTargetId }?.id
            ?: normalizedTargets.firstOrNull()?.id.orEmpty()

        return TargetStore(
            targets = normalizedTargets,
            selectedTargetId = validSelectedId,
        )
    }

    private fun parseTargetsJson(rawJson: String): List<SavedTarget>? {
        return try {
            val array = JSONArray(rawJson)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString(JSON_ID).ifBlank { continue }
                    add(
                        SavedTarget(
                            id = id,
                            target = WolTarget(
                                name = obj.optString(JSON_NAME, WolTarget.DEFAULT_NAME)
                                    .ifBlank { WolTarget.DEFAULT_NAME },
                                macAddress = obj.optString(JSON_MAC, WolTarget.DEFAULT_MAC),
                                broadcastIp = obj.optString(
                                    JSON_BROADCAST_IP,
                                    WolTarget.DEFAULT_BROADCAST_IP,
                                ),
                                port = obj.optInt(JSON_PORT, WolTarget.DEFAULT_PORT),
                            ),
                            bootConfig = BootVerificationConfig(
                                serverIp = obj.optString(
                                    JSON_SERVER_IP,
                                    BootVerificationConfig.DEFAULT_SERVER_IP,
                                ),
                                probePort = obj.optInt(
                                    JSON_PROBE_PORT,
                                    BootVerificationConfig.DEFAULT_PROBE_PORT,
                                ),
                                timeoutSeconds = obj.optInt(
                                    JSON_PROBE_TIMEOUT_SECONDS,
                                    BootVerificationConfig.DEFAULT_TIMEOUT_SECONDS,
                                ),
                            ),
                        ),
                    )
                }
            }
        } catch (_: JSONException) {
            null
        }
    }

    private fun serializeTargets(targets: List<SavedTarget>): String {
        val array = JSONArray()
        for (item in targets) {
            val obj = JSONObject().apply {
                put(JSON_ID, item.id)
                put(JSON_NAME, item.target.name)
                put(JSON_MAC, item.target.macAddress)
                put(JSON_BROADCAST_IP, item.target.broadcastIp)
                put(JSON_PORT, item.target.port)
                put(JSON_SERVER_IP, item.bootConfig.serverIp)
                put(JSON_PROBE_PORT, item.bootConfig.probePort)
                put(JSON_PROBE_TIMEOUT_SECONDS, item.bootConfig.timeoutSeconds)
            }
            array.put(obj)
        }
        return array.toString()
    }

    private companion object {
        const val PREFS_NAME = "wol_target_prefs"
        const val KEY_TARGETS_JSON = "saved_targets_json"
        const val KEY_SELECTED_ID = "selected_target_id"

        // Legacy single-target keys preserved for seamless migration
        const val KEY_NAME = "target_name"
        const val KEY_MAC = "target_mac"
        const val KEY_IP = "target_broadcast_ip"
        const val KEY_PORT = "target_port"
        const val KEY_SERVER_IP = "probe_server_ip"
        const val KEY_PROBE_PORT = "probe_tcp_port"
        const val KEY_PROBE_TIMEOUT_SECONDS = "probe_timeout_seconds"

        const val JSON_ID = "id"
        const val JSON_NAME = "name"
        const val JSON_MAC = "mac"
        const val JSON_BROADCAST_IP = "broadcastIp"
        const val JSON_PORT = "port"
        const val JSON_SERVER_IP = "serverIp"
        const val JSON_PROBE_PORT = "probePort"
        const val JSON_PROBE_TIMEOUT_SECONDS = "timeoutSeconds"
    }
}
