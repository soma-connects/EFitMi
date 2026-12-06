package app.efitmi.android

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.efitmi.android.photo.PhotoLoader
import app.efitmi.android.photo.tintPersonPixels
import app.efitmi.android.segmentation.MlKitPersonSegmenter
import app.efitmi.android.segmentation.PersonSegmenter
import app.efitmi.android.segmentation.toMask
import app.efitmi.core.Checked
import app.efitmi.core.Mask
import app.efitmi.core.Measurement
import app.efitmi.core.Measurer
import app.efitmi.core.View as BodyView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/** One photo after segmentation: the silhouette to measure, and a picture of it to show. */
class Segmented(val mask: Mask, val preview: Bitmap)

/** Everything the screen shows. The screen draws this and nothing else. */
data class UiState(
    val heightText: String = "",
    val front: Segmented? = null,
    val side: Segmented? = null,
    /** Photos still being read and cut out. */
    val loading: Set<BodyView> = emptySet(),
    val measuring: Boolean = false,
    /** The last answer: numbers with their error bars, or a refusal that says what to fix. */
    val outcome: Checked<Measurement>? = null,
    /** A photo could not be read at all (not the same as a refusal to measure). */
    val problem: String? = null,
    /** Which photo the in-app camera is open for, or null when it is closed. */
    val cameraFor: BodyView? = null,
) {
    /** Null until the person has typed a usable height. There is no default. */
    val heightCm: Double? get() = parseHeightCm(heightText)

    val canMeasure: Boolean
        get() = heightCm != null && front != null && side != null && loading.isEmpty() && !measuring
}

/**
 * Holds the screen's state and does the slow work (reading photos, running the
 * segmentation model, measuring) off the main thread.
 *
 * Why a ViewModel: it survives the screen rotating, so a person who turns their
 * phone does not lose both photos.
 */
class MeasureViewModel(app: Application) : AndroidViewModel(app) {
    // The same Measurer the validation tool scored against BodyM, with the shipped model.
    private val measurer = Measurer()
    private val segmenter: PersonSegmenter = MlKitPersonSegmenter()

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun setHeight(text: String) = _state.update { it.copy(heightText = text, outcome = null) }

    fun openCamera(view: BodyView) = _state.update { it.copy(cameraFor = view, problem = null) }

    fun closeCamera() = _state.update { it.copy(cameraFor = null) }

    /** [uri] is a gallery photo, or a file the in-app camera just saved in this app's private cache. */
    fun choosePhoto(view: BodyView, uri: Uri) {
        _state.update { it.copy(loading = it.loading + view, outcome = null, problem = null) }
        viewModelScope.launch {
            val result = try {
                val bitmap = withContext(Dispatchers.IO) {
                    PhotoLoader.load(getApplication<Application>().contentResolver, uri)
                }
                val confidence = segmenter.segment(bitmap)
                Result.success(withContext(Dispatchers.Default) { cutOut(bitmap, confidence.toMask()) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                // The picture is now in memory (or unreadable); a copy of a body photo should not stay on disk.
                discardIfOurCapture(uri)
            }
            _state.update { s ->
                val s2 = s.copy(loading = s.loading - view)
                result.fold(
                    onSuccess = { if (view == BodyView.FRONT) s2.copy(front = it) else s2.copy(side = it) },
                    onFailure = { s2.copy(problem = "That photo could not be read (${it.message ?: it::class.simpleName}). Try another.") },
                )
            }
        }
    }

    fun measure() {
        val s = _state.value
        val height = s.heightCm ?: return
        val front = s.front ?: return
        val side = s.side ?: return
        _state.update { it.copy(measuring = true, outcome = null) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Default) { measurer.measure(front.mask, side.mask, height) }
            _state.update { it.copy(measuring = false, outcome = outcome) }
        }
    }

    /**
     * Deletes [uri] if it is a photo the in-app camera saved in this app's cache folder.
     * Anything else (a gallery photo, a file elsewhere) is never touched.
     */
    private fun discardIfOurCapture(uri: Uri) {
        if (uri.scheme != "file") return
        val file = java.io.File(uri.path ?: return)
        val cache = getApplication<Application>().cacheDir.canonicalPath + java.io.File.separator
        if (file.canonicalPath.startsWith(cache)) file.delete()
    }

    override fun onCleared() {
        (segmenter as? java.io.Closeable)?.close()
    }

    private fun cutOut(bitmap: Bitmap, mask: Mask): Segmented {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val tinted = tintPersonPixels(pixels, w, h, mask)
        return Segmented(mask, Bitmap.createBitmap(tinted, w, h, Bitmap.Config.ARGB_8888))
    }
}
