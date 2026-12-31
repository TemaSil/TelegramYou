package com.telegramyou.app.ui.chat

import com.telegramyou.app.ui.glass.ChatGlassLayer
import com.telegramyou.app.ui.glass.LocalChatGlass
import com.telegramyou.app.ui.glass.shadedMediaSurface
import androidx.compose.runtime.CompositionLocalProvider

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import com.telegramyou.app.ui.glass.GlassDropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.text.style.TextOverflow
import com.telegramyou.app.telegram.model.withPermissions
import com.telegramyou.app.telegram.model.MessagePermissions
import com.telegramyou.app.telegram.model.DownloadOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.telegramyou.app.i18n.tr

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import com.telegramyou.app.TelegramYouApp
import com.telegramyou.app.ui.icons.Symbols
import com.telegramyou.app.ui.theme.appColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.DialogWindowProvider
import com.telegramyou.app.ui.motion.LocalReduceMotion
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.telegramyou.app.telegram.model.ChatMessage
import com.telegramyou.app.ui.media.FileTransfer
import com.telegramyou.app.telegram.model.MessageContentType

/**
 * A chat's photos and videos, full-screen, one swipe apart — as the official
 * client pages through them. [items] come from galleryOf; the pager opens on
 * [startId] and keeps each page by its message id, so older media loading in
 * behind does not move the one being looked at.
 *
 * Each page is the viewer it always was: a photo zooms, pans and is thrown
 * away by a drag down (PhotoPage), a video plays with its own controls
 * (VideoPage) — only the page in view, so a neighbour holds no player. The
 * pager receives an outward swipe starting at a zoomed photo's edge.
 *
 * [onPage] is told which message came into view, so what it needs — a
 * photo's full size, a video's file — is fetched as it is reached.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MediaGallery(
    items: List<ChatMessage>,
    startId: Long,
    transfers: Map<Int, FileTransfer>,
    onPage: (ChatMessage) -> Unit,
    onDismiss: () -> Unit,
    sourceTitle: String = "",
    canReply: Boolean = true,
    onMessageAction: ((ChatMessage, MediaMessageAction) -> Unit)? = null
) {
    if (items.isEmpty()) return
    val origins = LocalMediaOrigins.current
    val reduceMotion = LocalReduceMotion.current
    val progress = remember { Animatable(0f) }
    var viewport by remember { mutableStateOf<Rect?>(null) }
    var closing by remember { mutableStateOf(false) }
    val fullyOpen by remember { derivedStateOf { progress.value == 1f && !closing } }
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismiss)
    val close: () -> Unit = { closing = true }

    // Back is the dialog's to report; it closes the way a tap on Close does.
    Dialog(
        onDismissRequest = { close() },
        // Out to the edges, under the status and navigation bars: inside
        // them the bars showed the chat through, which the owner saw as a
        // transparent navigation bar over the viewer (1.9).
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        // The viewer is dark whatever the app is, in the wallpaper's colours
        // all the same: its buttons are tonal ones of the dark scheme.
        val appearance by (LocalContext.current.applicationContext as TelegramYouApp)
            .appearance.settings.collectAsState()
        MaterialExpressiveTheme(
            colorScheme = appColorScheme(
                darkTheme = true,
                dynamicColor = appearance.dynamicColor,
                accent = appearance.accent,
                pureBlack = appearance.pureBlack
            ),
            motionScheme = MaterialTheme.motionScheme,
            shapes = MaterialTheme.shapes,
            typography = MaterialTheme.typography
        ) {
        // The window's own fade and dim are off: the gallery draws both
        // itself, in step with the photo it grows out of. Left on, the
        // window faded over the top of that, and on a slow phone it could
        // be caught half gone, over a chat that was already back.
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.setWindowAnimations(0)
            window?.setDimAmount(0f)
            window?.let { w ->
                // Light icons on the dark viewer, and no scrim of the
                // system's own behind the navigation bar.
                WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
                if (android.os.Build.VERSION.SDK_INT >= 29) w.isNavigationBarContrastEnforced = false
            }
        }
        val pager = rememberPagerState(
            initialPage = items.indexOfFirst { it.id == startId }.coerceAtLeast(0)
        ) { items.size }
        // currentPage can cross the midpoint and come back during a cancelled
        // swipe. Keep the zoom flag as long as PhotoPage itself stays active.
        val settled = items.getOrNull(pager.settledPage)
        var zoomed by remember(settled?.id) { mutableStateOf(false) }
        // Crossing a video while swiping should not download it.
        LaunchedEffect(settled?.id) { settled?.let(onPage) }

        LaunchedEffect(viewport != null, closing) {
            if (closing) {
                progress.animateTo(0f, tween(if (reduceMotion) 120 else 220, easing = FastOutSlowInEasing))
                dismiss()
            } else if (viewport != null) {
                progress.animateTo(1f, tween(if (reduceMotion) 120 else 260, easing = LinearOutSlowInEasing))
            }
        }

        // The controls, up or tapped away on a video (2.0); back with each
        // new page, so a photo swiped to is never left without its Close.
        var chrome by remember { mutableStateOf(true) }
        var touching by remember { mutableStateOf(false) }
        var lastRelease by remember { mutableLongStateOf(0L) }
        // A photo's caption, three lines until it is opened (2.9.2); shut
        // again on every new page, so the next photo is not under words.
        var captionOpen by remember { mutableStateOf(false) }
        LaunchedEffect(pager.settledPage) {
            chrome = true
            captionOpen = false
        }
        androidx.activity.compose.BackHandler(enabled = captionOpen) { captionOpen = false }

        val current = items.getOrNull(pager.currentPage)
        // The still is always the initial view. A swipe ends motion, even on a cached page.
        var motion by remember(current?.id, current?.motionVideo?.fileId) { mutableStateOf(false) }
        val showThumbnails = !motion && items.size > 1 && current?.contentType == MessageContentType.Photo
        val strip = rememberLazyListState(initialFirstVisibleItemIndex = (pager.currentPage - 2).coerceAtLeast(0))
        LaunchedEffect(showThumbnails, pager.currentPage, reduceMotion) {
            if (showThumbnails) {
                val index = (pager.currentPage - 2).coerceAtLeast(0)
                if (reduceMotion) strip.scrollToItem(index) else strip.animateScrollToItem(index)
            }
        }
        // Release the space occupied by the row as it goes away. The counter
        // stays below the controls and the media itself stays centred.
        val controlsInset by animateDpAsState(
            targetValue = if (showThumbnails) 96.dp else 28.dp,
            animationSpec = if (reduceMotion) snap() else MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "galleryControlsInset"
        )
        var menu by remember(current?.id) { mutableStateOf(false) }
        var permissions by remember(current?.id) { mutableStateOf<MessagePermissions?>(null) }
        val host = remember { SnackbarHostState() }
        val context = LocalContext.current
        val repository = (context.applicationContext as TelegramYouApp).telegramRepository
        LaunchedEffect(menu, current?.id) {
            if (menu && current != null) {
                permissions = try {
                    repository.messagePermissions(current.chatId, current.id) ?: MessagePermissions(
                        current.canBeEdited, current.canBeDeletedForSelf, current.canBeDeletedForEveryone, true)
                } catch (cancelled: CancellationException) { throw cancelled }
                  catch (_: Exception) { null }
            }
        }
        val act: (MediaMessageAction) -> Unit = { action ->
            menu = false
            current?.let { message ->
                val target = permissions?.let { message.withPermissions(it) } ?: message
                onDismiss()
                onMessageAction?.invoke(target, action)
            }
        }
        val fileAction: (Boolean) -> Unit = { share ->
            menu = false
            current?.let { message ->
                scope.launch {
                    val video = message.video?.takeIf { message.contentType == MessageContentType.Video }
                    var path = video?.path ?: message.photoPath
                    if (path == null) {
                        val id = video?.fileId ?: message.photoFileId
                        if (id != null) {
                            val result = try { repository.downloadToList(message.chatId, message.id, id) }
                                catch (cancelled: CancellationException) { throw cancelled }
                                catch (_: Exception) { DownloadOutcome.Failed }
                            path = (result as? DownloadOutcome.Done)?.path
                        }
                    }
                    val local = path
                    if (local == null) host.showSnackbar(tr("Could not download this media", "Не удалось скачать медиа"))
                    else {
                        val mime = if (video != null) "video/mp4" else "image/jpeg"
                        val name = message.fileName ?: "telegramyou-${message.id}.${if (video != null) "mp4" else "jpg"}"
                        val ok = withContext(Dispatchers.IO) {
                            if (share) MediaActions.share(context, local, mime, name, writtenCaption(message))
                            else MediaActions.canSaveToDownloads && MediaActions.saveToDownloads(context, local, mime)
                        }
                        if (!ok) host.showSnackbar(tr("Could not save or share this media", "Не удалось сохранить или отправить медиа"))
                        else if (!share) host.showSnackbar(tr("Saved to Downloads", "Сохранено в Загрузки"))
                    }
                }
            }
        }
        // Where the page in view goes back to: taken when the close begins,
        // since the bubble may have moved while the gallery was open.
        val target = remember(current?.id, closing) {
            if (reduceMotion || closing && (zoomed || pager.isScrollInProgress)) null
            else current?.let { origins?.get(it.id) }
        }
        val transition = MediaTransition(
            origin = target,
            aspect = current?.let(::aspectOf) ?: 1f,
            viewport = viewport
        )
        var dragProgress by remember(current?.id) { mutableFloatStateOf(0f) }

        ChatGlassLayer(LocalChatStyle.current.materialGlass) {
        val glass = LocalChatGlass.current
        CompositionLocalProvider(LocalChatGlass provides glass.takeIf { fullyOpen && chrome }) {
        Box(
            Modifier
                .fillMaxSize()
                // Observe without consuming touches, including children such as the slider.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressed = event.changes.any { it.pressed }
                            if (touching && !pressed) lastRelease = event.changes.first().uptimeMillis
                            touching = pressed
                        }
                    }
                }
                .onGloballyPositioned { viewport = Rect(it.positionOnScreen(), it.size.toSize()) }
                .drawBehind {
                    drawRect(Color.Black.copy(alpha = progress.value * (1f - 0.8f * dragProgress)))
                }
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = progress.value
                        clip = true
                        shape = transition.clipShape(p, size, target?.cornerPx ?: ORIGIN_CORNER.toPx())
                        // Nothing until the window has been measured: the
                        // first frame does not yet know where to start from.
                        alpha = if (viewport == null) 0f else transition.contentAlpha(p)
                    }
            ) {
                HorizontalPager(
                    state = pager,
                    userScrollEnabled = fullyOpen,
                    key = { page -> items[page].id },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = progress.value
                            val scale = transition.scale(p, size)
                            scaleX = scale
                            scaleY = scale
                            val shift = transition.shift(p, size)
                            translationX = shift.x
                            translationY = shift.y
                        }
                ) { page ->
                    val message = items[page]
                    val video = when {
                        message.contentType == MessageContentType.Video -> message.video
                        motion && page == pager.currentPage -> message.motionVideo
                        else -> null
                    }
                    if (video != null) {
                        VideoPage(
                            video = video,
                            title = writtenCaption(message),
                            transfer = video.fileId?.let { transfers[it] },
                            active = page == pager.settledPage && !pager.isScrollInProgress,
                            onClose = close,
                            showClose = false,
                            chrome = chrome && fullyOpen,
                            onToggleChrome = { chrome = !chrome },
                            autoHide = message.contentType == MessageContentType.Video &&
                                !touching && !menu && !captionOpen,
                            lastRelease = lastRelease,
                            closing = closing,
                            onDismissProgress = { if (page == pager.currentPage) dragProgress = it },
                            galleryInset = controlsInset.coerceAtLeast(28.dp)
                        )
                    } else {
                        PhotoPage(
                            path = message.photoPath,
                            mini = message.photoMini,
                            caption = writtenCaption(message),
                            onDismiss = close,
                            onZoomChanged = { if (page == pager.settledPage) zoomed = it },
                            active = page == pager.settledPage,
                            closing = closing,
                            onDismissProgress = { if (page == pager.currentPage) dragProgress = it },
                            showClose = false,
                            onTap = {
                                if (captionOpen) captionOpen = false else chrome = !chrome
                            },
                            showCaption = false
                        )
                    }
                }
            }
            // The viewer's own chrome, over every page and still while they
            // swipe: Close as a tonal button, and where this is among the
            // chat's photos as a pill — Expressive's containers rather than
            // white glyphs straight on the picture.
            androidx.compose.animation.AnimatedVisibility(
                visible = chrome && fullyOpen,
                enter = fadeIn(tween(100)),
                exit = fadeOut(tween(80))
            ) {
            Box(Modifier.fillMaxSize()) {
            val shownCaption = items.getOrNull(pager.currentPage)
                ?.takeIf { !motion && it.contentType != MessageContentType.Video }
                ?.let(::writtenCaption)
                .orEmpty()
            // The photo dimmed while its caption is open, so the words are
            // read on a quiet ground; a tap on it puts them away.
            androidx.compose.animation.AnimatedVisibility(
                visible = captionOpen && shownCaption.isNotEmpty(),
                enter = androidx.compose.animation.fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = androidx.compose.animation.fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = CAPTION_DIM))
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                            onClickLabel = tr("Show less", "Свернуть")
                        ) { captionOpen = false }
                )
            }
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PlayerControlButton(Symbols.Close, tr("Close", "Закрыть"), close, Modifier.size(48.dp))
                val titleGlass = LocalChatGlass.current
                Column(
                    Modifier.weight(1f).then(
                        if (titleGlass == null) Modifier else Modifier.shadedMediaSurface(titleGlass, 24.dp)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(sourceTitle.ifBlank { current?.senderName.orEmpty() }, color = Color.White,
                        style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    current?.let { Text(mediaByline(it), color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                if (current?.motionVideo != null) {
                    PlayerControlButton(
                        if (motion) Symbols.Image else Symbols.PlayArrowFilled,
                        if (motion) tr("Show still photo", "Показать фото")
                        else tr("Play motion photo", "Оживить фото"),
                        {
                            zoomed = false
                            captionOpen = false
                            motion = !motion
                        },
                        Modifier.size(48.dp)
                    )
                }
                Box {
                    PlayerControlButton(Symbols.MoreVert, tr("More", "Ещё"), { menu = true }, Modifier.size(48.dp))
                    GlassDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (permissions?.canForward == true) {
                            if (MediaActions.canSaveToDownloads) {
                                DropdownMenuItem(text = { Text(tr("Save to Downloads", "Сохранить в Загрузки")) }, leadingIcon = { Icon(Symbols.Download, null) }, onClick = { fileAction(false) })
                            }
                            DropdownMenuItem(text = { Text(tr("Share", "Поделиться")) }, leadingIcon = { Icon(Symbols.Share, null) }, onClick = { fileAction(true) })
                            if (onMessageAction != null) DropdownMenuItem(text = { Text(tr("Forward", "Переслать")) }, leadingIcon = { Icon(Symbols.Forward, null) }, onClick = { act(MediaMessageAction.Forward) })
                        }
                        if (onMessageAction != null) {
                            if (canReply) DropdownMenuItem(text = { Text(tr("Reply", "Ответить")) }, leadingIcon = { Icon(Symbols.Reply, null) }, onClick = { act(MediaMessageAction.Reply) })
                            DropdownMenuItem(text = { Text(tr("Show in chat", "Показать в чате")) }, onClick = { act(MediaMessageAction.ShowInChat) })
                            if (permissions?.canDeleteForSelf == true || permissions?.canDeleteForEveryone == true) {
                                DropdownMenuItem(text = { Text(tr("Delete", "Удалить")) }, leadingIcon = { Icon(Symbols.Delete, null) }, onClick = { act(MediaMessageAction.Delete) })
                            }
                        }
                    }
                }
            }
            // The others as a strip along the foot (2.9.1), the one in view
            // outlined, a tap going to it — over a photo; a video has its
            // own controls there.
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                if (shownCaption.isNotEmpty()) {
                    androidx.compose.runtime.key(current?.id) {
                        ViewerCaption(
                            text = shownCaption,
                            open = captionOpen,
                            onOpenChange = { captionOpen = it }
                        )
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.6f))
                        .navigationBarsPadding()
                ) {
                    AnimatedVisibility(
                        visible = showThumbnails,
                        enter = if (reduceMotion) EnterTransition.None else
                            fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                slideInVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 3 } +
                                expandVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
                        exit = if (reduceMotion) ExitTransition.None else
                            fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 3 } +
                                shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec())
                    ) {
                        androidx.compose.foundation.lazy.LazyRow(
                            state = strip,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 4.dp)
                        ) {
                            items(items.size, key = { items[it].id }) { index ->
                                val item = items[index]
                                val chosen = index == pager.currentPage
                                GalleryThumbnail(item, tr("Item ${index + 1}", "Номер ${index + 1}"),
                                    Modifier.size(48.dp).clip(MaterialTheme.shapes.small)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        .then(if (chosen) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small) else Modifier)
                                        .clickable(enabled = showThumbnails) { scope.launch { pager.animateScrollToPage(index) } })
                            }
                        }
                    }
                    Text(tr("${pager.currentPage + 1} of ${items.size}", "${pager.currentPage + 1} из ${items.size}"),
                        color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp))
                }
            }
            SnackbarHost(host, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
            }
            }
        }
        }
        }
        }
    }
}

/**
 * A photo's caption in the viewer (2.9.2): on a dark band of its own along
 * the foot, never straight on the picture — white words on a photo were
 * unreadable on anything light, and a long caption covered the whole of it.
 * Three lines, then an ellipsis and a chevron; a tap, or a drag up, opens
 * it to scroll through on the dimmed photo, and a tap, a drag down, Back or
 * a tap on the photo shuts it. A tap on the photo with it shut puts it
 * away with the rest of the chrome.
 *
 * A solid scrim, not a gradient and not a blur: Material's own way of
 * putting words over an image.
 */
@Composable
private fun ViewerCaption(text: String, open: Boolean, onOpenChange: (Boolean) -> Unit) {
    val dragThreshold = with(androidx.compose.ui.platform.LocalDensity.current) { 20.dp.toPx() }
    var long by remember(text) { mutableStateOf(false) }
    var travel by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val dragState = androidx.compose.foundation.gestures.rememberDraggableState { delta -> travel += delta }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = CAPTION_SCRIM))
            .clickable(
                enabled = long || open,
                onClickLabel = if (open) tr("Show less", "Свернуть") else tr("Show more", "Показать полностью")
            ) { onOpenChange(!open) }
            .draggable(
                state = dragState,
                orientation = androidx.compose.foundation.gestures.Orientation.Vertical,
                onDragStarted = { travel = 0f },
                onDragStopped = {
                    when {
                        travel < -dragThreshold && !open && long -> onOpenChange(true)
                        travel > dragThreshold && open -> onOpenChange(false)
                    }
                }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())
    ) {
        Text(
            text,
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (open) Int.MAX_VALUE else CAPTION_LINES,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            onTextLayout = { layout -> if (!open) long = layout.hasVisualOverflow },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = CAPTION_OPEN_MAX)
                .verticalScroll(rememberScrollState(), enabled = open)
        )
        if (long || open) {
            Icon(
                if (open) Symbols.KeyboardArrowDown else Symbols.KeyboardArrowUp,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(20.dp)
            )
        }
    }
}

/** Lines of a photo's caption before it is opened. */
private const val CAPTION_LINES = 3

/** The band under a caption, and the photo's dimming while one is open. */
private const val CAPTION_SCRIM = 0.6f
private const val CAPTION_DIM = 0.55f

/** How tall an open caption grows before it scrolls. */
private val CAPTION_OPEN_MAX = 360.dp

/** A photo's or a video's width over its height, as the bubble reserved it. */
private fun aspectOf(message: ChatMessage): Float =
    message.video?.takeIf { message.contentType == MessageContentType.Video }?.aspect
        ?: message.photoAspect

/** About a bubble's corners, which a photo in one is cut to. */
private val ORIGIN_CORNER = 16.dp

/** Who sent it and when, under the viewer's counter: "Lina Park · 26 Oct, 14:08". */
private fun mediaByline(message: ChatMessage): String {
    val time = if (message.date > 0) {
        java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm", java.util.Locale.getDefault())
            .format(java.time.Instant.ofEpochSecond(message.date).atZone(java.time.ZoneId.systemDefault()))
    } else {
        message.timeLabel
    }
    return time
}


@Composable
private fun GalleryThumbnail(message: ChatMessage, description: String, modifier: Modifier) {
    val repository = (LocalContext.current.applicationContext as TelegramYouApp).telegramRepository
    val path by produceState(message.photoPath ?: message.video?.thumbPath, message.id, message.photoPath, message.video?.thumbPath) {
        if (value == null) message.video?.thumbFileId?.let { value = repository.downloadFile(it) }
    }
    Box(modifier.semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        if (path != null) AsyncImage(
            path, null, Modifier.fillMaxSize(),
            contentScale = if (message.contentType == MessageContentType.Video) ContentScale.Fit else ContentScale.Crop
        )
        else (message.photoMini ?: message.video?.mini)?.let { BlurredMini(it, Modifier.fillMaxSize()) }
        if (message.contentType == MessageContentType.Video) Icon(Symbols.PlayArrowFilled, null,
            tint = Color.White, modifier = Modifier.size(18.dp))
    }
}
