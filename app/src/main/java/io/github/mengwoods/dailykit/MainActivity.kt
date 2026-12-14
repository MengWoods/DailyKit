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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
            MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Color(0xFF81D7C6),
                secondaryContainer = Color(0xFF194D46), onSecondaryContainer = Color(0xFFD8FFF5))
                else lightColorScheme(primary = Color(0xFF006B60), secondaryContainer = Color(0xFFCAEFE6),
                    onSecondaryContainer = Color(0xFF003B34))) {
                Home(model, prefs)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Home(vm: StateModel, prefs: Preferences) {
    val rows by vm.rows.collectAsState()
    val tab = prefs[tabKey] ?: tabs.first()
    var day by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var selected by rememberSaveable { mutableStateOf("") }
    val list = rows.find { it.id == selected }
    var editor by vm::draft
    var deleting by remember { mutableStateOf<Entry?>(null) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm) { for (msg in vm.messages.events) snack.showSnackbar(msg) }
    BackHandler(list != null) { selected = "" }
    Scaffold(Modifier.imePadding(), snackbarHost = { SnackbarHost(snack) }, topBar = {
        if (tab != "Calendar") TopAppBar(title = { Text(list?.title ?: tab, maxLines = 1) }, navigationIcon = {
            if (list != null) IconButton({ selected = "" }) { Icon(Icons.Default.ArrowBack, "Back") }
        }, actions = {
            if (list != null) IconButton({ editor = list }) { Icon(Icons.Default.Edit, "Edit list") }
            IconButton({ settings = true }) { Icon(Icons.Default.Settings, "Settings") }
        })
    }, bottomBar = {
        NavigationBar {
            tabs.forEachIndexed { i, name ->
                NavigationBarItem(tab == name, { selected = ""; vm.pref(tabKey, name) }, icon = {
                    Icon(listOf(Icons.Default.Edit, Icons.Default.DateRange, Icons.Default.List)[i], null)
                }, label = { Text(name) })
            }
        }
    }, floatingActionButton = {
        if (list == null && tab != "Calendar") FloatingActionButton({
            editor = when (tab) {
                "Notes" -> Entry(kind = "note")
                else -> Entry(kind = "list")
            }
        }) { Icon(Icons.Default.Add, "Add") }
    }) { padding ->
        Column(Modifier.padding(padding).background(tint(list?.color ?: 0)).padding(horizontal = if (tab == "Calendar") 4.dp else 16.dp).fillMaxSize()) {
            when {
                list != null -> Checklist(vm, list, rows.filter { it.parent == list.id }, { deleting = it }, { editor = it })
                tab == "Calendar" -> Agenda(vm, rows.filter { it.kind == "event" }, day, { day = it },
                    prefs[wideKey] ?: false, prefs[fitKey] ?: true, prefs[nowKey] ?: true, { settings = true }, { editor = it }, { deleting = it })
                else -> key(tab) {
                    var search by rememberSaveable { mutableStateOf("") }
                    val notes = tab == "Notes"
                    if (notes) OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(),
                        singleLine = true, placeholder = { Text("Search notes") }, leadingIcon = { Icon(Icons.Default.Search, null) })
                    val visible = rows.filter {
                        it.kind == (if (notes) "note" else "list") && (it.title + " " + it.body).contains(search, true)
                    }.sortedByDescending { it.flag }
                    LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (visible.isEmpty()) item { Text(if (search.isEmpty()) "Tap + to create your first " +
                            (if (notes) "note." else "list.") else "No matching notes") }
                        items(visible, key = { it.id }) { row ->
                            val children = rows.filter { it.parent == row.id }
                            Tile(row.title.ifBlank { "Untitled" }, if (notes) row.body else
                                "${children.count { it.flag }} of ${children.size} complete",
                                listOfNotNull("Pinned".takeIf { row.flag }, stamp(row.updated).takeIf { notes }).joinToString("  ·  "), row.color,
                                { if (notes) editor = row else selected = row.id }, { deleting = row })
                        }
                        item { Spacer(Modifier.height(88.dp)) }
                    }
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
fun Tile(title: String, body: String, detail: String, color: Int, open: () -> Unit, remove: () -> Unit) {
    OutlinedCard(onClick = open, colors = CardDefaults.outlinedCardColors(containerColor = tint(color)), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (detail.isNotEmpty()) Text(detail, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                if (body.isNotEmpty()) Text(body, maxLines = 3)
            }
            IconButton(remove) { Icon(Icons.Default.Delete, "Delete $title") }
        }
    }
}

@Composable
fun Confirm(message: String, action: String, cancel: () -> Unit, confirm: () -> Unit) {
    AlertDialog(cancel, title = { Text(message) }, confirmButton = { TextButton(confirm) { Text(action) } },
        dismissButton = { TextButton(cancel) { Text("Cancel") } })
}
