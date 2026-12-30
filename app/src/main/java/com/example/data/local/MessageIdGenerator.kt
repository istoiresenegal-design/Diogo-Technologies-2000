package com.example.data.local

import java.security.MessageDigest

object MessageIdGenerator {
    /**
     * Generates a deterministic, Firestore-safe ID ([a-zA-Z0-9_-]+) from device + SMS content
     * and original reception timestamp so duplicate broadcasts or retries never create duplicates.
     */
    fun generate(
        deviceId: String,
        sender: String,
        body: String,
        receivedAtMillis: Long
    ): String {
        val raw = "$deviceId|${sender.trim()}|${body.trim()}|$receivedAtMillis"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        val hex = buildString(digest.size * 2) {
            for (b in digest) {
                append(((b.toInt() ushr 4) and 0x0F).toString(16))
                append((b.toInt() and 0x0F).toString(16))
            }
        }
        return "msg_${hex.take(40)}"
    }
}
