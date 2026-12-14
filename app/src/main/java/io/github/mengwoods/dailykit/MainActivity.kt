package io.github.mengwoods.dailykit

import android.app.Application
import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.*
import androidx.lifecycle.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

val tabs = listOf("Notes", "Calendar", "Lists")
val themeKey = stringPreferencesKey("theme")
val tabKey = stringPreferencesKey("tab")
val fitKey = booleanPreferencesKey("fitWeek")
val nowKey = booleanPreferencesKey("showTime")
val wideKey = booleanPreferencesKey("wide")

class StateModel(val kit: Application) : AndroidViewModel(kit) {
    val dao = (kit as Kit).dao
    var draft by mutableStateOf<Entry?>(null)
    val rows = dao.observe().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val messages = ChannelMessages()
    private val writes = kotlinx.coroutines.channels.Channel<suspend () -> Unit>(Int.MAX_VALUE)
    init {
        viewModelScope.launch {
            for (write in writes) try { write() } catch (e: Exception) { messages.send("Could not save changes") }
        }
    }
    fun write(block: suspend Entries.() -> Unit) { writes.trySend { dao.block() } }
    fun put(vararg entries: Entry) = write { put(*entries) }
    fun <T> pref(key: Preferences.Key<T>, value: T) = write { kit.settings.edit { it[key] = value } }
}

class ChannelMessages {
    val events = kotlinx.coroutines.channels.Channel<String>(10)
    fun send(message: String) { events.trySend(message) }
}

class MainActivity : ComponentActivity() {
    private val model by viewModels<StateModel>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val prefs = settings.data.collectAsState(null).value ?: return@setContent
            val dark = when (prefs[themeKey]) {
                "Dark" -> true
                "Light" -> false
                else -> isSystemInDarkTheme()
            }
            SideEffect {
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            DailyTheme(dark) {
                Home(model, prefs)
            }
        }
    }
}

private fun pageIndex(page: String) = tabs.indexOf(page).let { if (it < 0) tabs.size else it }

@Composable
fun Home(vm: StateModel, prefs: Preferences) {
    val rows by vm.rows.collectAsState()
    var tab by rememberSaveable { mutableStateOf(prefs[tabKey] ?: tabs.first()) }
    val focus = LocalFocusManager.current
    val calendar = rememberSaveableStateHolder()
    val noteScroll = rememberLazyListState()
    val listScroll = rememberLazyListState()
    var search by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var selected by rememberSaveable { mutableStateOf("") }
    val list = rows.find { it.id == selected }
    var editor by vm::draft
    var deleting by remember { mutableStateOf<Entry?>(null) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm) { for (msg in vm.messages.events) snack.showSnackbar(msg) }
    BackHandler(list != null) { selected = "" }
    Scaffold(Modifier.imePadding(), snackbarHost = { SnackbarHost(snack) }, bottomBar = {
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
            tabs.forEachIndexed { i, name ->
                NavigationBarItem(tab == name, {
                    focus.clearFocus()
                    selected = ""
                    if (tab != name) {
                        tab = name
                        vm.pref(tabKey, name)
                    }
                }, icon = {
                    Icon(listOf(Icons.Default.Edit, Icons.Default.DateRange, Icons.AutoMirrored.Filled.List)[i], null)
                }, label = { Text(name) })
            }
        }
    }, floatingActionButton = {
        AnimatedVisibility(list == null && tab != "Calendar", enter = fadeIn() + scaleIn(initialScale = .85f),
            exit = fadeOut() + scaleOut(targetScale = .85f)) {
            FloatingActionButton(containerColor = MaterialTheme.colorScheme.primary, onClick = {
                if (tab != "Calendar" && list == null) editor = Entry(kind = if (tab == "Notes") "note" else "list")
            }) { Icon(Icons.Default.Add, if (tab == "Notes") "New note" else "New list") }
        }
    }) { padding ->
        AnimatedContent(
            targetState = list?.id ?: tab, modifier = Modifier.padding(padding).fillMaxSize(),
            transitionSpec = {
                val direction = if (pageIndex(targetState) > pageIndex(initialState)) 1 else -1
                (fadeIn(tween(160, 45)) + slideInHorizontally(tween(230)) { direction * it / 14 })
                    .togetherWith(fadeOut(tween(100)) + slideOutHorizontally(tween(150)) { -direction * it / 20 })
            }, label = "Organizer navigation"
        ) { page ->
            val current = rows.find { it.id == page && it.kind == "list" }
            Column(Modifier.fillMaxSize().background(if (current == null) MaterialTheme.colorScheme.background
                else tint(current.color)).padding(horizontal = if (page == "Calendar") 4.dp else 16.dp)) {
                if (page != "Calendar") {
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (current != null) IconButton({ selected = "" }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                        }
                        Text(current?.title ?: page, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                        if (current != null) IconButton({ editor = current }) { Icon(Icons.Default.Edit, "Edit list") }
                        IconButton({ settings = true }) { Icon(Icons.Default.Settings, "Settings") }
                    }
                }
                when (page) {
                    "Calendar" -> calendar.SaveableStateProvider(page) {
                        Agenda(vm, rows.filter { it.kind == "event" }, day, { day = it },
                            prefs[wideKey] ?: false, prefs[fitKey] ?: true, prefs[nowKey] ?: true,
                            { settings = true }, { editor = it }, { deleting = it })
                    }
                    "Notes", "Lists" -> {
                        val notes = page == "Notes"
                        Library(rows, notes, if (notes) noteScroll else listScroll, if (notes) search else "",
                            { search = it }, { if (notes) editor = it else selected = it.id }, { deleting = it })
                    }
                    else -> if (current != null) Checklist(vm, current, rows.filter { it.parent == current.id },
                        { deleting = it }, { editor = it })
                }
            }
        }
    }
    editor?.let { draft ->
        val original = rows.find { it.kind == "event" && it.id == draft.id }
        Edit(vm, draft, original?.let { { editor = null; deleting = it } }) { editor = null }
    }
    if (settings) Settings(vm, rows, prefs) { settings = false }
    deleting?.let { e ->
        Confirm("Delete ${e.title.ifBlank { "this note" }}?" + if (e.kind == "list") " All items will be removed." else "",
            "Delete", { deleting = null }) {
            vm.write { remove(e.id); if (e.kind == "event") vm.kit.schedule(e.copy(flag = false)) }
            deleting = null
        }
    }
}

fun stamp(time: Long): String = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("MMM d, yyyy HH:mm", Locale.ENGLISH))

@Composable
private fun Library(rows: List<Entry>, notes: Boolean, state: LazyListState, search: String,
                    query: (String) -> Unit, open: (Entry) -> Unit, remove: (Entry) -> Unit) {
    val scope = rememberCoroutineScope()
    if (notes) {
        fun filter(value: String) {
            query(value)
            scope.launch { state.scrollToItem(0) }
        }
        OutlinedTextField(search, { filter(it) }, Modifier.fillMaxWidth(), singleLine = true,
            shape = MaterialTheme.shapes.large,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface, focusedContainerColor = MaterialTheme.colorScheme.surface),
            placeholder = { Text("Search notes") }, leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = { if (search.isNotEmpty()) IconButton({ filter("") }) { Icon(Icons.Default.Close, "Clear search") } })
    }
    val visible = remember(rows, notes, search) {
        rows.filter { it.kind == (if (notes) "note" else "list") &&
            (search.isEmpty() || (it.title + " " + it.body).contains(search, true)) }.sortedByDescending { it.flag }
    }
    val children = remember(rows, notes) { if (notes) emptyMap() else rows.filter { it.kind == "item" }.groupBy { it.parent } }
    LazyColumn(state = state, contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (visible.isEmpty()) item {
            when {
                search.isNotEmpty() -> EmptyState(Icons.Default.Search, "No matching notes", "Try another word or clear your search.")
                notes -> EmptyState(Icons.Default.Edit, "Your first note", "Tap + to write a note. Changes save automatically.")
                else -> EmptyState(Icons.AutoMirrored.Filled.List, "Start a list", "Tap + to create a shopping list or plan your tasks.")
            }
        }
        items(visible, key = { it.id }) { row ->
            val items = children[row.id].orEmpty()
            val done = items.count { it.flag }
            Tile(row.title.ifBlank { "Untitled" }, if (notes) row.body else "$done of ${items.size} complete",
                listOfNotNull("Pinned".takeIf { row.flag }, if (notes) stamp(row.updated) else null).joinToString("  ·  "),
                row.color, { open(row) }, { remove(row) }, Modifier.animateItem(),
                if (items.isEmpty()) null else { { Completion(done, items.size) } })
        }
    }
}

@Composable
fun Tile(title: String, body: String, detail: String, color: Int, open: () -> Unit, remove: () -> Unit,
         modifier: Modifier = Modifier, footer: (@Composable () -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    OutlinedCard(onClick = open, colors = CardDefaults.outlinedCardColors(containerColor = tint(color),
        contentColor = colors.onSurface), border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (detail.isNotEmpty()) Text(detail, color = colors.primary, style = MaterialTheme.typography.labelMedium)
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (body.isNotBlank()) Text(body, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                footer?.invoke()
            }
            IconButton(remove) { Icon(Icons.Default.Delete, "Delete $title", Modifier.size(20.dp), tint = colors.onSurfaceVariant) }
        }
    }
}

@Composable
fun Confirm(message: String, action: String, cancel: () -> Unit, confirm: () -> Unit) {
    AlertDialog(cancel, title = { Text(message) }, confirmButton = { TextButton(confirm) { Text(action) } },
        dismissButton = { TextButton(cancel) { Text("Cancel") } })
}
