package `in`.melo.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource

/**
 * Reads an HTTP resource in bounded ranges, as [YouTubeDataSource] does for audio: the YouTube
 * CDN refuses (403) or throttles open-ended requests, so the video player asks for about a
 * megabyte at a time.
 */
@UnstableApi
internal class RangedHttpDataSource(private val upstream: HttpDataSource) : BaseDataSource(true) {
    class Factory(private val upstream: HttpDataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = RangedHttpDataSource(upstream.createDataSource())
    }

    private var spec: DataSpec? = null
    private var position = 0L
    private var requestEnd = UNSET
    private var resourceEnd = UNSET
    private var bytesLeftInRange = 0L
    private var rangeYielded = false
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        transferInitializing(dataSpec)
        position = dataSpec.position
        requestEnd = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.position + dataSpec.length else UNSET
        resourceEnd = UNSET
        openNextRange()
        opened = true
        transferStarted(dataSpec)
        val end = knownEnd()
        return if (end == UNSET) C.LENGTH_UNSET.toLong() else end - dataSpec.position
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesLeftInRange <= 0L) {
            val end = knownEnd()
            if (end != UNSET && position >= end) return C.RESULT_END_OF_INPUT
            upstream.close()
            openNextRange()
            if (bytesLeftInRange <= 0L) return C.RESULT_END_OF_INPUT
        }
        val read = upstream.read(buffer, offset, minOf(length.toLong(), bytesLeftInRange).toInt())
        if (read == C.RESULT_END_OF_INPUT) {
            // The range ended early: open the next one from where reading stopped.
            if (!rangeYielded) return C.RESULT_END_OF_INPUT
            bytesLeftInRange = 0L
            return read(buffer, offset, length)
        }
        rangeYielded = true
        position += read
        bytesLeftInRange -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = spec?.uri

    override fun close() {
        bytesLeftInRange = 0L
        try { upstream.close() } finally {
            if (opened) { opened = false; transferEnded() }
        }
    }

    private fun knownEnd(): Long = when {
        requestEnd != UNSET && resourceEnd != UNSET -> minOf(requestEnd, resourceEnd)
        requestEnd != UNSET -> requestEnd
        else -> resourceEnd
    }

    private fun openNextRange() {
        val address = checkNotNull(spec).uri
        val end = knownEnd()
        val length = minOf(RANGE_BYTES, if (end != UNSET) end - position else Long.MAX_VALUE)
        rangeYielded = false
        if (length <= 0L) { bytesLeftInRange = 0L; return }
        try {
            upstream.open(DataSpec.Builder().setUri(address).setPosition(position).setLength(length).build())
        } catch (failure: HttpDataSource.InvalidResponseCodeException) {
            if (failure.responseCode == 416) { bytesLeftInRange = 0L; return }
            throw failure
        }
        val served = upstream.responseHeaders.entries.firstOrNull { it.key.equals("Content-Range", true) }?.value?.firstOrNull()
            ?.let { CONTENT_RANGE.find(it) }
        if (served != null) {
            val (_, last, total) = served.destructured
            bytesLeftInRange = last.toLong() - position + 1
            total.toLongOrNull()?.let { resourceEnd = it }
        } else bytesLeftInRange = length
    }

    private companion object {
        const val RANGE_BYTES = 900_000L
        val UNSET = C.LENGTH_UNSET.toLong()
        val CONTENT_RANGE = Regex("""bytes (\d+)-(\d+)/(\d+|\*)""")
    }
}
