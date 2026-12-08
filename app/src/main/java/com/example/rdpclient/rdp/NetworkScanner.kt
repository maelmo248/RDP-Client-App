package com.example.rdpclient.rdp

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max

/** Ordinateur trouvé sur le réseau local avec le Bureau à distance ouvert. */
data class DiscoveredHost(val ip: String, val name: String?, val port: Int = 3389)

/**
 * Recherche des PC acceptant le Bureau à distance sur le réseau local :
 * on teste le port 3389 de chaque adresse du réseau Wi-Fi, puis on demande son nom
 * au PC (requête NetBIOS, à laquelle Windows répond avec le nom de l'ordinateur).
 */
object NetworkScanner {

    private const val RDP_PORT = 3389
    private const val CONNECT_TIMEOUT_MS = 450
    private const val PARALLEL = 64
    private const val MAX_HOSTS = 1024

    class NoLocalNetwork : Exception()

    /** Adresse IPv4 du téléphone sur le Wi-Fi (ou Ethernet) et longueur du préfixe réseau. */
    fun localNetwork(context: Context): Pair<Inet4Address, Int>? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val isLan = { caps: NetworkCapabilities? ->
            caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        }
        var props: LinkProperties? = null
        val active = cm.activeNetwork
        if (active != null && isLan(cm.getNetworkCapabilities(active))) {
            props = cm.getLinkProperties(active)
        } else {
            // Un VPN peut être le réseau actif : on cherche le Wi-Fi derrière.
            @Suppress("DEPRECATION")
            for (n in cm.allNetworks) {
                if (isLan(cm.getNetworkCapabilities(n))) {
                    props = cm.getLinkProperties(n); break
                }
            }
        }
        val link = props?.linkAddresses?.firstOrNull {
            it.address is Inet4Address && !it.address.isLoopbackAddress && !it.address.isLinkLocalAddress
        } ?: return null
        return (link.address as Inet4Address) to link.prefixLength
    }

    private fun toInt(a: Inet4Address): Int =
        a.address.fold(0) { acc, b -> (acc shl 8) or (b.toInt() and 0xFF) }

    private fun toIp(v: Int) = "${(v ushr 24) and 0xFF}.${(v ushr 16) and 0xFF}.${(v ushr 8) and 0xFF}.${v and 0xFF}"

    /** Adresses à tester : tout le sous-réseau (limité à 1024 adresses autour du téléphone). */
    fun candidates(own: Inet4Address, prefix: Int): List<String> {
        val p = max(prefix, 22).coerceAtMost(30)
        val mask = if (p == 0) 0 else (-1 shl (32 - p))
        val ip = toInt(own)
        val network = ip and mask
        val broadcast = network or mask.inv()
        val list = ArrayList<String>()
        var v = network + 1
        while (v < broadcast && list.size < MAX_HOSTS) {
            if (v != ip) list += toIp(v)
            v++
        }
        return list
    }

    /**
     * Lance la recherche. [onProgress] et [onFound] sont appelés sur le thread principal.
     * @throws NoLocalNetwork si le téléphone n'est pas connecté à un Wi-Fi.
     */
    suspend fun scan(
        context: Context,
        onProgress: (done: Int, total: Int) -> Unit,
        onFound: (DiscoveredHost) -> Unit,
    ) {
        val (own, prefix) = localNetwork(context) ?: throw NoLocalNetwork()
        val hosts = candidates(own, prefix)
        val done = AtomicInteger(0)
        val semaphore = Semaphore(PARALLEL)
        withContext(Dispatchers.Main) { onProgress(0, hosts.size) }
        coroutineScope {
            hosts.map { ip ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        if (isRdpOpen(ip)) {
                            val host = DiscoveredHost(ip, resolveName(ip))
                            withContext(Dispatchers.Main) { onFound(host) }
                        }
                        val n = done.incrementAndGet()
                        if (n % 8 == 0 || n == hosts.size) {
                            withContext(Dispatchers.Main) { onProgress(n, hosts.size) }
                        }
                    }
                }
            }.awaitAll()
        }
    }

    private fun isRdpOpen(ip: String): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(ip, RDP_PORT), CONNECT_TIMEOUT_MS); true }
    } catch (_: Exception) {
        false
    }

    private fun resolveName(ip: String): String? {
        netbiosName(ip)?.let { return it }
        return try {
            val name = InetAddress.getByName(ip).canonicalHostName
            if (name == ip) null else name.substringBefore('.').ifBlank { null }
        } catch (_: Exception) {
            null
        }
    }

    /** Demande son nom NetBIOS au PC (port UDP 137). Windows répond avec le nom de l'ordinateur. */
    private fun netbiosName(ip: String): String? {
        val query = ByteArray(50)
        query[0] = 0x52; query[1] = 0x44          // identifiant de transaction
        query[5] = 1                               // 1 question
        query[12] = 0x20                           // nom encodé de 32 caractères
        // Nom "*" complété de zéros, encodage NetBIOS (chaque demi-octet + 'A')
        query[13] = 'C'.code.toByte(); query[14] = 'K'.code.toByte()
        for (i in 15 until 45) query[i] = 'A'.code.toByte()
        query[45] = 0
        query[47] = 0x21                           // type NBSTAT
        query[49] = 0x01                           // classe IN
        return try {
            DatagramSocket().use { socket ->
                socket.soTimeout = 800
                socket.send(DatagramPacket(query, query.size, InetAddress.getByName(ip), 137))
                val buf = ByteArray(1024)
                val packet = DatagramPacket(buf, buf.size)
                socket.receive(packet)
                if (packet.length < 57) return null
                val count = buf[56].toInt() and 0xFF
                for (i in 0 until count) {
                    val off = 57 + i * 18
                    if (off + 18 > packet.length) break
                    val suffix = buf[off + 15].toInt() and 0xFF
                    val group = (buf[off + 16].toInt() and 0x80) != 0
                    if (suffix == 0 && !group) {
                        return String(buf, off, 15, Charsets.US_ASCII).trim().ifBlank { null }
                    }
                }
                null
            }
        } catch (_: Exception) {
            null
        }
    }
}
