package dev.clustix.aurora

import dev.clustix.aurora.data.ProfileFile
import org.junit.Assert.*
import org.junit.Test

class ProfileFileTest {
    @Test fun readsUtf8WithBomAndWhitespace() {
        assertEquals("https://example.org/sub?token=test", ProfileFile.read("\uFEFF https://example.org/sub?token=test\n".byteInputStream()))
    }
    @Test fun rejectsBinaryAndEmpty() {
        assertTrue(runCatching { ProfileFile.read(byteArrayOf(0xFF.toByte(), 0).inputStream()) }.isFailure)
        assertTrue(runCatching { ProfileFile.read("\n".byteInputStream()) }.isFailure)
    }
    @Test fun rejectsOversizedFiles() {
        assertTrue(runCatching { ProfileFile.read(ByteArray(8 * 1024 * 1024 + 1).inputStream()) }.isFailure)
    }
}
