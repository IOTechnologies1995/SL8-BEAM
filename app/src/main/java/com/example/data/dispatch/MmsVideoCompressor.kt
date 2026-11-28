package com.example.data.dispatch

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer

/**
 * Compresses/remuxes video attachments to fit within carrier MMS max message size limits
 * using Android's built-in MediaExtractor + MediaCodec + MediaMuxer APIs (no external SDKs).
 */
object MmsVideoCompressor {

    private const val TIMEOUT_US = 15_000L

    fun compressVideoForMms(
        context: Context,
        sourceUri: Uri,
        maxBytes: Int
    ): ByteArray? {
        val rawBytes = runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
        }.getOrNull() ?: return null

        if (rawBytes.size <= maxBytes) {
            return rawBytes
        }

        val tempIn = File(context.cacheDir, "mms_vid_in_${System.currentTimeMillis()}.mp4")
        val tempOut = File(context.cacheDir, "mms_vid_out_${System.currentTimeMillis()}.mp4")
        return try {
            tempIn.writeBytes(rawBytes)
            val meta = inspectVideo(tempIn)
            // Attempt 1: Downscale & re-encode video stream to strictly target carrier MMS budget
            val reencoded = transcodeVideoTrackToFit(
                inputFile = tempIn,
                outputFile = tempOut,
                meta = meta,
                maxBytes = maxBytes
            )
            if (reencoded && tempOut.exists() && tempOut.length() in 1L..maxBytes.toLong()) {
                tempOut.readBytes()
            } else {
                // Attempt 2: Trim/remux first few seconds that fit cleanly under maxBytes
                runCatching { tempOut.delete() }
                val trimmed = trimRemuxToFit(
                    inputFile = tempIn,
                    outputFile = tempOut,
                    maxBytes = maxBytes
                )
                if (trimmed && tempOut.exists() && tempOut.length() in 1L..maxBytes.toLong()) {
                    tempOut.readBytes()
                } else {
                    null
                }
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { tempIn.delete() }
            runCatching { tempOut.delete() }
        }
    }

    private data class VideoMeta(
        val width: Int,
        val height: Int,
        val durationMs: Long,
        val rotation: Int
    )

    private fun inspectVideo(file: File): VideoMeta {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 640
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 480
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(1_000L) ?: 5_000L
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            VideoMeta(w, h, dur, rot)
        } catch (_: Throwable) {
            VideoMeta(640, 480, 5_000L, 0)
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Remuxes a shortened clip (preserving original H.264/AAC tracks without re-encoding)
     * capped at `maxBytes` when hardware transcoding isn't available or still overshoots.
     */
    private fun trimRemuxToFit(
        inputFile: File,
        outputFile: File,
        maxBytes: Int
    ): Boolean = runCatching {
        val extractor = MediaExtractor()
        extractor.setDataSource(inputFile.absolutePath)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        try {
            val trackMap = mutableMapOf<Int, Int>()
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    trackMap[i] = muxer.addTrack(fmt)
                }
            }
            if (trackMap.isEmpty()) return false
            val meta = inspectVideo(inputFile)
            if (meta.rotation in setOf(90, 180, 270)) {
                muxer.setOrientationHint(meta.rotation)
            }
            muxer.start()
            muxerStarted = true

            val buffer = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            val safeCap = (maxBytes * 0.88).toLong().coerceAtLeast(64 * 1024L)
            var writtenBytes = 0L
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                if (writtenBytes + sampleSize > safeCap) break
                val srcTrack = extractor.sampleTrackIndex
                val dstTrack = trackMap[srcTrack]
                if (dstTrack != null) {
                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = extractor.sampleTime
                    info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }
                    muxer.writeSampleData(dstTrack, buffer, info)
                    writtenBytes += sampleSize
                }
                extractor.advance()
            }
            writtenBytes > 0L
        } finally {
            runCatching { if (muxerStarted) muxer.stop() }
            runCatching { muxer.release() }
            runCatching { extractor.release() }
        }
    }.getOrDefault(false)

    /**
     * Re-encodes video frames into a low-bitrate H.264 MP4 stream targeting `maxBytes`.
     * Caps clip length to keep carrier MMS bitrate watchable (>= 96 kbps).
     */
    private fun transcodeVideoTrackToFit(
        inputFile: File,
        outputFile: File,
        meta: VideoMeta,
        maxBytes: Int
    ): Boolean = runCatching {
        val extractor = MediaExtractor()
        extractor.setDataSource(inputFile.absolutePath)
        var videoTrackIndex = -1
        var inputFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("video/")) {
                videoTrackIndex = i
                inputFormat = fmt
                break
            }
        }
        if (videoTrackIndex < 0 || inputFormat == null) {
            extractor.release()
            return false
        }

        extractor.selectTrack(videoTrackIndex)
        val inMime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return false

        // Compute MMS-friendly dimensions (multiples of 16)
        val maxSide = if (maxBytes >= 700_000) 480 else 320
        val scale = (maxSide.toFloat() / maxOf(meta.width, meta.height).coerceAtLeast(1)).coerceAtMost(1f)
        val outWidth = ((meta.width * scale).toInt() / 16 * 16).coerceIn(160, 640)
        val outHeight = ((meta.height * scale).toInt() / 16 * 16).coerceIn(128, 640)

        // Cap duration so bitrate stays >= 96 kbps and file fits cleanly in maxBytes
        val targetBits = (maxBytes * 8L * 0.80).toLong().coerceAtLeast(512_000L)
        val maxDurationSec = (targetBits / 96_000.0).coerceIn(3.0, 25.0)
        val effectiveDurationSec = (meta.durationMs / 1000.0).coerceIn(1.0, maxDurationSec)
        val maxPtsUs = (effectiveDurationSec * 1_000_000.0).toLong()
        val targetBitrate = (targetBits / effectiveDurationSec).toInt().coerceIn(80_000, 450_000)

        val encoderFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outWidth, outHeight).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, 15)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }

        val decoder = MediaCodec.createDecoderByType(inMime)
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerTrack = -1
        var muxerStarted = false

        try {
            inputFormat.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            decoder.configure(inputFormat, null, null, 0)
            encoder.configure(encoderFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            decoder.start()
            encoder.start()
            if (meta.rotation in setOf(90, 180, 270)) {
                muxer.setOrientationHint(meta.rotation)
            }

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var decoderDone = false
            var encoderDone = false
            var lastEncodedPts = -1L
            val minFrameIntervalUs = 1_000_000L / 15L

            while (!encoderDone) {
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            val pts = extractor.sampleTime
                            if (sampleSize < 0 || pts > maxPtsUs) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                if (!decoderDone) {
                    val decOutIdx = decoder.dequeueOutputBuffer(decInfo, TIMEOUT_US)
                    if (decOutIdx >= 0) {
                        val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        val decBuf = decoder.getOutputBuffer(decOutIdx)
                        val shouldEncode = !isEos && decInfo.size > 0 &&
                            (lastEncodedPts < 0 || decInfo.presentationTimeUs - lastEncodedPts >= minFrameIntervalUs)

                        if (shouldEncode && decBuf != null) {
                            val encInIdx = encoder.dequeueInputBuffer(TIMEOUT_US)
                            if (encInIdx >= 0) {
                                val encInBuf = encoder.getInputBuffer(encInIdx)
                                if (encInBuf != null) {
                                    encInBuf.clear()
                                    val copyLen = minOf(decInfo.size, encInBuf.remaining())
                                    decBuf.position(decInfo.offset)
                                    decBuf.limit(decInfo.offset + copyLen)
                                    encInBuf.put(decBuf)
                                    encoder.queueInputBuffer(encInIdx, 0, copyLen, decInfo.presentationTimeUs, 0)
                                    lastEncodedPts = decInfo.presentationTimeUs
                                }
                            }
                        }
                        decoder.releaseOutputBuffer(decOutIdx, false)
                        if (isEos) {
                            decoderDone = true
                            val encInIdx = encoder.dequeueInputBuffer(TIMEOUT_US * 4)
                            if (encInIdx >= 0) {
                                encoder.queueInputBuffer(encInIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            }
                        }
                    }
                }

                val encOutIdx = encoder.dequeueOutputBuffer(encInfo, TIMEOUT_US)
                when {
                    encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            muxerTrack = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    encOutIdx >= 0 -> {
                        val encodedBuf = encoder.getOutputBuffer(encOutIdx)
                        if (encodedBuf != null && muxerStarted &&
                            (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                            encInfo.size > 0
                        ) {
                            encodedBuf.position(encInfo.offset)
                            encodedBuf.limit(encInfo.offset + encInfo.size)
                            muxer.writeSampleData(muxerTrack, encodedBuf, encInfo)
                        }
                        val eos = (encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        encoder.releaseOutputBuffer(encOutIdx, false)
                        if (eos) encoderDone = true
                    }
                }
            }
            muxerStarted && outputFile.exists() && outputFile.length() > 0L
        } finally {
            runCatching { decoder.stop() }
            runCatching { decoder.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            runCatching { if (muxerStarted) muxer.stop() }
            runCatching { muxer.release() }
            runCatching { extractor.release() }
        }
    }.getOrDefault(false)
}
