package com.example.wakeonlan.data

import com.example.wakeonlan.domain.ActivityLogEntry

interface ActivityLogRepository {
    suspend fun loadLogs(): List<ActivityLogEntry>
    suspend fun appendLog(entry: ActivityLogEntry): List<ActivityLogEntry>
    suspend fun clearLogs()

    companion object {
        const val MAX_LOG_ENTRIES = 1_000
    }
}
