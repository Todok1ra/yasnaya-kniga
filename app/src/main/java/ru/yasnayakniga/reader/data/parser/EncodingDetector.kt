package ru.yasnayakniga.reader.data.parser

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

object EncodingDetector {

    private val WINDOWS_1251: Charset = Charset.forName("windows-1251")

    fun decodeBytes(bytes: ByteArray, declaredCharset: String? = null): String {
        if (bytes.isEmpty()) return ""

        // UTF-8 BOM
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }

        // UTF-16 LE / BE BOM
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            }
        }

        if (!declaredCharset.isNullOrBlank()) {
            runCatching {
                val charset = Charset.forName(declaredCharset.trim())
                return String(bytes, charset)
            }
        }

        // Strict UTF-8 check
        val utf8Candidate = runCatching {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        }.getOrNull()

        if (utf8Candidate != null) {
            return utf8Candidate
        }

        // Fallback to Windows-1251 for Russian text files
        return String(bytes, WINDOWS_1251)
    }

    fun extractXmlDeclaredEncoding(bytes: ByteArray): String? {
        val headerSize = minOf(bytes.size, 256)
        val asciiHeader = String(bytes, 0, headerSize, Charsets.ISO_8859_1)
        val match = Regex("""encoding\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(asciiHeader)
        return match?.groupValues?.getOrNull(1)
    }
}
