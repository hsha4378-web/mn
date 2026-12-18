package com.fawj3.cardreader.core

import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.security.MessageDigest

/**
 * Offline activation codes (UPDATE v3). The app only VERIFIES codes: it holds the owner's
 * Ed25519 public key, never the private key. Codes are made with the separate KeyMaker tool.
 *
 * Code = Crockford Base32 of 73 bytes: payload (9) + Ed25519 signature of the payload (64).
 * payload: [0] version=1, [1..4] device id (00000000 = any device),
 *          [5..6] issue day since 2026-01-01 UTC (uint16 BE), [7..8] valid days (65535 = unlimited).
 */
object License {
    const val PUBLIC_KEY_HEX = "204230ea06b4a57b7a73a0aec253c2c01fd22e89816cf7ffb3b2602c62d8796b"
    const val ANY_DEVICE = "00000000"
    const val UNLIMITED_DAYS = 65535
    const val DAY_MS = 86_400_000L
    /** 2026-01-01T00:00:00Z */
    const val EPOCH_MS = 1_767_225_600_000L
    /** Clock moved back more than this from the newest time ever seen → treat as expired. */
    const val ROLLBACK_MS = 12 * 3_600_000L
    /** From this long before the end the banner turns orange. */
    const val WARN_MS = 2 * DAY_MS

    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private const val BYTES = 73
    private const val CHARS = (BYTES * 8 + 4) / 5   // 117

    class Code(val payload: ByteArray, val signature: ByteArray) {
        val version get() = payload[0].toInt() and 0xFF
        val device: String get() = hex(payload.copyOfRange(1, 5)).uppercase()
        val issueDay get() = u16(payload, 5)
        val days get() = u16(payload, 7)
        val unlimited get() = days == UNLIMITED_DAYS
        val startMs get() = EPOCH_MS + issueDay * DAY_MS
        /** Exclusive. Long.MAX_VALUE for an unlimited code. */
        val endMs get() = if (unlimited) Long.MAX_VALUE else startMs + days * DAY_MS
        /** Stored instead of the code, so a code can be entered only once per device. */
        val hash: String get() = hex(MessageDigest.getInstance("SHA-256").digest(payload + signature))
    }

    enum class Error { INVALID, OTHER_DEVICE, EXPIRED, NOT_YET, USED, CLOCK }

    /** Uppercase, drop separators/whitespace, map the look-alike letters O→0, I/L→1. */
    fun normalize(text: String): String = buildString {
        for (c in text.uppercase()) when (c) {
            '-', ' ', '\n', '\r', '\t', '\u00A0' -> {}
            'O' -> append('0')
            'I', 'L' -> append('1')
            else -> append(c)
        }
    }

    /**
     * Decodes to exactly 73 bytes, or null. Strict: the text must be exactly 117 symbols and the
     * one trailing pad bit must be 0, so that changing ANY character is rejected.
     */
    fun decode(text: String): ByteArray? {
        val s = normalize(text)
        if (s.length != CHARS) return null
        val out = ByteArray(BYTES)
        var acc = 0L; var bits = 0; var n = 0
        for (c in s) {
            val v = ALPHABET.indexOf(c)
            if (v < 0) return null
            acc = (acc shl 5) or v.toLong(); bits += 5
            if (bits >= 8) {
                bits -= 8
                if (n < BYTES) out[n++] = ((acc shr bits) and 0xFF).toByte()
                acc = acc and ((1L shl bits) - 1)
            }
        }
        if (n != BYTES || acc != 0L) return null   // leftover pad bits must be zero
        return out
    }

    fun encode(bytes: ByteArray): String {
        val sb = StringBuilder()
        var acc = 0; var bits = 0
        for (b in bytes) {
            acc = (acc shl 8) or (b.toInt() and 0xFF); bits += 8
            while (bits >= 5) { bits -= 5; sb.append(ALPHABET[(acc shr bits) and 31]) }
            acc = acc and ((1 shl bits) - 1)
        }
        if (bits > 0) sb.append(ALPHABET[(acc shl (5 - bits)) and 31])
        return sb.chunked(5).joinToString("-")
    }

    /** Decodes and checks the signature. Null if the code is malformed, tampered or not version 1. */
    fun parse(text: String, publicKey: ByteArray = unhex(PUBLIC_KEY_HEX)): Code? {
        val b = decode(text) ?: return null
        val payload = b.copyOfRange(0, 9); val sig = b.copyOfRange(9, BYTES)
        val ok = try {
            Ed25519Signer().run {
                init(false, Ed25519PublicKeyParameters(publicKey, 0))
                update(payload, 0, payload.size)
                verifySignature(sig)
            }
        } catch (_: Exception) { false }
        if (!ok) return null
        val code = Code(payload, sig)
        return if (code.version == 1) code else null
    }

    /** Full check of a code being entered. Null = accept. */
    fun check(text: String, deviceCode: String, now: Long, lastSeen: Long, used: Set<String>,
              publicKey: ByteArray = unhex(PUBLIC_KEY_HEX)): Pair<Code?, Error?> {
        val code = parse(text, publicKey) ?: return null to Error.INVALID
        val err = when {
            code.device != ANY_DEVICE && !code.device.equals(deviceCode, true) -> Error.OTHER_DEVICE
            clockRolledBack(now, lastSeen) -> Error.CLOCK
            code.hash in used -> Error.USED
            now >= code.endMs -> Error.EXPIRED
            now < code.startMs - DAY_MS -> Error.NOT_YET
            else -> null
        }
        return code to err
    }

    fun clockRolledBack(now: Long, lastSeen: Long) = lastSeen > 0 && now < lastSeen - ROLLBACK_MS

    /** Stored licence: end (exclusive; Long.MAX_VALUE = unlimited, 0 = never activated). */
    sealed class Status {
        object None : Status()
        data class Active(val endMs: Long, val daysLeft: Int, val warn: Boolean) : Status() {
            val unlimited get() = endMs == Long.MAX_VALUE
        }
        data class Expired(val endMs: Long) : Status()
        object Clock : Status()
        val canWork get() = this is Active
    }

    fun status(endMs: Long, now: Long, lastSeen: Long): Status = when {
        endMs <= 0L -> Status.None
        clockRolledBack(now, lastSeen) -> Status.Clock
        endMs == Long.MAX_VALUE -> Status.Active(endMs, Int.MAX_VALUE, false)
        now >= endMs -> Status.Expired(endMs)
        else -> Status.Active(endMs, ((endMs - now + DAY_MS - 1) / DAY_MS).toInt(), endMs - now <= WARN_MS)
    }

    /** A new code while one is active: the later end wins. */
    fun combine(currentEnd: Long, code: Code) = maxOf(currentEnd, code.endMs)

    /** first 4 bytes of SHA-256(ANDROID_ID + "fawj3"), 8 uppercase hex characters. */
    fun deviceCode(androidId: String): String =
        hex(MessageDigest.getInstance("SHA-256").digest((androidId + "fawj3").toByteArray(Charsets.UTF_8)).copyOfRange(0, 4)).uppercase()

    fun day(ms: Long): String = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()

    private fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)
    fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    fun unhex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
