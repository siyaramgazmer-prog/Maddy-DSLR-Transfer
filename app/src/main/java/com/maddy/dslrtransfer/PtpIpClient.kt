package com.maddy.dslrtransfer

import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.provider.MediaStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random

data class PtpObject(val handle: Int, val format: Int, val size: Int, val name: String)

class PtpResult(val code: Int, val params: IntArray, val data: ByteArray)

class CanonPtpIp(private val context: Context) {

    companion object {
        const val PORT = 15740
        const val OP_OPEN_SESSION = 0x1002
        const val OP_GET_OBJECT_HANDLES = 0x1007
        const val OP_GET_OBJECT_INFO = 0x1008
        const val OP_GET_OBJECT = 0x1009
        const val OP_CANON_SET_REMOTE_MODE = 0x9114
        const val OP_CANON_SET_EVENT_MODE = 0x9115
        const val FORMAT_FOLDER = 0x3001
        const val ROOT = -1 // 0xFFFFFFFF
        val MEDIA_EXT = setOf("jpg", "jpeg", "cr2", "cr3", "mp4", "mov")
    }

    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private var netCallback: ConnectivityManager.NetworkCallback? = null
    private var cmdSocket: Socket? = null
    private var evtSocket: Socket? = null
    private lateinit var cmdOut: DataOutputStream
    private lateinit var cmdIn: DataInputStream
    private var txId = 0
    private var sessionId = 0
    private var host = "192.168.1.1"

    // Camera ke Wi-Fi se connect karta hai aur PTP/IP session khulta hai
    suspend fun connect() {
        close()
        val net = requestWifi()
            ?: throw IOException("Wi-Fi network nahi mila. Phone ko camera ke Wi-Fi se connect kariye, mobile data band rakhiye.")
        host = cameraHost(net)

        val cmd = net.socketFactory.createSocket()
        cmd.connect(InetSocketAddress(host, PORT), 8000)
        cmd.soTimeout = 15000
        cmdSocket = cmd
        cmdOut = DataOutputStream(cmd.getOutputStream())
        cmdIn = DataInputStream(cmd.getInputStream())

        // 1. Command channel init
        val guid = ByteArray(16).also { Random().nextBytes(it) }
        val name = "DSLRTransfer".toByteArray(Charsets.UTF_16LE) + byteArrayOf(0, 0)
        sendPacket(cmdOut, 1, guid + name)
        val (t1, p1) = readPacket(cmdIn)
        if (t1 != 2) {
            throw IOException("Camera ne connection reject kiya (type=$t1). Camera Connect app band kariye aur camera restart kariye.")
        }
        sessionId = ByteBuffer.wrap(p1, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int

        // 2. Event channel init (doosra connection)
        val evt = net.socketFactory.createSocket()
        evt.connect(InetSocketAddress(host, PORT), 8000)
        evt.soTimeout = 15000
        evtSocket = evt
        sendPacket(DataOutputStream(evt.getOutputStream()), 3, intLE(sessionId))
        val (t2, _) = readPacket(DataInputStream(evt.getInputStream()))
        if (t2 != 4) throw IOException("Event channel init fail (type=$t2)")

        // 3. PTP session open
        val open = transaction(OP_OPEN_SESSION, intArrayOf(1))
        if (open.code != 0x2001 && open.code != 0x201E) {
            throw IOException("OpenSession fail: 0x${open.code.toString(16)}")
        }

        // Canon EOS ke liye (fail ho to ignore)
        runCatching {
            transaction(OP_CANON_SET_REMOTE_MODE, intArrayOf(1))
            transaction(OP_CANON_SET_EVENT_MODE, intArrayOf(1))
        }
    }

    // Saari photo/video files ki list (folders ke andar bhi)
    fun listFiles(): List<PtpObject> {
        val out = mutableListOf<PtpObject>()
        val seen = HashSet<Int>()

        fun walk(parent: Int, depth: Int) {
            if (depth > 5) return
            for (h in getHandles(parent)) {
                if (!seen.add(h)) continue
                val info = getInfo(h) ?: continue
                if (info.format == FORMAT_FOLDER) walk(h, depth + 1) else out.add(info)
            }
        }

        walk(ROOT, 0)
        if (out.isEmpty()) {
            seen.clear()
            walk(0, 0)
        }
        return out
            .filter { it.name.substringAfterLast('.', "").lowercase() in MEDIA_EXT }
            .sortedBy { it.name }
    }

    fun download(handle: Int): ByteArray {
        val r = transaction(OP_GET_OBJECT, intArrayOf(handle))
        if (r.code != 0x2001) throw IOException("GetObject fail: 0x${r.code.toString(16)}")
        return r.data
    }

    fun close() {
        runCatching { cmdSocket?.close() }
        runCatching { evtSocket?.close() }
        cmdSocket = null
        evtSocket = null
        netCallback?.let { cb -> runCatching { cm.unregisterNetworkCallback(cb) } }
        netCallback = null
        txId = 0
    }

    // Wi-Fi network ko force karke pakadna (mobile data se bachne ke liye)
    private suspend fun requestWifi(): Network? {
        val deferred = CompletableDeferred<Network?>()
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                deferred.complete(network)
            }
            override fun onUnavailable() {
                deferred.complete(null)
            }
        }
        netCallback = cb
        cm.requestNetwork(request, cb, 15000)
        return withTimeoutOrNull(16000) { deferred.await() }
    }

    // Camera ka IP: Wi-Fi ka gateway (camera hi hota hai), nahi mila to fallback
    private fun cameraHost(net: Network): String {
        val lp: LinkProperties? = cm.getLinkProperties(net)
        val gw = lp?.routes?.firstNotNullOfOrNull { route ->
            (route.gateway as? Inet4Address)?.hostAddress?.takeIf { it != "0.0.0.0" }
        }
        return gw ?: "192.168.1.1"
    }

    private fun getHandles(parent: Int): IntArray {
        val r = transaction(OP_GET_OBJECT_HANDLES, intArrayOf(ROOT, 0, parent))
        if (r.code != 0x2001 || r.data.size < 4) return IntArray(0)
        val bb = ByteBuffer.wrap(r.data).order(ByteOrder.LITTLE_ENDIAN)
        val count = bb.int
        return IntArray(count) { bb.int }
    }

    private fun getInfo(handle: Int): PtpObject? {
        val r = transaction(OP_GET_OBJECT_INFO, intArrayOf(handle))
        if (r.code != 0x2001 || r.data.size < 53) return null
        val bb = ByteBuffer.wrap(r.data).order(ByteOrder.LITTLE_ENDIAN)
        bb.position(4)
        val format = bb.short.toInt() and 0xFFFF
        bb.position(8)
        val size = bb.int
        bb.position(52)
        val name = readPtpString(bb)
        return PtpObject(handle, format, size, name)
    }

    private fun readPtpString(bb: ByteBuffer): String {
        val n = bb.get().toInt() and 0xFF
        if (n == 0) return ""
        val chars = ByteArray(n * 2)
        bb.get(chars)
        return String(chars, Charsets.UTF_16LE).trimEnd('\u0000')
    }

    // Ek PTP operation bhejna aur reply lena
    private fun transaction(op: Int, params: IntArray = IntArray(0)): PtpResult {
        val id = txId++
        val bb = ByteBuffer.allocate(10 + params.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(1) // data phase info
        bb.putShort(op.toShort())
        bb.putInt(id)
        for (p in params) bb.putInt(p)
        sendPacket(cmdOut, 6, bb.array())

        val buf = ByteArrayOutputStream()
        while (true) {
            val (type, p) = readPacket(cmdIn)
            when (type) {
                9 -> { }
                10, 12 -> buf.write(p, 4, p.size - 4)
                7 -> {
                    val code = ByteBuffer.wrap(p, 0, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
                    val n = (p.size - 6) / 4
                    val respParams = IntArray(n) {
                        ByteBuffer.wrap(p, 6 + it * 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    }
                    return PtpResult(code, respParams, buf.toByteArray())
                }
                else -> throw IOException("Camera se unexpected packet type=$type")
            }
        }
    }

    private fun sendPacket(out: DataOutputStream, type: Int, payload: ByteArray) {
        val bb = ByteBuffer.allocate(8 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(8 + payload.size)
        bb.putInt(type)
        bb.put(payload)
        out.write(bb.array())
        out.flush()
    }

    private fun readPacket(inp: DataInputStream): Pair<Int, ByteArray> {
        val header = ByteArray(8)
        inp.readFully(header)
        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val len = bb.int
        val type = bb.int
        if (len < 8) throw IOException("Bad packet length: $len")
        val payload = ByteArray(len - 8)
        inp.readFully(payload)
        return type to payload
    }

    private fun intLE(v: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
}

// File ko phone ke Download/DSLRTransfer folder mein save karta hai (Android 10+)
fun saveToDownloads(context: Context, name: String, bytes: ByteArray): String {
    val ext = name.substringAfterLast('.', "").lowercase()
    val mime = when (ext) {
        "jpg", "jpeg" -> "image/jpeg"
        "mp4" -> "video/mp4"
        "mov" -> "video/quicktime"
        else -> "application/octet-stream"
    }
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, name)
        put(MediaStore.Downloads.MIME_TYPE, mime)
        put(MediaStore.Downloads.RELATIVE_PATH, "Download/DSLRTransfer")
        put(MediaStore.Downloads.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: throw IOException("Save nahi ho paya: $name")
    resolver.openOutputStream(uri)?.use { it.write(bytes) }
        ?: throw IOException("Output stream nahi mila")
    values.clear()
    values.put(MediaStore.Downloads.IS_PENDING, 0)
    resolver.update(uri, values, null, null)
    return name
}
