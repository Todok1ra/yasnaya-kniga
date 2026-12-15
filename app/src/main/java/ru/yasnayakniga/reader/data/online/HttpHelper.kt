package ru.yasnayakniga.reader.data.online

import ru.yasnayakniga.reader.data.parser.EncodingDetector
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset

data class HttpBytesResponse(
    val bytes: ByteArray,
    val contentType: String?
)

object HttpHelper {

    private const val USER_AGENT = "YasnayaKniga/1.5 (Android Senior-Friendly Book Reader)"
    const val SEARCH_CONNECT_TIMEOUT_MS = 4_500
    const val SEARCH_READ_TIMEOUT_MS = 5_500
    const val DOWNLOAD_CONNECT_TIMEOUT_MS = 10_000
    const val DOWNLOAD_READ_TIMEOUT_MS = 20_000

    fun getResponse(
        urlString: String,
        connectTimeoutMs: Int = SEARCH_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = SEARCH_READ_TIMEOUT_MS,
        maxRedirects: Int = 5
    ): HttpBytesResponse {
        var currentUrl = urlString
        var redirects = 0

        while (redirects <= maxRedirects) {
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "*/*")
            }

            try {
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IOException("Пустое перенаправление от сервера ($code)")
                    currentUrl = URL(URL(currentUrl), location).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IOException("Сервер ответил кодом $code")
                }
                val contentType = connection.contentType
                val bytes = connection.inputStream.use { it.readBytes() }
                return HttpBytesResponse(bytes = bytes, contentType = contentType)
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Слишком много перенаправлений при загрузке")
    }

    fun getBytes(
        urlString: String,
        connectTimeoutMs: Int = DOWNLOAD_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = DOWNLOAD_READ_TIMEOUT_MS,
        maxRedirects: Int = 5
    ): ByteArray {
        return getResponse(urlString, connectTimeoutMs, readTimeoutMs, maxRedirects).bytes
    }

    fun getString(
        urlString: String,
        forcedCharset: Charset? = null,
        connectTimeoutMs: Int = SEARCH_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = SEARCH_READ_TIMEOUT_MS
    ): String {
        val response = getResponse(urlString, connectTimeoutMs, readTimeoutMs)
        if (forcedCharset != null) {
            return String(response.bytes, forcedCharset)
        }
        val detected = extractCharset(response.contentType, response.bytes)
        return if (detected != null) {
            String(response.bytes, detected)
        } else {
            EncodingDetector.decodeBytes(response.bytes)
        }
    }

    fun getStringAutoCharset(
        urlString: String,
        fallbackCharset: Charset,
        connectTimeoutMs: Int = SEARCH_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = SEARCH_READ_TIMEOUT_MS
    ): String {
        val response = getResponse(urlString, connectTimeoutMs, readTimeoutMs)
        val detected = extractCharset(response.contentType, response.bytes)
        return String(response.bytes, detected ?: fallbackCharset)
    }

    private fun extractCharset(contentType: String?, bytes: ByteArray): Charset? {
        if (!contentType.isNullOrBlank()) {
            val m = Regex("""charset=([A-Za-z0-9_\-]+)""", RegexOption.IGNORE_CASE).find(contentType)
            val name = m?.groupValues?.getOrNull(1)
            if (!name.isNullOrBlank()) {
                runCatching { return Charset.forName(name.trim()) }
            }
        }
        val head = String(bytes, 0, minOf(bytes.size, 1024), Charsets.ISO_8859_1)
        val metaMatch = Regex("""charset\s*=\s*["']?([A-Za-z0-9_\-]+)""", RegexOption.IGNORE_CASE).find(head)
        val metaName = metaMatch?.groupValues?.getOrNull(1)
        if (!metaName.isNullOrBlank()) {
            runCatching { return Charset.forName(metaName.trim()) }
        }
        return null
    }
}
