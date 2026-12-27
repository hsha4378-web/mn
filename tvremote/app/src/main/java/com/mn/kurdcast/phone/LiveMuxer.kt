package com.mn.kurdcast.phone

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.container.Mp4OrientationData
import androidx.media3.muxer.BufferInfo
import androidx.media3.muxer.FragmentedMp4Muxer
import androidx.media3.muxer.Muxer
import androidx.media3.muxer.MuxerException
import androidx.media3.muxer.MuxerUtil
import com.google.common.collect.ImmutableList
import com.mn.kurdcast.common.LiveMp4
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer

/** Writes the lighter copy in parts of about four seconds, each playable as soon as it is on the disk. */
@OptIn(UnstableApi::class)
class LiveMuxer(private val live: LiveMp4) : Muxer {
    private val muxer = FragmentedMp4Muxer.Builder(live).setFragmentDurationMs(3500).build()
    private val video = ArrayList<Boolean>()
    private var keySeen = false

    override fun addTrack(format: Format): Int {
        val isVideo = MimeTypes.isVideo(format.sampleMimeType)
        val id = muxer.addTrack(format)
        if (isVideo) muxer.addMetadataEntry(Mp4OrientationData(format.rotationDegrees))
        live.addTrack(if (isVideo) 90_000 else 48_000, isVideo) // the units Media3's muxer counts in
        video.add(isVideo)
        return id
    }

    override fun writeSampleData(trackId: Int, byteBuffer: ByteBuffer, bufferInfo: BufferInfo) {
        val empty = bufferInfo.size == 0 || !byteBuffer.hasRemaining()
        val key = bufferInfo.flags and C.BUFFER_FLAG_KEY_FRAME != 0
        if (video[trackId] && !empty) { live.nextVideoUs = bufferInfo.presentationTimeUs; if (key) keySeen = true }
        muxer.writeSampleData(trackId, byteBuffer, bufferInfo)
        if (!empty && (!video[trackId] || keySeen)) live.sample(trackId, bufferInfo.presentationTimeUs)
    }

    override fun addMetadataEntry(metadataEntry: Metadata.Entry) { if (MuxerUtil.isMetadataSupported(metadataEntry)) muxer.addMetadataEntry(metadataEntry) }

    override fun close() { live.nextVideoUs = -1; muxer.close(); live.end() }

    /** [made] hears of the copy as soon as its file is open. */
    class Factory(private val made: (LiveMp4) -> Unit) : Muxer.Factory {
        override fun create(path: String): Muxer = try {
            LiveMuxer(LiveMp4(FileOutputStream(path)).also(made))
        } catch (e: IOException) { throw MuxerException("cannot write", e) }

        override fun getSupportedSampleMimeTypes(trackType: Int): ImmutableList<String> = when (trackType) {
            C.TRACK_TYPE_VIDEO -> FragmentedMp4Muxer.SUPPORTED_VIDEO_SAMPLE_MIME_TYPES
            C.TRACK_TYPE_AUDIO -> FragmentedMp4Muxer.SUPPORTED_AUDIO_SAMPLE_MIME_TYPES
            else -> ImmutableList.of()
        }
    }
}
