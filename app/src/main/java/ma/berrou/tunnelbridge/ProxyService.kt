package ma.berrou.tunnelbridge

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom

class ProxyService : Service() {
    private var server: Socks5ProxyServer? = null
    private var username = "pc"
    private var password = ""
    private var host = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startProxy()
            ACTION_STOP -> stopProxy()
            ACTION_STATUS_REQUEST -> sendStatus()
        }
        return START_NOT_STICKY
    }

    private fun startProxy() {
        if (server?.isRunning == true) {
            sendStatus()
            return
        }
        val localAddress = findHotspotAddress()
        if (localAddress == null) {
            broadcastError("لم أجد عنوان نقطة اتصال محلية. شغّل نقطة الاتصال ثم أعد المحاولة.")
            stopSelf()
            return
        }
        host = localAddress
        password = randomPassword()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, notification())
        val proxy = Socks5ProxyServer(host, PORT, username, password) { sendStatus() }
        server = proxy
        proxy.start(onStarted = { sendStatus() }, onError = { error ->
            broadcastError(error)
            stopProxy()
        })
    }

    private fun stopProxy() {
        server?.stop()
        server = null
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else stopForeground(true)
        sendStatus()
        stopSelf()
    }

    private fun sendStatus() {
        val intent = Intent(ACTION_STATUS).setPackage(packageName)
            .putExtra(EXTRA_RUNNING, server?.isRunning == true)
            .putExtra(EXTRA_HOST, host)
            .putExtra(EXTRA_PORT, PORT)
            .putExtra(EXTRA_USER, username)
            .putExtra(EXTRA_PASSWORD, password)
            .putExtra(EXTRA_CLIENTS, server?.clients?.get() ?: 0)
        sendBroadcast(intent)
    }

    private fun broadcastError(message: String) {
        sendBroadcast(Intent(ACTION_STATUS).setPackage(packageName).putExtra(EXTRA_ERROR, message))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Tunnel Bridge", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(): Notification {
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, ProxyService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder.setContentTitle("Tunnel Bridge يعمل")
            .setContentText("SOCKS5 متاح على $host:$PORT")
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .addAction(android.R.drawable.ic_media_pause, "إيقاف", stopIntent)
            .setOngoing(true)
            .build()
    }

    private fun findHotspotAddress(): String? {
        val candidates = mutableListOf<Pair<Int, String>>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val network = interfaces.nextElement()
                val name = network.name.lowercase()
                if (!network.isUp || network.isLoopback || name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("pdp")) continue
                val wifiLike = listOf("wlan", "ap", "swlan", "softap", "p2p").any { name.contains(it) }
                if (!wifiLike) continue
                val addresses = network.inetAddresses
                while (addresses.hasMoreElements()) {
                    val address = addresses.nextElement()
                    if (address !is Inet4Address || address.isLoopbackAddress || address.isLinkLocalAddress) continue
                    val raw = address.hostAddress ?: continue
                    val secondOctet = raw.split('.').getOrNull(1)?.toIntOrNull()
                    val isPrivate = raw.startsWith("192.168.") || raw.startsWith("10.") ||
                        (raw.startsWith("172.") && secondOctet != null && secondOctet in 16..31)
                    if (isPrivate) candidates += (if (raw.startsWith("192.168.")) 0 else 1) to raw
                }
            }
        } catch (_: Exception) {
            return null
        }
        return candidates.sortedBy { it.first }.firstOrNull()?.second
    }

    private fun randomPassword(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
        val random = SecureRandom()
        return buildString { repeat(12) { append(alphabet[random.nextInt(alphabet.length)]) } }
    }

    companion object {
        const val PORT = 1080
        const val ACTION_START = "ma.berrou.tunnelbridge.START"
        const val ACTION_STOP = "ma.berrou.tunnelbridge.STOP"
        const val ACTION_STATUS_REQUEST = "ma.berrou.tunnelbridge.STATUS"
        const val ACTION_STATUS = "ma.berrou.tunnelbridge.STATUS_RESULT"
        const val EXTRA_RUNNING = "running"
        const val EXTRA_HOST = "host"
        const val EXTRA_PORT = "port"
        const val EXTRA_USER = "user"
        const val EXTRA_PASSWORD = "password"
        const val EXTRA_CLIENTS = "clients"
        const val EXTRA_ERROR = "error"
        private const val CHANNEL_ID = "tunnel_bridge"
        private const val NOTIFICATION_ID = 8120
    }
}
