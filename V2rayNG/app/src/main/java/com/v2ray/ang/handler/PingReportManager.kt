package com.v2ray.ang.handler

import com.v2ray.ang.AppConfig
import com.v2ray.ang.dto.entities.ServersCache
import com.v2ray.ang.util.LogUtil
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Sends local delay-test results of the free configs to the VPN Config Hub.
 * Only a hash of the share link goes out, never the link itself.
 */
object PingReportManager {

    const val ENDPOINT = "https://code-ara.ir/vpn/api/report"

    const val OPERATOR_ADSL = "adsl"
    const val OPERATOR_IRANCELL = "irancell"
    const val OPERATOR_HAMRAH_AVAL = "hamrah-aval"

    const val MAX_ROWS = 300
    private const val MAX_LATENCY_MS = 60_000L
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 20_000

    /** One result row: the public config id and what the test showed. */
    data class Row(val linkId: String, val ok: Boolean, val latencyMs: Long?)

    /** Public, non-secret id for a share link: sha256 of the link without its "#name". */
    fun linkIdFor(link: String): String {
        val plain = link.substringBefore('#')
        if (plain.isEmpty()) {
            return ""
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(plain.toByteArray(Charsets.UTF_8))
        val builder = StringBuilder(digest.size * 2)
        for (byte in digest) {
            builder.append("%02x".format(byte))
        }
        return builder.toString()
    }

    /**
     * Turn tested servers of one group into rows.
     * A positive delay is a pass, a negative delay is a fail, a zero delay is "not tested" and stays out.
     */
    fun collectRows(servers: List<ServersCache>): List<Row> {
        val rows = mutableListOf<Row>()
        val seen = HashSet<String>()
        for (server in servers) {
            if (rows.size >= MAX_ROWS) {
                break
            }
            val delay = server.testDelayMillis
            if (delay == 0L) {
                continue
            }
            val linkId = linkIdFor(AngConfigManager.shareUriOf(server.guid))
            if (linkId.isEmpty() || !seen.add(linkId)) {
                continue
            }
            rows.add(
                Row(
                    linkId = linkId,
                    ok = delay > 0,
                    latencyMs = if (delay > 0) minOf(delay, MAX_LATENCY_MS) else null,
                )
            )
        }
        return rows
    }

    fun buildBody(operatorKey: String, groupTitle: String, rows: List<Row>): String {
        val results = JSONArray()
        for (row in rows) {
            val item = JSONObject()
            item.put("linkId", row.linkId)
            item.put("ok", row.ok)
            item.put("latencyMs", row.latencyMs ?: JSONObject.NULL)
            results.put(item)
        }

        val body = JSONObject()
        body.put("client", "v2rayNG-custom")
        if (groupTitle.isNotEmpty()) {
            body.put("group", groupTitle)
        }
        body.put("operator", operatorKey)
        body.put("measuredAt", System.currentTimeMillis())
        body.put("results", results)
        return body.toString()
    }

    /** Post the rows in the background. The caller does not wait for a user-visible result. */
    fun send(operatorKey: String, groupTitle: String, rows: List<Row>): Boolean {
        if (rows.isEmpty()) {
            return false
        }
        var connection: HttpURLConnection? = null
        return try {
            val payload = buildBody(operatorKey, groupTitle, rows).toByteArray(Charsets.UTF_8)
            connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
            }
            connection.outputStream.use { it.write(payload) }
            val code = connection.responseCode
            if (code !in 200..299) {
                LogUtil.w(AppConfig.TAG, "Ping report was refused with code $code")
            }
            code in 200..299
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to send the ping report", e)
            false
        } finally {
            connection?.disconnect()
        }
    }
}
