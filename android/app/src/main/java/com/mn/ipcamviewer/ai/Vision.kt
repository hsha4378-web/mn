package com.mn.ipcamviewer.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import com.google.android.gms.tasks.Tasks
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.TimeUnit

/** A person or vehicle found in a frame. Box in the frame's pixels. */
data class Found(val kind: Kind, val label: String, val score: Float, val box: RectF)

enum class Kind { PERSON, VEHICLE }

/**
 * On-device AI, no internet needed:
 * - EfficientDet-Lite0 (COCO) finds people, cars, trucks, buses, motorcycles
 * - ML Kit text recognition reads number plates
 * Everything runs on the caller's (background) thread; one instance is shared by all cameras.
 */
class Vision private constructor(context: Context) {
    private val detector: ObjectDetector = ObjectDetector.createFromOptions(
        context,
        ObjectDetector.ObjectDetectorOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("efficientdet_lite0.tflite").build())
            .setRunningMode(RunningMode.IMAGE)
            .setScoreThreshold(0.45f)
            .setMaxResults(15)
            .build(),
    )
    private val ocr = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    @Synchronized
    fun detect(frame: Bitmap): List<Found> {
        val r = detector.detect(BitmapImageBuilder(frame).build())
        return r.detections().mapNotNull { d ->
            val c = d.categories().maxByOrNull { it.score() } ?: return@mapNotNull null
            val kind = kindOf(c.categoryName()) ?: return@mapNotNull null
            Found(kind, c.categoryName(), c.score(), RectF(d.boundingBox()))
        }
    }

    /** Reads the number plate in a vehicle picture, null if no plate-like text is clear enough. */
    fun readPlate(vehicle: Bitmap): String? {
        val text = Tasks.await(ocr.process(InputImage.fromBitmap(vehicle, 0)), 10, TimeUnit.SECONDS)
        val lines = text.textBlocks.flatMap { it.lines }.map { it.text }
        return Plates.best(lines)
    }

    companion object {
        @Volatile private var instance: Vision? = null
        fun get(context: Context): Vision =
            instance ?: synchronized(this) { instance ?: Vision(context.applicationContext).also { instance = it } }

        fun kindOf(label: String): Kind? = when (label) {
            "person" -> Kind.PERSON
            "car", "truck", "bus", "motorcycle" -> Kind.VEHICLE
            else -> null
        }
    }
}
