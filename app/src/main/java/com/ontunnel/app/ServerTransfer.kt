package com.ontunnel.app

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.crypto.Mac
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.security.MessageDigest

/**
 * Portable ON Tunnel server files.
 * Plain files use JSON; locked files use PBKDF2-HMAC-SHA256 + AES-256-GCM.
 */
object ServerTransfer {
    private const val FORMAT = "ontunnel-servers"
    private const val LOCKED_FORMAT = "ontunnel-servers-locked"
    private const val VERSION = 1
    private const val DEVICE_LOCKED_VERSION = 2
    private const val DEVICE_LOCK_KEY = "ON-Tunnel-Portable-Lock-v2-2026"
    private const val ITERATIONS = 210_000
    private const val OT_HEADER = "ON-TUNNEL-OT/1"

    fun export(entries: List<ServerEntry>, password: String? = null): String {
        require(entries.isNotEmpty()) { "There are no servers to export" }
        if (password == null && entries.any { it.locked }) return exportDeviceLocked(entries)
        val payload = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("servers", JSONArray().also { a -> entries.forEach { a.put(it.toJson()) } })
        val plain = payload.toString()
        if (password == null) return plain
        require(password.length >= 6) { "Password must contain at least 6 characters" }

        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val key = derive(password, salt, ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        cipher.updateAAD("$LOCKED_FORMAT:$VERSION".toByteArray(Charsets.UTF_8))
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return JSONObject()
            .put("format", LOCKED_FORMAT)
            .put("version", VERSION)
            .put("kdf", "PBKDF2-HMAC-SHA256")
            .put("iterations", ITERATIONS)
            .put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            .put("data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .toString()
    }

    fun isLockedFile(text: String): Boolean = runCatching {
        JSONObject(text.trim()).optString("format") == LOCKED_FORMAT
    }.getOrDefault(false)

    fun requiresPassword(text: String): Boolean = runCatching {
        val root = JSONObject(text.trim())
        root.optString("format") == LOCKED_FORMAT && root.optInt("version", -1) == VERSION
    }.getOrDefault(false)

    fun requiresPasswordOt(text: String): Boolean = runCatching {
        val lines = text.trim().lineSequence().toList()
        if (lines.firstOrNull() != OT_HEADER || lines.getOrNull(1) != "L") false
        else {
            val payload = String(Base64.decode(lines.drop(2).joinToString("").trim(),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
            requiresPassword(payload)
        }
    }.getOrDefault(false)

    fun requiresPasswordUri(text: String): Boolean = runCatching {
        val raw = text.trim()
        val encoded = when {
            raw.startsWith("ontunnel://l/", true) -> raw.substringAfter("ontunnel://l/").substringBefore('#')
            raw.startsWith("ontunnel://locked/", true) -> raw.substringAfter("ontunnel://locked/").substringBefore('#')
            else -> return@runCatching false
        }
        val payload = String(Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
        requiresPassword(payload)
    }.getOrDefault(false)

    fun importServers(text: String, password: String? = null, preserveLock: Boolean = false): List<ServerEntry> {
        val raw = text.trim()
        require(raw.isNotEmpty()) { "File is empty" }
        val root = JSONObject(raw)
        val format = root.optString("format")
        val body = if (format == LOCKED_FORMAT) {
            val version = root.optInt("version", -1)
            if (version == DEVICE_LOCKED_VERSION) {
                require(root.optString("kdf") == "APP-SHARED-AES-256-GCM") { "Unsupported encryption method" }
                val iv = Base64.decode(root.getString("iv"), Base64.DEFAULT)
                val data = Base64.decode(root.getString("data"), Base64.DEFAULT)
                require(iv.size == 12) { "Invalid locked file" }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, deviceLockKey(), GCMParameterSpec(128, iv))
                cipher.updateAAD("$LOCKED_FORMAT:$DEVICE_LOCKED_VERSION".toByteArray(Charsets.UTF_8))
                gunzip(cipher.doFinal(data))
            } else {
                require(!password.isNullOrEmpty()) { "This older locked file requires its original password" }
                require(version == VERSION) { "Unsupported locked file version" }
                require(root.optString("kdf") == "PBKDF2-HMAC-SHA256") { "Unsupported encryption method" }
                val iterations = root.optInt("iterations", ITERATIONS)
                require(iterations in 100_000..1_000_000) { "Invalid encryption settings" }
                val salt = Base64.decode(root.getString("salt"), Base64.DEFAULT)
                val iv = Base64.decode(root.getString("iv"), Base64.DEFAULT)
                val data = Base64.decode(root.getString("data"), Base64.DEFAULT)
                require(salt.size == 16 && iv.size == 12) { "Invalid locked file" }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, derive(password!!, salt, iterations), GCMParameterSpec(128, iv))
                cipher.updateAAD("$LOCKED_FORMAT:$VERSION".toByteArray(Charsets.UTF_8))
                String(cipher.doFinal(data), Charsets.UTF_8)
            }
        } else raw

        val obj = JSONObject(body)
        val array = obj.optJSONArray("servers")
            ?: (if (obj.has("config") && obj.has("name")) JSONArray().put(obj) else null)
            ?: error("This is not an ON Tunnel server file")
        val result = mutableListOf<ServerEntry>()
        for (i in 0 until array.length()) {
            val source = array.optJSONObject(i) ?: continue
            val entry = ServerEntry.fromJson(source) ?: continue
            // Password-protected containers always import as read-only locked servers.
            result += entry.copy(
                id = java.util.UUID.randomUUID().toString(),
                locked = format == LOCKED_FORMAT || (preserveLock && entry.locked),
                subscription = false
            )
        }
        require(result.isNotEmpty()) { "No valid servers found in this file" }
        return result
    }

    /** True when the content uses the ON Tunnel .ot single-server container. */
    fun isOtFile(text: String): Boolean = text.trimStart().startsWith(OT_HEADER + "\n")

    fun isLockedOtFile(text: String): Boolean =
        isOtFile(text) && text.trim().lineSequence().drop(1).firstOrNull() == "L"

    /**
     * Export one server with a UI lock flag but no password.
     * Locked .ot files are read-only in ON Tunnel; their contents are not encrypted.
     */
    fun exportOt(entry: ServerEntry, locked: Boolean = false): String {
        val portable = entry.copy(noteHtml = "", locked = locked, subscription = false)
        val payload = if (locked) exportDeviceLocked(listOf(portable)) else export(listOf(portable))
        val encoded = Base64.encodeToString(payload.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return OT_HEADER + "\n" + (if (locked) "L" else "U") + "\n" + encoded
    }

    fun importOt(text: String, password: String? = null): ServerEntry {
        val raw = text.trim()
        require(isOtFile(raw)) { "Only ON Tunnel .ot files are supported" }
        val lines = raw.lineSequence().toList()
        require(lines.size >= 3) { "Invalid .ot file" }
        val mode = lines[1].trim()
        require(mode == "U" || mode == "L") { "Unsupported .ot file mode" }
        val payload = String(Base64.decode(lines.drop(2).joinToString("").trim(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
        if (mode == "L") require(isLockedFile(payload)) {
            "This older locked .ot file is not encrypted. Ask the owner to export it again."
        }
        val imported = importServers(payload, password, preserveLock = mode == "L")
        require(imported.size == 1) { "An .ot file must contain exactly one server" }
        return imported.single().copy(locked = mode == "L", subscription = false)
    }

    /**
     * Portable URI for all protocols. Locked means read-only inside ON Tunnel; no password is used.
     */
    /**
     * Protocol-specific portable URIs. V2Ray uses its native URI when available;
     * SSH/OpenVPN carry the full profile in a URL-safe Base64 parameter.
     * Base64 is encoding, not encryption: credentials remain recoverable.
     */
    fun isLockedUri(text: String): Boolean =
        text.trim().startsWith("ontunnel://l1/", ignoreCase = true) ||
            text.trim().startsWith("ontunnel://l/", ignoreCase = true) ||
            text.trim().startsWith("ontunnel://locked/", ignoreCase = true)

    fun shareUri(entry: ServerEntry, locked: Boolean, password: String? = null): String {
        if (locked) {
            val portable = entry.copy(locked = true, subscription = false)
            val encrypted = exportDeviceLocked(listOf(portable), compactSingleServer = true)
            val root = JSONObject(encrypted)
            val iv = Base64.decode(root.getString("iv"), Base64.DEFAULT)
            val data = Base64.decode(root.getString("data"), Base64.DEFAULT)
            val compact = ByteArray(iv.size + data.size)
            System.arraycopy(iv, 0, compact, 0, iv.size)
            System.arraycopy(data, 0, compact, iv.size, data.size)
            val encoded = Base64.encodeToString(compact,
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            return "ontunnel://l1/$encoded"
        }
        if (entry.type == ServerEntry.TYPE_V2RAY) {
            if (entry.uri.isNotBlank()) return entry.uri
            val encoded = Base64.encodeToString(entry.config.toByteArray(Charsets.UTF_8),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            return "v2ray://$encoded#${enc(entry.name)}"
        }
        val profileJson = when (entry.type) {
            ServerEntry.TYPE_OPENVPN -> OvpnProfile.fromJson(entry.config)?.toJson()?.toString()
            ServerEntry.TYPE_SSH -> SshProfile.fromJson(entry.config)?.toJson()?.toString()
            else -> null
        } ?: error("Unsupported server type")
        val encoded = Base64.encodeToString(profileJson.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val name = enc(entry.name)
        return when (entry.type) {
            ServerEntry.TYPE_OPENVPN -> {
                val p = OvpnProfile.fromJson(entry.config)!!
                val host = p.serverOverride.ifBlank { p.remote?.host.orEmpty() }
                val port = p.remote?.port ?: 1194
                "ovpn://${enc(p.username)}:${enc(p.password)}@$host:$port?mode=${enc(p.mode)}&proxy=${enc(p.proxyHost)}%3A${p.proxyPort}&profile=$encoded&locked=0#$name"
            }
            ServerEntry.TYPE_SSH -> {
                val p = SshProfile.fromJson(entry.config)!!
                "ssh://${enc(p.username)}:${enc(p.password)}@${p.host}:${p.port}?mode=${enc(p.mode)}&proxy=${enc(p.proxyHost)}%3A${p.proxyPort}&profile=$encoded&locked=0#$name"
            }
            else -> error("Unsupported server type")
        }
    }

    fun importText(text: String, password: String? = null): List<ServerEntry> {
        val raw = text.trim()
        if (isLockedUri(raw)) {
            if (raw.startsWith("ontunnel://l1/", true)) {
                val encoded = raw.substringAfter("ontunnel://l1/", "").substringBefore('#').trim()
                require(encoded.isNotBlank()) { "Locked URI has no encrypted data" }
                val compact = Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
                require(compact.size > 28) { "Invalid encrypted server URI" }
                val iv = compact.copyOfRange(0, 12)
                val data = compact.copyOfRange(12, compact.size)
                val encrypted = JSONObject()
                    .put("format", LOCKED_FORMAT)
                    .put("version", DEVICE_LOCKED_VERSION)
                    .put("kdf", "APP-SHARED-AES-256-GCM")
                    .put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                    .put("data", Base64.encodeToString(data, Base64.NO_WRAP))
                    .toString()
                return importServers(encrypted, password, preserveLock = true)
            }
            val encoded = when {
                raw.startsWith("ontunnel://l/", true) -> raw.substringAfter("ontunnel://l/", "").substringBefore('#').trim()
                else -> raw.substringAfter("ontunnel://locked/", "").substringBefore('#').trim()
            }
            require(encoded.isNotBlank()) { "Locked URI has no encrypted data" }
            val encrypted = String(Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
            require(isLockedFile(encrypted)) { "Invalid encrypted server URI" }
            return importServers(encrypted, password, preserveLock = true)
        }
        if (raw.startsWith("ovpn://", true) || raw.startsWith("ssh://", true)) {
            val scheme = raw.substringBefore("://").lowercase()
            val query = raw.substringAfter('?').substringBefore('#')
            val params = query.split("&").mapNotNull { part ->
                val bits = part.split("=", limit = 2)
                if (bits.size == 2) dec(bits[0]) to bits[1] else null
            }.toMap()
            val encoded = params["profile"] ?: error("The $scheme URI has no profile data")
            val decoded = String(Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
            val name = raw.substringAfter('#', "").takeIf { it.isNotBlank() }?.let(::dec)
            val entry = when (scheme) {
                "ovpn" -> {
                    val p = OvpnProfile.fromJson(decoded) ?: error("Invalid OpenVPN URI")
                    ServerEntry.openVpn(if (name.isNullOrBlank()) p else p.copy(name = name))
                }
                "ssh" -> {
                    val p = SshProfile.fromJson(decoded) ?: error("Invalid SSH URI")
                    ServerEntry.ssh(if (name.isNullOrBlank()) p else p.copy(name = name))
                }
                else -> error("Unsupported URI")
            }
            return listOf(entry)
        }
        if (raw.startsWith("v2ray://", true)) {
            val encoded = raw.substringAfter("://").substringBefore('#')
            val config = String(Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
            val name = raw.substringAfter('#', "").takeIf { it.isNotBlank() }?.let(::dec) ?: "V2Ray"
            return listOf(ServerEntry(name = name, config = config))
        }
        if (raw.startsWith("vless://", true) || raw.startsWith("vmess://", true) || raw.startsWith("trojan://", true)) {
            val parsed = V2RayConfigParser.parse(raw)
            return listOf(ServerEntry(name = parsed.name, config = parsed.config, uri = parsed.uri))
        }
        if (raw.startsWith("{")) {
            val json = JSONObject(raw)
            if (json.optString("format") == LOCKED_FORMAT) return importServers(raw, password, preserveLock = true)
            if (json.has("outbounds")) {
                val parsed = V2RayConfigParser.parse(raw)
                return listOf(ServerEntry(name = parsed.name, config = parsed.config, uri = parsed.uri))
            }
            return importServers(raw)
        }
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        require(lines.isNotEmpty()) { "No supported servers found" }
        require(lines.size > 1) { "No supported servers found in clipboard" }
        val entries = mutableListOf<ServerEntry>()
        for (line in lines) entries += importText(line, password)
        require(entries.isNotEmpty()) { "No supported servers found" }
        return entries
    }

    private fun enc(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun dec(value: String): String = try {
        java.net.URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
    } catch (_: Exception) { value }


    private fun exportDeviceLocked(
        entries: List<ServerEntry>,
        compactSingleServer: Boolean = false
    ): String {
        require(entries.isNotEmpty()) { "There are no servers to export" }
        val payload = if (compactSingleServer) {
            require(entries.size == 1) { "Compact locked URI supports one server" }
            val entry = entries.single()
            val compactConfig = runCatching { JSONObject(entry.config).toString() }
                .getOrDefault(entry.config)
            JSONObject()
                .put("name", entry.name)
                .put("config", compactConfig)
                .put("type", entry.type)
                .apply { if (entry.uri.isNotBlank()) put("uri", entry.uri) }
                .toString()
        } else {
            JSONObject()
                .put("format", FORMAT)
                .put("version", VERSION)
                .put("servers", JSONArray().also { a -> entries.forEach { a.put(it.toJson()) } })
                .toString()
        }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deviceLockKey(), GCMParameterSpec(128, iv))
        cipher.updateAAD("$LOCKED_FORMAT:$DEVICE_LOCKED_VERSION".toByteArray(Charsets.UTF_8))
        val encrypted = cipher.doFinal(gzip(payload))
        return JSONObject()
            .put("format", LOCKED_FORMAT)
            .put("version", DEVICE_LOCKED_VERSION)
            .put("kdf", "APP-SHARED-AES-256-GCM")
            .put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            .put("data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .toString()
    }

    private fun deviceLockKey(): SecretKeySpec {
        val bytes = MessageDigest.getInstance("SHA-256").digest(DEVICE_LOCK_KEY.toByteArray(Charsets.UTF_8))
        return SecretKeySpec(bytes, "AES")
    }

    private fun gzip(value: String): ByteArray {
        val output = ByteArrayOutputStream()
        val gzip = object : GZIPOutputStream(output) {
            init {
                def.setLevel(java.util.zip.Deflater.BEST_COMPRESSION)
            }
        }
        gzip.use { it.write(value.toByteArray(Charsets.UTF_8)) }
        return output.toByteArray()
    }

    private fun gunzip(value: ByteArray): String =
        GZIPInputStream(ByteArrayInputStream(value)).bufferedReader(Charsets.UTF_8).use { it.readText() }

    /** PBKDF2-HMAC-SHA256 implemented with Mac for Android API 24 compatibility. */
    private fun derive(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(javax.crypto.spec.SecretKeySpec(password.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val block = ByteArray(salt.size + 4)
        System.arraycopy(salt, 0, block, 0, salt.size)
        block[block.size - 1] = 1
        var u = mac.doFinal(block)
        val result = u.copyOf()
        for (i in 2..iterations) {
            u = mac.doFinal(u)
            for (j in result.indices) result[j] = (result[j].toInt() xor u[j].toInt()).toByte()
        }
        return SecretKeySpec(result, "AES")
    }
}
