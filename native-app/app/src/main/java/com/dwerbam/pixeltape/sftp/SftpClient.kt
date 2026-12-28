package com.dwerbam.pixeltape.sftp

import com.dwerbam.pixeltape.data.RemoteEntry
import com.dwerbam.pixeltape.data.Source
import com.dwerbam.pixeltape.data.extOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.KeyPairGenerator
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64 as JBase64

object SftpSupport {
    const val AVAILABLE_HINT = "SFTP directo requiere la librería JSch (com.github.mwiede:jsch). WebDAV sigue disponible."
}

/** SFTP directo con JSch: lista, lee textos y descarga con append por offset. */
class SftpClient(private val src: Source) {
    private fun jsch(): Any {
        try {
            val cls = Class.forName("com.jcraft.jsch.JSch")
            return cls.getDeclaredConstructor().newInstance()
        } catch (e: ClassNotFoundException) {
            throw IllegalStateException(SftpSupport.AVAILABLE_HINT)
        }
    }

    private fun openSession(): Any {
        val jsch = jsch()
        val cfgClass = Class.forName("com.jcraft.jsch.Session")
        val user = src.sftpUser
        val host = src.sftpHost
        val port = if (src.sftpPort <= 0) 22 else src.sftpPort
        val session = jsch.javaClass.getMethod("getSession", String::class.java, String::class.java, Int::class.javaPrimitiveType)
            .invoke(jsch, user, host, port)
        val sessionClass = session.javaClass
        sessionClass.getMethod("setConfig", String::class.java, String::class.java)
            .invoke(session, "StrictHostKeyChecking", "no")
        if (src.sftpPassword.isNotBlank()) {
            sessionClass.getMethod("setPassword", String::class.java).invoke(session, src.sftpPassword)
        }
        if (src.sftpKeyPath.isNotBlank()) {
            try {
                val keyFile = File(src.sftpKeyPath)
                if (keyFile.exists()) {
                    jsch.javaClass.getMethod("addIdentity", String::class.java).invoke(jsch, keyFile.absolutePath)
                }
            } catch (_: Exception) {}
        }
        sessionClass.getMethod("connect").invoke(session)
        return session
    }

    private fun openChannelSftp(session: Any): Any {
        val channel = session.javaClass.getMethod("openChannel", String::class.java).invoke(session, "sftp")
        channel.javaClass.getMethod("connect").invoke(channel)
        return channel
    }

    private fun closeQuietly(session: Any?, channel: Any?) {
        try { channel?.javaClass?.getMethod("disconnect")?.invoke(channel) } catch (_: Exception) {}
        try { session?.javaClass?.getMethod("disconnect")?.invoke(session) } catch (_: Exception) {}
    }

    suspend fun list(remotePath: String): List<RemoteEntry> = withContext(Dispatchers.IO) {
        var session: Any? = null
        var channel: Any? = null
        try {
            session = openSession()
            channel = openChannelSftp(session)
            val full = joinRemote(src.sftpRemotePath.ifBlank { "/" }, remotePath)
            val vec = channel.javaClass.getMethod("ls", String::class.java).invoke(channel, full)
            @Suppress("UNCHECKED_CAST")
            val entries = (vec as? Iterable<Any>)?.toList() ?: emptyList()
            val out = mutableListOf<RemoteEntry>()
            for (e in entries) {
                try {
                    val m = e.javaClass
                    val filename = m.getMethod("getFilename").invoke(e) as? String ?: continue
                    if (filename == "." || filename == "..") continue
                    val attrs = m.getMethod("getAttrs").invoke(e)
                    val isDir = attrs.javaClass.getMethod("isDir").invoke(attrs) as? Boolean ?: false
                    val size = (attrs.javaClass.getMethod("getSize").invoke(attrs) as? Number)?.toLong()
                    out.add(RemoteEntry(
                        name = filename,
                        remotePath = joinRemote(remotePath, filename),
                        fullPath = joinRemote(full, filename),
                        isDir = isDir, size = size, ext = extOf(filename),
                        sourceId = src.id
                    ))
                } catch (_: Exception) {}
            }
            out.sortedWith(compareBy({ !it.isDir }, { it.name.lowercase() }))
        } finally {
            closeQuietly(session, channel)
        }
    }

    suspend fun readText(remotePath: String): String = withContext(Dispatchers.IO) {
        var session: Any? = null
        var channel: Any? = null
        try {
            session = openSession(); channel = openChannelSftp(session)
            val full = joinRemote(src.sftpRemotePath.ifBlank { "/" }, remotePath)
            val input = channel.javaClass.getMethod("get", String::class.java).invoke(channel, full) as InputStream
            input.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally { closeQuietly(session, channel) }
    }

    suspend fun readBytes(remotePath: String): ByteArray = withContext(Dispatchers.IO) {
        var session: Any? = null
        var channel: Any? = null
        try {
            session = openSession(); channel = openChannelSftp(session)
            val full = joinRemote(src.sftpRemotePath.ifBlank { "/" }, remotePath)
            val input = channel.javaClass.getMethod("get", String::class.java).invoke(channel, full) as InputStream
            input.use { it.readBytes() }
        } finally { closeQuietly(session, channel) }
    }

    suspend fun downloadToFile(remotePath: String, target: File, startByte: Long = 0): Long = withContext(Dispatchers.IO) {
        var session: Any? = null
        var channel: Any? = null
        try {
            session = openSession(); channel = openChannelSftp(session)
            val full = joinRemote(src.sftpRemotePath.ifBlank { "/" }, remotePath)
            val input = channel.javaClass.getMethod("get", String::class.java).invoke(channel, full) as InputStream
            var skipped = 0L
            if (startByte > 0) {
                val toSkip = startByte
                input.use { inp ->
                    while (skipped < toSkip) {
                        val s = inp.skip(toSkip - skipped)
                        if (s <= 0) { if (inp.read() < 0) break }
                        skipped += s
                    }
                    FileOutputStream(target, true).use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) { val n = inp.read(buf); if (n <= 0) break; out.write(buf, 0, n) }
                        out.flush()
                    }
                }
            } else {
                input.use { inp ->
                    FileOutputStream(target, false).use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) { val n = inp.read(buf); if (n <= 0) break; out.write(buf, 0, n) }
                        out.flush()
                    }
                }
            }
            target.length()
        } finally { closeQuietly(session, channel) }
    }

    private fun joinRemote(base: String, rel: String): String {
        val b = base.trimEnd('/'); val r = rel.trimStart('/')
        return when {
            b.isEmpty() -> "/$r"
            r.isEmpty() -> b.ifBlank { "/" }
            else -> "$b/$r"
        }
    }
}
