package com.ex.diary

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.ex.diary.data.DiaryBlock
import com.ex.diary.data.DiaryEntry
import com.ex.diary.data.DiaryRepository
import com.ex.diary.data.PasswordStore
import com.ex.diary.data.RichText
import com.ex.diary.data.StyleFlag
import com.ex.diary.data.TextSpan
import com.ex.diary.data.TypingStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.crypto.SecretKey

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            MaterialTheme {
                DiaryApp()
            }
        }
    }
}

// ─── State Models for Block Editor ──────────────────────────────────────────

class TextBlockState(
    initialText: String = "",
    initialSpans: List<TextSpan> = emptyList(),
) {
    val id: String = UUID.randomUUID().toString()
    var textFieldValue by mutableStateOf(TextFieldValue(initialText))
    var spans by mutableStateOf(initialSpans)
    var typingStyle by mutableStateOf(TypingStyle())
}

class ImageBlockState(
    val fileName: String,
    initialBitmap: Bitmap? = null,
) {
    val id: String = UUID.randomUUID().toString()
    var bitmap by mutableStateOf(initialBitmap)
}

sealed interface EditorBlockItem {
    val id: String
    class Text(val state: TextBlockState) : EditorBlockItem {
        override val id: String = state.id
    }
    class Image(val state: ImageBlockState) : EditorBlockItem {
        override val id: String = state.id
    }
}

// ─── Root App ───────────────────────────────────────────────────────────────

@Composable
fun DiaryApp() {
    val context = LocalContext.current
    val passwordStore = remember { PasswordStore(context) }
    val repository = remember { DiaryRepository(context) }

    var screen by rememberSaveable { mutableStateOf("lock") }
    var editingEntryId by rememberSaveable { mutableStateOf<String?>(null) }
    var masterKey by remember { mutableStateOf<SecretKey?>(null) }

    // Auto-skip lock if no password set yet
    LaunchedEffect(Unit) {
        if (!passwordStore.hasPassword()) {
            screen = "setup"
        }
    }

    when (screen) {
        "lock" -> LockScreen(
            passwordStore = passwordStore,
            onUnlocked = { key ->
                masterKey = key
                screen = "list"
            },
            onSetup = { screen = "setup" },
        )
        "setup" -> SetupPasswordScreen(
            passwordStore = passwordStore,
            onCreated = { key ->
                masterKey = key
                screen = "list"
            },
        )
        "list" -> {
            val key = masterKey
            if (key != null) {
                DiaryListScreen(
                    repository = repository,
                    masterKey = key,
                    onNewEntry = {
                        editingEntryId = null
                        screen = "editor"
                    },
                    onEditEntry = { id ->
                        editingEntryId = id
                        screen = "editor"
                    },
                    onLock = {
                        masterKey = null
                        screen = "lock"
                    },
                )
            }
        }
        "editor" -> {
            val key = masterKey
            if (key != null) {
                EditorScreen(
                    repository = repository,
                    masterKey = key,
                    entryId = editingEntryId,
                    onBack = { screen = "list" },
                )
            }
        }
    }
}

// ─── Lock Screen ────────────────────────────────────────────────────────────

@Composable
fun LockScreen(
    passwordStore: PasswordStore,
    onUnlocked: (SecretKey) -> Unit,
    onSetup: () -> Unit,
) {
    var password by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    if (!passwordStore.hasPassword()) {
        LaunchedEffect(Unit) { onSetup() }
        return
    }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = "Diary Terkunci",
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Masukkan kata sandi untuk membuka",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    error = null
                },
                label = { Text("Kata sandi") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { e -> { Text(e) } },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    val key = passwordStore.unlock(password.toCharArray())
                    if (key != null) {
                        onUnlocked(key)
                    } else {
                        error = "Kata sandi salah"
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = password.isNotEmpty(),
            ) {
                Text("Buka")
            }
        }
    }
}

// ─── Setup Password Screen ─────────────────────────────────────────────────

@Composable
fun SetupPasswordScreen(
    passwordStore: PasswordStore,
    onCreated: (SecretKey) -> Unit,
) {
    var password by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = "Buat Kata Sandi",
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Kata sandi ini akan mengunci diary kamu",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    error = null
                },
                label = { Text("Kata sandi") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = confirm,
                onValueChange = {
                    confirm = it
                    error = null
                },
                label = { Text("Ulangi kata sandi") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { e -> { Text(e) } },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    when {
                        password.length < 4 -> error = "Minimal 4 karakter"
                        password != confirm -> error = "Kata sandi tidak sama"
                        else -> {
                            val key = passwordStore.create(password.toCharArray())
                            onCreated(key)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = password.isNotEmpty() && confirm.isNotEmpty(),
            ) {
                Text("Simpan Kata Sandi")
            }
        }
    }
}

// ─── Diary List Screen ──────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaryListScreen(
    repository: DiaryRepository,
    masterKey: SecretKey,
    onNewEntry: () -> Unit,
    onEditEntry: (String) -> Unit,
    onLock: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val entries = remember { mutableStateListOf<DiaryEntry>() }
    var deleteTarget by remember { mutableStateOf<DiaryEntry?>(null) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val loaded = repository.list(masterKey)
            entries.clear()
            entries.addAll(loaded)
        }
    }

    // Delete confirmation dialog
    deleteTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus catatan?") },
            text = { Text("Catatan dan gambar di dalamnya akan dihapus.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch(Dispatchers.IO) {
                        repository.deleteEntry(masterKey, entry.id)
                        withContext(Dispatchers.Main) {
                            entries.remove(entry)
                            deleteTarget = null
                        }
                    }
                }) { Text("Hapus", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Batal") }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Note Diary") },
                actions = {
                    IconButton(onClick = onLock) {
                        Icon(Icons.Default.Lock, contentDescription = "Kunci")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onNewEntry) {
                Icon(Icons.Default.Add, contentDescription = "Catatan baru")
            }
        },
    ) { innerPadding ->
        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Belum ada catatan.\nKetuk + untuk menulis.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 80.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(entries, key = { it.id }) { entry ->
                    DiaryEntryCard(
                        entry = entry,
                        onClick = { onEditEntry(entry.id) },
                        onDelete = { deleteTarget = entry },
                    )
                }
            }
        }
    }
}

@Composable
fun DiaryEntryCard(
    entry: DiaryEntry,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }
    val imageCount = entry.imageNames().size

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title.ifBlank { "Tanpa judul" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = entry.plainText().take(80).ifBlank { "—" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = dateFormat.format(Date(entry.updatedAt)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                    if (imageCount > 0) {
                        Spacer(Modifier.width(10.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(4.dp),
                        ) {
                            Text(
                                text = "📷 $imageCount gambar",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Hapus",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

// ─── Editor Screen ──────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    repository: DiaryRepository,
    masterKey: SecretKey,
    entryId: String?,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var title by rememberSaveable { mutableStateOf("") }
    val blocks = remember { mutableStateListOf<EditorBlockItem>() }
    var focusedBlockIndex by remember { mutableIntStateOf(0) }
    var loaded by rememberSaveable { mutableStateOf(false) }
    var existingEntry by remember { mutableStateOf<DiaryEntry?>(null) }

    // Load existing entry or setup new entry
    LaunchedEffect(entryId) {
        if (entryId != null && !loaded) {
            withContext(Dispatchers.IO) {
                val all = repository.list(masterKey)
                val entry = all.find { it.id == entryId }
                if (entry != null) {
                    existingEntry = entry
                    val loadedItems = mutableListOf<EditorBlockItem>()
                    for (block in entry.blocks) {
                        when (block) {
                            is DiaryBlock.Text -> {
                                loadedItems.add(
                                    EditorBlockItem.Text(
                                        TextBlockState(block.text, block.spans),
                                    ),
                                )
                            }
                            is DiaryBlock.Image -> {
                                val bmp = repository.loadImage(masterKey, block.fileName, 800)
                                loadedItems.add(
                                    EditorBlockItem.Image(
                                        ImageBlockState(block.fileName, bmp),
                                    ),
                                )
                            }
                        }
                    }
                    withContext(Dispatchers.Main) {
                        title = entry.title
                        blocks.clear()
                        if (loadedItems.isEmpty()) {
                            blocks.add(EditorBlockItem.Text(TextBlockState()))
                        } else {
                            blocks.addAll(loadedItems)
                        }
                    }
                }
                loaded = true
            }
        } else if (!loaded) {
            blocks.clear()
            blocks.add(EditorBlockItem.Text(TextBlockState()))
            loaded = true
        }
    }

    // Multiple Image picker launcher
    val pickImages = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                try {
                    val newImageItems = mutableListOf<EditorBlockItem.Image>()
                    for (uri in uris) {
                        val fileName = withContext(Dispatchers.IO) {
                            repository.importImage(masterKey, uri)
                        }
                        val bmp = withContext(Dispatchers.IO) {
                            repository.loadImage(masterKey, fileName, 800)
                        }
                        newImageItems.add(EditorBlockItem.Image(ImageBlockState(fileName, bmp)))
                    }

                    val curIndex = focusedBlockIndex.coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
                    val currentBlock = blocks.getOrNull(curIndex)

                    if (currentBlock is EditorBlockItem.Text) {
                        val tfv = currentBlock.state.textFieldValue
                        val text = tfv.text
                        val spans = currentBlock.state.spans
                        val selStart = tfv.selection.start.coerceIn(0, text.length)

                        if (text.isEmpty()) {
                            blocks.removeAt(curIndex)
                            var insertAt = curIndex
                            for (imgItem in newImageItems) {
                                blocks.add(insertAt, imgItem)
                                insertAt++
                            }
                            val nextText = TextBlockState()
                            blocks.add(insertAt, EditorBlockItem.Text(nextText))
                            focusedBlockIndex = insertAt
                        } else if (selStart == 0) {
                            var insertAt = curIndex
                            for (imgItem in newImageItems) {
                                blocks.add(insertAt, imgItem)
                                insertAt++
                            }
                            focusedBlockIndex = insertAt
                        } else if (selStart == text.length) {
                            var insertAt = curIndex + 1
                            for (imgItem in newImageItems) {
                                blocks.add(insertAt, imgItem)
                                insertAt++
                            }
                            val nextText = TextBlockState()
                            blocks.add(insertAt, EditorBlockItem.Text(nextText))
                            focusedBlockIndex = insertAt
                        } else {
                            val leftText = text.substring(0, selStart)
                            val leftSpans = RichText.slice(spans, 0, selStart)
                            val rightText = text.substring(selStart)
                            val rightSpans = RichText.slice(spans, selStart, text.length)

                            currentBlock.state.textFieldValue = TextFieldValue(leftText, TextRange(leftText.length))
                            currentBlock.state.spans = leftSpans

                            var insertAt = curIndex + 1
                            for (imgItem in newImageItems) {
                                blocks.add(insertAt, imgItem)
                                insertAt++
                            }
                            val nextText = TextBlockState(rightText, rightSpans)
                            blocks.add(insertAt, EditorBlockItem.Text(nextText))
                            focusedBlockIndex = insertAt
                        }
                    } else {
                        var insertAt = blocks.size
                        for (imgItem in newImageItems) {
                            blocks.add(insertAt, imgItem)
                            insertAt++
                        }
                        val nextText = TextBlockState()
                        blocks.add(insertAt, EditorBlockItem.Text(nextText))
                        focusedBlockIndex = insertAt
                    }
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar("Beberapa/semua gambar tidak bisa ditambahkan")
                }
            }
        }
    }

    // Active text block for toolbar highlight calculation
    val currentFocusedTextBlock = blocks.getOrNull(focusedBlockIndex) as? EditorBlockItem.Text
    val displayStyle = remember(
        currentFocusedTextBlock?.state?.textFieldValue,
        currentFocusedTextBlock?.state?.spans,
        currentFocusedTextBlock?.state?.typingStyle,
    ) {
        if (currentFocusedTextBlock != null) {
            val tfv = currentFocusedTextBlock.state.textFieldValue
            RichText.displayStyle(
                text = tfv.text,
                spans = currentFocusedTextBlock.state.spans,
                selectionStart = tfv.selection.start,
                selectionEnd = tfv.selection.end,
                typing = currentFocusedTextBlock.state.typingStyle,
            )
        } else {
            TypingStyle()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(if (entryId == null) "Catatan Baru" else "Ubah Catatan") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    TextButton(onClick = {
                        scope.launch {
                            val now = System.currentTimeMillis()
                            val diaryBlocks = mutableListOf<DiaryBlock>()
                            val currentImageNames = mutableSetOf<String>()

                            for (item in blocks) {
                                when (item) {
                                    is EditorBlockItem.Text -> {
                                        val text = item.state.textFieldValue.text
                                        if (text.isNotEmpty() || blocks.size == 1) {
                                            val normalizedSpans = RichText.normalize(text.length, item.state.spans)
                                            diaryBlocks.add(DiaryBlock.Text(text, normalizedSpans))
                                        }
                                    }
                                    is EditorBlockItem.Image -> {
                                        diaryBlocks.add(DiaryBlock.Image(item.state.fileName))
                                        currentImageNames.add(item.state.fileName)
                                    }
                                }
                            }

                            val entry = DiaryEntry(
                                id = entryId ?: UUID.randomUUID().toString(),
                                title = title,
                                createdAt = existingEntry?.createdAt ?: now,
                                updatedAt = now,
                                blocks = diaryBlocks,
                            )
                            withContext(Dispatchers.IO) {
                                repository.save(masterKey, entry)
                                existingEntry?.let { old ->
                                    val deletedImages = old.imageNames() - currentImageNames
                                    repository.deleteImages(deletedImages)
                                }
                            }
                            snackbarHostState.showSnackbar("Catatan disimpan")
                            onBack()
                        }
                    }) {
                        Text("Simpan")
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.ime,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Sticky Floating Formatting Toolbar (B, I, U & Tambah Gambar)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = 3.dp,
                tonalElevation = 2.dp,
            ) {
                FormattingToolbar(
                    displayStyle = displayStyle,
                    onBold = {
                        val block = (blocks.getOrNull(focusedBlockIndex) as? EditorBlockItem.Text)
                            ?: blocks.filterIsInstance<EditorBlockItem.Text>().lastOrNull()
                        block?.let { tb ->
                            val tfv = tb.state.textFieldValue
                            val sel = tfv.selection
                            if (sel.start != sel.end) {
                                tb.state.spans = RichText.applyToggle(
                                    tfv.text.length,
                                    tb.state.spans,
                                    sel.start,
                                    sel.end,
                                    StyleFlag.Bold,
                                )
                                tb.state.typingStyle = RichText.typingAt(tfv.text.length, tb.state.spans, sel.end)
                            } else {
                                tb.state.typingStyle = tb.state.typingStyle.copy(bold = !tb.state.typingStyle.bold)
                            }
                        }
                    },
                    onItalic = {
                        val block = (blocks.getOrNull(focusedBlockIndex) as? EditorBlockItem.Text)
                            ?: blocks.filterIsInstance<EditorBlockItem.Text>().lastOrNull()
                        block?.let { tb ->
                            val tfv = tb.state.textFieldValue
                            val sel = tfv.selection
                            if (sel.start != sel.end) {
                                tb.state.spans = RichText.applyToggle(
                                    tfv.text.length,
                                    tb.state.spans,
                                    sel.start,
                                    sel.end,
                                    StyleFlag.Italic,
                                )
                                tb.state.typingStyle = RichText.typingAt(tfv.text.length, tb.state.spans, sel.end)
                            } else {
                                tb.state.typingStyle = tb.state.typingStyle.copy(italic = !tb.state.typingStyle.italic)
                            }
                        }
                    },
                    onUnderline = {
                        val block = (blocks.getOrNull(focusedBlockIndex) as? EditorBlockItem.Text)
                            ?: blocks.filterIsInstance<EditorBlockItem.Text>().lastOrNull()
                        block?.let { tb ->
                            val tfv = tb.state.textFieldValue
                            val sel = tfv.selection
                            if (sel.start != sel.end) {
                                tb.state.spans = RichText.applyToggle(
                                    tfv.text.length,
                                    tb.state.spans,
                                    sel.start,
                                    sel.end,
                                    StyleFlag.Underline,
                                )
                                tb.state.typingStyle = RichText.typingAt(tfv.text.length, tb.state.spans, sel.end)
                            } else {
                                tb.state.typingStyle = tb.state.typingStyle.copy(underline = !tb.state.typingStyle.underline)
                            }
                        }
                    },
                    onAddImage = { pickImages.launch("image/*") },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            // Scrollable Content area
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                // Main Diary Container (Paper card layout for entry)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        // Title
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Judul Catatan") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(12.dp))

                        // Interleaved blocks inside the diary page
                        blocks.forEachIndexed { index, blockItem ->
                            when (blockItem) {
                                is EditorBlockItem.Text -> {
                                    val textBlockState = blockItem.state
                                    val visualTransformation = remember(textBlockState.spans) {
                                        VisualTransformation { text ->
                                            TransformedText(
                                                buildRichAnnotatedString(text.text, textBlockState.spans),
                                                OffsetMapping.Identity,
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                    ) {
                                        BasicTextField(
                                            value = textBlockState.textFieldValue,
                                            onValueChange = { newValue ->
                                                val oldText = textBlockState.textFieldValue.text
                                                textBlockState.spans = RichText.adjustEdit(
                                                    oldText,
                                                    newValue.text,
                                                    textBlockState.spans,
                                                    textBlockState.typingStyle,
                                                )
                                                textBlockState.typingStyle = RichText.typingAt(
                                                    newValue.text.length,
                                                    textBlockState.spans,
                                                    newValue.selection.start,
                                                )
                                                textBlockState.textFieldValue = newValue
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onFocusChanged { focusState ->
                                                    if (focusState.isFocused) {
                                                        focusedBlockIndex = index
                                                    }
                                                },
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                color = MaterialTheme.colorScheme.onSurface,
                                            ),
                                            visualTransformation = visualTransformation,
                                            decorationBox = { innerTextField ->
                                                Box(modifier = Modifier.fillMaxWidth()) {
                                                    if (textBlockState.textFieldValue.text.isEmpty() &&
                                                        (blocks.size == 1 || focusedBlockIndex == index)
                                                    ) {
                                                        Text(
                                                            text = "Tulis catatan…",
                                                            style = MaterialTheme.typography.bodyLarge,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                                        )
                                                    }
                                                    innerTextField()
                                                }
                                            },
                                        )
                                    }
                                }

                                is EditorBlockItem.Image -> {
                                    val imgState = blockItem.state
                                    val bmp = imgState.bitmap
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                    ) {
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "Gambar di dalam diary",
                                                contentScale = ContentScale.FillWidth,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp)),
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(180.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .border(
                                                        1.dp,
                                                        MaterialTheme.colorScheme.outlineVariant,
                                                        RoundedCornerShape(12.dp),
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = "Memuat gambar…",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                if (index in blocks.indices) {
                                                    blocks.removeAt(index)
                                                    if (blocks.isEmpty()) {
                                                        blocks.add(EditorBlockItem.Text(TextBlockState()))
                                                        focusedBlockIndex = 0
                                                    } else {
                                                        focusedBlockIndex = (index - 1).coerceAtLeast(0)
                                                    }
                                                }
                                            },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(8.dp),
                                            colors = IconButtonDefaults.iconButtonColors(
                                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                            ),
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Hapus gambar",
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(80.dp))
            }
        }
    }
}

// ─── Formatting Toolbar ─────────────────────────────────────────────────────

@Composable
fun FormattingToolbar(
    displayStyle: TypingStyle,
    onBold: () -> Unit,
    onItalic: () -> Unit,
    onUnderline: () -> Unit,
    onAddImage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Bold
        Surface(
            onClick = onBold,
            shape = RoundedCornerShape(8.dp),
            color = if (displayStyle.bold) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(44.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    "B",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                )
            }
        }

        // Italic
        Surface(
            onClick = onItalic,
            shape = RoundedCornerShape(8.dp),
            color = if (displayStyle.italic) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(44.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    "I",
                    style = MaterialTheme.typography.titleMedium.copy(fontStyle = FontStyle.Italic),
                )
            }
        }

        // Underline
        Surface(
            onClick = onUnderline,
            shape = RoundedCornerShape(8.dp),
            color = if (displayStyle.underline) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(44.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    "U",
                    style = MaterialTheme.typography.titleMedium.copy(
                        textDecoration = TextDecoration.Underline,
                    ),
                )
            }
        }

        Spacer(Modifier.weight(1f))

        // Add image button
        Surface(
            onClick = onAddImage,
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.height(44.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "Tambah gambar",
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("Gambar", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

// ─── Rich Text Helper ───────────────────────────────────────────────────────

fun buildRichAnnotatedString(text: String, spans: List<TextSpan>): AnnotatedString {
    return buildAnnotatedString {
        append(text)
        for (span in spans) {
            val start = span.start.coerceIn(0, text.length)
            val end = span.end.coerceIn(0, text.length)
            if (start >= end) continue
            addStyle(
                SpanStyle(
                    fontWeight = if (span.bold) FontWeight.Bold else null,
                    fontStyle = if (span.italic) FontStyle.Italic else null,
                    textDecoration = if (span.underline) TextDecoration.Underline else null,
                ),
                start,
                end,
            )
        }
    }
}
