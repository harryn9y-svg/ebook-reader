package com.ann.ebookreader

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.highlights.Highlight
import com.ann.ebookreader.library.Shelf
import com.ann.ebookreader.pages.PageReader
import com.ann.ebookreader.progress.ReadingSession
import com.ann.ebookreader.reader.AutoRun
import com.ann.ebookreader.reader.Removals
import com.ann.ebookreader.reader.TextReader
import com.ann.ebookreader.settings.BookSettings
import com.ann.ebookreader.settings.ReaderSettings
import com.ann.ebookreader.ui.home.HomeRoute
import com.ann.ebookreader.ui.home.HomeViewModel
import com.ann.ebookreader.ui.home.IntroScreen
import com.ann.ebookreader.ui.reader.NextVolume
import com.ann.ebookreader.ui.reader.NoKeyboard
import com.ann.ebookreader.ui.reader.PageReaderRoute
import com.ann.ebookreader.ui.reader.TextReaderRoute
import com.ann.ebookreader.ui.reader.TurnsWithPhone
import com.ann.ebookreader.ui.settings.BookSettingsActions
import com.ann.ebookreader.ui.theme.AppTheme
import com.ann.ebookreader.ui.theme.WarmLight
import com.ann.ebookreader.widget.Door
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {
    private val viewModel: HomeViewModel by viewModels()
    private val light by lazy { ScreenLight(window) }
    private val keys = VolumeKeys()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) openFrom(intent)
        setContent { App(viewModel, light, keys) }
    }

    /** The app is open already and another one hands over a book. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFrom(intent)
    }

    private fun openFrom(intent: Intent) {
        // Coming back from the list of recent apps repeats the old intent.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (intent.action == Intent.ACTION_VIEW) intent.data?.let(viewModel::openFile)
        Door.of(intent)?.let { viewModel.enter(it, Door.bookOf(intent)) }
    }

    /** The home screen of the phone is what comes next, more often than not. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) (application as EbookReaderApp).atHome.update()
    }

    // Public in Activity; only the library in between marks its own as internal.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!keys.take(event)) return super.dispatchKeyEvent(event)
        // Whoever turns pages is awake.
        onUserInteraction()
        return true
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        light.touched()
    }
}

@Composable
private fun App(viewModel: HomeViewModel, light: ScreenLight, keys: VolumeKeys) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val book = uiState.opened
    val intro = uiState.intro
    // Keeps the place in the library while a book is open.
    val kept = rememberSaveableStateHolder()
    if (book == null) {
        val settings by viewModel.settings.settings.collectAsStateWithLifecycle()
        AppTheme(settings.look, settings.isAppDark) { kept.SaveableStateProvider("home") { HomeRoute(viewModel, uiState) } }
    } else if (intro != null) {
        BackHandler(onBack = viewModel::closeBook)
        val settings by viewModel.settings.settings.collectAsStateWithLifecycle()
        AppTheme(settings.look, settings.isAppDark) {
            IntroScreen(book, intro, viewModel.covers, onBack = viewModel::closeBook, onStart = viewModel::startReading)
        }
    } else {
        BackHandler(onBack = viewModel::closeBook)
        TurnsWithPhone()
        NoKeyboard()
        val own = remember(book) { viewModel.settings.forBook(book.id) }
        val settings by own.settings.collectAsStateWithLifecycle()
        val next = remember(book, uiState.books, uiState.collections) { Shelf.next(book, uiState.collections, uiState.books) }
            ?.let { NextVolume(it, viewModel.covers, uiState.opening) { viewModel.openNext(it) } }
        // By day or by night like the page, so that a menu never glares over a dark one.
        AppTheme(settings.look, settings.colors.dark, settings.colors) {
            // One volume after the other: nothing of the screen is kept.
            key(book.id) {
                WarmLight(settings) { ReaderRoute(book, uiState.openedAt, viewModel.data, own, settings, light, keys, next, uiState.listen, viewModel::onListening, viewModel::closeBook) }
            }
        }
    }
}

/** A reader lives exactly as long as its screen, so leaving a book frees all of its memory. */
@Composable
private fun ReaderRoute(
    book: StoredBook,
    startAt: Highlight?,
    data: AppData,
    own: BookSettings,
    settings: ReaderSettings,
    light: ScreenLight,
    keys: VolumeKeys,
    next: NextVolume?,
    /** Reading aloud begins by itself. */
    listen: Boolean,
    onListening: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val actions = BookSettingsActions(
        isChanged = own.isChanged,
        onChange = own::set,
        onReset = own::reset,
        onFullScreen = own::toggleFullScreen,
        onAutoPace = { own.changeAutoPace(text = !book.hasPages, it) },
        onWarm = own::setWarm,
        onWarmth = own::setWarmth,
    )
    val auto = remember(book) { AutoRun(SystemClock::elapsedRealtime) }
    val session = remember(book) { ReadingSession(book.id, book.title, data.log, data.places) }
    DisposableEffect(session) {
        light.keepOn {
            session.touched()
            auto.touched()
        }
        onDispose {
            light.letGo()
            session.close()
        }
    }
    LifecycleResumeEffect(session) {
        session.setVisible(true)
        onPauseOrDispose {
            auto.pause()
            session.setVisible(false)
        }
    }
    LaunchedEffect(auto, session, auto.isRunning) {
        light.isRunning = auto.isRunning
        session.setRunning(auto.isRunning)
        while (auto.isRunning) {
            delay(AUTO_CHECK)
            auto.check()
        }
    }
    val scope = rememberCoroutineScope()
    val removals = remember(book) { Removals(data.bookmarks, data.highlights, scope) }
    if (book.hasPages) {
        val reader = remember(book) { PageReader(book, data.places, data.bookmarks, data.memory, settings.crop) }
        DisposableEffect(reader) { onDispose { reader.close() } }
        PageReaderRoute(reader, settings, actions, auto, keys, removals, next, onBack)
    } else {
        val reader = remember(book) { TextReader(context, book, own, data.places, data.bookmarks, data.highlights, data.fonts, data.memory.isSmall, startAt, auto, removals) }
        DisposableEffect(reader) { onDispose { reader.close() } }
        LaunchedEffect(reader) {
            reader.state.map { it.speaking && !it.paused }.distinctUntilChanged().collect(session::setSpeaking)
        }
        LaunchedEffect(reader, listen) {
            if (listen) {
                reader.listen()
                onListening()
            }
        }
        TextReaderRoute(reader, settings, actions, data.fonts, auto, keys, removals, onBack = onBack)
    }
}

/** Often enough to pause a book that nobody watches. */
private const val AUTO_CHECK = 10_000L
