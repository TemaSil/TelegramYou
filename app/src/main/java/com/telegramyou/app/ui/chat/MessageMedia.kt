package com.telegramyou.app.ui.chat

import com.telegramyou.app.telegram.model.LinkPreview
import com.telegramyou.app.ui.glass.GlassScope
import com.telegramyou.app.ui.glass.ChatGlassLayer
import com.telegramyou.app.ui.glass.LocalChatGlass
import com.telegramyou.app.ui.glass.shadedMediaSurface
import com.telegramyou.app.i18n.tr
import androidx.compose.animation.AnimatedVisibility

import androidx.compose.animation.core.animate
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.telegramyou.app.media.MiniThumbnail
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.Image
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.runtime.derivedStateOf
import com.telegramyou.app.ui.media.pagesAtEdge
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.awaitEachGesture
import com.telegramyou.app.ui.icons.Symbols
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.telegramyou.app.telegram.model.VideoContent
import com.telegramyou.app.telegram.model.waveformBars
import com.telegramyou.app.ui.media.FileTransfer
import com.telegramyou.app.ui.media.transferLabel
import com.telegramyou.app.ui.media.transferProgress
import com.telegramyou.app.ui.media.Zoom
import com.telegramyou.app.ui.media.dismissProgress
import com.telegramyou.app.ui.media.shouldDismiss
import com.telegramyou.app.ui.media.zoomAfterGesture
import com.telegramyou.app.ui.media.zoomAtPoint
import com.telegramyou.app.ui.motion.LocalReduceMotion
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// What a bubble holds when it is more than words: photos and their viewer, videos, GIFs, round video messages, voice notes and their waveform.

/**
 * One photo, full-screen, zoomable and thrown away by a drag down — a page
 * of MediaGallery. [path] null while the photo is still arriving. One finger
 * pans only once the photo is zoomed: zoomed out, a sideways drag belongs
 * to the gallery around it, to go to the next.
 *
 * `ContentScale.Fit` also keeps the whole picture visible here, and
 * the whole point of opening it is to see the parts the bubble cut off.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PhotoPage(
    path: String?,
    caption: String,
    onDismiss: () -> Unit,
    onZoomChanged: (Boolean) -> Unit = {},
    active: Boolean = true,
    /**
     * The gallery is shrinking it back into its bubble: a drag that let it
     * go is undone on the way, so it lands where the bubble is rather than
     * as far below it as the finger took it.
     */
    closing: Boolean = false,
    /** Off in the gallery, which draws its own Close over every page. */
    showClose: Boolean = true,
    /**
     * What a tap on the photo does; closing it when null. The gallery
     * passes its chrome's toggle (2.9.2), so a tap puts the counter, the
     * strip and the caption away and brings them back, as Google Photos
     * and Telegram do — the quick way to see the picture without words on it.
     */
    onTap: (() -> Unit)? = null,
    /** Off in the gallery, which draws the caption itself over every page; see ViewerCaption. */
    showCaption: Boolean = true,
    mini: String? = null,
    onDismissProgress: ((Float) -> Unit)? = null
) {
    // Where the photo is and how big, and how far a drag has taken it towards
    // being let go. Both are remembered per photo rather than hoisted: a
    // viewer that reopened at yesterday's zoom would be answering a question
    // nobody asked.
    var zoom by remember(path) { mutableStateOf(Zoom()) }
    var intrinsic by remember(path) { mutableStateOf(Size.Zero) }
    var zoomAnimation by remember { mutableStateOf<Job?>(null) }
    val zoomScope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    var dragY by remember { mutableFloatStateOf(0f) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val fit = if (intrinsic.width > 0f && intrinsic.height > 0f) {
        minOf(viewport.width / intrinsic.width, viewport.height / intrinsic.height)
    } else 1f
    val contentWidth = if (intrinsic.width > 0f) intrinsic.width * fit else viewport.width.toFloat()
    val contentHeight = if (intrinsic.height > 0f) intrinsic.height * fit else viewport.height.toFloat()
    // Rotation and a decoded image can change the letterboxing. Never keep
    // an offset that was legal for the previous fitted dimensions.
    LaunchedEffect(viewport, intrinsic) {
        zoomAnimation?.cancel()
        zoom = zoomAfterGesture(zoom, 1f, 0f, 0f, viewport.width.toFloat(), viewport.height.toFloat(), contentWidth, contentHeight)
    }

    val progress = dismissProgress(dragY, viewport.height.toFloat())
    // The scrim thins and the photo shrinks together, so letting go halfway is
    // visibly halfway rather than a state the gesture cannot show.
    val scrim = 0.92f * (1f - progress)
    SideEffect { onDismissProgress?.invoke(progress) }
    val dismissScale = 1f - progress * 0.2f
    val zoomed by remember(path) { derivedStateOf { zoom.isZoomed } }
    LaunchedEffect(active, path) {
        if (!active) {
            zoomAnimation?.cancel()
            zoom = Zoom()
        }
    }
    LaunchedEffect(zoomed, active) { if (active) onZoomChanged(zoomed) }
    val settle = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(closing) {
        if (closing && dragY != 0f) {
            animate(dragY, 0f, animationSpec = settle) { value, _ -> dragY = value }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { viewport = it }
            // Its own scrim, because the photo is the content rather than
            // something sitting on a surface.
            .then(if (onDismissProgress == null) Modifier.background(Color.Black.copy(alpha = scrim)) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (path == null) {
            mini?.let { BlurredMini(it, Modifier.fillMaxSize()) }
            CircularProgressIndicator(color = Color.White)
        }
        AsyncImage(
            model = path,
            contentDescription = if (!isMediaCaption(caption)) tr("Photo", "Фото") else caption,
            contentScale = ContentScale.Fit,
            onSuccess = { loaded ->
                intrinsic = Size(loaded.result.image.width.toFloat(), loaded.result.image.height.toFloat())
            },
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    stateDescription = when {
                        intrinsic.width <= 0f -> tr("Loading image", "Загрузка изображения")
                        zoomed -> tr("Zoomed in", "Увеличено")
                        else -> tr("Original size", "Исходный размер")
                    }
                }
                // Pinch and drag, in one gesture detector because they are
                // one gesture: two fingers scale, one pans, and which is
                // happening changes mid-stroke.
                .pointerInput(path, contentWidth, contentHeight) {
                    // Two fingers always; one only once zoomed in. A
                    // single finger on a photo at rest is a swipe to the
                    // next in the gallery, and taking it here would stop
                    // the pager from ever seeing it.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        zoomAnimation?.cancel()
                        var travel = Offset.Zero
                        var captured = false
                        var paging = false
                        do {
                            val event = awaitPointerEvent()
                            val fingers = event.changes.count { it.pressed }
                            if (paging || fingers == 0) continue
                            val pan = event.calculatePan()
                            if (fingers >= 2) captured = true
                            if (!captured && zoom.isZoomed) {
                                travel += pan
                                if (travel.getDistance() < viewConfiguration.touchSlop) continue
                                paging = zoom.pagesAtEdge(travel.x, travel.y, size.width.toFloat(), contentWidth)
                                captured = !paging
                            }
                            if (captured) {
                                val focus = event.calculateCentroid(useCurrent = false)
                                if (focus == Offset.Unspecified) continue
                                zoom = zoomAfterGesture(
                                    current = zoom,
                                    scaleChange = event.calculateZoom(),
                                    panX = pan.x,
                                    panY = pan.y,
                                    viewportWidth = size.width.toFloat(),
                                    viewportHeight = size.height.toFloat(),
                                    contentWidth = contentWidth,
                                    contentHeight = contentHeight,
                                    focusX = focus.x,
                                    focusY = focus.y
                                )
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                // Drag to dismiss, and only while zoomed out: once the
                // photo is larger than the frame a vertical drag means
                // "look further down", which is what the detector above
                // is for.
                .pointerInput(path, zoomed) {
                    if (zoomed) return@pointerInput
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (shouldDismiss(dragY, size.height.toFloat())) {
                                onDismiss()
                            } else {
                                dragY = 0f
                            }
                        },
                        onDragCancel = { dragY = 0f }
                    ) { _, delta -> dragY += delta }
                }
                .pointerInput(path, contentWidth, contentHeight, reduceMotion) {
                    detectTapGestures(
                        // A tap on the photo closes it, as it always has.
                        // A tap while zoomed does not: the photo is being
                        // looked at, and a stray finger should not end
                        // that.
                        onTap = { if (onTap != null) onTap() else if (!zoom.isZoomed) onDismiss() },
                        onDoubleTap = { point ->
                            zoomAnimation?.cancel()
                            val from = zoom
                            val target = zoomAtPoint(from, point.x, point.y, size.width.toFloat(), size.height.toFloat(), contentWidth, contentHeight)
                            zoomAnimation = zoomScope.launch {
                                if (!reduceMotion) {
                                    animate(0f, 1f, animationSpec = settle) { fraction, _ ->
                                        val p = fraction.coerceIn(0f, 1f)
                                        zoom = zoomAfterGesture(
                                            Zoom(
                                                from.scale + (target.scale - from.scale) * p,
                                                from.offsetX + (target.offsetX - from.offsetX) * p,
                                                from.offsetY + (target.offsetY - from.offsetY) * p
                                            ), 1f, 0f, 0f, size.width.toFloat(), size.height.toFloat(), contentWidth, contentHeight
                                        )
                                    }
                                }
                                zoom = target
                            }
                        }
                    )
                }
                // Keep gesture coordinates in viewport pixels at every scale.
                .graphicsLayer {
                    scaleX = zoom.scale * dismissScale
                    scaleY = zoom.scale * dismissScale
                    translationX = zoom.offsetX
                    translationY = zoom.offsetY + dragY
                }
        )
        if (showCaption && isMediaCaption(caption)) {
            Text(
                caption,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(24.dp)
                    // Out of the way of the photo itself once it is being
                    // examined, and back when it is not.
                    .alpha(if (zoomed) 0f else 1f - progress)
            )
        }
        if (showClose) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(8.dp)
                    .alpha(1f - progress)
            ) {
                Icon(Symbols.Close, contentDescription = tr("Close", "Закрыть"), tint = Color.White)
            }
        }
    }
}

/**
 * A photo in a bubble.
 *
 * The space is reserved from the photo's own aspect ratio before any bytes
 * arrive, so the bubble does not change size when they do — in a list, one
 * bubble resizing moves everything below it, which is the difference between
 * a conversation loading and a conversation jumping.
 *
 * The download is asked for when this appears rather than on a tap, because a
 * photo is meant to be seen without being asked for. Coil takes it from there:
 * a cache, cancellation when the row scrolls away, and downsampling to the
 * size actually drawn.
 */
@Composable
internal fun PhotoMessage(
    bleedTop: Boolean,
    framed: Boolean = true,
    path: String?,
    /** The minithumbnail, drawn blurred until [path] is here; see BlurredMini. */
    mini: String? = null,
    aspect: Float,
    caption: String,
    outgoing: Boolean,
    transfer: FileTransfer?,
    onVisible: () -> Unit,
    onOpen: () -> Unit,
    /** The message's own menu: a picture is the bubble, so it holds the bubble's long-press. */
    onLongClick: () -> Unit = {},
    /** The message, so the gallery opens out of here and closes back in; see MediaOrigins. */
    originId: Long? = null,
    /** Sent under a spoiler: covered until tapped; see SpoilerCover. */
    spoiler: Boolean = false
) {
    LaunchedEffect(path) {
        if (path == null) onVisible()
    }
    Column {
        Box(
            modifier = Modifier
                // The whole width of the bubble, out past the padding the
                // words inside it keep: the photo is the bubble, with its
                // corners, and the caption and the time sit under it. It used
                // to be a smaller rounded picture inside the bubble, framed
                // by a band of bubble colour on every side.
                .mediaEdges(framed, bleedTop)
                .fillMaxWidth()
                // Clamped: a panorama would otherwise be a sliver and a very
                // tall photo would fill the screen on its own.
                .aspectRatio(aspect.coerceIn(0.45f, 1.9f))
                .mediaOrigin(originId)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .combinedClickable(onClick = onOpen, onLongClick = onLongClick),
            contentAlignment = Alignment.Center
        ) {
            // Under the photo rather than instead of it: it stays while the
            // decoded picture is on its way, so the blur sharpens into the
            // photo instead of blinking out first.
            mini?.let { BlurredMini(it, Modifier.fillMaxSize()) }
            if (path == null) {
                // Only where nothing is known about the file. Once bytes are
                // moving the bar below says it better, and two spinners for
                // one wait is one too many.
                if (transfer == null) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp)
                    )
                }
            } else {
                if (aspect < 0.45f || aspect > 1.9f) MediaPreviewBackdrop(path)
                AsyncImage(
                    model = path,
                    contentDescription = if (!isMediaCaption(caption)) tr("Photo", "Фото") else caption,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            transfer?.let {
                TransferOverlay(
                    transfer = it,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                )
            }
            if (spoiler && originId != null) SpoilerCover(originId, mini, path)
        }
        // "Photo" is what a message with no caption is called, not something
        // the sender wrote, so it is not repeated under the picture.
        if (isMediaCaption(caption)) {
            Spacer(Modifier.height(6.dp))
            Text(
                caption,
                color = if (outgoing) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * A picture sent under a spoiler (2.2), hidden until it is tapped and then
 * shown for as long as the conversation stays open, as the official client
 * has it: the picture itself, blurred past reading, and "Spoiler" over it.
 *
 * Blurred on the owner's word of 14 October 2026 — the second place blur is
 * granted in this client (CLAUDE.md), and done the same way as the first:
 * on the pixels of Telegram's minithumbnail ([mini], BlurredMini), never
 * with Modifier.blur. A photo of one's own that has no minithumbnail yet —
 * it has not been uploaded — is drawn the same way from [path]: decoded a
 * few pixels across and smoothed back up, which is what a minithumbnail is.
 * The tap that uncovers is only that; the next one opens it.
 */
@Composable
internal fun SpoilerCover(messageId: Long, mini: String?, path: String?, modifier: Modifier = Modifier) {
    var revealed by rememberSaveable(messageId) { mutableStateOf(false) }
    if (revealed) return
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClickLabel = tr("Show", "Показать")) { revealed = true }
            .semantics(mergeDescendants = true) { contentDescription = tr("Spoiler", "Спойлер") }
    ) {
        if (mini != null) {
            BlurredMini(mini, Modifier.fillMaxSize())
        } else if (path != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(path).size(SPOILER_PIXELS).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier.fillMaxSize()
            )
        }
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.45f),
            contentColor = Color.White
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(Symbols.VisibilityOff, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Spoiler", "Спойлер"), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * The bar over a file that is moving, and the line that says which way.
 *
 * `LinearProgressIndicator` in both of its forms: determinate once the size
 * is known, indeterminate before that — because a determinate bar at zero
 * claims a length the server has not given yet, and a bar that sits still is
 * indistinguishable from one that has stalled.
 *
 * On a scrim, because it is drawn over whatever the file will become: a
 * poster, a photo, the first frame of a video.
 */
@Composable
internal fun TransferOverlay(transfer: FileTransfer, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            transferLabel(transfer),
            color = Color.White,
            style = MaterialTheme.typography.labelMedium
        )
        val progress = transferProgress(transfer)
        if (progress == null) {
            LinearProgressIndicator(
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.3f),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            LinearProgressIndicator(
                progress = { progress },
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.3f),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * A video message: its poster, its length, and the one control it needs.
 *
 * Built like [PhotoMessage] on purpose — same clamped aspect, same rounded
 * container, same reserved space before anything arrives — because a video in
 * a chat is a picture you can start, and making it a different shape would
 * say it was a different kind of thing.
 *
 * Two things sit over the poster: a play button in the middle, and the
 * duration in the corner. Both are drawn on scrims rather than straight onto
 * the frame, because a poster can be any colour and white on a white sky is
 * not a control.
 *
 * The poster is fetched on sight and the video is not. Scrolling past a
 * conversation should not pull down everything anyone ever sent.
 */
@Composable
internal fun VideoMessage(
    video: VideoContent,
    caption: String,
    outgoing: Boolean,
    bleedTop: Boolean,
    framed: Boolean = true,
    transfer: FileTransfer?,
    onPosterVisible: () -> Unit,
    onOpen: () -> Unit,
    /** The message's own menu: a picture is the bubble, so it holds the bubble's long-press. */
    onLongClick: () -> Unit = {},
    /** The message, so the gallery opens out of here; see MediaOrigins. */
    originId: Long? = null,
    /** Sent under a spoiler: covered until tapped; see SpoilerCover. */
    spoiler: Boolean = false
) {
    LaunchedEffect(video.thumbPath) {
        if (video.thumbPath == null) onPosterVisible()
    }
    Column {
        val label = if (!isMediaCaption(caption)) {
            tr("Video, ${formatDuration(video.durationSeconds.toLong())}", "Видео, ${formatDuration(video.durationSeconds.toLong())}")
        } else {
            tr("Video, $caption", "Видео, $caption")
        }
        Box(
            modifier = Modifier
                // Out to the bubble's edges, as a photo is: the video is the
                // bubble, and its caption and time sit under it. It was a
                // smaller rounded frame inside a band of bubble colour.
                .mediaEdges(framed, bleedTop)
                .fillMaxWidth()
                .aspectRatio(video.aspect.coerceIn(0.45f, 1.9f))
                .mediaOrigin(originId)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .combinedClickable(onClick = onOpen, onLongClick = onLongClick)
                // One description for the whole thing, on the part that is
                // tappable. The poster, the play button and the duration are
                // three nodes describing one object, and a screen reader
                // announcing all three in a row is how a photo of a cat
                // becomes "cat, play, nought colon eight".
                .semantics(mergeDescendants = true) { contentDescription = label },
            contentAlignment = Alignment.Center
        ) {
            val glassPreview = LocalChatStyle.current.materialGlass && !spoiler
            ChatGlassLayer(glassPreview) {
                val glass = LocalChatGlass.current.takeIf { glassPreview }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        video.mini?.let { BlurredMini(it, Modifier.fillMaxSize(), ContentScale.Fit) }
                        video.thumbPath?.let { poster ->
                            if (video.aspect < 0.45f || video.aspect > 1.9f) MediaPreviewBackdrop(poster)
                            AsyncImage(
                                model = poster,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        // The button is there whether or not the poster is. A video with
                        // no frame yet is still a video, and a bubble showing only a
                        // spinner would look like a photo that failed.
                        VideoPlayBadge(glass)
                        transfer?.let {
                            TransferOverlay(
                                transfer = it,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                            )
                        }
                        // The duration moves out of the way while a bar is there: they
                        // want the same corner, and the bar is the one worth reading.
                        if (video.durationSeconds > 0 && transfer == null) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = Color.Black.copy(alpha = 0.45f),
                                contentColor = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    formatDuration(video.durationSeconds.toLong()),
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (spoiler && originId != null) SpoilerCover(originId, video.mini, video.thumbPath)
                }
            }
        }
        // As with a photo: "Video" is what an untitled one is called, not
        // something the sender wrote.
        if (isMediaCaption(caption)) {
            Spacer(Modifier.height(6.dp))
            Text(
                caption,
                color = if (outgoing) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * A GIF: Telegram's name for a short silent MP4. Out to the bubble's edges
 * like a photo, and playing on its own, looping, without sound — which is
 * what makes it a GIF rather than a video with a play button. Its poster
 * holds the space until the file is here, and the file is fetched on sight:
 * they are small, and a GIF that waits for a tap is a still picture.
 *
 * A tap opens it full screen, as a video.
 */
@Composable
internal fun AnimationMessage(
    gif: VideoContent,
    caption: String,
    outgoing: Boolean,
    bleedTop: Boolean,
    framed: Boolean = true,
    transfer: FileTransfer?,
    onVisible: () -> Unit,
    onOpen: () -> Unit,
    /** The message's own menu: a picture is the bubble, so it holds the bubble's long-press. */
    onLongClick: () -> Unit = {},
    /** The message, so the gallery opens out of here; see MediaOrigins. */
    originId: Long? = null,
    /** Sent under a spoiler: covered until tapped; see SpoilerCover. */
    spoiler: Boolean = false
) {
    LaunchedEffect(gif.path, gif.thumbPath) {
        if (gif.path == null || gif.thumbPath == null) onVisible()
    }
    Column {
        Box(
            modifier = Modifier
                .mediaEdges(framed, bleedTop)
                .fillMaxWidth()
                .aspectRatio(gif.aspect.coerceIn(0.6f, 1.9f))
                .mediaOrigin(originId)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .combinedClickable(onClick = onOpen, onLongClick = onLongClick)
                .semantics(mergeDescendants = true) {
                    contentDescription = if (!isMediaCaption(caption)) "GIF" else tr("GIF, $caption", "GIF, $caption")
                },
            contentAlignment = Alignment.Center
        ) {
            gif.mini?.let { BlurredMini(it, Modifier.fillMaxSize()) }
            gif.thumbPath?.let { poster ->
                AsyncImage(
                    model = poster,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            gif.path?.let { path ->
                InlineVideo(
                    path = path,
                    playing = true,
                    muted = true,
                    loop = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (gif.path == null && transfer == null) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
            }
            transfer?.let {
                TransferOverlay(
                    transfer = it,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                )
            }
            // Said, as every client says it: a loop that plays by itself
            // could otherwise be taken for a video already running.
            Surface(
                shape = MaterialTheme.shapes.small,
                color = Color.Black.copy(alpha = 0.45f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    "GIF",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            if (spoiler && originId != null) SpoilerCover(originId, gif.mini, gif.thumbPath)
        }
        if (isMediaCaption(caption)) {
            Spacer(Modifier.height(6.dp))
            Text(
                caption,
                color = if (outgoing) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * A round video message, standing on the conversation with no bubble round
 * it, as it does in every Telegram client. Its first frame rests in the
 * circle; a tap plays it in place, with sound, and a second tap pauses. It
 * goes back to the start when it ends.
 *
 * Fetched on sight, like a GIF: a video message is seconds long, and one that
 * had to download after the tap would answer the tap with a spinner.
 */
@Composable
internal fun VideoNoteMessage(
    note: VideoContent,
    transfer: FileTransfer?,
    onVisible: () -> Unit,
    /**
     * Whether this circle is the one playing (2.9.1): held by the chat, so
     * the next round video plays when this one ends and only one plays at a
     * time, as in Telegram's own app. A tap while the file is still
     * arriving is kept: the circle starts as soon as there is something.
     */
    playing: Boolean,
    onToggle: () -> Unit,
    onEnded: () -> Unit,
    /** The speed voice messages play at, which round ones share; a tap on its chip steps it. */
    speed: Float = 1f,
    onSpeed: () -> Unit = {},
    /** Its words, once Telegram has written them down (2.9.1), as a voice message's. */
    transcript: String? = null,
    transcribing: Boolean = false,
    onTranscribe: (() -> Unit)? = null
) {
    LaunchedEffect(note.path, note.thumbPath) {
        if (note.path == null || note.thumbPath == null) onVisible()
    }
    // Larger while it plays, as Telegram's circle grows to be watched.
    val circle by androidx.compose.animation.core.animateDpAsState(
        if (playing) VIDEO_NOTE_PLAYING_SIZE else VIDEO_NOTE_SIZE,
        MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "videoNoteSize"
    )
    // Read fresh by the winding gesture, which outlives a recomposition.
    val isPlaying by rememberUpdatedState(playing)
    // How far it has played, round the edge; and where a finger on the
    // edge has wound it to, sent to the player once (2.8.2).
    var played by remember { mutableFloatStateOf(0f) }
    var seekTo by remember { mutableStateOf<Float?>(null) }
    var winding by remember { mutableStateOf(false) }
    val duration = formatDuration(note.durationSeconds.toLong())
    val description = if (playing && note.path != null) tr("Video message, playing", "Видеосообщение, играет") else tr("Video message, $duration", "Видеосообщение, $duration")
    Column {
    Row(verticalAlignment = Alignment.Bottom) {
    Box(
        modifier = Modifier
            .size(circle)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            // Read here, in composition, and handed over as a value: a state
            // read inside the semantics block does not bring it up to date,
            // so the circle played while TalkBack still heard its length.
            .semantics(mergeDescendants = true) { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        note.thumbPath?.let { poster ->
            AsyncImage(
                model = poster,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        note.path?.let { path ->
            InlineVideo(
                path = path,
                playing = playing,
                muted = false,
                loop = false,
                modifier = Modifier.fillMaxSize(),
                onEnded = {
                    played = 0f
                    onEnded()
                },
                speed = speed,
                onProgress = { if (!winding) played = it },
                seekTo = seekTo,
                onSeeked = { seekTo = null }
            )
        }
        // The ring: Material's own determinate indicator, as large as the
        // circle, filling clockwise from the top as it plays — and, held at
        // the edge, wound by the finger.
        if (playing || winding) {
            CircularProgressIndicator(
                progress = { played },
                strokeWidth = 4.dp,
                trackColor = Color.Black.copy(alpha = 0.25f),
                color = Color.White,
                gapSize = 0.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
            )
        }
        when {
            note.path == null -> {
                val progress = transfer?.let(::transferProgress)
                if (progress != null) {
                    CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(40.dp))
                } else {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
            }
            // A Box, not a Surface: Material's Surface swallows touches so
            // nothing behind it gets them, and this one sits exactly where a
            // thumb aims — a tap on the play mark did nothing at all.
            !playing -> Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(52.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
            ) {
                Icon(
                    Symbols.PlayArrowFilled,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        if (!playing && note.durationSeconds > 0) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = Color.Black.copy(alpha = 0.45f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
            ) {
                Text(
                    duration,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        // The tap catcher, over everything else in the circle. Once the
        // video is loaded its picture is an Android TextureView, and a real
        // View inside Compose takes the touches that land on it — so a tap
        // on a loaded circle did nothing, and only one made before the file
        // arrived ever started it. Drawn last, this sees the tap first.
        // A finger set on the edge while it plays winds it: round the ring
        // to where it should be, as in Telegram's own circles. One set in
        // the middle, or on a paused circle, is left to the tap and to the
        // conversation's scrolling.
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(note.path) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val centre = Offset(size.width / 2f, size.height / 2f)
                        val at = down.position - centre
                        if (!isPlaying || !onRing(at.x, at.y, size.width / 2f)) return@awaitEachGesture
                        val slop = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                            ?: return@awaitEachGesture
                        winding = true
                        fun windTo(position: Offset) {
                            val d = position - centre
                            played = ringFraction(d.x, d.y)
                            seekTo = played
                        }
                        windTo(slop.position)
                        drag(slop.id) { change ->
                            windTo(change.position)
                            change.consume()
                        }
                        winding = false
                    }
                }
                .clickable(onClick = onToggle)
        )
        // The speed, while it plays: a tap steps it, as on a voice message.
        if (playing) {
            Surface(
                onClick = onSpeed,
                shape = MaterialTheme.shapes.small,
                color = Color.Black.copy(alpha = 0.45f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
            ) {
                Text(
                    com.telegramyou.app.ui.media.playbackSpeedLabel(speed),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
    // Voice to text for a round video too (2.9.1), beside the circle.
    if (onTranscribe != null) {
        if (transcribing) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(8.dp).size(24.dp))
        } else {
            IconButton(onClick = onTranscribe) {
                Icon(
                    if (transcript != null) Symbols.SpeechToTextFilled else Symbols.SpeechToText,
                    contentDescription = if (transcript != null) tr("Hide the words", "Скрыть текст") else tr("Write it down", "Расшифровать")
                )
            }
        }
    }
    }
    transcript?.let { words ->
        Text(
            words,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .padding(top = 8.dp)
                .widthIn(max = VIDEO_NOTE_PLAYING_SIZE)
        )
    }
    }
}

/** What the play button on a voice bubble is currently doing. */
enum class VoiceState { Idle, Loading, Playing }

/**
 * A voice message, with the one control it needs.
 *
 * Play and pause are the same button showing which of the two it is, because
 * the gesture is the same tap and a second button would have to be greyed out
 * half the time. A file still arriving gets a spinner in the button's place
 * rather than a play triangle that does nothing for two seconds.
 *
 * There is no waveform yet. Nothing captures amplitudes when recording and
 * TDLib's own waveform is not read here, so drawing one would be drawing a
 * shape that has nothing to do with the sound.
 */
@Composable
internal fun VoiceMessage(
    label: String,
    waveform: List<Int>,
    state: VoiceState,
    outgoing: Boolean,
    onToggle: () -> Unit,
    progress: Float,
    onSeek: (Float) -> Unit,
    transcript: String? = null,
    transcribing: Boolean = false,
    onTranscribe: (() -> Unit)? = null
) {
    val tint = if (outgoing) MaterialTheme.colorScheme.onPrimary
    else MaterialTheme.colorScheme.primary
    Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
        when (state) {
            VoiceState.Loading -> CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = tint,
                modifier = Modifier
                    .size(24.dp)
                    .padding(2.dp)
            )
            else -> IconButton(onClick = onToggle, modifier = Modifier.size(24.dp)) {
                Icon(
                    if (state == VoiceState.Playing) Symbols.PauseFilled
                    else Symbols.PlayArrowFilled,
                    contentDescription = if (state == VoiceState.Playing) tr("Pause voice message", "Пауза") else tr("Play voice message", "Слушать голосовое"),
                    tint = tint
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Waveform(
            bars = remember(waveform) { waveformBars(waveform, WAVEFORM_BARS) },
            color = tint,
            progress = progress,
            onSeek = onSeek,
            modifier = Modifier
                .width(120.dp)
                .height(28.dp)
        )
        if (label.isNotEmpty()) {
            Spacer(Modifier.width(10.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (outgoing) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface
            )
        }
        // Voice to text (2.7): Telegram writes it down, the words open under
        // the row, and the same button puts them away.
        if (onTranscribe != null) {
            Spacer(Modifier.width(4.dp))
            if (transcribing) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = tint,
                    modifier = Modifier
                        .size(32.dp)
                        .padding(6.dp)
                )
            } else {
                IconButton(onClick = onTranscribe, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (transcript != null) Symbols.SpeechToTextFilled else Symbols.SpeechToText,
                        contentDescription = if (transcript != null) tr("Hide text", "Скрыть текст")
                        else tr("Voice to text", "Расшифровать"),
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
    AnimatedVisibility(visible = transcript != null) {
        Text(
            transcript.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = if (outgoing) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .widthIn(max = 260.dp)
                .padding(top = 6.dp)
        )
    }
    }
}

/** How many bars a voice bubble draws, whatever the recording's length. */
internal const val WAVEFORM_BARS = 28

/**
 * The shape of what was said.
 *
 * Drawn rather than composed, and this is the case CLAUDE.md keeps a place
 * for: Material has no component for a bar chart of amplitudes, and
 * twenty-eight Boxes with animated heights would be twenty-eight layout nodes
 * per bubble in a list that scrolls.
 *
 * A silent bar is still drawn, at a minimum height, because a row with gaps in
 * it reads as a broken picture rather than as a pause.
 */
@Composable
internal fun Waveform(
    bars: List<Float>,
    color: Color,
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier.pointerInput(bars.size) {
            // Tapping the bars moves playback there, which is the only reason
            // to know where in the row the finger landed. A drag is left to
            // the list, so scrolling past a voice message still scrolls.
            detectTapGestures { offset ->
                onSeek((offset.x / size.width).coerceIn(0f, 1f))
            }
        }
    ) {
        if (bars.isEmpty()) return@Canvas
        val slot = size.width / bars.size
        // Roughly a third of each slot is the gap; the rest is the bar.
        val barWidth = slot * 0.6f
        val radius = barWidth / 2f
        // Measured in bars rather than pixels: a bar half-filled would be a
        // second way of showing the same thing, at a resolution nobody reads.
        val played = (bars.size * progress).toInt()
        bars.forEachIndexed { index, value ->
            val height = (size.height * value).coerceAtLeast(barWidth)
            val left = index * slot + (slot - barWidth) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(left, (size.height - height) / 2f),
                size = Size(barWidth, height),
                cornerRadius = CornerRadius(radius, radius),
                // The part already heard is solid and the rest is faded,
                // rather than two colours: one of them would have to be picked
                // out of the scheme for a bubble that is already tinted, and
                // opacity says "behind you" in either palette.
                alpha = if (index < played) 1f else 0.4f
            )
        }
    }
}

/** A round video message's diameter: a little under the bubble's widest, as Telegram draws it. */
internal val VIDEO_NOTE_SIZE = 220.dp

/** A round video playing: larger, as Telegram's circle grows to be watched (2.9.1). */
internal val VIDEO_NOTE_PLAYING_SIZE = 300.dp

/**
 * Where a photo, a video or a GIF meets the edge of its message. [framed]:
 * out to the bubble's edges, past the padding its words keep, and clipped
 * by the bubble — the caption under it brings the bubble with it. Not
 * framed: there is no bubble, and the picture is rounded on its own, so it
 * is the message itself. See the content rules in ROADMAP.md.
 */
internal fun Modifier.mediaEdges(framed: Boolean, bleedTop: Boolean): Modifier =
    if (framed) {
        bleed(horizontal = BUBBLE_PADDING_H, top = if (bleedTop) BUBBLE_PADDING_V else 0.dp)
    } else {
        clip(MEDIA_SHAPE)
    }

/** The corners of a picture that is a message on its own. */
internal val MEDIA_SHAPE = RoundedCornerShape(20.dp)

/**
 * Telegram's minithumbnail — the forty-pixel JPEG that comes inside a photo,
 * video or GIF message — stretched over the space the picture will fill and
 * softened, as every official client shows it while the real file comes
 * down. The owner asked for exactly this on 29 September; it is a picture
 * that has not arrived yet, not blur used as a surface (see CLAUDE.md).
 *
 * The blur is MiniThumbnail's, done on the pixels off the main thread, so
 * it looks the same on Android 8 as on 15 — `Modifier.blur` does nothing
 * below 12. Decoded once per [data] for as long as the bubble is composed.
 */
@Composable
internal fun BlurredMini(
    data: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val picture by produceState<ImageBitmap?>(null, data) {
        value = withContext(Dispatchers.Default) { decodeMini(data) }
    }
    picture?.let {
        Image(
            bitmap = it,
            contentDescription = null,
            contentScale = contentScale,
            filterQuality = FilterQuality.Medium,
            modifier = modifier
        )
    }
}

private fun decodeMini(data: String): ImageBitmap? = try {
    val bytes = java.util.Base64.getDecoder().decode(data)
    val source = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    source?.let { bitmap ->
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val soft = MiniThumbnail.blur(pixels, width, height)
        Bitmap.createBitmap(soft, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
} catch (_: IllegalArgumentException) {
    null
}

/** How many pixels across a spoiler's own photo is decoded at, to be smoothed back up; see SpoilerCover. */
private const val SPOILER_PIXELS = 24

/** Preserve unusually tall screenshots and panoramas inside fixed grid cells. */
internal fun photoPreviewScale(aspect: Float): ContentScale =
    if (aspect in 0.6f..1.9f) ContentScale.Crop else ContentScale.Fit


@Composable
private fun VideoPlayBadge(glass: GlassScope?) {
    Surface(
        shape = CircleShape,
        color = if (glass == null) Color.Black.copy(alpha = 0.45f) else Color.Transparent,
        contentColor = Color.White,
        modifier = Modifier.size(52.dp).shadedMediaSurface(glass, 26.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Symbols.PlayArrowFilled,
                // Described by the container above, which is what a
                // reader announces and what a finger taps.
                contentDescription = null,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@Composable
internal fun LinkMedia(preview: LinkPreview, open: (VideoContent?) -> Unit) {
    val playable = preview.video != null || preview.externalVideo
    val loader = LocalFileLoader.current
    val fileId = preview.photoFileId
    var loading by remember(preview) { mutableStateOf(preview.photoPath == null && fileId != null) }
    val poster by produceState(preview.photoPath, preview) {
        value = preview.photoPath
        if (value == null && fileId != null && loader != null) {
            value = try {
                loader(fileId)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        loading = false
    }
    if (!loading && !playable && poster == null && preview.mini == null) return
    val aspect = preview.aspect.coerceIn(.75f, 2f)
    val action = if (playable) Modifier.clickable(
        onClickLabel = if (preview.externalVideo) tr("Open video link", "Открыть ссылку на видео")
            else tr("Play video", "Воспроизвести видео")
    ) { open(preview.video) }.semantics {
        contentDescription = tr("Video preview", "Превью видео")
    } else Modifier
    val glass = playable && LocalChatStyle.current.materialGlass
    Box(Modifier.fillMaxWidth().aspectRatio(aspect).clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.surfaceContainerHighest).then(action)) {
        ChatGlassLayer(glass) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                preview.mini?.let { BlurredMini(it, Modifier.fillMaxSize(), ContentScale.Fit) }
                poster?.let { path ->
                    if (aspect != preview.aspect) MediaPreviewBackdrop(path)
                    AsyncImage(path, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
                if (playable) {
                    VideoPlayBadge(LocalChatGlass.current.takeIf { glass })
                    if (preview.duration > 0) {
                        Surface(
                            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                            color = Color.Black.copy(alpha = .64f), contentColor = Color.White, shape = CircleShape
                        ) {
                            Text(formatDuration(preview.duration.toLong()), Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}
