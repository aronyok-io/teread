package org.teread.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.teread.core.Scan
import org.teread.core.Selection
import org.teread.core.selection
import org.teread.core.transcribe

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TEread() }
    }
}

enum class Appearance { System, Light, Dark }
enum class Edit(val corners: Int) { Crop(2), Perspective(4) }

@Composable
private fun TEread() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { Recognizer(context.applicationContext) }
    val settings = remember { context.getSharedPreferences("appearance", 0) }
    var theme by remember { mutableStateOf(Appearance.entries.firstOrNull { it.name == settings.getString("theme", null) } ?: Appearance.System) }
    var language by remember { mutableStateOf(OcrLanguage.English) }
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var scan by remember { mutableStateOf<Scan?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<String?>(null) }
    var permitted by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val cameraAvailable = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

    DisposableEffect(engine) {
        onDispose {
            Thread(engine::close, "teread-cleanup").start()
        }
    }

    fun load(selected: OcrLanguage = language, operation: () -> Bitmap) {
        if (working) return
        working = true
        error = null
        scope.launch {
            try {
                val bitmap = withContext(Dispatchers.IO) { operation() }
                image = bitmap
                scan = null
                scan = withContext(Dispatchers.Default) { engine.scan(bitmap, selected) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = "Couldn’t process the image. Check the image or try again."
            } catch (_: UnsatisfiedLinkError) {
                error = "OCR is unavailable on this device."
            } finally {
                working = false
            }
        }
    }

    val openImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) load { readImage(context.contentResolver, uri) }
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { result ->
        permitted = result
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val value = pendingExport
        pendingExport = null
        if (uri != null && value != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    require(uri.scheme == "content")
                    val stream = context.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot write")
                    stream.bufferedWriter(Charsets.UTF_8).use { it.write(value) }
                }
                Toast.makeText(context, "Text exported", Toast.LENGTH_SHORT).show()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = "Couldn’t export the text."
            }
        }
    }

    fun clear() {
        image = null
        scan = null
        error = null
    }

    val dark = when (theme) {
        Appearance.System -> isSystemInDarkTheme()
        Appearance.Light -> false
        Appearance.Dark -> true
    }
    val palette = if (dark) {
        darkColorScheme(primary = Color(0xFFA6E9C9), background = Color(0xFF101717), surface = Color(0xFF182221))
    } else {
        lightColorScheme(primary = Color(0xFF176044), background = Color(0xFFF3F8F4), surface = Color(0xFFE7F0EA))
    }
    BackHandler(image != null && !working) { clear() }

    MaterialTheme(colorScheme = palette) {
        Surface(color = palette.background, contentColor = palette.onBackground) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("TEread", Modifier.weight(1f), color = palette.onBackground, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Picker(language.label, OcrLanguage.entries, { it.label }, !working) { value ->
                        language = value
                        image?.let { bitmap -> load(value) { bitmap } }
                    }
                    Picker("Theme", Appearance.entries, { it.name }) { value ->
                        theme = value
                        settings.edit().putString("theme", value.name).apply()
                    }
                }
                if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, Modifier.padding(12.dp), color = palette.error) }
                val current = image
                if (current != null) {
                    Review(
                        current, scan, working, ::clear, { operation -> load(operation = operation) },
                        onCopy = { value ->
                            val clip = ClipData.newPlainText("TEread", value)
                            if (Build.VERSION.SDK_INT >= 33) {
                                clip.description.extras = PersistableBundle().apply {
                                    putBoolean("android.content.extra.IS_SENSITIVE", true)
                                }
                            }
                            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                            if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                        },
                        onShare = { value ->
                            val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, value)
                            context.startActivity(Intent.createChooser(intent, "Share text"))
                        },
                        onExport = { value ->
                            pendingExport = value
                            export.launch("teread.txt")
                        },
                    )
                } else if (permitted && cameraAvailable) {
                    CameraPanel(
                        language, engine, working,
                        onCapture = { bitmap -> load { bitmap } },
                        onImport = { openImage.launch("image/*") },
                        onError = { error = it },
                    )
                } else {
                    Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(if (cameraAvailable) "Allow camera access to scan live." else "Import an image to scan text.")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { openImage.launch("image/*") }, enabled = !working) { Text("Import image") }
                            if (cameraAvailable) OutlinedButton(onClick = { askPermission.launch(Manifest.permission.CAMERA) }) {
                                Text("Enable camera")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun <T> Picker(
    title: String,
    choices: List<T>,
    label: (T) -> String,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(enabled = enabled, onClick = { expanded = true }) { Text(title) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(text = { Text(label(choice)) }, onClick = {
                    expanded = false
                    onSelect(choice)
                })
            }
        }
    }
}

@Composable
private fun Review(
    image: Bitmap,
    result: Scan?,
    busy: Boolean,
    onBack: () -> Unit,
    onEdit: (() -> Bitmap) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onExport: (String) -> Unit,
) {
    val words = result?.words.orEmpty()
    var mode by remember { mutableStateOf(Selection.Word) }
    var anchor by remember(image, result) { mutableIntStateOf(-1) }
    var edit by remember(image) { mutableStateOf<Edit?>(null) }
    var corners by remember(image, edit) { mutableStateOf(emptyList<ImagePoint>()) }
    var showCode by remember(result) { mutableStateOf(words.isEmpty() && result?.code != null) }
    val selected = words.selection(if (mode == Selection.All) 0 else anchor, mode)
    val transcription = remember(words) { words.transcribe(words.indices.toSet()) }
    val shownText = when {
        showCode -> result?.code?.text.orEmpty()
        selected.isEmpty() -> transcription
        else -> words.transcribe(selected)
    }
    var field by remember(image, result, shownText, showCode) {
        mutableStateOf(TextFieldValue(shownText))
    }
    val range = field.selection
    val output = if (range.collapsed) field.text else field.text.substring(range.min, range.max)

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, enabled = !busy) { Text("Back") }
            Spacer(Modifier.weight(1f))
            Picker("Edit image", listOf("Rotate", "Crop", "Straighten"), { it }, !busy) { action ->
                when (action) {
                    "Rotate" -> onEdit { image.rotated(90) }
                    "Crop" -> edit = Edit.Crop
                    "Straighten" -> edit = Edit.Perspective
                }
            }
        }
        ImageReview(
            image, words, selected, corners, Modifier.weight(1f).fillMaxWidth(),
            onTap = { point ->
                if (!busy) {
                    val activeEdit = edit
                    if (activeEdit != null) {
                        if (corners.size < activeEdit.corners) corners = corners + point
                    } else {
                        val index = words.indexOfFirst { it.bounds.contains(point.x, point.y) }
                        if (index >= 0) {
                            if (mode == Selection.All) mode = Selection.Word
                            anchor = index
                            showCode = false
                        }
                    }
                }
            },
        )
        val activeEdit = edit
        if (activeEdit != null) {
            val instruction = when (activeEdit) {
                Edit.Crop -> "Tap opposite corners of the crop."
                Edit.Perspective -> "Tap the four corners clockwise, starting at the top left."
            }
            Text(instruction, Modifier.padding(12.dp))
            Row(Modifier.padding(horizontal = 8.dp)) {
                TextButton(onClick = { edit = null }) { Text("Cancel") }
                TextButton(onClick = { corners = emptyList() }) { Text("Reset") }
                Button(enabled = !busy && corners.size == activeEdit.corners, onClick = {
                    val points = corners
                    edit = null
                    onEdit {
                        when (activeEdit) {
                            Edit.Crop -> image.crop(points[0], points[1])
                            Edit.Perspective -> image.rectify(points)
                        }
                    }
                }) { Text("Apply") }
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                tonalElevation = 2.dp,
            ) {
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (showCode) "Code result" else "Detected text",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (words.isNotEmpty()) {
                            Picker(if (mode == Selection.All) "All text" else mode.name,
                                Selection.entries, { if (it == Selection.All) "Select all" else it.name },
                            ) {
                                mode = it
                                if (anchor < 0) anchor = 0
                                showCode = false
                            }
                        }
                        if (result?.code != null && words.isNotEmpty()) {
                            TextButton(onClick = { showCode = !showCode }) { Text(if (showCode) "OCR" else "Code") }
                        }
                    }
                    if (shownText.isNotEmpty() && !busy) {
                        Text(
                            "Touch and hold, then drag the handles to select text.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        BasicTextField(
                            value = field,
                            onValueChange = { field = it },
                            readOnly = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                                .padding(12.dp)
                                .heightIn(max = 124.dp)
                                .verticalScroll(rememberScrollState()),
                        )
                    } else {
                        Text(
                            if (busy) "Reading image…" else if (result != null) "No text or code found." else "Text will appear here.",
                            Modifier.padding(vertical = 8.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (output.isNotEmpty() && !busy) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onCopy(output) }) { Text(if (range.collapsed) "Copy text" else "Copy selection") }
                        TextButton(onClick = { onShare(output) }) { Text("Share") }
                        TextButton(onClick = { onExport(output) }) { Text("Export") }
                    }
                }
            }
        }
    }
}
