package dev.wrapkit.core.storage

import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.FilterOutputStream
import java.io.IOException

class SafWriteCleanerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `writeWithRollback deletes partial SAF destination on mid-stream ENOSPC and preserves source`() {
        val originalPayload = ByteArray(16_384) { (it % 127).toByte() }
        val exportedSource = tempFolder.newFile("vid_out.mp4").apply { writeBytes(originalPayload) }
        val safDestination = tempFolder.newFile("Photos_Movies_destination.mp4")

        var written = 0
        var thrown: IOException? = null
        try {
            SafWriteCleaner.writeWithRollback(
                sourceFile = exportedSource,
                openOutput = {
                    val raw = safDestination.outputStream()
                    object : FilterOutputStream(raw) {
                        override fun write(b: ByteArray, off: Int, len: Int) {
                            if (written >= 4096) {
                                throw IOException("write failed: ENOSPC (No space left on device)")
                            }
                            val chunk = minOf(len, 4096 - written)
                            out.write(b, off, chunk)
                            written += chunk
                            if (len > chunk) {
                                throw IOException("write failed: ENOSPC (No space left on device)")
                            }
                        }
                    }
                },
                deletePartial = { safDestination.delete() },
            )
        } catch (e: IOException) {
            thrown = e
        }

        assertThat(thrown).isNotNull()
        assertThat(SafWriteCleaner.isOutOfSpaceError(thrown)).isTrue()
        assertThat(safDestination.exists()).isFalse()
        assertThat(exportedSource.exists()).isTrue()
        assertThat(exportedSource.readBytes()).isEqualTo(originalPayload)
    }

    @Test
    fun `writeWithRollback commits complete bytes cleanly when destination has space`() {
        val payload = "FTYP_MP4_VALID_STREAM_CONTENT".encodeToByteArray()
        val exportedSource = tempFolder.newFile("ok_out.mp4").apply { writeBytes(payload) }
        val safDestination = tempFolder.newFile("saved_ok.mp4")
        var cleanupCalled = false

        SafWriteCleaner.writeWithRollback(
            sourceFile = exportedSource,
            openOutput = { safDestination.outputStream() },
            deletePartial = { cleanupCalled = true },
        )

        assertThat(cleanupCalled).isFalse()
        assertThat(safDestination.exists()).isTrue()
        assertThat(safDestination.readBytes()).isEqualTo(payload)
    }

    @Test
    fun `isOutOfSpaceError inspects wrapped exception chains and builds honest message`() {
        val wrapped = IllegalStateException(
            "Muxer copy failed",
            IOException("pwrite failed: No space left on device"),
        )
        assertThat(SafWriteCleaner.isOutOfSpaceError(wrapped)).isTrue()
        assertThat(SafWriteCleaner.userMessageForFailure("Video export failed", wrapped))
            .contains("Not enough storage space")
        assertThat(SafWriteCleaner.userMessageForFailure("Video export failed", wrapped))
            .contains("original file was not modified")
    }
}
