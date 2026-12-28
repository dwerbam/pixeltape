package com.dwerbam.pixeltape.net

import com.dwerbam.pixeltape.data.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.*

/** La UI pregunta y, si acepta, fija la huella. */
class CertChallengeException(
    val host: String,
    val subject: String,
    val issuer: String,
    val notAfterMillis: Long,
    val sha256: String,
    cause: Throwable? = null
) : IOException("Certificado no verificado para $host", cause)

class HttpStatusException(val status: Int, msg: String) : IOException(msg)

/** WebDAV (OkHttp) con pinning por host confirmado. */
class WebDavClient(
    private val pinsProvider: () -> Map<String, String>,
    private val pinConsumer: (String, String) -> Unit
) {
    private fun sha256Hex(cert: X509Certificate): String {
        val d = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        return d.joinToString("") { "%02x".format(it) }
    }

    private class SystemTm : X509TrustManager {
        private val delegate: X509TrustManager by lazy {
            val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            tmf.init(null as java.security.KeyStore?)
            tmf.trustManagers.firstOrNull { it is X509TrustManager } as X509TrustManager
        }
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) =
            delegate.checkServerTrusted(chain, authType)
        override fun getAcceptedIssuers(): Array<X509Certificate> = delegate.acceptedIssuers ?: emptyArray()
    }

    private fun clientForHost(host: String, captured: MutableList<X509Certificate>): OkHttpClient {
        val pinned = pinsProvider()[host.lowercase()]
        val tm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull() ?: throw CertificateException("Sin certificado")
                captured.clear(); captured.add(leaf)
                if (pinned != null) {
                    if (!sha256Hex(leaf).equals(pinned, ignoreCase = true)) {
                        throw CertificateException("Certificado distinto al fijado para $host")
                    }
                    return
                }
                SystemTm().checkServerTrusted(chain, authType)
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(null, arrayOf<TrustManager>(tm), null)
        val verifier = HostnameVerifier { hostname, session ->
            if (pinsProvider()[host.lowercase()] != null) true
            else {
                try {
                    val cn = session.peerCertificates.firstOrNull() as? X509Certificate
                    val dnsAlt = cn?.subjectAlternativeNames?.firstOrNull { it[0] == 7 }?.get(1) as? String
                    val cnName = cn?.subjectX500Principal?.name?.split(",")?.firstOrNull { it.trim().startsWith("CN=") }?.substringAfter("=")?.trim()
                    val expected = (dnsAlt ?: cnName ?: return@HostnameVerifier false).lowercase()
                    val h = (hostname ?: host).lowercase()
                    h == expected || (expected.startsWith("*.") && h.endsWith(expected.substring(1)) && h.count { it == '.' } == expected.count { it == '.' })
                } catch (e: Exception) { false }
            }
        }
        return OkHttpClient.Builder()
            .sslSocketFactory(ctx.socketFactory, tm)
            .hostnameVerifier(verifier)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .protocols(listOf(Protocol.HTTP_1_1))
            .build()
    }

    private fun challengeOf(host: String, captured: List<X509Certificate>, e: Exception): CertChallengeException? {
        val leaf = captured.firstOrNull() ?: return null
        return CertChallengeException(
            host = host,
            subject = leaf.subjectX500Principal.name,
            issuer = leaf.issuerX500Principal.name,
            notAfterMillis = leaf.notAfter?.time ?: 0L,
            sha256 = sha256Hex(leaf),
            cause = e
        )
    }

    fun encPath(p: String): String =
        p.split("/").filter { it.isNotEmpty() }.joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    fun urlFor(src: Source, remotePath: String): String {
        val base = src.url.trimEnd('/')
        val rel = encPath(remotePath)
        return if (rel.isEmpty()) "$base/" else "$base/$rel"
    }

    fun authHeader(src: Source): String {
        val raw = "${src.user}:${src.pass}"
        return "Basic " + android.util.Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
    }

    /** PROPFIND Depth:1. */
    suspend fun list(src: Source, remotePath: String): List<RemoteEntry> {
        val url = urlFor(src, remotePath)
        val host = URL(url).host
        val captured = mutableListOf<X509Certificate>()
        val client = clientForHost(host, captured)
        val bodyXml = """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:displayname/><d:resourcetype/><d:getcontentlength/></d:prop></d:propfind>"""
        val req = Request.Builder().url(url)
            .header("Authorization", authHeader(src))
            .header("Depth", "1")
            .header("Content-Type", "application/xml; charset=utf-8")
            .method("PROPFIND", bodyXml.toRequestBody("application/xml".toMediaType()))
            .build()
        try {
            client.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) throw HttpStatusException(resp.code, "Credenciales rechazadas (HTTP ${resp.code})")
                if (!resp.isSuccessful) throw HttpStatusException(resp.code, "HTTP ${resp.code} al listar $remotePath")
                val xml = resp.body?.string() ?: ""
                return parseDav(xml, remotePath)
            }
        } catch (e: CertChallengeException) { throw e }
        catch (e: Exception) {
            if (e is SSLHandshakeException || e.cause is CertificateException) {
                throw challengeOf(host, captured, e) ?: e
            }
            throw e
        }
    }

    private fun parseDav(xml: String, basePath: String): List<RemoteEntry> {
        val out = mutableListOf<RemoteEntry>()
        return try {
            val factory = XmlPullParserFactory.newInstance()
            factory.isNamespaceAware = true
            val parser = factory.newPullParser()
            parser.setInput(xml.reader())
            var href: String? = null
            var displayName: String? = null
            var isDir = false
            var len: Long? = null
            var ev = parser.eventType
            fun flush() {
                val h = href ?: return
                val decoded = runCatching { java.net.URLDecoder.decode(h, "UTF-8") }.getOrDefault(h)
                val pathOnly = runCatching { URL(decoded).path }.getOrDefault(decoded)
                val baseNorm = "/" + basePath.trim('/')
                val thisNorm = "/" + pathOnly.trim('/')
                if (thisNorm.equals(baseNorm, ignoreCase = true)) { href = null; displayName = null; isDir = false; len = null; return }
                val name = displayName?.takeIf { it.isNotBlank() }
                    ?: pathOnly.trimEnd('/').substringAfterLast('/')
                if (name.isBlank()) { href = null; return }
                out.add(RemoteEntry(
                    name = name,
                    remotePath = pathOnly.trimEnd('/').ifBlank { "/" },
                    fullPath = pathOnly,
                    isDir = isDir,
                    size = len,
                    ext = extOf(name)
                ))
                href = null; displayName = null; isDir = false; len = null
            }
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> when (parser.name?.substringAfter(':')?.lowercase()) {
                        "response" -> { /* nuevo recurso */ }
                        "href" -> href = parser.nextText()?.trim()
                        "displayname" -> displayName = parser.nextText()?.trim()
                        "getcontentlength" -> len = parser.nextText()?.trim()?.toLongOrNull()
                        "collection" -> isDir = true
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name?.substringAfter(':')?.lowercase() == "response") flush()
                    }
                }
                ev = parser.next()
            }
            out
        } catch (e: Exception) {
            Regex("""<[^>]*href>([^<]+)</[^>]*href>""").findAll(xml).mapNotNull { m ->
                val p = m.groupValues[1].trim()
                val pathOnly = runCatching { URL(p).path }.getOrDefault(p)
                val name = pathOnly.trimEnd('/').substringAfterLast('/')
                if (name.isBlank()) null else RemoteEntry(name, pathOnly, pathOnly, pathOnly.endsWith("/"), null, extOf(name))
            }.toList()
        }
    }

    data class DownloadResult(val status: Int, val size: Long, val total: Long)

    /** Descarga con Range; append solo si 206. */
    suspend fun downloadToFile(
        src: Source, remotePath: String, target: File,
        startByte: Long = 0, onProgress: ((Long, Long) -> Unit)? = null
    ): DownloadResult {
        val url = urlFor(src, remotePath)
        val host = URL(url).host
        val captured = mutableListOf<X509Certificate>()
        val client = clientForHost(host, captured).newBuilder()
            .callTimeout(300, TimeUnit.SECONDS).build()
        val b = Request.Builder().url(url).header("Authorization", authHeader(src)).get()
        if (startByte > 0) b.header("Range", "bytes=$startByte-")
        try {
            client.newCall(b.build()).execute().use { resp ->
                val body = resp.body ?: throw IOException("Sin cuerpo (HTTP ${resp.code})")
                if (resp.code == 416 && startByte > 0) {
                    return DownloadResult(416, target.length(), startByte)
                }
                if (resp.code != 200 && resp.code != 206) throw HttpStatusException(resp.code, "HTTP ${resp.code}")
                val append = resp.code == 206 && startByte > 0 && target.exists()
                var total = -1L
                val cr = resp.header("Content-Range") ?: ""
                Regex("""bytes\s+\d+-\d+/(\d+)""").find(cr)?.let { total = it.groupValues[1].toLong() }
                if (total < 0) {
                    val cl = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    total = if (resp.code == 206) cl + startByte else cl
                }
                FileOutputStream(target, append).use { out ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(64 * 1024)
                        var done = if (append) startByte else 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            done += n
                            onProgress?.invoke(done, total)
                        }
                        out.flush()
                    }
                }
                return DownloadResult(resp.code, target.length(), total)
            }
        } catch (e: CertChallengeException) { throw e }
        catch (e: Exception) {
            if (e is SSLHandshakeException || e.cause is CertificateException) {
                throw challengeOf(host, captured, e) ?: e
            }
            throw e
        }
    }
}
