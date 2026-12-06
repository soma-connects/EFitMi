package app.efitmi.android.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.efitmi.android.MeasureViewModel
import app.efitmi.android.Segmented
import app.efitmi.core.Checked
import app.efitmi.core.Girth
import app.efitmi.core.View as BodyView
import kotlin.math.roundToInt

/**
 * The whole app, for now: type a height, pick a front and a side photo, read the answer.
 *
 * Compose draws whatever [MeasureViewModel.state] says. Nothing here holds state
 * of its own, so rotating the phone or switching apps cannot lose a photo.
 */
@Composable
fun MeasureScreen(vm: MeasureViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()

    // The system photo picker needs no permission: the person hands us one photo at a time.
    val pickFront = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.choosePhoto(BodyView.FRONT, uri)
    }
    val pickSide = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.choosePhoto(BodyView.SIDE, uri)
    }
    val imageOnly = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("EFitMi", style = MaterialTheme.typography.headlineMedium)
            Text("Chest, waist and hip from two photos and your height.")

            OutlinedTextField(
                value = state.heightText,
                onValueChange = vm::setHeight,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Your height (cm)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                supportingText = { Text("Needed. It sets the scale of both photos, so no number can be given without it.") },
            )

            PhotoCard(
                title = "Front photo",
                segmented = state.front,
                loading = BodyView.FRONT in state.loading,
                onChoose = { pickFront.launch(imageOnly) },
            )
            PhotoCard(
                title = "Side photo",
                segmented = state.side,
                loading = BodyView.SIDE in state.loading,
                onChoose = { pickSide.launch(imageOnly) },
            )

            state.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(onClick = vm::measure, enabled = state.canMeasure, modifier = Modifier.fillMaxWidth()) {
                Text(if (state.measuring) "Measuring..." else "Measure")
            }

            when (val outcome = state.outcome) {
                null -> Unit
                is Checked.Ok -> ResultCard(outcome.value.girths)
                is Checked.Refused -> RefusalCard(outcome.reason.advice, outcome.detail)
            }

            Guidance()
        }
    }
}

@Composable
private fun PhotoCard(title: String, segmented: Segmented?, loading: Boolean, onChoose: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            when {
                loading -> CircularProgressIndicator()
                segmented != null -> {
                    Image(
                        bitmap = segmented.preview.asImageBitmap(),
                        contentDescription = "$title, with the outline found for you tinted red",
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        contentScale = ContentScale.Fit,
                    )
                    Text(
                        "The red area is what will be measured. If it is not just your body, choose another photo.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            OutlinedButton(onClick = onChoose, enabled = !loading) {
                Text(if (segmented == null) "Choose photo" else "Choose a different photo")
            }
        }
    }
}

@Composable
private fun ResultCard(girths: List<Girth>) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Your measurements", style = MaterialTheme.typography.titleMedium)
            for (g in girths) {
                Column {
                    // Whole centimetres: the typical error is several cm, so a decimal would claim a precision we do not have.
                    Text(
                        "${g.name.replaceFirstChar { it.uppercase() }}: ${g.cm.roundToInt()} cm",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Typically about ${g.typicalErrorCm.roundToInt()} cm off. " +
                            "One time in ten, more than ${g.rareErrorCm.roundToInt()} cm off.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Text(
                "Those error figures were measured on clean silhouettes from a 3D-scan dataset, " +
                    "not on phone photos. A phone's cut-out is rougher and has not been measured yet, " +
                    "so your result may be further off. This is not a tailor's measurement.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun RefusalCard(advice: String, detail: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("No measurement yet", style = MaterialTheme.typography.titleMedium)
            Text(advice, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall)
            Text(
                "A wrong number that looks right is worse than none, so nothing is shown until the photos can support one.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun Guidance() {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("For a usable photo", style = MaterialTheme.typography.titleMedium)
            Text("- Your whole body from head to feet in both photos. Cut-off feet are the most common reason for no result.")
            Text("- Hold the phone upright, with a plain background behind you.")
            Text("- Fitted clothes. Loose clothing adds to the measurement.")
            Text("- Front photo: arms a little away from your body. Side photo: stand side-on to the camera.")
        }
    }
}
