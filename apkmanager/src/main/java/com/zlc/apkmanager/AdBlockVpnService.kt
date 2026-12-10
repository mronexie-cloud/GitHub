package com.zlc.apkmanager

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.HttpURLConnection
import java.net.URL
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 一键去广告（无需电脑的方式）：
 * 建一个只接管"域名查询"的本地 VPN，把所有域名查询转给 AdGuard DNS
 * （和私人 DNS 填 dns.adguard-dns.com 用的是同一套去广告服务器）。
 * 网页、视频等其它流量完全不经过这里，不影响网速。
 */
class AdBlockVpnService : VpnService() {

    companion object {
        private const val TAG = "AdBlock"
        const val ACTION_STOP = "com.zlc.apkmanager.STOP_ADBLOCK"

        // AdGuard DNS 去广告服务器（dns.adguard-dns.com 对应的地址）
        private val UPSTREAMS = listOf("94.140.14.14", "94.140.15.15")

        private const val DOH_URL = "https://dns.adguard-dns.com/dns-query"
        private const val TUN_ADDRESS = "10.111.222.1"
        private const val FAKE_DNS = "10.111.222.2"

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running
    }

    private var tun: ParcelFileDescriptor? = null
    private var loop: Thread? = null
    private var workers: ExecutorService? = null
    @Volatile private var stopping = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "onStartCommand action=${intent?.action}")
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            stopSelf()
            return START_NOT_STICKY
        }
        if (tun == null) startVpn()
        return START_STICKY
    }

    private fun startVpn() {
        val builder = Builder()
            .setSession("APK管家 去广告")
            .addAddress(TUN_ADDRESS, 32)
            .addDnsServer(FAKE_DNS)
            .addRoute(FAKE_DNS, 32) // 只有发往这个假 DNS 地址的查询会进来
        runCatching { builder.addDisallowedApplication(packageName) }

        val fd = try {
            builder.establish()
        } catch (e: Exception) {
            Log.e(TAG, "establish failed", e)
            null
        }
        if (fd == null) {
            Log.w(TAG, "establish returned null")
            // 用户没有授权或授权被取消
            _running.value = false
            stopSelf()
            return
        }
        Log.i(TAG, "vpn established")
        tun = fd
        stopping = false
        workers = Executors.newFixedThreadPool(8)
        _running.value = true
        loop = Thread({ runLoop(fd) }, "adblock-dns").also { it.start() }
    }

    private fun runLoop(fd: ParcelFileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buffer = ByteArray(32767)
        while (!stopping) {
            val n = try {
                input.read(buffer)
            } catch (e: Exception) {
                break
            }
            if (n > 0) {
                val packet = buffer.copyOf(n)
                runCatching { workers?.execute { handle(packet, output) } }
            } else {
                try {
                    Thread.sleep(15)
                } catch (e: InterruptedException) {
                    break
                }
            }
        }
    }

    /** 处理一个 IPv4 / UDP 的域名查询包 */
    private fun handle(pkt: ByteArray, output: FileOutputStream) {
        if (pkt.size < 28) return
        if ((pkt[0].toInt() shr 4) and 0xF != 4) return          // 只处理 IPv4
        val ihl = (pkt[0].toInt() and 0xF) * 4
        if (pkt[9].toInt() and 0xFF != 17) return                // 只处理 UDP
        if (pkt.size < ihl + 8) return
        val srcPort = u16(pkt, ihl)
        val dstPort = u16(pkt, ihl + 2)
        if (dstPort != 53) return
        val udpLen = u16(pkt, ihl + 4)
        val end = minOf(pkt.size, ihl + udpLen)
        if (end <= ihl + 8) return
        val query = pkt.copyOfRange(ihl + 8, end)

        val answer = forward(query)
        Log.i(TAG, "query ${query.size}B -> ${answer?.size ?: "NO ANSWER"}")
        if (answer == null) return

        // 组装回复包：来源 / 目标 地址和端口对调
        val total = 20 + 8 + answer.size
        val out = ByteArray(total)
        out[0] = 0x45
        put16(out, 2, total)
        put16(out, 6, 0x4000)
        out[8] = 64
        out[9] = 17
        System.arraycopy(pkt, 16, out, 12, 4) // 新来源 = 原目标
        System.arraycopy(pkt, 12, out, 16, 4) // 新目标 = 原来源
        put16(out, 10, ipChecksum(out))
        put16(out, 20, dstPort)
        put16(out, 22, srcPort)
        put16(out, 24, 8 + answer.size)
        // UDP 校验和填 0，IPv4 允许不校验
        System.arraycopy(answer, 0, out, 28, answer.size)

        synchronized(output) {
            runCatching { output.write(out) }
        }
    }

    /**
     * 优先用加密的 DoH（https://dns.adguard-dns.com/dns-query），
     * 运营商拦截或篡改不了；失败再退回普通 DNS。
     * 本 App 自己不走 VPN，所以访问 dns.adguard-dns.com 不会绕回来。
     */
    private fun forward(query: ByteArray): ByteArray? = forwardDoh(query) ?: forwardUdp(query)

    private fun forwardDoh(query: ByteArray): ByteArray? = try {
        val conn = (URL(DOH_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("Content-Type", "application/dns-message")
            setRequestProperty("Accept", "application/dns-message")
        }
        conn.outputStream.use { it.write(query) }
        val code = conn.responseCode
        if (code == 200) conn.inputStream.use { it.readBytes() } else {
            Log.w(TAG, "doh http $code")
            null
        }
    } catch (e: Exception) {
        Log.w(TAG, "doh failed: $e")
        null
    }

    private fun forwardUdp(query: ByteArray): ByteArray? {
        for (server in UPSTREAMS) {
            try {
                DatagramSocket().use { socket ->
                    protect(socket) // 这个查询本身不能再走 VPN
                    socket.soTimeout = 4000
                    socket.send(DatagramPacket(query, query.size, InetAddress.getByName(server), 53))
                    val buf = ByteArray(4096)
                    val resp = DatagramPacket(buf, buf.size)
                    socket.receive(resp)
                    return buf.copyOf(resp.length)
                }
            } catch (e: SocketTimeoutException) {
                // 换下一个服务器
            } catch (e: Exception) {
                Log.w(TAG, "udp $server failed: $e")
            }
        }
        return null
    }

    private fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)

    private fun put16(b: ByteArray, i: Int, v: Int) {
        b[i] = (v shr 8).toByte()
        b[i + 1] = v.toByte()
    }

    private fun ipChecksum(b: ByteArray): Int {
        var sum = 0
        var i = 0
        while (i < 20) {
            sum += u16(b, i)
            i += 2
        }
        while (sum shr 16 != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        return sum.inv() and 0xFFFF
    }

    private fun stopVpn() {
        stopping = true
        loop?.interrupt()
        loop = null
        workers?.shutdownNow()
        workers = null
        runCatching { tun?.close() }
        tun = null
        _running.value = false
    }

    override fun onRevoke() {
        stopVpn()
        stopSelf()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }
}
