package com.ann.ebookreader.ui.home

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ann.ebookreader.R
import com.ann.ebookreader.settings.AppLook
import com.ann.ebookreader.library.ShelfTab
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.theme.BlockStatusBar
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.forms
import com.ann.ebookreader.ui.theme.outline

class MenuActions(
    val onGoTo: (HomePlace) -> Unit,
    /** Opens the library with these books. */
    val onShelf: (ShelfTab) -> Unit,
)

/** A screen with the menu that comes in from the right. [content] gets what opens it, and has color behind the clock if [onColor]. */
@Composable
fun WithMenu(actions: MenuActions, onColor: Boolean = true, content: @Composable (onMenu: () -> Unit) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    val close = { isOpen = false }
    Surface(Modifier.fillMaxSize()) {
        Box {
            content { isOpen = true }
            BackHandler(isOpen, close)
            BlockStatusBar(onColor || isOpen)
            AnimatedVisibility(isOpen, enter = fadeIn(), exit = fadeOut()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(SHADE)
                        .clickable(interactionSource = null, indication = null, onClickLabel = stringResource(R.string.close_menu), onClick = close),
                )
            }
            AnimatedVisibility(
                visible = isOpen,
                modifier = Modifier.align(Alignment.CenterEnd),
                enter = slideInHorizontally { it },
                exit = slideOutHorizontally { it },
            ) { Menu(actions, close) }
        }
    }
}

private val SHADE = Color(0x8C080810)

@Composable
private fun Menu(actions: MenuActions, onClose: () -> Unit) {
    @Composable
    fun Entry(@DrawableRes icon: Int, @StringRes label: Int, onClick: () -> Unit) = MenuRow(icon, stringResource(label)) {
        onClose()
        onClick()
    }
    val colors = accents
    Surface(
        modifier = Modifier.fillMaxHeight().width(276.dp),
        shape = forms.side,
        color = if (colors.light != null && colors.dark) colors.panel else colors.block,
        border = outline,
        contentColor = colors.onBlock,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(bottom = 24.dp)) {
            IconAction(
                icon = R.drawable.ic_close,
                label = R.string.close_menu,
                onClick = onClose,
                modifier = Modifier.align(Alignment.End).padding(top = 12.dp, end = 12.dp, bottom = 8.dp),
            )
            Entry(R.drawable.ic_reading, R.string.books_reading) { actions.onGoTo(HomePlace.Reading) }
            Entry(R.drawable.ic_finished, R.string.books_finished) { actions.onGoTo(HomePlace.Finished) }
            MenuLine()
            Entry(R.drawable.ic_book, R.string.tab_text) { actions.onShelf(ShelfTab.TEXT) }
            Entry(R.drawable.ic_comic, R.string.tab_comics) { actions.onShelf(ShelfTab.COMICS) }
            Entry(R.drawable.ic_highlight, R.string.highlights) { actions.onGoTo(HomePlace.Highlights) }
            MenuLine()
            Entry(R.drawable.ic_add, R.string.menu_import) { actions.onGoTo(HomePlace.AddBooks()) }
            Entry(R.drawable.ic_settings, R.string.settings) { actions.onGoTo(HomePlace.Settings) }
        }
    }
}

@Composable
private fun MenuLine() = HorizontalDivider(Modifier.padding(horizontal = SIDE, vertical = 10.dp), color = accents.blockLine)

@Composable
private fun MenuRow(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(54.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = SIDE),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp), tint = if (accents.look == AppLook.SOFT) accents.main else accents.spark)
        Text(label, fontSize = 16.sp)
    }
}
