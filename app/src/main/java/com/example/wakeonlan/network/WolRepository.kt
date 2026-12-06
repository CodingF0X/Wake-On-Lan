package com.example.wakeonlan.network

import com.example.wakeonlan.domain.WolTarget

interface WolRepository {
    suspend fun sendMagicPacket(target: WolTarget): Result<Unit>
}
