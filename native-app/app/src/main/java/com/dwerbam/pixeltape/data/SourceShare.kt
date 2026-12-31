package com.dwerbam.pixeltape.data

import android.net.Uri

/**
 * Enlace compartible de una fuente: `pixeltape://source?...`.
 * La contraseña solo viaja si el usuario lo confirma al generar el QR.
 * Nunca incluye bridgeToken ni rutas de clave SSH locales.
 */
fun sourceShareLink(s: Source, includePassword: Boolean): String {
    val b = Uri.Builder().scheme("pixeltape").authority("source")
    b.appendQueryParameter("v", "1")
    b.appendQueryParameter("name", s.label())
    b.appendQueryParameter("proto", s.protocol.name.lowercase())
    when (s.protocol) {
        Protocol.WEBDAV -> {
            if (s.url.isNotBlank()) b.appendQueryParameter("url", s.url)
            if (s.user.isNotBlank()) b.appendQueryParameter("user", s.user)
            if (includePassword && s.pass.isNotBlank()) b.appendQueryParameter("pass", s.pass)
            if (s.remotePath.isNotBlank()) b.appendQueryParameter("path", s.remotePath)
        }
        Protocol.SFTP -> {
            if (s.sftpHost.isNotBlank()) b.appendQueryParameter("host", s.sftpHost)
            if (s.sftpPort != 22) b.appendQueryParameter("port", s.sftpPort.toString())
            if (s.sftpUser.isNotBlank()) b.appendQueryParameter("user", s.sftpUser)
            if (includePassword && s.sftpPassword.isNotBlank()) b.appendQueryParameter("pass", s.sftpPassword)
            if (s.sftpRemotePath.isNotBlank()) b.appendQueryParameter("path", s.sftpRemotePath)
        }
    }
    return b.build().toString()
}

/** Parsea un enlace pixeltape://source. Devuelve null si no es válido. */
fun parseSourceShareLink(raw: String): Source? {
    val text = raw.trim()
    if (text.isBlank() || text.length > 8192) return null
    val uri = runCatching { Uri.parse(text) }.getOrNull() ?: return null
    if (!uri.scheme.equals("pixeltape", true)) return null
    if (!uri.authority.equals("source", true)) return null
    val protoName = uri.getQueryParameter("proto")?.trim()?.uppercase() ?: return null
    val protocol = runCatching { Protocol.valueOf(protoName) }.getOrNull() ?: return null
    fun q(key: String): String = uri.getQueryParameter(key)?.trim() ?: ""
    val name = q("name").take(120)
    val path = q("path").ifBlank { "/" }
    val user = q("user")
    val pass = q("pass")
    return when (protocol) {
        Protocol.WEBDAV -> {
            val url = q("url")
            if (url.isBlank()) return null
            val parsed = runCatching { java.net.URI(url) }.getOrNull() ?: return null
            val scheme = parsed.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") return null
            if (parsed.host.isNullOrBlank()) return null
            Source(
                id = "",
                name = name,
                protocol = Protocol.WEBDAV,
                url = url,
                user = user,
                pass = pass,
                remotePath = path
            )
        }
        Protocol.SFTP -> {
            val host = q("host")
            if (host.isBlank() || host.contains('/')) return null
            val port = q("port").toIntOrNull()?.takeIf { it in 1..65535 } ?: 22
            if (user.isBlank()) return null
            Source(
                id = "",
                name = name,
                protocol = Protocol.SFTP,
                remotePath = path,
                sftpHost = host,
                sftpPort = port,
                sftpUser = user,
                sftpPassword = pass,
                sftpRemotePath = path
            )
        }
    }
}
