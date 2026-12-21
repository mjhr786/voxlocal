package app.voxlocal.data.download

import app.voxlocal.domain.download.DownloadRequest
import app.voxlocal.domain.download.DownloadTransport
import app.voxlocal.domain.download.OpenedDownload
import app.voxlocal.domain.download.RedirectRejectedException
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Production HTTP client. There is no cleartext switch and no trust-all switch.
 * A test source set builds its own client when it needs the fake server certificate.
 */
fun createProductionClient(versionName: String): OkHttpClient = productionBuilder(versionName).build()

internal fun productionBuilder(versionName: String): OkHttpClient.Builder {
    return OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .cache(null)
        .addInterceptor(UserAgentInterceptor(versionName))
        .addInterceptor(HttpsOnlyInterceptor())
}

class OkHttpDownloadClient(
    private val client: OkHttpClient,
) : DownloadTransport {
    override suspend fun open(request: DownloadRequest): OpenedDownload {
        val builder = Request.Builder().url(request.url)
        val range = request.rangeFromByteInclusive
        if (range != null) builder.header("Range", "bytes=$range-")
        val response = client.newCall(builder.build()).execute()
        val body = response.body
        return OpenedDownload(
            statusCode = response.code,
            contentLength = body.contentLength().takeIf { it >= 0 },
            totalSize = resourceSize(response),
            body = body.byteStream(),
            release = { response.close() },
        )
    }
}

private class UserAgentInterceptor(
    versionName: String,
) : Interceptor {
    private val userAgent = "VoxLocal/$versionName (Android; arm64-v8a)"

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request().newBuilder().header("User-Agent", userAgent).build()
        return chain.proceed(request)
    }
}

/**
 * Follows redirects before OkHttp opens the next socket.
 * A network interceptor runs only after the connection, which is too late to reject cleartext.
 */
private class HttpsOnlyInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        var request = chain.request()
        var followed = 0
        while (true) {
            if (request.url.scheme != "https") throw RedirectRejectedException()
            val response = chain.proceed(request)
            val location = redirectLocation(response) ?: return response
            val target = request.url.resolve(location)
            if (target == null || target.scheme != "https") {
                response.close()
                throw RedirectRejectedException()
            }
            response.close()
            followed++
            if (followed > MAX_REDIRECTS) throw IOException("too many redirects")
            request = request.newBuilder().url(target).build()
        }
    }

    private fun redirectLocation(response: Response): String? {
        if (response.code !in REDIRECT_CODES) return null
        return response.header("Location")
    }
}

private fun resourceSize(response: Response): Long? {
    val range = response.header("Content-Range")
    if (range != null) {
        return range.substringAfter(delimiter = "/", missingDelimiterValue = "").toLongOrNull()
    }
    if (response.code == 200) return response.body.contentLength().takeIf { it >= 0 }
    return null
}

private const val CONNECT_TIMEOUT_SECONDS = 15L
private const val READ_TIMEOUT_SECONDS = 30L
private const val MAX_REDIRECTS = 5
private val REDIRECT_CODES = setOf(300, 301, 302, 303, 307, 308)
