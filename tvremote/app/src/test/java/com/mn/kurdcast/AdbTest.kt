package com.mn.kurdcast

import com.mn.kurdcast.common.Adb
import org.junit.Assert.*
import org.junit.Test
import java.io.DataInputStream
import java.io.File
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.interfaces.RSAPrivateCrtKey
import java.security.spec.RSAPublicKeySpec
import javax.crypto.Cipher
import kotlin.concurrent.thread

/** A small TV: the ADB handshake, shell and push, as adbd answers them. */
class AdbTest {
    private val key = Adb.key(File.createTempFile("adb", "key").also { it.delete() })

    private class FakeTv(val knows: Boolean, val key: java.security.PrivateKey, val allow: Boolean = true) {
        val srv = ServerSocket(0)
        var pub = ""; var shell = ""; var spec = ""
        val file = java.io.ByteArrayOutputStream()
        private fun s(x: String) = ByteBuffer.wrap(x.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).int
        val t = thread {
            srv.accept().use { c ->
                val i = DataInputStream(c.getInputStream()); val o = c.getOutputStream()
                fun send(cmd: String, a: Int, b: Int, d: ByteArray = ByteArray(0)) {
                    o.write(ByteBuffer.allocate(24 + d.size).order(ByteOrder.LITTLE_ENDIAN).putInt(s(cmd)).putInt(a).putInt(b).putInt(d.size)
                        .putInt(d.sumOf { it.toInt() and 255 }).putInt(s(cmd).inv()).put(d).array()); o.flush()
                }
                val token = ByteArray(20) { it.toByte() }
                val sync = java.io.ByteArrayOutputStream(); var service = ""
                try { while (true) {
                    val h = ByteArray(24); i.readFully(h); val b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
                    val cmd = String(h, 0, 4); b.int; val a0 = b.int; val a1 = b.int; val d = ByteArray(b.int); val sum = b.int; i.readFully(d)
                    check(sum == d.sumOf { it.toInt() and 255 })
                    when (cmd) {
                        "CNXN" -> send("AUTH", 1, 0, token)
                        "AUTH" -> if (a0 == 2) {
                            val k = key as RSAPrivateCrtKey
                            val p = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(k.modulus, k.publicExponent))
                            val plain = Cipher.getInstance("RSA/ECB/PKCS1Padding").run { init(Cipher.DECRYPT_MODE, p); doFinal(d) }
                            check(plain.size == 35 && plain.copyOfRange(15, 35).contentEquals(token))
                            if (knows) send("CNXN", 0x01000000, 4096, "device::".toByteArray()) else send("AUTH", 1, 0, token)
                        } else { pub = String(d); if (!allow) return@use; send("CNXN", 0x01000000, 4096, "device::".toByteArray()) }
                        "OPEN" -> {
                            service = String(d).trim('\u0000'); send("OKAY", 7, a0)
                            if (service.startsWith("shell:")) { shell = service; send("WRTE", 7, a0, "Star".toByteArray()); send("WRTE", 7, a0, "ting\n".toByteArray()); send("CLSE", 7, a0) }
                        }
                        "WRTE" -> {
                            check(d.size <= 4096); send("OKAY", 7, a0); sync.write(d)
                            val all = sync.toByteArray(); var p = 0
                            fun len(at: Int) = ByteBuffer.wrap(all, at, 4).order(ByteOrder.LITTLE_ENDIAN).int
                            file.reset()
                            while (p + 8 <= all.size) {
                                val id = String(all, p, 4); val n = len(p + 4)
                                if (id == "DONE") { send("WRTE", 7, a0, "OKAY".toByteArray() + ByteArray(4)); break }
                                if (p + 8 + n > all.size) break
                                if (id == "SEND") spec = String(all, p + 8, n) else file.write(all, p + 8, n)
                                p += 8 + n
                            }
                        }
                        "CLSE" -> if (service == "sync:") send("CLSE", 7, a0)
                    }
                } } catch (e: java.io.EOFException) { }
            }
        }
    }

    @Test fun knownPhone() {
        val tv = FakeTv(true, key); var asked = false
        Adb.connect("127.0.0.1", tv.srv.localPort, key, "t") { asked = true }.use { a ->
            assertEquals("Starting\n", a.shell("am start"))
            val data = ByteArray(150_001) { (it * 31).toByte() }; var pct = 0
            a.push(data.inputStream(), data.size.toLong(), "/data/local/tmp/k.apk") { pct = it }
            assertEquals(100, pct); assertArrayEquals(data, tv.file.toByteArray()); assertEquals("/data/local/tmp/k.apk,33188", tv.spec)
            assertEquals("Starting\n", a.shell("again"))
        }
        assertFalse(asked)
    }

    @Test fun newPhoneIsAskedOnce() {
        val tv = FakeTv(false, key); var asked = 0
        Adb.connect("127.0.0.1", tv.srv.localPort, key, "me@phone") { asked++ }.use { it.shell("x") }
        assertEquals(1, asked); assertTrue(tv.pub.endsWith(" me@phone\u0000"))
    }

    @Test fun failures() {
        try { Adb.connect("127.0.0.1", FakeTv(false, key, false).srv.localPort, key, "t"); fail() } catch (e: Adb.Failed) { assertEquals("denied", e.kind) }
        val free = ServerSocket(0).use { it.localPort }
        try { Adb.connect("127.0.0.1", free, key, "t"); fail() } catch (e: Adb.Failed) { assertEquals("refused", e.kind) }
    }

    /** Against Google's own adb: ADB_TEST_KEY is made by "adb keygen". */
    @Test fun publicKeyAsAdbWritesIt() {
        val path = System.getenv("ADB_TEST_KEY") ?: return
        val pem = File(path).readLines().filter { !it.startsWith("-") }.joinToString("")
        val k = Adb.decode(java.util.Base64.getDecoder().decode(pem))
        assertEquals(File("$path.pub").readText().substringBefore(' ').trim(), Adb.publicKey(k, "x").substringBefore(' '))
        File("$path.checked").writeText("ok")
    }

    @Test fun addresses() {
        assertEquals("192.168.0.105" to 5555, Adb.parseAddress(" ١٩٢.١٦٨.٠.١٠٥ "))
        assertEquals("192.168.0.105" to 4444, Adb.parseAddress("192.168.0.105:4444"))
        for (bad in listOf("", "192.168.0", "192.168.0.300", "a b", "192.168.0.1:x", "1.2.3.4;ls")) assertNull(bad, Adb.parseAddress(bad))
    }
}
