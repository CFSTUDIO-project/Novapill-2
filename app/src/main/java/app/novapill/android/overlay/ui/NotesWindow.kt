package app.novapill.android.overlay.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.NovaGraph
import app.novapill.android.core.Note
import app.novapill.android.core.NotesLogic
import app.novapill.android.data.NotesDb
import app.novapill.android.overlay.FloatingHandle
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.components.pressable
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType
import app.novapill.android.util.IntentLauncher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val NONE = -1L

internal enum class SaveState { IDLE, DIRTY, SAVED }

/**
 * Everything the notes window knows while it is open: the list, the note being edited and its save state.
 * Edits are kept in memory and written by [flush] (the window does it 0.7 s after the last keystroke, on the Save
 * button, when going back and when the window closes). A note that was left completely empty is thrown away.
 */
@Stable
internal class NotesModel(private val db: NotesDb, private val scope: CoroutineScope) {
    var notes by mutableStateOf<List<Note>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    var openId by mutableLongStateOf(NONE)
        private set
    var title by mutableStateOf("")
        private set
    var body by mutableStateOf(TextFieldValue(""))
        private set
    var saveState by mutableStateOf(SaveState.IDLE)
        private set
    var editVersion by mutableIntStateOf(0)
        private set
    var query by mutableStateOf("")
    var armedDelete by mutableStateOf(false)
    var hint by mutableStateOf<String?>(null)

    val editing: Boolean get() = openId != NONE
    val openPinned: Boolean get() = notes.firstOrNull { it.id == openId }?.pinned == true

    fun load() {
        scope.launch {
            val list = withContext(Dispatchers.IO) {
                try {
                    db.all()
                } catch (_: RuntimeException) {
                    emptyList()
                }
            }
            notes = NotesLogic.sorted(list)
            loaded = true
        }
    }

    fun newNote(text: String = "") {
        scope.launch {
            val now = System.currentTimeMillis()
            val id = try {
                withContext(Dispatchers.IO) { db.insert("", text, now) }
            } catch (_: RuntimeException) {
                hint = "The note could not be created"
                return@launch
            }
            val note = Note(id, "", text, false, now, now)
            notes = NotesLogic.sorted(notes + note)
            open(note)
        }
    }

    fun newFromClipboard(context: Context) {
        val text = ClipboardText.read(context)
        if (text == null) {
            hint = "Nothing to paste. Copy some text first."
            return
        }
        newNote(text)
    }

    fun open(note: Note) {
        openId = note.id
        title = note.title
        body = TextFieldValue(note.body)
        saveState = SaveState.IDLE
        armedDelete = false
    }

    fun onTitle(value: String) {
        if (value == title) return
        title = value
        touched()
    }

    fun onBody(value: TextFieldValue) {
        val changed = value.text != body.text
        body = value
        if (changed) touched()
    }

    private fun touched() {
        saveState = SaveState.DIRTY
        editVersion++
    }

    /** Inserts clipboard text where the cursor is. */
    fun paste(context: Context) {
        val text = ClipboardText.read(context)
        if (text == null) {
            hint = "Nothing to paste. Copy some text first."
            return
        }
        val selection = body.selection
        val (next, cursor) = NotesLogic.insertAt(body.text, selection.start, selection.end, text)
        body = TextFieldValue(next, TextRange(cursor))
        touched()
        hint = "Pasted"
    }

    fun copy(context: Context) {
        hint = if (ClipboardText.write(context, displayTitle(), body.text)) "Copied" else "Android refused to copy"
    }

    fun share(context: Context) {
        flush()
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, displayTitle())
            .putExtra(Intent.EXTRA_TEXT, NotesLogic.exportText(title, body.text))
        if (!IntentLauncher.start(context, Intent.createChooser(send, "Share note"))) hint = "No app can take it"
    }

    fun displayTitle(): String = NotesLogic.displayTitle(title, body.text)

    fun togglePin(id: Long) {
        val current = notes.firstOrNull { it.id == id } ?: return
        val next = !current.pinned
        notes = NotesLogic.sorted(notes.map { if (it.id == id) it.copy(pinned = next) else it })
        db.later { db.setPinned(id, next) }
    }

    /** Writes the open note when it has changed since the last write. */
    fun flush() {
        val id = openId
        if (id == NONE || saveState != SaveState.DIRTY) return
        val t = title
        val b = body.text
        val now = System.currentTimeMillis()
        val current = notes.firstOrNull { it.id == id } ?: return
        val updated = current.copy(title = t, body = b, updated = now)
        notes = NotesLogic.sorted(notes.map { if (it.id == id) updated else it })
        saveState = SaveState.SAVED
        db.later { db.update(id, t, b, now) }
    }

    /** Back to the list. An empty note is discarded instead of kept. */
    fun closeEditor() {
        val id = openId
        if (id == NONE) return
        if (NotesLogic.isBlank(title, body.text)) {
            notes = notes.filterNot { it.id == id }
            db.later { db.delete(id) }
        } else {
            flush()
        }
        openId = NONE
        title = ""
        body = TextFieldValue("")
        saveState = SaveState.IDLE
        armedDelete = false
    }

    /** Deleting needs a second tap on the bin within three seconds. */
    fun deleteOpen() {
        val id = openId
        if (id == NONE) return
        if (!armedDelete) {
            armedDelete = true
            hint = "Tap the bin again to delete"
            return
        }
        notes = notes.filterNot { it.id == id }
        db.later { db.delete(id) }
        openId = NONE
        title = ""
        body = TextFieldValue("")
        saveState = SaveState.IDLE
        armedDelete = false
    }

    /** The window is closing: write everything and wait for the writer, so nothing is lost. */
    fun finish() {
        closeEditor()
        db.flush()
    }
}

private object ClipboardText {
    fun read(context: Context): String? = try {
        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
        if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(context)?.toString()?.takeIf { it.isNotEmpty() } else null
    } catch (_: RuntimeException) {
        // Android only hands the clipboard to the app that has focus; without it the read fails or is empty.
        null
    }

    fun write(context: Context, label: String, text: String): Boolean = try {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, text))
        true
    } catch (_: RuntimeException) {
        false
    }
}

// -------------------------------------------------------------------------------------------------
// The window
// -------------------------------------------------------------------------------------------------

@Composable
internal fun FloatingNotesWindow(handle: FloatingHandle) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val model = remember { NotesModel(NovaGraph.notes, scope) }
    LaunchedEffect(Unit) { model.load() }
    LaunchedEffect(model.editVersion) {
        if (model.editVersion > 0) {
            delay(700)
            model.flush()
        }
    }
    LaunchedEffect(model.hint) {
        if (model.hint != null) {
            delay(2400)
            model.hint = null
        }
    }
    LaunchedEffect(model.armedDelete) {
        if (model.armedDelete) {
            delay(3000)
            model.armedDelete = false
        }
    }
    DisposableEffect(Unit) { onDispose { model.finish() } }

    val editing = model.editing
    FloatingFrame(
        title = if (editing) model.displayTitle() else "NOTES",
        titleStyle = if (editing) NovaType.BodyStrong.copy(fontSize = 14.sp, lineHeight = 18.sp) else NovaType.Label,
        buttonsZone = 150.dp,
        buttons = {
            if (editing) {
                RoundButton(NovaIcon.CHEVRON_LEFT, "Back to the notes", { model.closeEditor() }, size = 40.dp, container = NovaColors.Surface3, iconSize = 18.dp)
                Spacer(Modifier.width(6.dp))
                SaveButton(model)
            } else {
                RoundButton(NovaIcon.PLUS, "New note", { model.newNote() }, size = 40.dp, container = NovaColors.Surface3, iconSize = 18.dp)
            }
            Spacer(Modifier.width(6.dp))
            RoundButton(NovaIcon.CLOSE, "Close notes", { handle.close() }, size = 40.dp, container = NovaColors.Surface3, iconSize = 16.dp)
        },
    ) {
        AnimatedContent(
            targetState = editing,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val into = if (targetState) 1 else -1
                (slideInHorizontally(spring<IntOffset>(dampingRatio = 0.9f, stiffness = 500f)) { it * into / 5 } + fadeIn(tween(160))) togetherWith
                    (slideOutHorizontally(tween<IntOffset>(160)) { -it * into / 6 } + fadeOut(tween(120)))
            },
            label = "notesScreen",
        ) { isEditing ->
            if (isEditing) NoteEditor(model, context) else NotesList(model, context)
        }
    }
}

@Composable
private fun SaveButton(model: NotesModel) {
    val dirty = model.saveState == SaveState.DIRTY
    val tint by animateColorAsState(if (dirty) NovaColors.Crimson else NovaColors.Text2, tween(180), label = "saveTint")
    RoundButton(
        icon = if (dirty) NovaIcon.SAVE else NovaIcon.CHECK,
        label = if (dirty) "Save now" else "Saved",
        onClick = { model.flush() },
        size = 40.dp,
        container = NovaColors.Surface3,
        tint = tint,
        iconSize = 18.dp,
    )
}

// -------------------------------------------------------------------------------------------------
// The list
// -------------------------------------------------------------------------------------------------

@Composable
private fun NotesList(model: NotesModel, context: Context) {
    val shown = remember(model.notes, model.query) { model.notes.filter { NotesLogic.matches(it, model.query) } }
    val now = remember(model.notes) { System.currentTimeMillis() }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchField(model.query, { model.query = it }, Modifier.weight(1f))
            RoundButton(
                NovaIcon.CLIPBOARD,
                "New note from the clipboard",
                { model.newFromClipboard(context) },
                size = 40.dp,
                container = NovaColors.Surface3,
                iconSize = 18.dp,
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                !model.loaded -> Unit
                model.notes.isEmpty() -> EmptyNotes(onNew = { model.newNote() }, onClipboard = { model.newFromClipboard(context) })
                shown.isEmpty() -> PillText(
                    "No note matches",
                    NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    Modifier.align(Alignment.TopCenter).padding(top = 28.dp),
                    color = NovaColors.Text3,
                )
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    items(shown, key = { it.id }) { note ->
                        NoteRow(
                            note = note,
                            now = now,
                            modifier = Modifier.animateItem(),
                            onOpen = { model.open(note) },
                            onPin = { model.togglePin(note.id) },
                        )
                    }
                }
            }
            val hint = model.hint
            if (hint != null) HintChip(hint, Modifier.align(Alignment.BottomCenter).padding(10.dp))
        }
    }
}

@Composable
private fun NoteRow(note: Note, now: Long, modifier: Modifier, onOpen: () -> Unit, onPin: () -> Unit) {
    val preview = remember(note.title, note.body) { NotesLogic.preview(note.title, note.body) }
    Row(
        modifier
            .fillMaxWidth()
            .pressable(label = "Open note", pressedScale = 0.985f, onClick = onOpen)
            .clip(RoundedCornerShape(14.dp))
            .padding(start = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PillText(
                    NotesLogic.displayTitle(note.title, note.body),
                    NovaType.BodyStrong.copy(fontSize = 15.sp, lineHeight = 20.sp),
                    Modifier.weight(1f, fill = false),
                )
                PillText(
                    NotesLogic.age(now, note.updated),
                    NovaType.Caption.copy(fontSize = 11.sp, lineHeight = 14.sp),
                    Modifier.padding(start = 8.dp),
                    color = NovaColors.Text3,
                )
            }
            if (preview.isNotEmpty()) {
                PillText(
                    preview,
                    NovaType.Caption.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    Modifier.padding(top = 2.dp),
                    color = NovaColors.Text3,
                    maxLines = 2,
                )
            }
        }
        RoundButton(
            icon = NovaIcon.PIN,
            label = if (note.pinned) "Unpin note" else "Pin note",
            onClick = onPin,
            size = 40.dp,
            tint = if (note.pinned) NovaColors.Crimson else NovaColors.Text4,
            iconSize = 17.dp,
        )
    }
}

@Composable
private fun EmptyNotes(onNew: () -> Unit, onClipboard: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NovaIconView(NovaIcon.NOTE, NovaColors.Text4, size = 40.dp)
        Spacer(Modifier.height(10.dp))
        PillText("No notes yet", NovaType.BodyStrong, color = NovaColors.Text1)
        PillText(
            "Write one, or keep a long text you copied.",
            NovaType.Caption.copy(fontSize = 12.sp, lineHeight = 16.sp),
            Modifier.padding(top = 2.dp),
            color = NovaColors.Text3,
            maxLines = 2,
            align = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("New", onNew, icon = NovaIcon.PLUS, container = NovaColors.Crimson, content = NovaColors.White, height = 40.dp)
            PillButton("From clipboard", onClipboard, icon = NovaIcon.CLIPBOARD, height = 40.dp)
        }
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.height(40.dp).clip(CircleShape).background(NovaColors.Surface3).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NovaIconView(NovaIcon.SEARCH, NovaColors.Text3, size = 16.dp)
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = NovaType.Body.copy(color = NovaColors.Text1, fontSize = 14.sp, lineHeight = 18.sp),
            cursorBrush = SolidColor(NovaColors.Crimson),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) PillText("Search notes", NovaType.Body.copy(fontSize = 14.sp, lineHeight = 18.sp), color = NovaColors.Text4)
                    inner()
                }
            },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun HintChip(text: String, modifier: Modifier = Modifier) {
    PillText(
        text,
        NovaType.Caption.copy(fontSize = 12.sp, lineHeight = 16.sp),
        modifier.clip(CircleShape).background(NovaColors.Surface3).padding(horizontal = 14.dp, vertical = 8.dp),
        color = NovaColors.Text1,
    )
}

// -------------------------------------------------------------------------------------------------
// The editor
// -------------------------------------------------------------------------------------------------

@Composable
private fun NoteEditor(model: NotesModel, context: Context) {
    val titleStyle = NovaType.Title.copy(fontSize = 17.sp, lineHeight = 22.sp)
    val bodyStyle = NovaType.Body.copy(color = NovaColors.Text1, fontSize = 15.sp, lineHeight = 22.sp)
    Column(Modifier.fillMaxSize()) {
        BasicTextField(
            value = model.title,
            onValueChange = model::onTitle,
            singleLine = true,
            textStyle = titleStyle,
            cursorBrush = SolidColor(NovaColors.Crimson),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth()) {
                    if (model.title.isEmpty()) PillText("Title", titleStyle, color = NovaColors.Text4)
                    inner()
                }
            },
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp),
        )
        PillText(
            model.hint ?: NotesLogic.stats(model.body.text),
            NovaType.Caption.copy(fontSize = 11.sp, lineHeight = 14.sp),
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            color = if (model.hint != null) NovaColors.Crimson else NovaColors.Text3,
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(NovaColors.Hairline))
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            BasicTextField(
                value = model.body,
                onValueChange = model::onBody,
                textStyle = bodyStyle,
                cursorBrush = SolidColor(NovaColors.Crimson),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth().defaultMinSize(minHeight = 160.dp)) {
                        if (model.body.text.isEmpty()) PillText("Write or paste here", bodyStyle, color = NovaColors.Text4)
                        inner()
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(NovaColors.Hairline))
        EditorToolbar(model, context)
    }
}

@Composable
private fun EditorToolbar(model: NotesModel, context: Context) {
    val armed = model.armedDelete
    val deleteContainer by animateColorAsState(
        if (armed) NovaColors.Danger.copy(alpha = 0.22f) else NovaColors.Surface3,
        tween(160),
        label = "deleteContainer",
    )
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 28.dp, top = 6.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton(NovaIcon.CLIPBOARD, "Paste at the cursor", { model.paste(context) }, size = 40.dp, container = NovaColors.Surface3, iconSize = 18.dp)
        RoundButton(NovaIcon.COPY, "Copy the whole note", { model.copy(context) }, size = 40.dp, container = NovaColors.Surface3, iconSize = 18.dp)
        RoundButton(NovaIcon.SHARE, "Share the note", { model.share(context) }, size = 40.dp, container = NovaColors.Surface3, iconSize = 18.dp)
        RoundButton(
            NovaIcon.PIN,
            if (model.openPinned) "Unpin note" else "Pin note",
            { model.togglePin(model.openId) },
            size = 40.dp,
            container = NovaColors.Surface3,
            tint = if (model.openPinned) NovaColors.Crimson else NovaColors.Text1,
            iconSize = 18.dp,
        )
        RoundButton(
            NovaIcon.TRASH,
            if (armed) "Confirm delete" else "Delete the note",
            { model.deleteOpen() },
            size = 40.dp,
            container = deleteContainer,
            tint = if (armed) NovaColors.Danger else NovaColors.Text1,
            iconSize = 18.dp,
        )
    }
}
