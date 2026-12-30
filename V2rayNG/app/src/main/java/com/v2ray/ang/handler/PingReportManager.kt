package com.v2ray.ang.handler

import android.net.Network
import android.os.SystemClock
import com.v2ray.ang.AppConfig
import com.v2ray.ang.dto.entities.ServersCache
import com.v2ray.ang.util.LogUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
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

    const val MAX_ROWS = 180
    private const val MAX_LATENCY_MS = 60_000L
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MIN_UPLOAD_INTERVAL_MS = 61_000L
    private const val MAX_REQUEST_DURATION_MS = 35_000L

    private val uploadMutex = Mutex()
    private var lastSuccessfulUploadElapsedMs = 0L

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

    fun chunkRows(rows: List<Row>): List<List<Row>> = rows.chunked(MAX_ROWS)

    internal fun canStartBatch(
        stopAtEpochMillis: Long?,
        nowEpochMillis: Long,
        waitMillis: Long
    ): Boolean = stopAtEpochMillis == null ||
            nowEpochMillis + waitMillis + MAX_REQUEST_DURATION_MS < stopAtEpochMillis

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

    /** Post every result in rate-limited batches using the captured cellular network when supplied. */
    suspend fun send(
        operatorKey: String,
        groupTitle: String,
        rows: List<Row>,
        network: Network? = null,
        stopAtEpochMillis: Long? = null
    ): Boolean = uploadMutex.withLock {
        if (rows.isEmpty()) {
            return@withLock false
        }

        for (batch in chunkRows(rows)) {
            val elapsed = SystemClock.elapsedRealtime() - lastSuccessfulUploadElapsedMs
            val waitMillis = if (lastSuccessfulUploadElapsedMs != 0L && elapsed < MIN_UPLOAD_INTERVAL_MS) {
                MIN_UPLOAD_INTERVAL_MS - elapsed
            } else {
                0L
            }
            if (!canStartBatch(stopAtEpochMillis, System.currentTimeMillis(), waitMillis)) {
                LogUtil.w(AppConfig.TAG, "Stopped ping report uploads before the cellular test window ended")
                return@withLock false
            }
            if (waitMillis > 0L) {
                delay(waitMillis)
            }
            if (!canStartBatch(stopAtEpochMillis, System.currentTimeMillis(), 0L)) {
                LogUtil.w(AppConfig.TAG, "Stopped ping report uploads before the cellular test window ended")
                return@withLock false
            }

            val sent = withContext(Dispatchers.IO) {
                postBatch(operatorKey, groupTitle, batch, network)
            }
            if (!sent) return@withLock false
            lastSuccessfulUploadElapsedMs = SystemClock.elapsedRealtime()
        }

        true
    }

    private fun postBatch(
        operatorKey: String,
        groupTitle: String,
        rows: List<Row>,
        network: Network?
    ): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(ENDPOINT)
            val opened = network?.openConnection(url) ?: url.openConnection()
            val httpConnection = opened as? HttpURLConnection
                ?: throw IOException("Ping report endpoint did not use HTTP")
            connection = httpConnection
            val payload = buildBody(operatorKey, groupTitle, rows).toByteArray(Charsets.UTF_8)
            httpConnection.apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
            }
            httpConnection.outputStream.use { it.write(payload) }
            val code = httpConnection.responseCode
            if (code !in 200..299) {
                LogUtil.w(AppConfig.TAG, "Ping report batch was refused with code $code")
            }
            code in 200..299
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to send a ping report batch", error)
            false
        } finally {
            connection?.disconnect()
        }
    }
}
