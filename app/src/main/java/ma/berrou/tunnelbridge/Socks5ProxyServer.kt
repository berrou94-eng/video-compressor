package ma.berrou.tunnelbridge

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/** Local RFC 1928 SOCKS5 TCP CONNECT server with RFC 1929 username/password auth. */
class Socks5ProxyServer(
    private val bindAddress: String,
    private val port: Int,
    private val username: String,
    private val password: String,
    private val onClientsChanged: () -> Unit
) {
    @Volatile var isRunning: Boolean = false
        private set
    val clients = AtomicInteger(0)
    private var listener: ServerSocket? = null
    private val workers = Executors.newCachedThreadPool()

    fun start(onStarted: () -> Unit, onError: (String) -> Unit) {
        Thread({
            try {
                val socket = ServerSocket()
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(InetAddress.getByName(bindAddress), port), 32)
                listener = socket
                isRunning = true
                onStarted()
                while (isRunning) {
                    val client = socket.accept()
                    workers.execute { handleClient(client) }
                }
            } catch (e: Exception) {
                if (isRunning) onError(e.message ?: "تعذّر فتح منفذ SOCKS5")
            } finally {
                isRunning = false
                listener?.close()
                listener = null
            }
        }, "socks5-listener").apply { isDaemon = true; start() }
    }

    fun stop() {
        isRunning = false
        try { listener?.close() } catch (_: Exception) { }
        workers.shutdownNow()
    }

    private fun handleClient(client: Socket) {
        var counted = false
        try {
            client.tcpNoDelay = true
            val input = DataInputStream(BufferedInputStream(client.getInputStream()))
            val output = DataOutputStream(BufferedOutputStream(client.getOutputStream()))
            if (input.readUnsignedByte() != 5) return
            val methodCount = input.readUnsignedByte()
            val methods = ByteArray(methodCount)
            input.readFully(methods)
            if (methods.none { (it.toInt() and 0xff) == 2 }) {
                output.write(byteArrayOf(5, 0xff.toByte())); output.flush(); return
            }
            output.write(byteArrayOf(5, 2)); output.flush()

            if (input.readUnsignedByte() != 1) return
            val userLength = input.readUnsignedByte()
            val userBytes = ByteArray(userLength); input.readFully(userBytes)
            val passLength = input.readUnsignedByte()
            val passBytes = ByteArray(passLength); input.readFully(passBytes)
            val ok = String(userBytes, Charsets.UTF_8) == username && String(passBytes, Charsets.UTF_8) == password
            output.write(byteArrayOf(1, if (ok) 0 else 1)); output.flush()
            if (!ok) return

            val version = input.readUnsignedByte()
            val command = input.readUnsignedByte()
            input.readUnsignedByte() // RSV
            val atyp = input.readUnsignedByte()
            if (version != 5 || command != 1) { reply(output, 7); return }
            val host = when (atyp) {
                1 -> ByteArray(4).also(input::readFully).joinToString(".") { (it.toInt() and 0xff).toString() }
                3 -> ByteArray(input.readUnsignedByte()).also(input::readFully).toString(Charsets.UTF_8)
                4 -> InetAddress.getByAddress(ByteArray(16).also(input::readFully)).hostAddress
                else -> { reply(output, 8); return }
            }
            val targetPort = input.readUnsignedShort()
            val remote = Socket()
            try {
                remote.connect(InetSocketAddress(host, targetPort), 12000)
                remote.tcpNoDelay = true
                reply(output, 0)
                clients.incrementAndGet(); onClientsChanged()
                counted = true
                relay(client, remote)
            } catch (_: Exception) {
                reply(output, 5)
            } finally {
                try { remote.close() } catch (_: Exception) { }
                if (counted) { clients.decrementAndGet(); onClientsChanged() }
            }
        } catch (_: Exception) {
            // Client closed or sent malformed data; close only this session.
        } finally {
            try { client.close() } catch (_: Exception) { }
        }
    }

    private fun reply(output: DataOutputStream, code: Int) {
        output.write(byteArrayOf(5, code.toByte(), 0, 1, 0, 0, 0, 0, 0, 0)); output.flush()
    }

    private fun relay(left: Socket, right: Socket) {
        val a = Thread { copy(left, right) }
        val b = Thread { copy(right, left) }
        a.isDaemon = true; b.isDaemon = true
        a.start(); b.start()
        try { a.join(); b.join() } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
    }

    private fun copy(source: Socket, destination: Socket) {
        try {
            val input = source.getInputStream()
            val output = destination.getOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                output.write(buffer, 0, count)
                output.flush()
            }
        } catch (_: Exception) { }
        finally {
            try { destination.shutdownOutput() } catch (_: Exception) { }
            try { source.close() } catch (_: Exception) { }
        }
    }
}
