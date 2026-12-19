package com.maddy.dslrtransfer

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder

object CameraConnection {
    // Camera Wi-Fi mode mein aam taur par ye IP hota hai
    const val CAMERA_IP = "192.168.1.1"
    const val PTP_IP_PORT = 15740

    fun testConnection(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val wifiNetwork = cm.allNetworks.firstOrNull { net ->
            cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: return "Wi-Fi network nahi mila. Phone ko camera ke Wi-Fi se connect kariye."

        return try {
            // Wi-Fi network se hi socket banaiye, taaki traffic mobile data se na jaye
            val socket = wifiNetwork.socketFactory.createSocket()
            socket.connect(InetSocketAddress(CAMERA_IP, PTP_IP_PORT), 5000)
            socket.soTimeout = 5000

            val out = DataOutputStream(socket.getOutputStream())
            val input = DataInputStream(socket.getInputStream())

            out.write(buildInitCommandRequest())
            out.flush()

            // PTP/IP packet: length (4 bytes) + type (4 bytes) + baaki data
            val header = ByteArray(8)
            input.readFully(header)
            val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val length = bb.int
            val type = bb.int

            val body = ByteArray(maxOf(0, length - 8))
            input.readFully(body)
            socket.close()

            when (type) {
                2 -> "Connected! Camera ne handshake accept kar liya (ACK)."
                5 -> "Camera ne connection reject kiya (Init Fail). Camera Connect app band hai ya nahi, check kariye."
                else -> "Camera se unexpected reply: type=$type, length=$length"
            }
        } catch (e: Exception) {
            "Connection failed: ${e.javaClass.simpleName} - ${e.message}"
        }
    }

    private fun buildInitCommandRequest(): ByteArray {
        val name = "DSLRTransfer\u0000".toByteArray(Charsets.UTF_16LE)
        val guid = ByteArray(16).also { java.util.Random().nextBytes(it) }
        val total = 8 + 16 + name.size
        val bb = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(total)
        bb.putInt(1) // 1 = Init Command Request
        bb.put(guid)
        bb.put(name)
        return bb.array()
    }
}
