package com.kinping.app

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Runs in the background (as a foreground service, so Android keeps it alive):
 * announces this device on the Wi-Fi, keeps the device list fresh and listens for rings.
 */
class IntercomService : Service() {

    companion object {
        const val ACTION_HELLO = "com.kinping.app.HELLO"

        fun start(ctx: Context, action: String? = null) {
            val i = Intent(ctx, IntercomService::class.java).setAction(action)
            try { ctx.startForegroundService(i) } catch (_: Exception) { }
        }
    }

    private lateinit var store: Store
    @Volatile private var running = true
    @Volatile private var dirty = false
    @Volatile private var udp: DatagramSocket? = null
    @Volatile private var tcp: ServerSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private val sched = Executors.newSingleThreadScheduledExecutor()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        Hub.load(this)
        Notifs.createChannels(this)
        goForeground()

        multicastLock = getSystemService(WifiManager::class.java)?.createMulticastLock("kinping")?.apply {
            setReferenceCounted(false); acquire()
        }
        thread(name = "udp") { udpLoop() }
        thread(name = "tcp") { tcpLoop() }
        sched.scheduleWithFixedDelay({
            sayHello()
            if (dirty) { dirty = false; store.savePeers(Hub.peers.values) }
            Hub.changed()
        }, 0, 5, TimeUnit.SECONDS)
    }

    private fun goForeground() {
        val n = Notifs.service(this, store.myName)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(Notifs.ID_SERVICE, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(Notifs.ID_SERVICE, n)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground() // also refreshes the name shown in the notification
        if (intent?.action == ACTION_HELLO) Net.io.execute { sayHello() }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        sched.shutdownNow()
        try { udp?.close() } catch (_: Exception) { }
        try { tcp?.close() } catch (_: Exception) { }
        try { multicastLock?.release() } catch (_: Exception) { }
        super.onDestroy()
    }

    // ---------- Discovery ----------

    private fun helloBytes(ask: Boolean): ByteArray = JSONObject()
        .put("t", "hello").put("id", store.myId).put("name", store.myName).put("kind", store.myKind).put("ask", ask)
        .toString().toByteArray(Charsets.UTF_8)

    private fun sayHello() {
        val s = udp ?: return
        val data = helloBytes(ask = true)
        for (addr in Net.broadcastAddresses()) {
            try { s.send(DatagramPacket(data, data.size, addr, Net.UDP_PORT)) } catch (_: Exception) { }
        }
    }

    private fun replyHello(to: InetAddress) {
        val s = udp ?: return
        val data = helloBytes(ask = false)
        try { s.send(DatagramPacket(data, data.size, to, Net.UDP_PORT)) } catch (_: Exception) { }
    }

    private fun udpLoop() {
        val buf = ByteArray(4096)
        while (running) {
            try {
                val s = DatagramSocket(null).apply {
                    reuseAddress = true; broadcast = true; bind(InetSocketAddress(Net.UDP_PORT))
                }
                udp = s
                while (running) {
                    val pk = DatagramPacket(buf, buf.size)
                    s.receive(pk)
                    val j = try { JSONObject(String(pk.data, 0, pk.length, Charsets.UTF_8)) } catch (_: Exception) { continue }
                    if (j.optString("t") != "hello") continue
                    val id = j.optString("id")
                    if (id.isEmpty() || id == store.myId) continue
                    val ip = pk.address?.hostAddress ?: continue
                    seen(id, j.optString("name", "Device"), ip, j.optString("kind", ""))
                    if (j.optBoolean("ask")) replyHello(pk.address)
                }
            } catch (_: Exception) {
                if (running) Thread.sleep(2000)
            }
        }
    }

    private fun seen(id: String, name: String, ip: String, kind: String = "") {
        val now = System.currentTimeMillis()
        val p = Hub.peers[id]
        if (p == null) {
            Hub.peers[id] = Peer(id, name, ip, now, kind.ifEmpty { "phone" })
            store.savePeers(Hub.peers.values)
            Hub.changed()
        } else {
            val changed = p.name != name || p.ip != ip || (kind.isNotEmpty() && p.kind != kind)
            val wasOffline = !p.online
            p.name = name; p.ip = ip; p.lastSeen = now
            if (kind.isNotEmpty()) p.kind = kind
            dirty = true
            if (changed) store.savePeers(Hub.peers.values)
            if (changed || wasOffline) Hub.changed()
        }
    }

    // ---------- Messages ----------

    private fun tcpLoop() {
        while (running) {
            try {
                val ss = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(Net.TCP_PORT)) }
                tcp = ss
                while (running) {
                    val c = ss.accept()
                    Net.io.execute { handle(c) }
                }
            } catch (_: Exception) {
                if (running) Thread.sleep(2000)
            }
        }
    }

    private fun handle(c: Socket) {
        try {
            c.use { s ->
                s.soTimeout = 5000
                val line = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8)).readLine() ?: return
                val j = JSONObject(line)
                val ip = s.inetAddress?.hostAddress ?: ""
                val fromId = j.optString("fromId")
                val fromName = j.optString("fromName", "Someone")
                if (fromId.isNotEmpty() && fromId != store.myId && ip.isNotEmpty()) seen(fromId, fromName, ip)

                when (j.optString("t")) {
                    "ring" -> {
                        val kind = CallKind.of(j.optString("kind", "custom"))
                        val text = j.optString("text").ifEmpty { kind.title.ifEmpty { "Come here, please!" } }
                        val call = Call(fromName, ip, text, j.optString("callId"), kind)
                        Hub.main.post { Alarm.start(this, call) }
                    }
                    "ack" -> Notifs.showReply(this, fromName, j.optString("text", "On my way"))
                }
                s.getOutputStream().apply { write("ok\n".toByteArray()); flush() }
            }
        } catch (_: Exception) { }
    }
}
