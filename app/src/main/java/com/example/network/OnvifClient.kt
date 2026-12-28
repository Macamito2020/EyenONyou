package com.example.network

import android.util.Base64
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

sealed interface OnvifConnectResult {
    data class Success(
        val deviceName: String,
        val rtspUrl: String,
        val mediaXAddr: String,
        val usedAuth: Boolean
    ) : OnvifConnectResult

    data class AuthRequired(val message: String) : OnvifConnectResult
    data class Error(val message: String) : OnvifConnectResult
}

/**
 * Lightweight ONVIF SOAP client using OkHttp.
 * Only sends WS-Security credentials explicitly provided by the user — never attempts password guessing.
 */
object OnvifClient {

    private val SOAP_MEDIA_TYPE = "application/soap+xml; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    fun isValidHttpUrl(url: String): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        return (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
    }

    fun isValidRtspOrHost(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return false
        return if (trimmed.contains("://")) {
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            (scheme == "rtsp" || scheme == "rtsps" || scheme == "http" || scheme == "https") &&
                !uri.host.isNullOrBlank()
        } else {
            // Basic hostname / IPv4 validation
            Regex("^[a-zA-Z0-9._-]+$").matches(trimmed)
        }
    }

    suspend fun probeAndGetRtspUri(
        xAddr: String,
        fallbackHost: String,
        fallbackPort: Int = 554,
        username: String? = null,
        password: String? = null
    ): OnvifConnectResult = withContext(Dispatchers.IO) {
        val targetDeviceUrl = if (isValidHttpUrl(xAddr)) xAddr.trim()
        else "http://${fallbackHost.trim()}:$fallbackPort/onvif/device_service"

        if (!isValidHttpUrl(targetDeviceUrl)) {
            return@withContext OnvifConnectResult.Error("Endereço ONVIF inválido.")
        }

        val hasExplicitCreds = !username.isNullOrBlank()

        // Step 1: Query GetCapabilities (discover Media service URL and check if auth is required)
        val capabilitiesBody = buildSoapEnvelope(
            bodyXml = """<tds:GetCapabilities xmlns:tds="http://www.onvif.org/ver10/device/wsdl"><tds:Category>Media</tds:Category></tds:GetCapabilities>""",
            username = username.takeIf { hasExplicitCreds },
            password = password.takeIf { hasExplicitCreds }
        )

        val capResponse = executeSoap(targetDeviceUrl, capabilitiesBody)
            ?: return@withContext OnvifConnectResult.Error("Sem resposta da câmara ONVIF.")

        if (capResponse.requiresAuth) {
            return@withContext OnvifConnectResult.AuthRequired(
                if (hasExplicitCreds) {
                    "Utilizador ou palavra-passe incorretos. Verifique as credenciais."
                } else {
                    "Esta câmara pede utilizador e palavra-passe para ligar."
                }
            )
        }

        val mediaXAddr = parseFirstTagText(capResponse.body, listOf("xaddr")).takeIf {
            it != null && isValidHttpUrl(it)
        } ?: targetDeviceUrl.replace("/device_service", "/media_service")

        // Step 2: Optionally read device model name (best-effort)
        var modelName = ""
        val infoBody = buildSoapEnvelope(
            bodyXml = """<tds:GetDeviceInformation xmlns:tds="http://www.onvif.org/ver10/device/wsdl"/>""",
            username = username.takeIf { hasExplicitCreds },
            password = password.takeIf { hasExplicitCreds }
        )
        val infoResponse = executeSoap(targetDeviceUrl, infoBody)
        if (infoResponse != null && !infoResponse.requiresAuth && infoResponse.code in 200..299) {
            val mfg = parseFirstTagText(infoResponse.body, listOf("manufacturer")).orEmpty()
            val model = parseFirstTagText(infoResponse.body, listOf("model")).orEmpty()
            modelName = listOf(mfg, model).filter { it.isNotBlank() }.joinToString(" ").trim()
        }

        // Step 3: GetProfiles
        val profilesBody = buildSoapEnvelope(
            bodyXml = """<trt:GetProfiles xmlns:trt="http://www.onvif.org/ver10/media/wsdl"/>""",
            username = username.takeIf { hasExplicitCreds },
            password = password.takeIf { hasExplicitCreds }
        )
        val profilesResponse = executeSoap(mediaXAddr, profilesBody)
            ?: return@withContext OnvifConnectResult.Error("Não foi possível obter perfis de vídeo da câmara.")

        if (profilesResponse.requiresAuth) {
            return@withContext OnvifConnectResult.AuthRequired(
                if (hasExplicitCreds) {
                    "Credenciais recusadas ao aceder ao vídeo da câmara."
                } else {
                    "Esta câmara exige utilizador e palavra-passe para obter o vídeo RTSP."
                }
            )
        }

        val profileToken = parseFirstProfileToken(profilesResponse.body)
        if (profileToken.isNullOrBlank()) {
            return@withContext OnvifConnectResult.Error("Nenhum perfil de vídeo ONVIF encontrado.")
        }

        // Step 4: GetStreamUri (RTSP)
        val safeToken = escapeXml(profileToken)
        val streamUriBody = buildSoapEnvelope(
            bodyXml = """
                <trt:GetStreamUri xmlns:trt="http://www.onvif.org/ver10/media/wsdl"
                                  xmlns:tt="http://www.onvif.org/ver10/schema">
                  <trt:StreamSetup>
                    <tt:Stream>RTP-Unicast</tt:Stream>
                    <tt:Transport><tt:Protocol>RTSP</tt:Protocol></tt:Transport>
                  </trt:StreamSetup>
                  <trt:ProfileToken>$safeToken</trt:ProfileToken>
                </trt:GetStreamUri>
            """.trimIndent(),
            username = username.takeIf { hasExplicitCreds },
            password = password.takeIf { hasExplicitCreds }
        )

        val streamResponse = executeSoap(mediaXAddr, streamUriBody)
            ?: return@withContext OnvifConnectResult.Error("Falha ao pedir endereço RTSP à câmara.")

        if (streamResponse.requiresAuth) {
            return@withContext OnvifConnectResult.AuthRequired("Credenciais necessárias para obter o endereço RTSP.")
        }

        val rawRtspUri = parseFirstTagText(streamResponse.body, listOf("uri")).orEmpty()
        if (rawRtspUri.isBlank() || !rawRtspUri.startsWith("rtsp", ignoreCase = true)) {
            return@withContext OnvifConnectResult.Error("A câmara não devolveu um endereço RTSP válido.")
        }

        OnvifConnectResult.Success(
            deviceName = modelName,
            rtspUrl = rawRtspUri,
            mediaXAddr = mediaXAddr,
            usedAuth = hasExplicitCreds
        )
    }

    suspend fun testTcpReachability(host: String, port: Int, timeoutMs: Int = 2500): Boolean =
        withContext(Dispatchers.IO) {
            val cleanHost = host.trim()
            if (cleanHost.isEmpty() || port !in 1..65535) return@withContext false
            var socket: Socket? = null
            try {
                socket = Socket()
                socket.connect(InetSocketAddress(cleanHost, port), timeoutMs)
                true
            } catch (_: Exception) {
                false
            } finally {
                try {
                    socket?.close()
                } catch (_: Exception) {
                }
            }
        }

    fun extractHostAndPort(url: String, defaultPort: Int = 554): Pair<String, Int>? {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return null
        return if (trimmed.contains("://")) {
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else defaultPort
            host to port
        } else {
            val parts = trimmed.split(":")
            val host = parts[0].trim()
            if (host.isEmpty()) return null
            val port = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..65535 } ?: defaultPort
            host to port
        }
    }

    private data class SoapResponse(val code: Int, val body: String, val requiresAuth: Boolean)

    private fun executeSoap(url: String, soapXml: String): SoapResponse? {
        return try {
            val request = Request.Builder()
                .url(url)
                .post(soapXml.toRequestBody(SOAP_MEDIA_TYPE))
                .build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                val faultAuth = body.contains("NotAuthorized", ignoreCase = true) ||
                    body.contains("FailedAuthentication", ignoreCase = true) ||
                    body.contains("ter:NotAuthorized", ignoreCase = true) ||
                    body.contains("InvalidSecurityToken", ignoreCase = true)
                val requiresAuth = response.code == 401 || response.code == 403 || faultAuth
                SoapResponse(response.code, body, requiresAuth)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun buildSoapEnvelope(
        bodyXml: String,
        username: String?,
        password: String?
    ): String {
        val headerXml = if (!username.isNullOrBlank()) {
            buildWsSecurityHeader(username, password.orEmpty())
        } else {
            ""
        }

        return """<?xml version="1.0" encoding="UTF-8"?>
<s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope">
  <s:Header>$headerXml</s:Header>
  <s:Body>$bodyXml</s:Body>
</s:Envelope>"""
    }

    private fun buildWsSecurityHeader(username: String, password: String): String {
        val nonceBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val nonceB64 = Base64.encodeToString(nonceBytes, Base64.NO_WRAP)

        val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val created = dateFormat.format(Date())

        val sha1 = MessageDigest.getInstance("SHA-1")
        sha1.update(nonceBytes)
        sha1.update(created.toByteArray(Charsets.UTF_8))
        sha1.update(password.toByteArray(Charsets.UTF_8))
        val digestB64 = Base64.encodeToString(sha1.digest(), Base64.NO_WRAP)

        val safeUser = escapeXml(username)
        return """
    <Security s:mustUnderstand="1" xmlns="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-secext-1.0.xsd">
      <UsernameToken>
        <Username>$safeUser</Username>
        <Password Type="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-username-token-profile-1.0#PasswordDigest">$digestB64</Password>
        <Nonce EncodingType="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-soap-message-security-1.0#Base64Binary">$nonceB64</Nonce>
        <Created xmlns="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-utility-1.0.xsd">$created</Created>
      </UsernameToken>
    </Security>"""
    }

    private fun parseFirstTagText(xml: String, targetLocalNames: List<String>): String? {
        return try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            parser.setInput(StringReader(xml))

            val lowerTargets = targetLocalNames.map { it.lowercase() }.toSet()
            var current = ""
            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> current = parser.name.orEmpty().lowercase()
                    XmlPullParser.TEXT -> {
                        if (current in lowerTargets) {
                            val text = parser.text.orEmpty().trim()
                            if (text.isNotEmpty()) return text
                        }
                    }
                    XmlPullParser.END_TAG -> current = ""
                }
                eventType = parser.next()
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun parseFirstProfileToken(xml: String): String? {
        return try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            parser.setInput(StringReader(xml))

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG && parser.name.equals("Profiles", ignoreCase = true)) {
                    val token = parser.getAttributeValue(null, "token")
                    if (!token.isNullOrBlank()) return token
                }
                eventType = parser.next()
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun escapeXml(value: String): String =
        value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
}
