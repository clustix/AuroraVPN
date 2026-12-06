package dev.clustix.aurora.data

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

internal object ProfileFile {
    private const val LIMIT = 8 * 1024 * 1024
    fun read(input: InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(output.size() + count <= LIMIT) { "Файл слишком большой" }
            output.write(buffer, 0, count)
        }
        val text = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(output.toByteArray())).toString().removePrefix("\uFEFF").trim()
        require(text.isNotBlank() && '\u0000' !in text) { "Файл не содержит текстовую конфигурацию" }
        return text
    }
}
