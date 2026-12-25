package com.mn.kurdcast.common

import java.io.Closeable
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.interfaces.RSAPrivateCrtKey
import java.security.spec.PKCS8EncodedKeySpec
import javax.crypto.Cipher

/**
 * A small ADB client: what "adb connect", "adb shell" and "adb push" do on a computer, from the phone.
 * The TV box needs "USB / network debugging" on, and asks once on its screen to allow this phone's key.
 * No Android classes: unit tested against a fake TV.
 */
class Adb private constructor(private val sock: Socket) : Closeable {
    /** [kind]: refused | timeout | tls | denied | io */
    class Failed(val kind: String, msg: String) : IOException(msg)

    private val input = DataInputStream(sock.getInputStream().buffered(64 * 1024))
    private val out: OutputStream = sock.getOutputStream()
    private var maxData = 4096
    private var nextId = 1
    var banner = ""; private set

    private class Msg(val cmd: Int, val a0: Int, val a1: Int, val data: ByteArray)

    private fun write(cmd: Int, a0: Int, a1: Int, data: ByteArray = EMPTY, len: Int = data.size) {
        var sum = 0
        for (i in 0 until len) sum += data[i].toInt() and 0xFF
        val b = ByteBuffer.allocate(24 + len).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(cmd).putInt(a0).putInt(a1).putInt(len).putInt(sum).putInt(cmd.inv()).put(data, 0, len)
        out.write(b.array()); out.flush()
    }

    private fun read(): Msg {
        val h = ByteArray(24); input.readFully(h)
        val b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
        val cmd = b.int; val a0 = b.int; val a1 = b.int; val len = b.int; b.int
        if (b.int != cmd.inv() || len < 0 || len > 1024 * 1024) throw Failed("io", "not ADB")
        return Msg(cmd, a0, a1, ByteArray(len).also { input.readFully(it) })
    }

    private fun handshake(key: PrivateKey, name: String, onAsk: () -> Unit) {
        write(CNXN, VERSION, MAX, "host::\u0000".toByteArray())
        var signed = false; var asked = false
        while (true) {
            val m = try { read() } catch (e: SocketTimeoutException) {
                throw Failed(if (asked) "denied" else "timeout", "no answer")
            } catch (e: EOFException) { throw Failed(if (asked) "denied" else "io", "closed") }
            when (m.cmd) {
                CNXN -> { maxData = m.a1.coerceIn(1024, MAX); banner = String(m.data).trim('\u0000'); return }
                STLS -> throw Failed("tls", "wireless debugging with pairing")
                AUTH -> if (m.a0 == 1) {
                    if (!signed) { signed = true; write(AUTH, 2, 0, sign(key, m.data)) }
                    else if (!asked) {
                        // the TV does not know this phone yet: it shows "Allow debugging?"
                        asked = true; sock.soTimeout = ASK_MS; onAsk()
                        write(AUTH, 3, 0, publicKey(key, name).toByteArray() + 0)
                    }
                }
            }
        }
    }

    /** One service on the TV ("shell:…", "sync:"). */
    private inner class Stream(service: String) {
        private val id = nextId++
        private var remote = 0
        private var ready = false
        private var closed = false
        private val got = java.io.ByteArrayOutputStream()

        init {
            write(OPEN, id, 0, (service + "\u0000").toByteArray())
            while (!ready && !closed) pump()
            if (closed) throw Failed("io", "refused: " + service.substringBefore(':'))
        }

        private fun pump() {
            val m = try { read() } catch (e: EOFException) { throw Failed("io", "connection closed") }
            if (m.a1 != id) { if (m.cmd == WRTE) write(OKAY, m.a1, m.a0); return }
            when (m.cmd) {
                OKAY -> { remote = m.a0; ready = true }
                WRTE -> { got.write(m.data); write(OKAY, id, remote) }
                CLSE -> { if (!closed) write(CLSE, id, m.a0); closed = true }
            }
        }

        fun send(data: ByteArray, len: Int = data.size) {
            var off = 0
            while (off < len) {
                while (!ready && !closed) pump()
                if (closed) throw Failed("io", "closed while sending")
                val n = minOf(maxData, len - off)
                ready = false
                write(WRTE, id, remote, data.copyOfRange(off, off + n))
                off += n
            }
        }

        fun readAll(): String { while (!closed) pump(); return got.toString("UTF-8") }
        fun readAtLeast(n: Int): ByteArray { while (got.size() < n && !closed) pump(); return got.toByteArray() }
        fun close() { if (!closed) { write(CLSE, id, remote); while (!closed) pump() } }
    }

    fun shell(cmd: String, timeoutMs: Int = 20_000): String {
        sock.soTimeout = timeoutMs
        return Stream("shell:$cmd").readAll()
    }

    fun push(src: InputStream, size: Long, path: String, onProgress: (Int) -> Unit = {}) {
        sock.soTimeout = 60_000
        val s = Stream("sync:")
        fun head(id: String, n: Int) = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).put(id.toByteArray()).putInt(n).array()
        val spec = "$path,33188".toByteArray() // 0100644
        s.send(head("SEND", spec.size) + spec)
        val buf = ByteArray(64 * 1024)
        var done = 0L; var last = -1
        while (true) {
            val n = src.read(buf)
            if (n < 0) break
            if (n == 0) continue
            s.send(head("DATA", n) + buf.copyOf(n))
            done += n
            val pct = if (size > 0) (done * 100 / size).toInt() else 0
            if (pct != last) { last = pct; onProgress(pct) }
        }
        s.send(head("DONE", (System.currentTimeMillis() / 1000).toInt()))
        val r = s.readAtLeast(8)
        if (r.size < 8 || String(r, 0, 4) != "OKAY") {
            val n = if (r.size >= 8) ByteBuffer.wrap(r, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.coerceIn(0, 500) else 0
            throw Failed("io", "push: " + String(s.readAtLeast(8 + n).drop(8).toByteArray()))
        }
        s.close()
    }

    override fun close() { try { sock.close() } catch (e: Exception) { } }

    companion object {
        const val PORT = 5555
        private const val CNXN = 0x4e584e43
        private const val AUTH = 0x48545541
        private const val OPEN = 0x4e45504f
        private const val OKAY = 0x59414b4f
        private const val CLSE = 0x45534c43
        private const val WRTE = 0x45545257
        private const val STLS = 0x534c5453
        private const val VERSION = 0x01000000
        private const val MAX = 256 * 1024
        private const val ASK_MS = 60_000
        private val EMPTY = ByteArray(0)

        /** Blocks; [onAsk] is called when the TV shows its question and someone has to press OK there. */
        fun connect(host: String, port: Int, key: PrivateKey, name: String, onAsk: () -> Unit = {}): Adb {
            val s = Net.socket()
            try { s.connect(InetSocketAddress(host, port), 4000) }
            catch (e: SocketTimeoutException) { s.close(); throw Failed("timeout", "no answer") }
            catch (e: java.net.ConnectException) { s.close(); throw Failed("refused", e.message ?: "refused") }
            catch (e: IOException) { s.close(); throw Failed("timeout", e.message ?: "unreachable") }
            s.soTimeout = 10_000; s.tcpNoDelay = true
            try { return Adb(s).also { it.handshake(key, name, onAsk) } }
            catch (e: Failed) { s.close(); throw e }
            catch (e: Exception) { s.close(); throw Failed("io", e.toString()) }
        }

        /** This phone's own key, made once: the TV remembers it after "Always allow". */
        fun key(file: File): PrivateKey {
            if (file.exists()) try { return decode(file.readBytes()) } catch (e: Exception) { }
            val k = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().private
            file.writeBytes(k.encoded)
            return k
        }

        fun decode(pkcs8: ByteArray): PrivateKey = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(pkcs8))

        private val SHA1_PREFIX = byteArrayOf(0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14)

        /** The TV's 20 random bytes, signed as if they were a SHA-1 hash. */
        fun sign(key: PrivateKey, token: ByteArray): ByteArray =
            Cipher.getInstance("RSA/ECB/PKCS1Padding").run { init(Cipher.ENCRYPT_MODE, key); doFinal(SHA1_PREFIX + token) }

        /** The public key in ADB's own form (as in adbkey.pub). */
        fun publicKey(key: PrivateKey, name: String): String {
            val k = key as RSAPrivateCrtKey
            val n = k.modulus
            val r32 = BigInteger.ONE.shiftLeft(32)
            fun le(x: BigInteger) = ByteArray(256).also { o -> x.toByteArray().reversed().forEachIndexed { i, b -> if (i < 256) o[i] = b } }
            val b = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN)
            b.putInt(64).putInt(r32.subtract(n.mod(r32).modInverse(r32)).toInt())
            b.put(le(n)).put(le(BigInteger.ONE.shiftLeft(4096).mod(n))).putInt(k.publicExponent.toInt())
            return base64(b.array()) + " " + name
        }

        /** java.util.Base64 needs Android 8. */
        private fun base64(d: ByteArray): String {
            val t = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
            val o = StringBuilder()
            for (i in d.indices step 3) {
                fun g(j: Int) = if (i + j < d.size) d[i + j].toInt() and 0xFF else 0
                val v = (g(0) shl 16) or (g(1) shl 8) or g(2)
                o.append(t[v shr 18 and 63]).append(t[v shr 12 and 63])
                o.append(if (i + 1 < d.size) t[v shr 6 and 63] else '=').append(if (i + 2 < d.size) t[v and 63] else '=')
            }
            return o.toString()
        }

        /** "192.168.0.105", "192.168.0.105:5555" (also typed with Kurdish digits) → host and port; null when it is not an address. */
        fun parseAddress(s: String): Pair<String, Int>? {
            val t = UrlUtil.toLatinDigits(s).trim().removePrefix("http://").trimEnd('/')
            val host = t.substringBefore(':')
            val port = if (':' in t) t.substringAfter(':').toIntOrNull() ?: return null else PORT
            if (host.isEmpty() || !host.all { it.isLetterOrDigit() || it == '.' || it == '-' } || port !in 1..65535) return null
            if (host.all { it.isDigit() || it == '.' } && (host.split('.').size != 4 || host.split('.').any { (it.toIntOrNull() ?: 999) > 255 })) return null
            return host to port
        }
    }
}
