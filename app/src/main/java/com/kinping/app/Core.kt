package com.kinping.app

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors

/** Another KinPing device on the same Wi-Fi. */
class Peer(val id: String, @Volatile var name: String, @Volatile var ip: String, @Volatile var lastSeen: Long) {
    val online: Boolean get() = System.currentTimeMillis() - lastSeen < 20_000
}

/** An incoming ring. */
data class Call(val fromName: String, val fromIp: String, val text: String, val callId: String)

/** Saved settings: this device's id and name, and the devices seen before. */
class Store(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("kinping", Context.MODE_PRIVATE)

    val myId: String
        get() = p.getString("id", null) ?: UUID.randomUUID().toString().also { p.edit().putString("id", it).apply() }

    var myName: String
        get() = p.getString("name", null) ?: (Build.MODEL ?: "Android device")
        set(v) { p.edit().putString("name", v.trim().take(40)).apply() }

    fun hasName() = p.contains("name")

    var askedBattery: Boolean
        get() = p.getBoolean("askedBattery", false)
        set(v) { p.edit().putBoolean("askedBattery", v).apply() }

    /** Shows pretend devices so the screens can be tried without other phones. */
    var demo: Boolean
        get() = p.getBoolean("demo", false)
        set(v) { p.edit().putBoolean("demo", v).apply() }

    fun loadPeers(): List<Peer> = try {
        val arr = JSONArray(p.getString("peers", "[]"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Peer(o.getString("id"), o.getString("name"), o.getString("ip"), o.optLong("seen", 0))
        }
    } catch (_: Exception) { emptyList() }

    fun savePeers(list: Collection<Peer>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("ip", it.ip).put("seen", it.lastSeen)) }
        p.edit().putString("peers", arr.toString()).apply()
    }
}

/** In-process shared state between the background service and the screens. */
object Hub {
    val main = Handler(Looper.getMainLooper())
    val peers = ConcurrentHashMap<String, Peer>()
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    @Volatile private var loaded = false

    @Synchronized fun load(ctx: Context) {
        if (loaded) return
        Store(ctx).loadPeers().forEach { peers[it.id] = it }
        loaded = true
    }

    fun forget(ctx: Context, id: String) {
        peers.remove(id)
        Store(ctx).savePeers(peers.values)
        changed()
    }

    fun listen(l: () -> Unit) { listeners += l }
    fun unlisten(l: () -> Unit) { listeners -= l }
    fun changed() { main.post { listeners.forEach { it() } } }
}

/**
 * Pretend devices for trying out the screens. Ringing an online one "works" and it answers
 * "On my way!" a few seconds later; ringing the offline one fails, like a real switched-off device.
 */
object Demo {
    const val PREFIX = "demo:"

    fun peers(): List<Peer> {
        val now = System.currentTimeMillis()
        return listOf(
            Peer("demo-1", "Sam's Tab", "${PREFIX}1", now),
            Peer("demo-2", "Dad's Phone", "${PREFIX}2", now),
            Peer("demo-3", "Living Room Tablet", "${PREFIX}3", now),
            Peer("demo-4", "Grandpa's Tablet", "${PREFIX}offline", now - 3 * 60 * 60 * 1000L),
        )
    }

    fun isDemo(p: Peer) = p.ip.startsWith(PREFIX)

    fun ring(ctx: Context, p: Peer, done: (Boolean) -> Unit) {
        val reachable = p.ip != "${PREFIX}offline"
        Hub.main.postDelayed({ done(reachable) }, 600)
        if (reachable) Hub.main.postDelayed({ Notifs.showReply(ctx.applicationContext, p.name, "On my way! 👍") }, 3500)
    }
}

/** Network helpers. Discovery uses UDP broadcast; messages use one short TCP connection each. */
object Net {
    const val UDP_PORT = 47811
    const val TCP_PORT = 47812
    val io = Executors.newCachedThreadPool()

    fun broadcastAddresses(): List<InetAddress> {
        val out = mutableListOf<InetAddress>()
        try {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().forEach { ni ->
                if (!ni.isUp || ni.isLoopback) return@forEach
                ni.interfaceAddresses.forEach { ia -> ia.broadcast?.let { out += it } }
            }
        } catch (_: Exception) { }
        out += InetAddress.getByName("255.255.255.255")
        return out.distinct()
    }

    /** Sends one message; true if the other device confirmed it got it. Call off the main thread. */
    fun sendBlocking(ip: String, msg: JSONObject): Boolean = try {
        Socket().use { s ->
            s.connect(InetSocketAddress(ip, TCP_PORT), 4000)
            s.soTimeout = 5000
            val w = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
            w.write(msg.toString()); w.write("\n"); w.flush()
            BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8)).readLine() == "ok"
        }
    } catch (_: Exception) { false }

    fun send(ip: String, msg: JSONObject, done: ((Boolean) -> Unit)? = null) {
        io.execute {
            var ok = sendBlocking(ip, msg)
            if (!ok) { Thread.sleep(700); ok = sendBlocking(ip, msg) } // one retry: Wi-Fi may be waking up
            done?.let { cb -> Hub.main.post { cb(ok) } }
        }
    }

    fun ringMessage(store: Store, text: String): JSONObject = JSONObject()
        .put("t", "ring").put("fromId", store.myId).put("fromName", store.myName)
        .put("text", text).put("callId", UUID.randomUUID().toString())

    fun ackMessage(store: Store, text: String): JSONObject = JSONObject()
        .put("t", "ack").put("fromId", store.myId).put("fromName", store.myName).put("text", text)
}
