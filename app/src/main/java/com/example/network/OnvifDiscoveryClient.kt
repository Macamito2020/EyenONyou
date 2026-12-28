package com.example.network

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLDecoder
import java.util.UUID

data class DiscoveredOnvifCamera(
    val name: String,
    val ip: String,
    val port: Int,
    val protocol: String = "ONVIF",
    val xAddr: String = ""
)

/**
 * Performs real ONVIF WS-Discovery over local Wi-Fi using UDP multicast (239.255.255.250:3702).
 * Does not generate fake cameras when no ONVIF device responds.
 */
object OnvifDiscoveryClient {

    private const val MULTICAST_ADDRESS = "239.255.255.250"
    private const val MULTICAST_PORT = 3702
    private const val RECEIVE_TIMEOUT_MS = 650
    private const val TOTAL_SCAN_WINDOW_MS = 3500L

    suspend fun discover(context: Context): List<DiscoveredOnvifCamera> = withContext(Dispatchers.IO) {
        val discoveredByKey = LinkedHashMap<String, DiscoveredOnvifCamera>()
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = try {
            wifiManager?.createMulticastLock("eyeonyou_onvif_discovery")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
            null
        }

        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket().apply {
                soTimeout = RECEIVE_TIMEOUT_MS
                broadcast = true
            }

            val multicastInet = InetAddress.getByName(MULTICAST_ADDRESS)
            val probeMessages = listOf(
                buildProbeXml("dn:NetworkVideoTransmitter"),
                buildProbeXml("tds:Device")
            )

            for (probe in probeMessages) {
                val bytes = probe.toByteArray(Charsets.UTF_8)
                val packet = DatagramPacket(bytes, bytes.size, multicastInet, MULTICAST_PORT)
                try {
                    socket.send(packet)
                } catch (_: Exception) {
                    // Continue attempting remaining probe or receiving
                }
            }

            val buffer = ByteArray(8192)
            val deadline = System.currentTimeMillis() + TOTAL_SCAN_WINDOW_MS

            while (System.currentTimeMillis() < deadline) {
                try {
                    val responsePacket = DatagramPacket(buffer, buffer.size)
                    socket.receive(responsePacket)
                    val xml = String(responsePacket.data, responsePacket.offset, responsePacket.length, Charsets.UTF_8)
                    val senderIp = responsePacket.address?.hostAddress.orEmpty()
                    val parsed = parseProbeMatch(xml, senderIp)
                    if (parsed != null) {
                        val key = "${parsed.ip}:${parsed.port}"
                        val existing = discoveredByKey[key]
                        if (existing == null || (existing.xAddr.isBlank() && parsed.xAddr.isNotBlank())) {
                            discoveredByKey[key] = parsed
                        }
                    }
                } catch (_: SocketTimeoutException) {
                    // Keep listening until scan window expires
                } catch (_: Exception) {
                    break
                }
            }
        } catch (_: Exception) {
            // Network unavailable or multicast blocked on this interface
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
            try {
                if (multicastLock?.isHeld == true) {
                    multicastLock.release()
                }
            } catch (_: Exception) {
            }
        }

        discoveredByKey.values.toList()
    }

    private fun buildProbeXml(types: String): String {
        val messageId = "uuid:${UUID.randomUUID()}"
        return """<?xml version="1.0" encoding="UTF-8"?>
<e:Envelope xmlns:e="http://www.w3.org/2003/05/soap-envelope"
            xmlns:w="http://schemas.xmlsoap.org/ws/2004/08/addressing"
            xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery"
            xmlns:dn="http://www.onvif.org/ver10/network/wsdl"
            xmlns:tds="http://www.onvif.org/ver10/device/wsdl">
  <e:Header>
    <w:MessageID>$messageId</w:MessageID>
    <w:To e:mustUnderstand="true">urn:schemas-xmlsoap-org:ws:2005:04:discovery</w:To>
    <w:Action a:mustUnderstand="true" xmlns:a="http://www.w3.org/2003/05/soap-envelope">http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</w:Action>
  </e:Header>
  <e:Body>
    <d:Probe>
      <d:Types>$types</d:Types>
    </d:Probe>
  </e:Body>
</e:Envelope>"""
    }

    private fun parseProbeMatch(xml: String, fallbackIp: String): DiscoveredOnvifCamera? {
        return try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            parser.setInput(StringReader(xml))

            var xAddrsRaw = ""
            var scopesRaw = ""
            var currentTag = ""

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> currentTag = parser.name.orEmpty().lowercase()
                    XmlPullParser.TEXT -> {
                        val text = parser.text.orEmpty().trim()
                        if (text.isNotEmpty()) {
                            when (currentTag) {
                                "xaddrs" -> if (xAddrsRaw.isEmpty()) xAddrsRaw = text
                                "scopes" -> if (scopesRaw.isEmpty()) scopesRaw = text
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> currentTag = ""
                }
                eventType = parser.next()
            }

            if (xAddrsRaw.isBlank() && fallbackIp.isBlank()) return null

            val candidateXAddr = xAddrsRaw
                .split(Regex("\\s+"))
                .firstOrNull { addr ->
                    addr.startsWith("http://", ignoreCase = true) || addr.startsWith("https://", ignoreCase = true)
                }
                .orEmpty()

            val uri = candidateXAddr.takeIf { it.isNotBlank() }?.let { runCatching { URI(it) }.getOrNull() }
            val host = uri?.host?.takeIf { it.isNotBlank() } ?: fallbackIp
            if (host.isBlank()) return null

            val port = when {
                uri != null && uri.port > 0 -> uri.port
                uri?.scheme.equals("https", ignoreCase = true) -> 443
                else -> 80
            }

            val friendlyName = extractNameFromScopes(scopesRaw) ?: "Câmara ONVIF ($host)"

            DiscoveredOnvifCamera(
                name = friendlyName,
                ip = host,
                port = port,
                protocol = "ONVIF",
                xAddr = candidateXAddr.ifBlank { "http://$host:$port/onvif/device_service" }
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun extractNameFromScopes(scopes: String): String? {
        if (scopes.isBlank()) return null
        val tokens = scopes.split(Regex("\\s+"))
        val nameToken = tokens.firstOrNull { it.contains("/name/", ignoreCase = true) }
        val hwToken = tokens.firstOrNull { it.contains("/hardware/", ignoreCase = true) }

        val rawName = nameToken?.substringAfter("/name/")?.substringBefore("/")
        val rawHw = hwToken?.substringAfter("/hardware/")?.substringBefore("/")

        val decodedName = rawName?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }?.trim()
        val decodedHw = rawHw?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }?.trim()

        return when {
            !decodedName.isNullOrBlank() && !decodedHw.isNullOrBlank() && !decodedName.contains(decodedHw, ignoreCase = true) ->
                "$decodedName ($decodedHw)"
            !decodedName.isNullOrBlank() -> decodedName
            !decodedHw.isNullOrBlank() -> decodedHw
            else -> null
        }
    }
}
