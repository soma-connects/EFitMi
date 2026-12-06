package app.efitmi.android.segmentation

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.Segmenter
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.tasks.await
import java.io.Closeable

/**
 * Anything that can say, for every pixel of a photo, how likely it is that the
 * pixel is the person.
 *
 * The rest of the app depends on this, not on ML Kit. How good the silhouette
 * is decides how good every measurement is, and it is the part most likely to
 * be replaced, so swapping it must not touch the measurement code.
 */
interface PersonSegmenter {
    suspend fun segment(photo: Bitmap): Confidence
}

/**
 * Google ML Kit "selfie" segmentation, with the model bundled in the app.
 *
 * Known limits, because they bound the accuracy of everything downstream:
 *  - The model looks at a 256x256 version of the photo, whatever the photo's
 *    own size. For a whole body filling a portrait photo that is roughly one
 *    model pixel per 0.8 cm of the person. Output edges are smoothed up from
 *    that grid, not sharper than it.
 *  - It was trained for selfies and video calls. Whole-body photos at a
 *    distance are outside what it was built for, and nobody has measured how
 *    much worse it does. See "What these numbers do not cover" in the README.
 */
class MlKitPersonSegmenter : PersonSegmenter, Closeable {
    private val segmenter: Segmenter = Segmentation.getClient(
        SelfieSegmenterOptions.Builder()
            // One still photo, not a video stream: slower per frame, more accurate.
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build(),
    )

    override suspend fun segment(photo: Bitmap): Confidence {
        // Rotation 0: the bitmap is already upright (PhotoLoader applied the camera's rotation flag).
        val result = segmenter.process(InputImage.fromBitmap(photo, 0)).await()

        val count = result.width * result.height
        val buffer = result.buffer
        buffer.rewind()
        // The buffer holds one 32-bit float per pixel: the chance it is person.
        check(buffer.remaining() >= count * Float.SIZE_BYTES) {
            "segmentation returned ${buffer.remaining()} bytes for a ${result.width}x${result.height} mask"
        }
        val values = FloatArray(count)
        buffer.asFloatBuffer().get(values)
        return Confidence(result.width, result.height, values)
    }

    override fun close() = segmenter.close()
}
