package com.example.wakeonlan.data

import com.example.wakeonlan.domain.TargetStore

interface TargetRepository {
    suspend fun loadStore(): TargetStore
    suspend fun saveStore(store: TargetStore)
    suspend fun resetToDefault(): TargetStore
}
