package com.pj.ledger.data.backup

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.android.gms.auth.api.identity.*
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

private const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
private const val FILES = "https://www.googleapis.com/drive/v3/files"
private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id"
private const val READY = "ledger-snapshot.enc"
private const val PENDING = "ledger-upload.pending"

internal class DriveIdentity(private val context: Context) {
    private val client by lazy { Identity.getAuthorizationClient(context) }
    private val scopes = listOf(Scope(SCOPE))
    private fun account(name: String) = Account(name, "com.google")
    private fun <T> Task<T>.waitForResult(): T = Tasks.await(this, 60, TimeUnit.SECONDS)

    private fun request(name: String) = client.authorize(AuthorizationRequest.builder()
        .setRequestedScopes(scopes).setAccount(account(name)).build()).waitForResult()

    fun consent(name: String): PendingIntent? {
        val result = request(name)
        if (result.hasResolution()) return requireNotNull(result.pendingIntent)
        require(SCOPE in result.grantedScopes && result.accessToken != null)
        return null
    }

    fun accepted(intent: Intent) {
        val result = client.getAuthorizationResultFromIntent(intent)
        require(SCOPE in result.grantedScopes && result.accessToken != null)
    }

    fun revoke(name: String) {
        client.revokeAccess(RevokeAccessRequest.builder().setAccount(account(name)).setScopes(scopes).build())
            .waitForResult()
    }

    // Tokens live only in memory for this operation. Never launch consent UI from a worker.
    fun files(name: String, wifiOnly: Boolean): DriveFiles {
        val network = context.getSystemService(ConnectivityManager::class.java)
        fun checkNetwork() {
            val caps = network.getNetworkCapabilities(network.activeNetwork)
            if (wifiOnly && caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) throw WifiRequired()
            if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true) throw IOException()
        }
        checkNetwork()
        val result = request(name)
        val token = result.accessToken
        if (result.hasResolution() || token == null || SCOPE !in result.grantedScopes) throw NeedsConsent()
        return DriveFiles(token, ::checkNetwork) {
            try {
                client.clearToken(ClearTokenRequest.builder().setToken(token).build()).waitForResult()
            } catch (_: Exception) {
                // The worker still reports reauthorisation if Play services cannot evict the token.
            }
        }
    }
}

internal class DriveFiles(
    private val token: String,
    private val checkNetwork: () -> Unit,
    private val invalidate: () -> Unit
) : CloudFiles {
    private fun request(url: String, method: String = "GET", body: ByteArray? = null,
                        start: Int? = null): ByteArray {
        checkNetwork()
        val target = URL(url)
        require(target.protocol == "https" && target.host == "www.googleapis.com" &&
            target.userInfo == null && target.port in listOf(-1, 443))
        val connection = target.openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 45_000
            connection.requestMethod = if (method == "PATCH") "POST" else method
            if (method == "PATCH") connection.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            connection.setRequestProperty("Authorization", "Bearer $token")
            if (start != null) {
                connection.setRequestProperty("X-Upload-Content-Type", "application/octet-stream")
                connection.setRequestProperty("X-Upload-Content-Length", start.toString())
            }
            if (body != null) {
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(body.size)
                connection.setRequestProperty("Content-Type",
                    if (method == "PUT") "application/octet-stream" else "application/json; charset=UTF-8")
                connection.outputStream.use { it.write(body) }
            }
            when (connection.responseCode) {
                401 -> { invalidate(); throw NeedsConsent() }
                403 -> throw NeedsConsent()
                204 -> return byteArrayOf()
                200, 201 -> Unit
                else -> throw IOException()
            }
            if (start != null) return requireNotNull(connection.getHeaderField("Location")).encodeToByteArray()
            return connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count == -1) break
                    require(count > 0 && out.size() + count <= PortableFile.LIMIT)
                    out.write(buffer, 0, count)
                }
                out.toByteArray()
            }
        } finally { connection.disconnect() }
    }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
    private fun path(id: String): String {
        require(id.matches(Regex("[a-zA-Z0-9_-]+")))
        return "$FILES/$id"
    }

    override fun list(): List<CloudEntry> = buildList {
        val query = encode("trashed = false and (name = '$READY' or name = '$PENDING')")
        val base = "$FILES?spaces=appDataFolder&q=$query&orderBy=createdTime%20desc" +
            "&fields=nextPageToken,incompleteSearch,files(id,name)&pageSize=100"
        var page = ""
        do {
            val response = JSONObject(request(base + page).decodeToString())
            check(!response.optBoolean("incompleteSearch"))
            val rows = response.getJSONArray("files")
            for (i in 0 until rows.length()) {
                val entry = rows.getJSONObject(i)
                add(CloudEntry(entry.getString("id"), entry.getString("name") == PENDING))
            }
            page = response.optString("nextPageToken").takeIf { it.isNotEmpty() }
                ?.let { "&pageToken=" + encode(it) }.orEmpty()
        } while (page.isNotEmpty())
    }

    override fun download(id: String) = request(path(id) + "?alt=media")

    override fun upload(bytes: ByteArray): String {
        val meta = """{"name":"$PENDING","parents":["appDataFolder"]}""".encodeToByteArray()
        val url = request(UPLOAD, "POST", meta, bytes.size).decodeToString()
        return JSONObject(request(url, "PUT", bytes).decodeToString()).getString("id")
    }

    override fun publish(id: String) {
        request(path(id), "PATCH", """{"name":"$READY"}""".encodeToByteArray())
    }

    override fun remove(id: String) {
        request(path(id), "DELETE")
    }
}
