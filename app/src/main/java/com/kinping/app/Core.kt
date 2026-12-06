package com.kinping.app

import android.content.Context
import android.content.res.Configuration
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

/** Another KinPing device on the same Wi-Fi. [kind] is "phone" or "tablet". */
class Peer(
    val id: String,
    @Volatile var name: String,
    @Volatile var ip: String,
    @Volatile var lastSeen: Long,
    @Volatile var kind: String = "phone",
) {
    val online: Boolean get() = System.currentTimeMillis() - lastSeen < 20_000
}

/** What a call is about. Each kind has its own icon and default text. */
enum class CallKind(val id: String, val icon: Int, val title: String, val sub: String) {
    TEA("tea", R.drawable.ic_cup, "Tea's ready!", "Come and get it"),
    DINNER("dinner", R.drawable.ic_dinner, "Dinner's ready!", "Food on the table"),
    COME("come", R.drawable.ic_wave, "Come here, please!", "When you need them downstairs"),
    CUSTOM("custom", R.drawable.ic_chat, "", ""),
    TEST("test", R.drawable.ic_bell, "This is how a call sounds", "");

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: CUSTOM
    }
}

/** An incoming ring. */
data class Call(val fromName: String, val fromIp: String, val text: String, val callId: String, val kind: CallKind)

/** How this device behaves when it is rung. */
enum class RingMode(val id: String, val icon: Int, val label: String, val sub: String, val ringing: String) {
    LOUD("loud", R.drawable.ic_volume, "Sound and vibrate", "Loud alarm, even on silent", "Ringing out loud"),
    VIBRATE("vibrate", R.drawable.ic_vibrate, "Vibrate only", "Buzzes, no sound", "Vibrating, no sound"),
    SILENT("silent", R.drawable.ic_mute, "Silent", "Just a notification", "Silent call");

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: LOUD
    }
}

/** Saved settings: this device's id, name and ring mode, and the devices seen before. */
class Store(ctx: Context) {
    private val app = ctx.applicationContext
    private val p = app.getSharedPreferences("kinping", Context.MODE_PRIVATE)

    val myId: String
        get() = p.getString("id", null) ?: UUID.randomUUID().toString().also { p.edit().putString("id", it).apply() }

    var myName: String
        get() = p.getString("name", null) ?: (Build.MODEL ?: "Android device")
        set(v) { p.edit().putString("name", v.trim().take(40)).apply() }

    fun hasName() = p.contains("name")

    /** "tablet" on a large screen, otherwise "phone". */
    val myKind: String
        get() = if (app.resources.configuration.smallestScreenWidthDp >= 600 ||
            (app.resources.configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE
        ) "tablet" else "phone"

    var ringMode: RingMode
        get() = RingMode.of(p.getString("ringMode", null))
        set(v) { p.edit().putString("ringMode", v.id).apply() }

    /** Shows pretend devices so the screens can be tried without other phones. */
    var demo: Boolean
        get() = p.getBoolean("demo", false)
        set(v) { p.edit().putBoolean("demo", v).apply() }

    fun loadPeers(): List<Peer> = try {
        val arr = JSONArray(p.getString("peers", "[]"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Peer(o.getString("id"), o.getString("name"), o.getString("ip"), o.optLong("seen", 0), o.optString("kind", "phone"))
        }
    } catch (_: Exception) { emptyList() }

    fun savePeers(list: Collection<Peer>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("ip", it.ip).put("seen", it.lastSeen).put("kind", it.kind))
        }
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

    /** Real devices plus, when turned on, the demo ones; online first, then by name. */
    fun visible(store: Store): List<Peer> =
        (peers.values + (if (store.demo) Demo.peers() else emptyList()))
            .sortedWith(compareBy<Peer>({ !it.online }, { it.name.lowercase() }))

    fun find(store: Store, id: String): Peer? = visible(store).firstOrNull { it.id == id }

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
 * "On my way" a few seconds later; ringing the offline one fails, like a real switched-off device.
 */
object Demo {
    const val PREFIX = "demo:"

    fun peers(): List<Peer> {
        val now = System.currentTimeMillis()
        return listOf(
            Peer("demo-1", "Sam's Tab", "${PREFIX}1", now, "tablet"),
            Peer("demo-2", "Dad's Phone", "${PREFIX}2", now, "phone"),
            Peer("demo-3", "Living Room Tablet", "${PREFIX}3", now, "tablet"),
            Peer("demo-4", "Grandpa's Tablet", "${PREFIX}offline", now - 3 * 60 * 60 * 1000L, "tablet"),
        )
    }

    fun isDemo(p: Peer) = p.ip.startsWith(PREFIX)

    fun ring(ctx: Context, p: Peer, done: (Boolean) -> Unit) {
        val reachable = p.ip != "${PREFIX}offline"
        Hub.main.postDelayed({ done(reachable) }, 600)
        if (reachable) Hub.main.postDelayed({ Notifs.showReply(ctx.applicationContext, p.name, "On my way") }, 3500)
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

    fun ringMessage(store: Store, kind: CallKind, text: String): JSONObject = JSONObject()
        .put("t", "ring").put("fromId", store.myId).put("fromName", store.myName)
        .put("kind", kind.id).put("text", text).put("callId", UUID.randomUUID().toString())

    fun ackMessage(store: Store, text: String): JSONObject = JSONObject()
        .put("t", "ack").put("fromId", store.myId).put("fromName", store.myName).put("text", text)

    /** Rings [targets]; [done] gets the names that could not be reached. */
    fun ring(ctx: Context, store: Store, targets: List<Peer>, kind: CallKind, text: String, done: (List<String>) -> Unit) {
        if (targets.isEmpty()) { done(emptyList()); return }
        val msg = ringMessage(store, kind, text)
        var pending = targets.size
        val failed = mutableListOf<String>()
        for (p in targets) {
            val onResult: (Boolean) -> Unit = { ok ->
                if (!ok) failed += p.name
                pending--
                if (pending == 0) done(failed)
            }
            if (Demo.isDemo(p)) Demo.ring(ctx, p, onResult) else send(p.ip, msg, onResult)
        }
    }
}
