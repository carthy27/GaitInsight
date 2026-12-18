package com.gaitinsight.app.pose

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.gaitinsight.core.Landmark
import com.gaitinsight.core.PoseFrame
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** Poses found in a video, plus the frame size they were measured on. */
data class PoseTrack(val frames: List<PoseFrame>, val width: Int, val height: Int)

/**
 * Runs MediaPipe Pose Landmarker over a video file on the phone.
 * Frames are read at up to 30 per second and shrunk so the long side is [maxSide] pixels,
 * which keeps a 20 second clip to well under a minute on a mid-range phone.
 */
class PoseExtractor(
    private val context: Context,
    private val maxSide: Int = 640,
    private val maxFps: Double = 30.0,
    private val maxDurationSec: Double = 30.0,
) {
    fun extract(uri: Uri, onProgress: (Float) -> Unit = {}): PoseTrack {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val frameCount = retriever.meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toInt()
                ?: error("Couldn't read this video")
            val durationMs = retriever.meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong()
                ?: error("Couldn't read this video")
            val rotation = retriever.meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toInt() ?: 0
            val fps = frameCount * 1000.0 / durationMs
            val stride = max(1, ceil(fps / maxFps).toInt())
            val lastIndex = minOf(frameCount, (maxDurationSec * fps).toInt()) - 1
            val indices = (0..lastIndex step stride).toList()

            createLandmarker().use { landmarker ->
                val frames = ArrayList<PoseFrame>(indices.size)
                var size = 0 to 0
                for ((n, index) in indices.withIndex()) {
                    val raw = retriever.getFrameAtIndex(index) ?: continue
                    val bitmap = upright(shrink(raw), rotation)
                    size = bitmap.width to bitmap.height
                    val timestampMs = (index * 1000.0 / fps).roundToInt().toLong()
                    val result = landmarker.detectForVideo(BitmapImageBuilder(bitmap).build(), timestampMs)
                    val pose = result.landmarks().firstOrNull()
                    frames += PoseFrame(
                        timestampMs,
                        pose?.map { Landmark(it.x(), it.y(), it.z(), it.visibility().orElse(1f)) } ?: emptyList(),
                    )
                    if (bitmap !== raw) bitmap.recycle()
                    raw.recycle()
                    onProgress((n + 1f) / indices.size)
                }
                return PoseTrack(frames, size.first, size.second)
            }
        } finally {
            retriever.release()
        }
    }

    private fun createLandmarker(): PoseLandmarker {
        fun build(delegate: Delegate) = PoseLandmarker.createFromOptions(
            context,
            PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath(MODEL).setDelegate(delegate).build())
                .setRunningMode(RunningMode.VIDEO)
                .setNumPoses(1)
                .setMinPoseDetectionConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .build(),
        )
        // GPU is much faster where it works; some phones don't support it, so fall back to CPU.
        return runCatching { build(Delegate.GPU) }.getOrElse { build(Delegate.CPU) }
    }

    private fun shrink(b: Bitmap): Bitmap {
        val scale = maxSide.toFloat() / max(b.width, b.height)
        if (scale >= 1f) return b
        return Bitmap.createScaledBitmap(b, (b.width * scale).roundToInt(), (b.height * scale).roundToInt(), true)
    }

    /**
     * getFrameAtIndex usually applies the video's rotation already; rotate only if the frame
     * still comes out sideways (portrait video returned as a landscape frame).
     */
    private fun upright(b: Bitmap, rotation: Int): Bitmap {
        val sideways = rotation == 90 || rotation == 270
        if (!sideways || b.height >= b.width) return b
        val m = Matrix().apply { postRotate(rotation.toFloat()) }
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    }

    private fun MediaMetadataRetriever.meta(key: Int): String? = extractMetadata(key)

    companion object {
        const val MODEL = "pose_landmarker_full.task"
    }
}
