package app.voxlocal.domain.download

import java.io.Closeable
import java.io.IOException
import java.io.InputStream

data class DownloadRequest(
    val url: String,
    val rangeFromByteInclusive: Long?,
)

/**
 * One response body. The caller closes it.
 * [totalSize] is the full resource size when the response tells us, not the length of a range slice.
 */
class OpenedDownload(
    val statusCode: Int,
    val contentLength: Long?,
    val totalSize: Long?,
    val body: InputStream,
    private val release: () -> Unit,
) : Closeable {
    override fun close() {
        try {
            body.close()
        } finally {
            release()
        }
    }
}

/** The production client implements this. Tests can supply a scripted body. */
interface DownloadTransport {
    suspend fun open(request: DownloadRequest): OpenedDownload
}

/** The scheme was not https, on the first request or on a redirect hop. */
class RedirectRejectedException : IOException("https required")
