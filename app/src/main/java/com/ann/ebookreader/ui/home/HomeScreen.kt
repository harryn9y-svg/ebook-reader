package com.ann.ebookreader.ui.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ann.ebookreader.R
import com.ann.ebookreader.book.BookError
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.library.Covers
import com.ann.ebookreader.library.ReadStates
import com.ann.ebookreader.library.Shelf
import com.ann.ebookreader.library.ShelfItem
import com.ann.ebookreader.library.ShelfTab
import com.ann.ebookreader.progress.BookList
import com.ann.ebookreader.progress.ReadingStats
import com.ann.ebookreader.ui.backup.BackupRoute
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.common.LinkRow
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.common.SectionTitle
import com.ann.ebookreader.ui.common.Sheet
import com.ann.ebookreader.ui.common.UndoNotice
import com.ann.ebookreader.ui.progress.Count
import com.ann.ebookreader.ui.progress.GoalSheet
import com.ann.ebookreader.ui.progress.ReadingProgress
import com.ann.ebookreader.ui.settings.LibraryOptions
import com.ann.ebookreader.ui.settings.SettingsScreen
import com.ann.ebookreader.ui.settings.TapsScreen
import com.ann.ebookreader.ui.settings.fontOptions
import com.ann.ebookreader.ui.theme.accents
import java.io.File
import java.time.LocalDate

/** What can be done with the books and collections on a shelf. */
class ShelfActions(
    val onOpen: (StoredBook) -> Unit,
    /** A collection or an author. */
    val onOpenGroup: (ShelfItem) -> Unit,
    /** A long press. */
    val onMore: (ShelfItem) -> Unit,
)

@Composable
fun HomeRoute(viewModel: HomeViewModel, uiState: HomeUiState) {
    // Also after a book was closed, for how far it was read.
    LaunchedEffect(Unit) { viewModel.refresh() }
    val place = uiState.places.last()
    BackHandler(enabled = uiState.places.size > 1, onBack = viewModel::goBack)
    val log by viewModel.data.log.value.collectAsStateWithLifecycle()
    // The app may stay open over midnight.
    var today by remember { mutableStateOf(LocalDate.now()) }
    val stats = remember(log, today) { ReadingStats.of(log, today) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        viewModel.addFiles(uris)
    }
    // File managers rarely know the types of Kindle books, so every file can be picked.
    val pickFiles = { picker.launch(arrayOf("*/*")) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let(viewModel::addChosenFolder) }
    // Android's picker comes back to where it was last, so only the first time it is told where to begin.
    val pickFolder = { folder: File? -> folderPicker.launch(if (folder != null || uiState.folders.isEmpty()) viewModel.startOfChoice(folder) else null) }
    LifecycleResumeEffect(Unit) {
        viewModel.refreshAccess()
        today = LocalDate.now()
        onPauseOrDispose {}
    }
    val access = uiState.access
    var held by remember { mutableStateOf<ShelfItem?>(null) }
    val actions = ShelfActions(
        onOpen = viewModel::open,
        onOpenGroup = {
            when (it) {
                is ShelfItem.Collection -> viewModel.goTo(HomePlace.Collection(it.collection.name, it.collection.comics))
                is ShelfItem.Author -> viewModel.goTo(HomePlace.Author(it.name))
                is ShelfItem.Book -> viewModel.open(it.book)
            }
        },
        onMore = { held = it },
    )
    val menu = MenuActions(viewModel::goTo, viewModel::showLibrary)
    val chooseFolder = {
        when {
            access.seesAll -> viewModel.goTo(HomePlace.AddBooks(choosing = true))
            access.mode == AccessMode.FOLDERS -> pickFolder(null)
            else -> viewModel.goTo(HomePlace.Access)
        }
    }
    val emptyActions = EmptyActions(chooseFolder, pickFiles)
    val reading = remember(uiState.books, uiState.progress, log.takenOff) {
        Shelf.reading(uiState.books, uiState.progress, log.takenOff(BookList.READING))
    }
    val finished = remember(uiState.books, uiState.progress, log) {
        Shelf.finished(uiState.books, uiState.progress, log.finished.keys, log.takenOff(BookList.FINISHED))
    }
    // One that is being read again counts as such.
    val states = remember(uiState.progress, reading, finished) {
        ReadStates(uiState.progress, finished.mapTo(HashSet()) { it.id } - reading.mapTo(HashSet()) { it.id })
    }
    val screens = rememberSaveableStateHolder()
    // Coming back to the library finds it where it was, but choosing a folder begins anew each time.
    val toChoose = HomePlace.AddBooks(choosing = true)
    LaunchedEffect(uiState.places) { if (toChoose !in uiState.places) screens.removeState(toChoose.toString()) }
    screens.SaveableStateProvider(place.toString()) {
        when (place) {
            HomePlace.Home -> HomeScreen(
                uiState = uiState,
                stats = stats,
                reading = reading,
                finished = finished.size,
                covers = viewModel.covers,
                actions = actions,
                menu = menu,
                onFinish = viewModel::finish,
                onTakeOff = { viewModel.takeOff(BookList.READING, it) },
                onGoal = viewModel::setGoal,
                onEmpty = emptyActions,
                onStopScan = viewModel::stopScan,
            )
            is HomePlace.Library -> LibraryScreen(
                uiState = uiState,
                searchOnly = place.searching,
                states = states,
                goOn = reading.firstOrNull { it.isComic == (uiState.tab == ShelfTab.COMICS) },
                covers = viewModel.covers,
                actions = actions,
                menu = menu,
                onEmpty = emptyActions,
                onSearch = viewModel::search,
                onTab = viewModel::showTab,
                onView = viewModel::setView,
                onNewCollection = { viewModel.goTo(HomePlace.EditCollection(null, uiState.tab == ShelfTab.COMICS)) },
                onStopScan = viewModel::stopScan,
                onBack = viewModel::goBack,
            )
            HomePlace.Reading, HomePlace.Finished -> {
                val isReading = place == HomePlace.Reading
                BookListScreen(
                    title = stringResource(if (isReading) R.string.books_reading else R.string.books_finished),
                    books = if (isReading) reading else finished,
                    progress = uiState.progress,
                    covers = viewModel.covers,
                    onOpen = viewModel::open,
                    onBack = viewModel::goBack,
                    onFinish = if (isReading) viewModel::finish else null,
                    onTakeOff = { viewModel.takeOff(if (isReading) BookList.READING else BookList.FINISHED, it) },
                )
            }
            HomePlace.Highlights -> {
                val highlights by viewModel.data.highlights.value.collectAsStateWithLifecycle()
                HighlightsScreen(highlights, uiState.books, viewModel.covers, onOpen = viewModel::openAt, onBack = viewModel::goBack)
            }
            HomePlace.Settings -> {
                val settings by viewModel.settings.settings.collectAsStateWithLifecycle()
                SettingsScreen(
                    settings = settings,
                    onChange = viewModel.settings::set,
                    library = LibraryOptions(
                        folders = if (uiState.folders.size == 1) uiState.folders[0].name else "${uiState.folders.size}",
                        onFolders = { viewModel.goTo(HomePlace.AddBooks()) },
                    ),
                    fonts = fontOptions(viewModel.data.fonts),
                    goal = stats.goal,
                    onGoal = viewModel::setGoal,
                    onTaps = { viewModel.goTo(HomePlace.Taps) },
                    onBack = viewModel::goBack,
                ) {
                    SectionTitle(stringResource(R.string.section_data), Modifier.padding(bottom = 4.dp))
                    LinkRow(stringResource(R.string.backup)) { viewModel.goTo(HomePlace.Backup) }
                }
            }
            HomePlace.Taps -> {
                val settings by viewModel.settings.settings.collectAsStateWithLifecycle()
                TapsScreen(settings, viewModel.settings::set, onBack = viewModel::goBack)
            }
            HomePlace.Backup -> BackupRoute(viewModel.data.backups, onBack = viewModel::goBack)
            is HomePlace.AddBooks -> AddBooksScreen(
                uiState = uiState,
                choosing = place.choosing,
                actions = ScanActions(
                    onAdd = viewModel::addFolder,
                    onPickFolder = { if (access.mode == AccessMode.FOLDERS) pickFolder(it) else viewModel.goTo(HomePlace.Access) },
                    onDrop = viewModel::dropFolder,
                    onUndoDrop = viewModel::undoDrop,
                    onScanAgain = viewModel::scanAgain,
                    onPickFiles = pickFiles,
                    onByFolder = viewModel::setByFolder,
                    onWithDocuments = viewModel::setWithDocuments,
                    onAccess = { viewModel.goTo(HomePlace.Access) },
                ),
                onStopScan = viewModel::stopScan,
                onBack = viewModel::goBack,
            )
            HomePlace.Access -> AccessScreen(
                mode = access.mode ?: AccessMode.FOLDERS,
                onPickFolder = { pickFolder(null) },
                onAll = viewModel::useAllFiles,
                onPickFiles = pickFiles,
                onBack = viewModel::goBack,
            )
            is HomePlace.Collection -> uiState.collection(place.name, place.comics)?.let { collection ->
                VolumesScreen(
                    title = collection.name,
                    books = remember(collection, uiState.books) { Shelf.inside(collection, uiState.books) },
                    states = states,
                    covers = viewModel.covers,
                    actions = actions,
                    onBack = viewModel::goBack,
                ) {
                    IconAction(R.drawable.ic_add, R.string.add_books, { viewModel.goTo(HomePlace.EditCollection(place.name, place.comics)) })
                }
            }
            is HomePlace.Author -> VolumesScreen(
                title = place.name,
                books = remember(place, uiState.books) { Shelf.by(place.name, uiState.books) },
                states = states,
                covers = viewModel.covers,
                actions = actions,
                onBack = viewModel::goBack,
            )
            is HomePlace.EditCollection -> EditCollectionScreen(
                collection = place.name?.let { uiState.collection(it, place.comics) },
                comics = place.comics,
                firstBook = place.book,
                allBooks = uiState.books,
                covers = viewModel.covers,
                onDone = { viewModel.saveCollection(place.name, it) },
                onBack = viewModel::goBack,
            )
        }
    }
    if (access.isRefused) {
        AlertDialog(
            onDismissRequest = viewModel::forgetRefusal,
            confirmButton = { TextButton(viewModel::forgetRefusal) { Text(stringResource(R.string.close)) } },
            text = { Text(stringResource(R.string.folder_refused)) },
        )
    }
    uiState.moved?.let {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            val text = when (it.move) {
                ListMove.OFF_READING -> R.string.off_reading_done
                ListMove.OFF_FINISHED -> R.string.off_finished_done
                ListMove.TO_FINISHED -> R.string.to_finished_done
            }
            UndoNotice(stringResource(text, it.book.title), viewModel::undoMove)
        }
    }
    held?.let { item ->
        val lists = if (item !is ShelfItem.Book) emptyList() else buildList {
            if (reading.any { it.id == item.book.id }) add(BookList.READING)
            if (finished.any { it.id == item.book.id }) add(BookList.FINISHED)
        }
        HeldItem(item, lists, uiState, viewModel, onDismiss = { held = null })
    }
    if (uiState.failures.isNotEmpty() && uiState.importing == 0) Failures(uiState.failures, viewModel::clearFailures)
}

/** How the reading goes and the last books, ready to go on with. The books themselves are in the library. */
@Composable
private fun HomeScreen(
    uiState: HomeUiState,
    stats: ReadingStats,
    reading: List<StoredBook>,
    finished: Int,
    covers: Covers,
    actions: ShelfActions,
    menu: MenuActions,
    onFinish: (StoredBook) -> Unit,
    onTakeOff: (StoredBook) -> Unit,
    onGoal: (minutes: Int) -> Unit,
    onEmpty: EmptyActions,
    onStopScan: () -> Unit,
) = WithMenu(menu, onColor = uiState.books.isNotEmpty()) { onMenu ->
    if (uiState.books.isEmpty()) {
        Column {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.End) {
                IconAction(R.drawable.ic_menu, R.string.open_menu, onMenu)
            }
            Busy(uiState, onStopScan, showLast = false)
            EmptyLibrary(uiState, onEmpty)
        }
        return@WithMenu
    }
    var choosingGoal by remember { mutableStateOf(false) }
    ReadingProgress(
        stats = stats,
        recent = reading.take(RECENT),
        progress = uiState.progress,
        covers = covers,
        onOpen = actions.onOpen,
        onMore = { actions.onMore(ShelfItem.Book(it)) },
        onFinish = onFinish,
        onTakeOff = onTakeOff,
        counts = listOf(
            Count(reading.size, R.string.count_reading, accents.reading) { menu.onGoTo(HomePlace.Reading) },
            Count(finished, R.string.count_finished, accents.finished) { menu.onGoTo(HomePlace.Finished) },
            Count(uiState.books.size, R.string.count_library, accents.all) { menu.onGoTo(HomePlace.Library()) },
        ),
        onGoal = { choosingGoal = true },
        buttons = {
            IconAction(R.drawable.ic_search, R.string.search, { menu.onGoTo(HomePlace.Library(searching = true)) })
            IconAction(R.drawable.ic_menu, R.string.open_menu, onMenu)
        },
        notice = { Busy(uiState, onStopScan, showLast = false) },
    )
    if (choosingGoal) GoalSheet(stats.goal, onGoal, onDismiss = { choosingGoal = false })
}

private const val RECENT = 3

/** What a long press on a book or a collection offers. [lists] are those that hold the book. */
@Composable
private fun HeldItem(item: ShelfItem, lists: List<BookList>, uiState: HomeUiState, viewModel: HomeViewModel, onDismiss: () -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    fun done(action: () -> Unit) = {
        onDismiss()
        action()
    }
    if (item is ShelfItem.Book && removing) {
        RemoveDialog(item.book, onRemove = done { viewModel.remove(item.book) }, onDismiss = onDismiss)
        return
    }
    if (item is ShelfItem.Book && renaming) {
        NameSheet(
            book = item.book,
            original = remember(item) { viewModel.withOwnName(item.book) },
            onSave = { title, author -> done { viewModel.rename(item.book, title, author) }() },
            onDismiss = onDismiss,
        )
        return
    }
    Sheet(onDismiss) {
        Column(Modifier.padding(horizontal = SIDE)) {
            val title = when (item) {
                is ShelfItem.Book -> item.book.title
                is ShelfItem.Collection -> item.collection.name
                is ShelfItem.Author -> item.name
            }
            Text(title, Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.titleMedium, maxLines = 2)
            when (item) {
                is ShelfItem.Collection -> {
                    val collection = item.collection
                    LinkRow(
                        label = stringResource(R.string.edit_collection),
                        onClick = done { viewModel.goTo(HomePlace.EditCollection(collection.name, collection.comics)) },
                    )
                    LinkRow(stringResource(R.string.remove_collection), icon = null, onClick = done { viewModel.removeCollection(collection) })
                }
                is ShelfItem.Author -> Unit
                is ShelfItem.Book -> {
                    val book = item.book
                    val inside = uiState.collections.firstOrNull { book.id in it.books }
                    if (choosing) {
                        Shelf.shown(uiState.collections, uiState.books).filter { it.comics == book.isComic && it != inside }.forEach { collection ->
                            LinkRow(
                                label = collection.name,
                                onClick = done { viewModel.saveCollection(collection.name, collection.copy(books = collection.books + book.id)) },
                            )
                        }
                        LinkRow(
                            label = stringResource(R.string.new_collection),
                            onClick = done { viewModel.goTo(HomePlace.EditCollection(null, book.isComic, book.id)) },
                        )
                    } else {
                        for (list in lists) {
                            val label = if (list == BookList.READING) R.string.off_reading else R.string.off_finished
                            LinkRow(stringResource(label), icon = null, onClick = done { viewModel.takeOff(list, book) })
                        }
                        LinkRow(stringResource(R.string.put_in_collection), inside?.name.orEmpty()) { choosing = true }
                        if (inside != null) LinkRow(stringResource(R.string.take_out), icon = null, onClick = done { viewModel.takeOut(book) })
                        LinkRow(stringResource(R.string.rename_book)) { renaming = true }
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        LinkRow(stringResource(R.string.remove_book), icon = null, color = accents.warning) { removing = true }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoveDialog(book: StoredBook, onRemove: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = { TextButton(onClick = onRemove) { Text(stringResource(R.string.remove)) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    title = { Text(stringResource(R.string.remove_title)) },
    text = { Text(stringResource(R.string.remove_text, book.title)) },
)

@Composable
private fun Failures(failures: List<ImportFailure>, onSeen: () -> Unit) = AlertDialog(
    onDismissRequest = onSeen,
    confirmButton = { TextButton(onClick = onSeen) { Text(stringResource(R.string.close)) } },
    title = { Text(stringResource(R.string.not_opened)) },
    text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(failures) { Text("${it.name}: ${stringResource(errorText(it.error))}") }
        }
    },
)

private fun errorText(error: BookError) = when (error) {
    BookError.DRM -> R.string.error_drm
    BookError.KFX -> R.string.error_kfx
    BookError.ENCRYPTED_ARCHIVE -> R.string.error_encrypted
    BookError.CORRUPT -> R.string.error_corrupt
    BookError.UNSUPPORTED -> R.string.error_unsupported
    BookError.EMPTY -> R.string.error_empty
    BookError.IO -> R.string.error_io
    BookError.MISSING -> R.string.error_missing
    BookError.CLOSED -> R.string.error_closed
}
