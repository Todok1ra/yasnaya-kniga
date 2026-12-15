package ru.yasnayakniga.reader.data.online

import ru.yasnayakniga.reader.data.parser.EncodingDetector
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset

object HttpHelper {

    private const val USER_AGENT = "YasnayaKniga/1.1 (Android Senior-Friendly Book Reader)"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 18_000

    fun getBytes(urlString: String, maxRedirects: Int = 5): ByteArray {
        var currentUrl = urlString
        var redirects = 0

        while (redirects <= maxRedirects) {
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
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
                return connection.inputStream.use { it.readBytes() }
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Слишком много перенаправлений при загрузке")
    }

    fun getString(urlString: String, forcedCharset: Charset? = null): String {
        val bytes = getBytes(urlString)
        return if (forcedCharset != null) {
            String(bytes, forcedCharset)
        } else {
            EncodingDetector.decodeBytes(bytes)
        }
    }
}
