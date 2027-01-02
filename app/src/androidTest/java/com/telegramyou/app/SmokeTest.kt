package com.telegramyou.app

import com.telegramyou.app.media.TelegramFileDataSource
import com.telegramyou.app.telegram.model.FileStream
import com.telegramyou.app.telegram.model.MessageUpdate
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import android.os.Build
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import com.telegramyou.app.widgets.PersonWidget
import android.app.NotificationManager
import android.content.ContentValues
import androidx.core.app.NotificationCompat
import com.telegramyou.app.notifications.PostedNotifications
import android.os.SystemClock
import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.provider.MediaStore
import androidx.test.core.graphics.writeToTestStorage
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.regex.Pattern
import org.junit.runner.RunWith

/**
 * Walks the demo client from a cold start to a conversation, on a real device.
 *
 * This is the test that would have caught "it crashes after the login code",
 * and nothing that existed before it could: the unit tests never construct a
 * screen, and a green compile says only that the code links.
 *
 * It asserts almost nothing about what things look like. What it proves is
 * that each screen appears at all — which is the failure mode this project
 * actually has, because every composable here is written blind. The
 * screenshots it leaves behind are the other half: they are the only way
 * anyone working without a device sees what was built.
 *
 * Driven through UiAutomator rather than Compose's test rule. That rule waits
 * for the composition to go idle, and this app is never idle — the typing
 * indicator and the Expressive loading indicator are infinite animations.
 * UiAutomator reads the accessibility tree, which Compose publishes anyway,
 * and does not wait for anything to stop moving.
 */
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @Test
    @androidx.media3.common.util.UnstableApi
    fun musicStartsWithAndWithoutAPrefix() = measureMusicStartup()
    @Test
    @androidx.media3.common.util.UnstableApi
    fun streamReadsFromSeekPositionAcrossAStaleCacheBoundary() {
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val file = java.io.File.createTempFile("stream", ".bin", dir)
        val demo = com.telegramyou.app.telegram.demo.DemoTelegramClient()
        val files = object : com.telegramyou.app.telegram.messages.TelegramMessages by demo {
            override suspend fun streamFile(fileId: Int, offset: Long) =
                FileStream(file.path, 6L, 6L - offset, false)

            override suspend fun streamedFrom(fileId: Int, offset: Long): FileStream {
                assertEquals(4L, offset)
                file.appendBytes(byteArrayOf(4, 5))
                return FileStream(file.path, 6L, 2L, true)
            }
        }
        val stream = TelegramFileDataSource(files)
        try {
            file.writeBytes(byteArrayOf(0, 1, 2, 3))
            val spec = androidx.media3.datasource.DataSpec.Builder()
                .setUri(TelegramFileDataSource.uriOf(42)).setPosition(2L).build()
            assertEquals(4L, stream.open(spec))
            val bytes = ByteArray(4)
            assertEquals(1, stream.read(bytes, 0, 1))
            assertEquals(1, stream.read(bytes, 1, 1))
            assertEquals(2, stream.read(bytes, 2, 2))
            org.junit.Assert.assertArrayEquals(byteArrayOf(2, 3, 4, 5), bytes)
            assertEquals(-1, stream.read(bytes, 0, 1))
        } finally {
            stream.close()
            demo.shutdown()
            file.delete()
        }
    }



    private lateinit var device: UiDevice

    @Test
    fun typingAvatarMorphsStayInsideTheirClippingLayer() {
        // Exercise the real Android Path transformations, including each
        // return-home morph. Unit-square normalization alone does not keep
        // a rotating triangle or square inside the avatar's layer.
        val count = com.telegramyou.app.ui.components.SHAPE_COUNT
        for (start in 0 until count) {
            val stops = List(4) { (start + it * 3) % count }
            val pairs = stops.indices.map { stops[it] to stops[(it + 1) % stops.size] } +
                stops.map { it to start }
            for ((from, to) in pairs) {
                val morph = androidx.graphics.shapes.Morph(
                    com.telegramyou.app.ui.components.materialPolygon(from),
                    com.telegramyou.app.ui.components.materialPolygon(to)
                )
                for (step in 0..4) for (degrees in 0 until 360 step 15) {
                    val outline = com.telegramyou.app.ui.components.MorphShape(morph, step / 4f, degrees.toFloat())
                        .createOutline(
                            androidx.compose.ui.geometry.Size(96f, 96f),
                            androidx.compose.ui.unit.LayoutDirection.Ltr,
                            androidx.compose.ui.unit.Density(1f)
                        ) as androidx.compose.ui.graphics.Outline.Generic
                    val bounds = outline.path.getBounds()
                    assertTrue(
                        "morph $from to $to at $step/4 and $degrees degrees leaves its layer: $bounds",
                        bounds.left >= -0.01f && bounds.top >= -0.01f &&
                            bounds.right <= 96.01f && bounds.bottom <= 96.01f
                    )
                    assertTrue("the morph must remain visible", bounds.width > 0f && bounds.height > 0f)
                }
            }
        }
    }

    @Before
    fun launchFromCold() {
        // Every test here drives the demo backend — the code 12345, the
        // seeded chats, the chat that speaks on a timer. A live build has
        // none of those, and LiveClientTest is its test instead.
        assumeTrue("the smoke test drives the demo client", BuildConfig.USE_DEMO_CLIENT)
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        // Every shard mixes phone, tablet and foldable tests. Start each
        // test on the real phone display with gestures, so a tablet taskbar
        // cannot leak into phone screenshots. Launcher3 can retain its
        // taskbar after the display returns to phone size; restart its real
        // Home component explicitly, since pressing Home after force-stop
        // can resolve to Android's fallback activity instead.
        device.executeShellCommand("wm size reset")
        device.executeShellCommand("wm density reset")
        device.executeShellCommand(
            "cmd overlay enable-exclusive --user current --category com.android.internal.systemui.navbar.gestural"
        )
        assertTrue(
            "gesture navigation must be enabled for the phone screenshots",
            device.executeShellCommand("cmd overlay list --user current")
                .contains("[x] com.android.internal.systemui.navbar.gestural")
        )
        val home = device.executeShellCommand(
            "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME"
        ).lineSequence().lastOrNull { it.contains('/') }?.trim()
            ?: error("the emulator has no Home activity")
        val launcher = home.substringBefore('/')
        device.executeShellCommand("am force-stop $launcher")
        device.executeShellCommand(
            "am start -W -n $home -a android.intent.action.MAIN -c android.intent.category.HOME"
        )
        // Heads-up notifications off for the run, and this is the fix rather
        // than a convenience. The demo chat speaks every twenty-five seconds
        // and its heads-up lands across the app bar; UiAutomator finds the
        // control underneath it, clicks where it is, and the tap goes to the
        // notification instead — which opened the wrong chat in three
        // different tests on three different days, each time fixed locally by
        // waiting the notification out, and each time it came back somewhere
        // else. Nothing is lost: the reply test opens the shade itself, and
        // what it looks for is in there either way.
        device.executeShellCommand("settings put global heads_up_notifications_enabled 0")
        // Dark, on the owner's word: the screenshots on the front page are
        // taken from these runs, and the app follows the system's theme.
        device.executeShellCommand("cmd uimode night yes")
        // The notification permission before the app starts, not only at
        // sign-in: the service that posts a birthday looks the moment it
        // starts, and a permission given after that waited a quarter hour.
        if (Build.VERSION.SDK_INT >= 33) {
            val app = InstrumentationRegistry.getInstrumentation().targetContext.packageName
            device.executeShellCommand("pm grant $app android.permission.POST_NOTIFICATIONS")
        }
        // The demo's Lina has her birthday every day, and its card over the
        // chat list moved every row down — far enough to put the group under
        // the bottom bar. Put away for today in every test but the one about
        // it, so the list is the list the rest were written against.
        setBirthdayCardHidden(true)
        device.pressHome()
        device.waitForIdle(IDLE_TIMEOUT)
        launchApp()
        assertTrue(
            "a previous test left the phone with a tablet configuration",
            InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.smallestScreenWidthDp < 600
        )
        assertTrue(
            "the launcher's tablet taskbar stayed on the phone",
            device.wait(Until.gone(By.res(launcher, "taskbar_view")), STEP_TIMEOUT)
        )
    }

    /** The chat list's birthday card put away for today, or given back. */
    private fun setBirthdayCardHidden(hidden: Boolean) {
        val prefs = InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences("birthday-card", android.content.Context.MODE_PRIVATE)
        prefs.edit().apply {
            if (hidden) putString("dismissed", "birthdays-${java.time.LocalDate.now()}") else clear()
        }.commit()
    }

    /** Left as it was found, for whatever runs on this emulator next. */
    @After
    fun restoreHeadsUpNotifications() {
        // Skipped in a live build before the device was ever set up, and
        // JUnit runs this regardless.
        if (!::device.isInitialized) return
        device.executeShellCommand("settings put global heads_up_notifications_enabled 1")
        // A test that turned the screen leaves it upright and free again.
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    /**
     * Brings the app up from the launcher, clearing whatever was on the stack.
     *
     * A method rather than only a `@Before` because the reply test leaves the
     * app to type into the shade and has to come back afterwards: whether the
     * message actually arrived is a question only the conversation can answer.
     */
    private fun launchApp() {
        val context = InstrumentationRegistry.getInstrumentation().context
        val packageName = InstrumentationRegistry.getInstrumentation()
            .targetContext.packageName
        val launch = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: error("No launcher activity for $packageName")
        // Cleared, so a previous test's state cannot make this one pass.
        launch.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)

        if (!device.wait(Until.hasObject(By.pkg(packageName).depth(0)), LAUNCH_TIMEOUT)) {
            // What was on screen instead — the launcher, a system dialog, an
            // "isn't responding" — which the bare assertion never said.
            screenshot("failed-launching")
            fail("the app never drew anything")
        }
    }

    @Test
    fun signsInWithTheDemoCodeAndReachesTheChatList() {
        signIn()

        // Anchored on a chat the demo backend seeds, not on the app's name.
        // "TelegramYou" is written across the login screen too, so waiting for
        // it passed while the app was crashing on the way to the chat list —
        // a green test and a screenshot of the code screen labelled "chats".
        waitFor(By.text("Material Design"), "the chat list")
        screenshot("03-chats")

        // Into a conversation, which is where most of this project's code is.
        tap(By.text("Material Design"))
        waitFor(By.text("Welcome to TelegramYou"), "the conversation")
        // And opened at its latest line, which a conversation laid out from
        // the top and scrolled down once loaded did not reliably do. Not by
        // looking for the newest message's words: this chat speaks on a
        // timer, so which message is newest depends on how long the run has
        // taken. The jump-to-latest button is up exactly when the list is
        // not at its end, so its absence is the thing itself.
        device.waitForIdle(IDLE_TIMEOUT)
        assertFalse(
            "the conversation opened away from its latest message",
            device.hasObject(By.desc("Jump to latest"))
        )
        screenshot("04-chat")

        // And out again, to watch a notification arrive. The demo backend has
        // a chat that speaks on a timer precisely so this can be checked with
        // no account and no live server.
        //
        // Leaving the app is not incidental. The chat that speaks is the one
        // just opened, so while it is on screen its messages are suppressed —
        // which is the behaviour, not an obstacle. Only once the activity has
        // stopped is there anything to see.
        device.pressHome()
        device.waitForIdle(IDLE_TIMEOUT)
        waitForNotification()
        screenshot("05-notification")
    }

    /**
     * A group's header: the group's own picture, as Telegram has it, and —
     * switched on under For geeks (beta since 2.0.1) — the avatar cluster,
     * which that header is the only place for.
     *
     * A second test rather than more of the first: that one ends on the home
     * screen with the shade open, and getting from there to another
     * conversation means starting over — which is what a fresh test method
     * does for free.
     *
     * The chat it opens is the seeded group with several people talking in
     * it. A cluster needs more than one member; with one it falls back to a
     * single avatar, correctly and without showing anything.
     */
    @Test
    fun aGroupHeaderShowsItsMembers() {
        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")

        tap(By.text(GROUP_CHAT))
        // Anchored on a message only this group has, so landing in the wrong
        // conversation fails here rather than producing a confident
        // screenshot of the wrong screen. It has to be a recent one: the
        // conversation opens at the bottom, and the group's oldest message —
        // the first thing anchored on here — was scrolled off the top.
        waitFor(GROUP_OPEN, "the group")

        // The demo chat speaks on a timer, and its heads-up notification
        // lands across the top of the screen — over the very header this
        // test exists to photograph. Waiting for it to go is cheap: it names
        // the chat it came from, which is not this one, so its absence is
        // exactly the condition wanted.
        device.wait(Until.gone(By.text(NOTIFYING_CHAT)), HEADS_UP_TIMEOUT)
        screenshot("06-group-header")

        // The members' faces, from For geeks, and the capsule composer with
        // them, for how it sits (2.0.1). Set through the store and put back
        // however the test ends, since the tests share one install.
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp
        val geeks = app.geeks
        try {
            geeks.update { it.copy(groupFaces = true) }
            app.appearance.setComposerCapsule(true)
            SystemClock.sleep(SETTLE_MS)
            device.wait(Until.gone(By.text(NOTIFYING_CHAT)), HEADS_UP_TIMEOUT)
            screenshot("06b-group-faces")
        } finally {
            geeks.update { it.copy(groupFaces = false) }
            app.appearance.setComposerCapsule(false)
        }
    }

    @Test
    fun linkCardsUseTelegramPostersAndOpenVideo() {
        fun card(type: String) = com.telegramyou.app.telegram.tdlib.linkPreview(
            org.json.JSONObject("""{"link_preview":{"url":"https://example.org","type":$type}}""")
        )
        val photo = """{"sizes":[{"width":120,"height":80,"photo":{"id":1}},
            {"width":720,"height":360,"photo":{"id":2}},{"width":1280,"height":640,"photo":{"id":3}}]}"""
        val article = checkNotNull(card("""{"@type":"linkPreviewTypeArticle","photo":$photo}"""))
        assertEquals(2, article.photoFileId)
        assertEquals(2f, article.aspect, .001f)
        val external = checkNotNull(card("""{"@type":"linkPreviewTypeEmbeddedVideoPlayer","thumbnail":$photo}"""))
        assertTrue(external.externalVideo)
        assertNull(external.video)
        val direct = checkNotNull(card("""{"@type":"linkPreviewTypeVideo","video":{"video":{"id":42},
            "duration":8,"thumbnail":{"file":{"id":9}}}}"""))
        assertEquals(42, direct.video?.fileId)
        assertEquals(9, direct.photoFileId)
        assertEquals(8, direct.duration)
        assertNull(card("""{"@type":"linkPreviewTypeArticle"}"""))

        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        scrollChatsTo(By.text(GROUP_CHAT))
        tap(By.text(GROUP_CHAT))
        waitFor(GROUP_OPEN, "the group")
        tap(By.desc("Search in chat"))
        val field = By.clazz("android.widget.EditText").focused(true)
        waitFor(field, "the search field")
        device.findObject(field).text = "motion spec"
        waitFor(By.text("1 of 1"), "the link")
        tap(By.desc("Close search"))
        waitFor(By.desc("Video preview"), "the video poster")
        device.waitForIdle(IDLE_TIMEOUT)
        screenshot("28c-video-link")
        tap(By.desc("Video preview"))
        waitFor(By.desc("Pause"), "the linked video playing")
        device.pressBack()
        waitFor(GROUP_OPEN, "return to the group")
    }

    @Test
    fun senderFilterNarrowsGroupSearchAndCanBeCleared() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        scrollChatsTo(By.text(GROUP_CHAT))
        tap(By.text(GROUP_CHAT))
        waitFor(GROUP_OPEN, "the group")
        tap(By.desc("Search in chat"))
        val field = By.clazz("android.widget.EditText").focused(true)
        waitFor(field, "the search field")
        device.findObject(field).text = OLD_HIT_QUERY
        waitFor(By.text("1 of 1"), "the old hit")
        tap(By.desc("Search by sender"))
        waitFor(By.text("Search by sender"), "sender picker")
        tap(By.text("Lina Park"))
        waitFor(By.text("Nothing found"), "the hit belongs to Maya")
        screenshot("28b-sender-filter")
        tap(By.desc("Clear sender"))
        waitFor(By.text("1 of 1"), "the same query without a sender")
    }

    /**
     * A search hit far older than anything opening the chat loads: shown in
     * the conversation at once with "1 of 1" (2.9.1), and as a list; tapped,
     * the history around it replaces the latest messages and the hit is on
     * screen; the jump button then brings the latest back. The demo group
     * carries months of history before its visible conversation for this,
     * and its very first line is the one searched for.
     */
    @Test
    fun anOldSearchHitOpensWhereItIs() {
        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")
        tap(By.text(GROUP_CHAT))
        waitFor(GROUP_OPEN, "the group")
        tap(By.desc("Search in chat"))
        val field = By.clazz("android.widget.EditText").focused(true)
        waitFor(field, "the search field")
        device.findObject(field).text = OLD_HIT_QUERY
        // Gone to in the conversation at once, with which of how many it is
        // (2.9.1), as Telegram shows a search.
        waitFor(By.text("1 of 1"), "the hit counted")
        waitFor(By.textContains("first sketches"), "the old message in the conversation")
        screenshot("28a-search-in-chat")
        // And as a list, on asking; a hit there opens where it is as before.
        tap(By.text("Show as list"))
        // The result row; the words are bold inside it, so by containment.
        waitFor(By.textContains("first sketches"), "the old search hit")
        tap(By.textContains("first sketches"))
        waitFor(By.text("1 of 1"), "the selected result in context")
        tap(By.text("Show as list"))
        waitFor(By.textContains("first sketches"), "reopened results")
        device.pressBack()
        waitFor(By.text("1 of 1"), "Back keeps the query")
        tap(By.desc("Back"))
        waitFor(By.desc("Search in chat"), "Back closes search but stays in chat")
        waitFor(By.textContains("first sketches"), "the old message in the conversation")
        assertFalse(
            "the latest messages should have given way to the history around the hit",
            device.hasObject(By.textContains("Reviewing tonight"))
        )
        // The jump to the hit and its highlight run on a little after the
        // message is there, with the date chips over the list meanwhile.
        SystemClock.sleep(1_500)
        screenshot("28-old-search-hit")
        tap(By.desc("Jump to latest"))
        waitFor(By.textContains("Reviewing tonight"), "the latest messages again")
    }

    /**
     * A GIF and a round video message, the two kinds of video people send
     * most, which the chat used to show as a word each. The GIF is on screen
     * and playing by itself; the circle plays on a tap and pauses on another.
     * What is checked is that each is there and answers — how either looks
     * is for a person to judge.
     */
    @Test
    fun gifsAndVideoMessagesPlayInPlace() {
        signIn()
        waitFor(By.text("Lina Park"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Lina Park"))
        waitFor(By.desc("GIF"), "the GIF")
        val note = By.descStartsWith("Video message, ")
        waitFor(note, "the round video message")
        tap(note)
        // Looked for often rather than waited for: the demo's clip is four
        // seconds long, and on the emulator a wait that polls once a second
        // over a slow tree missed it playing — the audio in the log shows
        // it did play, from the tap to its end.
        val playingNote = By.desc("Video message, playing")
        val deadline = SystemClock.uptimeMillis() + STEP_TIMEOUT
        // And through a fresh accessibility cache each look: UiAutomator's
        // held the circle's old description while it played — the audio in
        // the log runs from the tap to the clip's end — the same staleness
        // the folder pager showed.
        while (SystemClock.uptimeMillis() < deadline) {
            if (Build.VERSION.SDK_INT >= 34) {
                InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
            }
            if (device.hasObject(playingNote)) break
            SystemClock.sleep(100)
        }
        waitFor(playingNote, "the video message playing")
        screenshot("31-video-note")
        // Paused by a second tap, or over by itself if the four seconds ran
        // out first — either way it comes back to rest on its length.
        try {
            device.findObject(playingNote)?.click()
        } catch (_: StaleObjectException) {
        }
        waitFor(By.desc("Video message, 0:08"), "the video message paused")
    }

    /**
     * The rail, which only exists where the window is big enough for one.
     *
     * Not by turning the phone, which was the first version of this and
     * failed for a reason worth keeping: Material leaves the bar along the
     * bottom whenever the window is short, and a phone in landscape is
     * short. That is its rule, not a bug, so a rail cannot appear there.
     *
     * So the window itself is resized to a tablet's — wide *and* tall — for
     * the length of this test, and put back afterwards. What is asserted is
     * where the destinations end up: down the left-hand side rather than
     * across the bottom, which is the one thing a bar masquerading as a rail
     * would fail.
     */
    @Test
    fun aTabletSizedWindowGetsARail() {
        // Signed in first, at the size the login screen was laid out for.
        // Resizing recreates the activity, and doing it before logging in
        // left this test tapping for a Continue button that had gone: the
        // demo client keeps its authentication in Application, so the app
        // comes back up at tablet size on the chat list rather than the
        // login screen.
        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")

        try {
            // A tablet, in the only terms the emulator takes: 2000x1400 at
            // 240dpi is 1333x933dp, which is expanded in width and medium in
            // height — the case Material answers with a rail.
            device.executeShellCommand("wm size 2000x1400")
            device.executeShellCommand("wm density 240")
            device.waitForIdle(IDLE_TIMEOUT)

            waitFor(By.text("Chats"), "the navigation")
            val chats = device.findObject(By.text("Chats"))
                ?: run {
                    screenshot("failed-finding-the-rail")
                    fail("the navigation had no Chats destination")
                    return
                }
            // The window takes a moment to be drawn again at the new size;
            // before that the capture is the old layout in a corner.
            SystemClock.sleep(2_000)
            screenshot("13-rail")
            assertTrue(
                "the destinations should be down the side, not across the bottom",
                chats.visibleBounds.centerX() < device.displayWidth / 4
            )
        } finally {
            // Whatever happened, the next test gets the phone it expects —
            // and gets it settled. Resetting the size tears every window
            // down and builds it again, and the test that ran next found
            // nothing on screen and failed in its own @Before: waiting for
            // idle is not enough, so this waits for the launcher to come
            // back the way launchApp waits for the app.
            device.executeShellCommand("wm density reset")
            device.executeShellCommand("wm size reset")
            device.pressHome()
            device.wait(
                Until.hasObject(By.pkg(device.launcherPackageName).depth(0)),
                LAUNCH_TIMEOUT
            )
            device.waitForIdle(IDLE_TIMEOUT)
        }
    }

    /**
     * A video goes into picture-in-picture from the player's button: the
     * window manager is asked whether the app's task is pinned, since the
     * small window is the system's and not something the app can be looked
     * into for. The app is opened again at the end, full size.
     */
    @Test
    fun aVideoGoesPictureInPicture() {
        signIn()
        waitFor(By.text(NOTIFYING_CHAT), "the chat list")
        awaitNoHeadsUp()
        tap(By.text(NOTIFYING_CHAT))
        waitFor(By.textContains("ButtonGroup"), "the conversation")
        tap(By.desc("Photos in this chat"))
        val poster = By.descContains(VIDEO_CAPTION)
        waitFor(poster, "the video in the media grid")
        tap(poster)
        waitFor(By.desc("Pause"), "the player, playing")
        tap(By.desc("Picture in picture"))
        val deadline = SystemClock.uptimeMillis() + STEP_TIMEOUT
        var pinned = false
        while (!pinned && SystemClock.uptimeMillis() < deadline) {
            pinned = device.executeShellCommand("dumpsys activity activities").contains("mode=pinned")
            if (!pinned) SystemClock.sleep(500)
        }
        screenshot("69-picture-in-picture")
        assertTrue("the video never went into picture-in-picture", pinned)
        launchApp()
    }

    /**
     * A video message, opened and played.
     *
     * The demo build ships a four-second clip precisely so this can be
     * checked with no account: the bubble draws its poster, tapping it opens
     * the player, and the player's own scrubber proves the thing is running
     * rather than merely on screen — a still first frame would satisfy every
     * weaker assertion.
     */
    @Test
    fun aVideoMessagePlays() {
        signIn()
        waitFor(By.text(NOTIFYING_CHAT), "the chat list")
        awaitNoHeadsUp()
        tap(By.text(NOTIFYING_CHAT))
        waitFor(By.textContains("ButtonGroup"), "the conversation")

        // Through the media grid rather than up the conversation, and that is
        // not a shortcut around a flaky scroll: the demo chat speaks every
        // twenty-five seconds and the list jumps to each new message, so
        // anything reached by scrolling back is snatched away mid-tap. The
        // grid holds still, and reaching a video from it is a path a person
        // takes too.
        tap(By.desc("Photos in this chat"))
        val poster = By.descContains(VIDEO_CAPTION)
        waitFor(poster, "the video in the media grid")
        tap(poster)

        // Pause, not Play: the button shows what it will do next, so a pause
        // icon is the player saying it is running.
        waitFor(By.desc("Pause"), "the player, playing")

        // And the clock proves it, since a pause icon over a black rectangle
        // would satisfy everything above. Polled, because the label is in
        // seconds and legitimately reads 0:00 for the whole first one.
        val clock = By.textContains(" / ")
        assertTrue(
            "the player never showed a time",
            device.wait(Until.hasObject(clock), STEP_TIMEOUT)
        )
        var label: String? = null
        val deadline = System.currentTimeMillis() + PLAYBACK_TIMEOUT
        while (System.currentTimeMillis() < deadline) {
            label = device.findObject(clock)?.text
            if (label != null && !label.startsWith("0:00")) break
            SystemClock.sleep(300)
        }
        screenshot("14-video")
        assertTrue(
            "the clip did not advance: $label",
            label != null && !label.startsWith("0:00")
        )

        // The clock is moving, so inactivity should hide the controls on its own.
        assertTrue("idle video controls stayed visible", device.wait(Until.gone(clock), 8_000))
        device.click(device.displayWidth / 2, device.displayHeight / 3)
        waitFor(By.desc("Pause"), "the controls restored by a tap")
        tap(By.desc("Pause"))
        waitFor(By.desc("Play"), "the paused video")
        SystemClock.sleep(4_500)
        assertTrue("paused video controls disappeared", device.hasObject(By.desc("Play")))
        tap(By.desc("Play"))
        waitFor(By.desc("Pause"), "the resumed video")

        // The speed steps on a tap, and says so.
        tap(By.desc("Playback speed 1×"))
        waitFor(By.desc("Playback speed 1.5×"), "the video at one and a half")
        tap(By.desc("Playback speed 1.5×"))
        tap(By.desc("Playback speed 2×"))
        tap(By.desc("Playback speed 0.5×"))
        waitFor(By.desc("Playback speed 1×"), "the speed back to normal")

        // One tap on the picture and every control goes, so the video has
        // the screen (2.0); another, and they are back.
        device.click(device.displayWidth / 2, device.displayHeight / 3)
        assertTrue(
            "the controls stayed up after a tap on the picture",
            device.wait(Until.gone(By.desc("Pause")), STEP_TIMEOUT)
        )
        screenshot("14b-video-immersive")
        device.click(device.displayWidth / 2, device.displayHeight / 2)
        waitFor(By.desc("Pause"), "the controls back after a second tap")

        // And the other video, whose file has not arrived: since 1.9 it
        // plays as it downloads rather than after — the demo writes it into
        // the cache a slice at a time, as TDLib does — so the player runs,
        // and its clock moves, before the file is whole.
        // Closed by a drag down, as a photo is (2.8.1), not by back.
        device.swipe(
            device.displayWidth / 2, (device.displayHeight * 0.3).toInt(),
            device.displayWidth / 2, (device.displayHeight * 0.75).toInt(), 20
        )
        assertTrue(
            "a drag down did not close the video",
            device.wait(Until.gone(By.desc("Playback speed 1×")), STEP_TIMEOUT)
        )
        waitFor(By.descContains("Composer, one take"), "the second video")
        tap(By.descContains("Composer, one take"))
        waitFor(By.desc("Pause"), "the streamed video, playing")
        var streamed: String? = null
        val streamDeadline = System.currentTimeMillis() + PLAYBACK_TIMEOUT
        while (System.currentTimeMillis() < streamDeadline) {
            streamed = device.findObject(clock)?.text
            if (streamed != null && !streamed.startsWith("0:00")) break
            SystemClock.sleep(300)
        }
        screenshot("15-streaming")
        assertTrue(
            "the streamed video did not advance: $streamed",
            streamed != null && !streamed.startsWith("0:00")
        )
    }

    /**
     * A group made from the pencil, and a chat joined through a link.
     *
     * Both end in a conversation that did not exist when the test started,
     * which is the only assertion that proves either worked: a form that
     * accepted a name and went nowhere would pass anything weaker.
     */
    @Test
    fun aGroupIsMadeAndALinkIsJoined() {
        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")

        // The pencil opens a FAB menu; the group is one of its items.
        tap(By.desc("Compose"))
        waitFor(By.text("New group"), "the FAB menu")
        screenshot("24-fab-menu")
        tap(By.text("Settings"))
        assertTrue("the FAB menu stayed after an outside tap", device.wait(Until.gone(By.text("New group")), STEP_TIMEOUT))
        waitFor(By.text(GROUP_CHAT), "the chat list after dismissing the FAB menu")
        tap(By.desc("Compose"))
        waitFor(By.text("New group"), "the reopened FAB menu")
        tap(By.text("New group"))
        waitFor(By.text("Group name"), "the new group form")
        type(NEW_GROUP_NAME)
        tap(By.text("Lina Park"))
        screenshot("16-new-group")
        // The accessibility tree as UiAutomator sees it, kept with the
        // screenshots. The create button is plainly on screen and yet was
        // found neither by its text nor by a description — and whatever hides
        // it from UiAutomator hides it from TalkBack too, which is worth
        // knowing rather than routing around.
        TestStorage().openOutputFile("hierarchy-new-group.xml").use { out ->
            device.dumpWindowHierarchy(out)
        }
        // The button has to be something TalkBack can name. The alpha's
        // extended button published an empty node, which this would catch.
        assertTrue(
            "the create button has no accessible name",
            device.wait(Until.hasObject(By.desc("Create")), DIALOG_TIMEOUT)
        )
        // Done on the keyboard creates a group, which is the path this takes.
        device.pressEnter()
        waitFor(By.text("You created the group"), "the new group's first line")

        device.pressBack()
        waitFor(By.text(NEW_GROUP_NAME), "the new group in the chat list")

        tap(By.desc("Compose"))
        tap(By.text("Join with a link"))
        type("t.me/joinchat/ExpressiveDesignClub")
        waitFor(By.text("Expressive Design Club"), "the link's preview")
        screenshot("17-join-link")
        tap(By.text("Join group"))
        waitFor(By.text("You joined the group"), "the joined group")
    }

    /**
     * The info screen behind the conversation's header.
     *
     * Reached the way a person reaches it — by tapping the name at the top of
     * a chat — because a route nothing navigates to is a screen nobody can
     * open. What it proves is that the members the header already knows
     * about arrive here as rows, and that the way out of the group is on it.
     */
    @Test
    fun theChatHeaderOpensInfo() {
        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")
        awaitNoHeadsUp()
        tap(By.text(GROUP_CHAT))
        waitFor(GROUP_OPEN, "the group")

        // The header, which is the title inside the app bar rather than the
        // row in the list behind it — and only once nothing is over it. A
        // heads-up notification lands across the app bar, and a tap that
        // reaches it opens the chat that sent it: this test failed by
        // arriving in "Material Design" and photographing it.
        awaitNoHeadsUp()
        tap(By.text(GROUP_CHAT))
        waitFor(By.text("Info"), "the info screen")
        screenshot("12-chat-info")

        // The chat's notifications: off for an hour, and the row says until
        // when. Scrolled to, because in a group they sit under the header.
        val muteFor = By.text("Mute for…")
        repeat(3) {
            if (device.wait(Until.hasObject(muteFor), SHORT_WAIT)) return@repeat
            try {
                device.findObject(By.scrollable(true))?.scroll(Direction.DOWN, 0.6f)
            } catch (_: StaleObjectException) {
            }
        }
        tap(muteFor)
        tap(By.text("1 hour"))
        waitFor(By.textStartsWith("Off until"), "the chat muted for an hour")
        screenshot("27-chat-notifications")

        // The way out, under Delete all my messages, and the members after
        // it — both below the first screen since the invite link grew its
        // Share and Revoke. Looked for going down, after the notifications
        // above them.
        scrollDownTo(By.textContains("Leave"))
        scrollDownTo(By.text("Members"))
    }

    /**
     * A story posted from "My story": a recent photo from the strip,
     * contacts only, Post — and the screen goes back to the list.
     */
    @Test
    fun aStoryIsPostedFromMyStory() {
        signIn()
        waitFor(By.text("My story"), "the stories rail")
        awaitNoHeadsUp()
        tap(By.text("My story"))
        // The question first: since the attach panel's strip went (2.2)
        // this screen is the one that asks for photos, and its dialog stands
        // over the screen before the screen can be found under it.
        allowPhotos()
        waitFor(By.text("New story"), "the new story screen")
        waitFor(By.desc("Recent photo"), "a recent photo to post")
        // The widest of the carousel's photos, not the first found: that was
        // the sliver at the right edge, and its centre is off the screen.
        device.findObjects(By.desc("Recent photo"))
            .maxByOrNull { it.visibleBounds.width() }!!
            .click()
        waitFor(By.desc("Story picture"), "the picture chosen")
        // No caption typed: the keyboard would stand over the buttons
        // below it, and a caption is optional.
        tap(By.text("My contacts"))
        screenshot("68-new-story")
        tap(By.text("Post story"))
        waitFor(By.text("Material Design"), "the chat list after posting")
        // Up in the rail beside the add entry, and it opens like anybody's.
        waitFor(By.text("Add story"), "the add entry renamed")
        tap(By.text("My story"))
        waitFor(By.desc("Story"), "the story just posted")
        screenshot("75-my-story")
        device.pressBack()
    }

    /**
     * A story opens and stays open.
     *
     * The viewer used to close itself the instant it opened: its state began
     * as "no story", and the route popped on that before the story had been
     * looked up. The demo never showed it, because nothing here opened a
     * story at all. Waiting for the caption proves the viewer is up; taking
     * the screenshot a beat later proves it stayed.
     */
    @Test
    fun aStoryOpensAndStaysOpen() {
        signIn()
        waitFor(By.text(STORY_AUTHOR), "the stories rail")
        awaitNoHeadsUp()
        tap(By.text(STORY_AUTHOR))
        waitFor(By.text(STORY_CAPTION), "the story viewer")
        Thread.sleep(1_500)
        assertTrue(
            "the story closed by itself",
            device.hasObject(By.text(STORY_CAPTION))
        )
        screenshot("21-story")
    }

    /**
     * Stories watched unseen (2.8): the eye at the top of a story turns it on
     * for a quarter of an hour, which the line under the name says, and a
     * tap on it again turns it off.
     */
    @Test
    fun aStoryIsWatchedUnseen() {
        signIn()
        waitFor(By.text(STORY_AUTHOR), "the stories rail")
        awaitNoHeadsUp()
        tap(By.text(STORY_AUTHOR))
        waitFor(By.text(STORY_CAPTION), "the story viewer")
        tap(By.desc("Watch unseen for 15 minutes"))
        waitFor(By.textStartsWith("Unseen ·"), "the line saying it is unseen")
        screenshot("131-story-unseen")
        val disableUnseen = By.desc("Be seen again")
        val author = By.text(STORY_AUTHOR)
        var toggledOff = false
        repeat(3) {
            if (toggledOff) return@repeat
            if (device.hasObject(author) && !device.hasObject(disableUnseen)) tap(author)
            val eye = device.wait(Until.findObject(disableUnseen), SHORT_WAIT)
            if (eye != null) {
                try {
                    eye.click()
                    toggledOff = true
                } catch (_: StaleObjectException) {
                    // The last frame can time out while the screenshot is written.
                }
            }
        }
        assertTrue("the story's unseen mode could not be turned off", toggledOff)
        // The story can run out and close while the test is in it; what is
        // checked is the setting, which the eye shows on opening it again.
        if (!device.wait(Until.hasObject(By.desc("Watch unseen for 15 minutes")), STEP_TIMEOUT)) {
            waitFor(By.text(STORY_AUTHOR), "the stories rail again")
            tap(By.text(STORY_AUTHOR))
            waitFor(By.desc("Watch unseen for 15 minutes"), "the eye open again")
        }
    }

    /**
     * The chat list's overflow menu reaches Saved Messages and the proxies,
     * and a proxy added there is listed.
     *
     * Saved Messages is proved by the composer: the menu item and the chat
     * row share a name, and only the conversation has a message field.
     */
    /**
     * The theme switched from the chat list's menu and back: the new one
     * spreads out of a circle over a picture of the old (ThemeReveal), and
     * the menu then offers the other way round.
     */
    @Test
    fun theThemeSwitchesFromTheMenuAndBack() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()

        tap(By.desc("More"))
        val toDark = device.wait(Until.hasObject(By.text("Dark theme")), SHORT_WAIT) == true
        val first = if (toDark) "Dark theme" else "Light theme"
        val second = if (toDark) "Light theme" else "Dark theme"
        tap(By.text(first))
        // Mid-reveal, if the emulator is quick enough to catch it.
        screenshot("23a-theme-reveal")
        waitFor(By.text("Material Design"), "the chat list in the other theme")
        tap(By.desc("More"))
        waitFor(By.text(second), "the menu offering the theme back")
        screenshot("23b-theme-switched")
        tap(By.text(second))
        waitFor(By.text("Material Design"), "the chat list back in its theme")
        tap(By.desc("More"))
        waitFor(By.text(first), "the menu as it was")
        device.pressBack()
    }

    /**
     * Ghost mode (2.8), from its own row in Settings: with Don't mark as read on, a chat with unread
     * messages opened and left keeps its count. Off again at the end, so
     * the next test reads chats as it always has.
     */
    @Test
    fun ghostModeLeavesAChatUnread() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        val dontRead = By.text("Don't mark as read")
        tap(By.text("Settings"))
        waitFor(By.text("Appearance"), "the settings")
        scrollSettingsTo(By.text("Ghost mode"))
        tap(By.text("Ghost mode"))
        tap(dontRead)
        try {
            backTo(By.text("Appearance"), "the settings")
            tap(By.text("Chats"))
            waitFor(By.text(GROUP_CHAT), "the chat list")
            tap(By.text(GROUP_CHAT))
            waitFor(GROUP_OPEN, "the group")
            device.waitForIdle(IDLE_TIMEOUT)
            backTo(By.text("Material Design"), "the chat list")
            scrollChatsTo(By.text(GROUP_CHAT))
            assertTrue("the group was marked read in ghost mode", device.hasObject(By.text("18")))
        } finally {
            tap(By.text("Settings"))
            scrollSettingsTo(By.text("Ghost mode"))
            tap(By.text("Ghost mode"))
            tap(dontRead)
        }
    }

    /**
     * The foldable, filmed (2.8): a phone's chat list; the phone unfolded —
     * the window grown to a Pixel Fold's inner screen at the same density,
     * which is how the app meets a real unfold; a chat opened and the list
     * folded to its pictures; a message typed on the keyboard, two photos
     * from the system's picker, a sticker; another chat from the pictures;
     * the phone turned on its side, the whole list beside the chat; folded
     * back. Recorded with screenrecord into evidence/video, for the owner to
     * watch rather than for an assertion — every step still waits for what
     * it needs, so a broken step fails here as anywhere.
     */
    @Test
    fun aFoldableIsUnfoldedAndUsed() {
        val photos = seedGallery()
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("All"))
        waitFor(By.text("Lina Park"), "the All folder before unfolding")
        val recording = recordScreen()
        try {
            SystemClock.sleep(VIDEO_BEAT)
            device.executeShellCommand("wm size 1840x2208")
            waitFor(By.text("Lina Park"), "the list on the unfolded screen")
            SystemClock.sleep(VIDEO_BEAT)
            tap(By.text("Lina Park"))
            waitFor(By.text("Message"), "Lina's chat beside the folded list")
            SystemClock.sleep(VIDEO_BEAT)

            // The keyboard up, as a person writing would have it; the words
            // set into the field rather than typed key by key, which the
            // emulator's keyboard ate letters of — once it sent "…it fit",
            // once it left "…it fi" as a draft that failed the next test.
            val field = By.clazz("android.widget.EditText")
            tap(field)
            SystemClock.sleep(VIDEO_BEAT / 2)
            device.findObject(field).text = "Unfolded and it fits"
            waitFor(field.text("Unfolded and it fits"), "the whole message in the field")
            SystemClock.sleep(VIDEO_BEAT / 2)
            tap(By.desc("Send"))
            waitFor(By.text("Unfolded and it fits"), "the message sent")
            device.pressBack()
            SystemClock.sleep(VIDEO_BEAT / 2)

            // Two photos from Android's own picker; shared in if the picker
            // will not be driven, so the film still has them.
            tap(By.desc("Attach"))
            allowPhotos()
            // The sheet's actions say their names as descriptions: each is
            // one button, its label merged into it.
            tap(By.desc("Gallery"))
            val picked = runCatching {
                val thumbnail = By.res(java.util.regex.Pattern.compile(".*:id/icon_thumbnail"))
                device.wait(Until.hasObject(thumbnail), STEP_TIMEOUT)
                device.findObjects(thumbnail).take(2).forEach { it.click(); SystemClock.sleep(400) }
                val add = By.text(java.util.regex.Pattern.compile("Add.*"))
                device.wait(Until.hasObject(add), STEP_TIMEOUT)
                device.findObject(add).click()
            }.isSuccess
            if (!picked) {
                device.pressBack()
                sharePhotos(photos.take(2), LINA_CHAT_ID)
            }
            waitFor(By.descStartsWith("Attachments,"), "the photos in the composer")
            SystemClock.sleep(VIDEO_BEAT)
            tap(By.desc("Send"))
            assertTrue(
                "the photos stayed in the composer",
                device.wait(Until.gone(By.descStartsWith("Attachments,")), STEP_TIMEOUT)
            )
            SystemClock.sleep(VIDEO_BEAT)

            // A sticker from the panel.
            tap(By.desc("Emoji, GIFs and stickers"))
            tap(By.text("Stickers"))
            val sticker = By.descEndsWith(" sticker")
            waitFor(sticker, "a sticker in the panel")
            SystemClock.sleep(VIDEO_BEAT / 2)
            device.findObjects(sticker).first().click()
            SystemClock.sleep(VIDEO_BEAT)
            device.pressBack()

            // Another chat, from the folded list's pictures.
            tap(By.desc("Material Design"))
            waitFor(By.text("Message"), "Material Design beside the pictures")
            SystemClock.sleep(VIDEO_BEAT)

            // On its side: the whole list beside the chat.
            device.executeShellCommand("wm size 2208x1840")
            waitFor(By.text("Lina Park"), "the whole list on the unfolded phone on its side")
            waitFor(By.selected(true).hasDescendant(By.text("All")), "the All folder still selected after turning")
            SystemClock.sleep(VIDEO_BEAT * 2)

            // Folded again: the chat comes along as a phone's screen.
            device.executeShellCommand("wm size reset")
            waitFor(By.text("Message"), "the chat on the folded phone")
            SystemClock.sleep(VIDEO_BEAT)
        } finally {
            // Nothing left in a composer as a draft for the next test.
            runCatching { device.findObject(By.clazz("android.widget.EditText"))?.text = "" }
            device.executeShellCommand("wm size reset")
            stopRecording(recording, "132-foldable")
        }
    }

    /**
     * A whole chat reported (2.8), from its info: Report, a reason picked
     * from Telegram's list, and the thanks.
     */
    @Test
    fun aChatIsReportedFromItsInfo() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text(GROUP_CHAT))
        waitFor(GROUP_OPEN, "the group")
        awaitNoHeadsUp()
        tap(By.text(GROUP_CHAT))
        waitFor(By.text("Info"), "the info screen")
        scrollDownTo(By.text("Report"))
        tap(By.text("Report"))
        waitFor(By.text("Spam"), "Telegram's reasons")
        tap(By.text("Spam"))
        waitFor(By.text("Reported. Thank you"), "the chat reported")
    }

    /**
     * Two panes (2.8): the emulator's screen made a tablet's — 2560×1600 at
     * 320dpi, 1280×800dp — the list gains an empty pane beside it, a chat
     * opens there with the list still showing, and Back empties the pane
     * rather than leaving; then an unfolded phone's held upright, a Pixel
     * Fold's inner screen, where the list folds to pictures beside a chat. The screen goes back whatever happens.
     */
    @Test
    fun aWideWindowOpensTheChatBesideTheList() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        try {
            device.executeShellCommand("wm size 2560x1600")
            device.executeShellCommand("wm density 320")
            waitFor(By.desc("No chat open"), "the empty pane beside the list")
            // Another test on this emulator can leave a folder tab chosen
            // that she is not in, and groups it made can stand above her.
            if (device.hasObject(By.text("All"))) tap(By.text("All"))
            scrollChatsTo(By.text("Lina Park"))
            tap(By.text("Lina Park"))
            waitFor(By.text("Message"), "the chat in the pane")
            assertTrue("the list went when the chat opened", device.hasObject(By.text("Material Design")))
            screenshot("129-two-panes")
            device.pressBack()
            waitFor(By.desc("No chat open"), "the pane emptied by Back")
            // An unfolded phone held upright — a Pixel Fold's inner screen,
            // 700dp: the whole list until a chat opens, then the list folded
            // to its pictures beside it, as Telegram's desktop app folds it.
            device.executeShellCommand("wm size 1840x2208")
            device.executeShellCommand("wm density 420")
            waitFor(By.text("Lina Park"), "the whole list on a foldable's width")
            tap(By.text("Lina Park"))
            waitFor(By.text("Message"), "the chat beside the folded list")
            waitFor(By.desc("Material Design"), "the list folded to its pictures")
            // The rail kept beside the pictures, so Settings is still a tap away.
            waitFor(By.desc("Settings"), "the rail beside the folded list")
            assertTrue(
                "the list kept its names beside the chat on a foldable",
                !device.hasObject(By.text("Material Design"))
            )
            screenshot("130-two-panes-foldable")
        } finally {
            device.executeShellCommand("wm size reset")
            device.executeShellCommand("wm density reset")
        }
        // Folded back to a phone with Lina's chat in the pane: it comes
        // along as a screen of its own, and Back is the list.
        waitFor(By.text("Message"), "the pane's chat, full screen at the phone's own size")
        backTo(By.text("Material Design"), "the chat list at the phone's own size")
    }

    /**
     * Saved Messages by chat (2.7): from its header, a list of where things
     * were saved from — My notes, Lina, Design Circle — and one of them
     * opened as a conversation with only what came from there.
     */
    @Test
    fun savedMessagesOpenByChat() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.desc("More"))
        tap(By.text("Saved Messages"))
        waitFor(By.text("Message"), "the Saved Messages conversation")
        tap(By.desc("Saved Messages by chat"))
        waitFor(By.text("My notes"), "Saved Messages by chat")
        waitFor(By.text("Design Circle"), "a chat saved from")
        screenshot("126-saved-by-chat")
        tap(By.text("Lina Park"))
        waitFor(By.text("Grab us a table by the window"), "what was saved from Lina")
        assertTrue(
            "My notes showed among what was saved from Lina",
            !device.hasObject(By.text("Color tokens & springs"))
        )
        device.pressBack()
        waitFor(By.text("My notes"), "the list again")
        device.pressBack()
        waitFor(By.desc("Saved Messages by chat"), "Saved Messages again")
    }

    /**
     * A checklist (2.9.1): written from the attach panel as a title and a
     * task a line, sent, and a task ticked off in the bubble.
     */
    @Test
    fun aChecklistIsSentAndTicked() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        // Groups other tests made on this device can push her down the list.
        scrollChatsTo(By.text("Lina Park"))
        tap(By.text("Lina Park"))
        waitFor(By.desc("Attach"), "the composer")
        tap(By.desc("Attach"))
        allowPhotos()
        tap(By.desc("Checklist"))
        waitFor(By.text("New checklist"), "the checklist form")
        val fields = device.findObjects(By.clazz("android.widget.EditText"))
        assertTrue("the form has ${fields.size} fields", fields.size >= 2)
        fields[0].text = "Trip"
        fields[1].text = "Tickets\nHotel"
        device.waitForIdle(IDLE_TIMEOUT)
        tap(By.text("Send"))
        waitFor(By.text("Tickets"), "the checklist in the chat")
        waitFor(By.text("0 of 2 done"), "nothing done yet")
        tap(By.text("Tickets"))
        waitFor(By.text("1 of 2 done"), "a task ticked off")
        screenshot("148-checklist")
    }

    /**
     * Unseen reactions (2.9.1): a heart over Lina's conversation goes to our
     * message she reacted to, and is gone once it has; and an @ in the group
     * goes to where this account is named.
     */
    @Test
    fun unseenReactionsAndMentionsAreGoneTo() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        checkNotNull((InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp).demoClient).simulateUnreadReaction()
        scrollChatsTo(By.text("Lina Park"))
        tap(By.text("Lina Park"))
        waitFor(By.desc("Unread reactions"), "the heart for an unseen reaction")
        screenshot("147-unread-reactions")
        tap(By.desc("Unread reactions"))
        waitFor(By.text("Yes — and the split send button feels great."), "the message reacted to")
        assertTrue(
            "the heart stayed after its reaction was seen",
            device.wait(Until.gone(By.desc("Unread reactions")), STEP_TIMEOUT)
        )
        backTo(By.text("Material Design"), "the chat list")
        scrollChatsTo(By.text(GROUP_CHAT))
        tap(By.text(GROUP_CHAT))
        waitFor(GROUP_OPEN, "the group")
        waitFor(By.desc("Unread mentions"), "the @ for an unseen mention")
        tap(By.desc("Unread mentions"))
        waitFor(By.textContains("the motion spec"), "the message naming this account")
        assertTrue(
            "the @ stayed after its mention was seen",
            device.wait(Until.gone(By.desc("Unread mentions")), STEP_TIMEOUT)
        )
    }

    /**
     * A channel one only reads (2.9.1): a post's menu has no Reply, no
     * Quote and no Pin — answering and pinning are for those who write
     * there, and the channel has no composer to answer in.
     */
    @Test
    fun aChannelPostIsNotAnswered() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        scrollChatsTo(By.text("TelegramYou News"))
        tap(By.text("TelegramYou News"))
        val post = By.text("Which screen should be redesigned next?")
        waitFor(post, "a post in the channel")
        device.findObject(post).longClick()
        waitFor(By.text("Copy"), "the post's menu")
        screenshot("146-channel-post-menu")
        assertFalse("a post one only reads offered Reply", device.hasObject(By.text("Reply")))
        assertFalse("a post one only reads offered Pin", device.hasObject(By.text("Pin")))
        device.pressBack()
        // Its foot has Discuss beside Mute (2.9.1), which opens the
        // channel's discussion group.
        waitFor(By.text("Discuss"), "Discuss in the channel's foot")
        tap(By.text("Discuss"))
        waitFor(By.text("TelegramYou News Chat"), "the channel's discussion group")
    }

    /**
     * Saved Messages as notes (2.9): a grid of cards, as Google Keep lays
     * notes out; a note opens out of its card to the whole screen and is
     * swiped back into it. The opened note offers edit, reminder, and delete.
     * The header's button still switches between the grid and conversation.
     */
    @Test
    fun savedMessagesAreNotes() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.desc("More"))
        tap(By.text("Saved Messages"))
        waitFor(By.desc("Show as chat"), "Saved Messages as notes")
        waitFor(By.text("Color tokens & springs"), "a note")
        screenshot("144-saved-notes")
        tap(By.text("Color tokens & springs"))
        waitFor(By.desc("Close note"), "the note opened out of its card")
        waitFor(By.text("Edit"), "the edit action")
        waitFor(By.text("Remind me"), "the reminder action")
        waitFor(By.text("Delete"), "the delete action")
        assertFalse("a tag action appeared in the note", device.hasObject(By.desc("Tag")))
        screenshot("145-saved-note")
        // Swiped down, it goes back into its card.
        device.swipe(
            device.displayWidth / 2, (device.displayHeight * 0.35).toInt(),
            device.displayWidth / 2, (device.displayHeight * 0.8).toInt(), 15
        )
        assertTrue(
            "a swipe down did not close the note",
            device.wait(Until.gone(By.desc("Close note")), STEP_TIMEOUT)
        )
        tap(By.text("Color tokens & springs"))
        tap(By.text("Remind me"))
        waitFor(By.text("Next"), "the reminder date picker")
        tap(By.text("Cancel"))
        tap(By.text("Color tokens & springs"))
        tap(By.text("Edit"))
        waitFor(By.desc("Cancel edit"), "the note opened for editing")
        tap(By.desc("Cancel edit"))
        waitFor(By.desc("Show as chat"), "the note grid after cancelling edit")
        tap(By.text("Color tokens & springs"))
        tap(By.text("Delete"))
        waitFor(By.text("Delete message?"), "the delete confirmation")
        tap(By.text("Cancel"))
        tap(By.desc("Show as chat"))
        waitFor(By.desc("Show as notes"), "the conversation")
        tap(By.desc("Show as notes"))
        waitFor(By.desc("Show as chat"), "the notes again")
    }

    /**
     * Saved Messages' tags (2.7): the heart on a note is a tag called Ideas,
     * which shows only what carries it, and is renamed from its pencil —
     * and named back, so the next test finds it as it was.
     */
    @Test
    fun savedMessagesAreFilteredByTag() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.desc("More"))
        tap(By.text("Saved Messages"))
        waitFor(By.desc("Tag Ideas"), "the tag row")
        tap(By.desc("Tag Ideas"))
        assertTrue(
            "an untagged message stayed under the tag",
            device.wait(Until.gone(By.text("Grab us a table by the window")), STEP_TIMEOUT)
        )
        waitFor(By.text("Color tokens & springs"), "the tagged note")
        screenshot("127-saved-tag")
        tap(By.desc("Name this tag"))
        waitFor(By.text("Name this tag"), "the naming dialog")
        val field = By.clazz("android.widget.EditText")
        waitFor(field, "the name field")
        device.findObject(field).text = "Plans"
        tap(By.text("Save"))
        waitFor(By.desc("Tag Plans"), "the tag renamed")
        tap(By.desc("Name this tag"))
        waitFor(field, "the name field")
        device.findObject(field).text = "Ideas"
        tap(By.text("Save"))
        waitFor(By.desc("Tag Ideas"), "the tag's name back")
    }

    /**
     * A shared folder's link (2.7), typed into Chat folders: the folder and
     * what it brings, the channel to join left out, and the folder added —
     * then deleted again, so the next test finds the folders as they were.
     */
    @Test
    fun aSharedFolderIsAddedByItsLink() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Settings"))
        waitFor(By.text("Chat folders"), "the settings")
        tap(By.text("Chat folders"))
        waitFor(By.text("Work"), "the demo's folders")
        scrollDownTo(By.text("Add a folder by link"))
        tap(By.text("Add a folder by link"))
        type("https://t.me/addlist/TelegramYouDemo")
        tap(By.text("Open"))
        waitFor(By.text("Add “Design friends”?"), "the shared folder's dialog")
        waitFor(By.text("Material Weekly"), "the channel it brings")
        screenshot("128-folder-invite")
        // Left out, so the chat list stays as other tests expect it.
        tap(By.text("Material Weekly"))
        tap(By.text("Add folder"))
        assertTrue(
            "the dialog stayed after Add folder",
            device.wait(Until.gone(By.text("Add folder")), STEP_TIMEOUT)
        )
        waitFor(By.text("Design friends"), "the folder among yours")
        tap(By.desc("Design friends options"))
        tap(By.text("Delete"))
        waitFor(By.text("Delete Design friends?"), "the delete question")
        device.findObjects(By.text("Delete")).maxByOrNull { it.visibleBounds.centerY() }!!.click()
        assertTrue(
            "the shared folder stayed after Delete",
            device.wait(Until.gone(By.text("Design friends")), STEP_TIMEOUT)
        )
    }

    @Test
    fun telegramNewsIsOptInAndOpensItsSource() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp
        val initial = app.geeks.settings.value
        val news = By.text("Telegram News")
        try {
            app.geeks.update { it.copy(telegramNews = false, musicLibrary = true) }
            signIn()
            waitFor(By.text("Material Design"), "the chat list")
            awaitNoHeadsUp()
            tap(By.desc("More"))
            waitFor(By.text("Saved Messages"), "the chat menu")
            assertFalse(device.hasObject(news))
            device.pressBack()
            tap(By.text("Settings"))
            scrollSettingsTo(By.text("For geeks"))
            assertFalse(device.hasObject(By.text("News")))
            tap(By.text("For geeks"))
            waitFor(By.text("Seconds in message times"), "the geek settings")
            scrollDownTo(news)
            assertFalse(device.hasObject(By.desc("Preview Telegram News")))
            assertFalse(app.geeks.settings.value.telegramNews)
            tap(news)
            kotlinx.coroutines.runBlocking {
                withTimeout(STEP_TIMEOUT) { app.geeks.settings.first { it.telegramNews } }
            }
            assertTrue(app.geeks.settings.value.telegramNews)
            device.pressBack()
            waitFor(By.text("For geeks"), "settings")
            tap(By.text("News"))
            waitFor(By.desc("Resume reading"), "news controls")
            // The chat list also has a folder named News.
            tap(By.text("Settings"))
            scrollSettingsTo(By.text("For geeks"))
            tap(By.text("News"))
            waitFor(By.desc("Resume reading"), "news controls after switching tabs")
            val channel = By.text(Pattern.compile("TelegramYou News|Material Sound"))
            waitFor(channel, "a channel post")
            waitFor(By.text("Music"), "the music tab alongside news")
            screenshot("52s-telegram-news")
            if (Build.VERSION.SDK_INT >= 33) {
                val instrumentation = InstrumentationRegistry.getInstrumentation()
                val locales = instrumentation.targetContext.getSystemService(android.app.LocaleManager::class.java)
                val previous = locales.applicationLocales
                try {
                    instrumentation.runOnMainSync { locales.applicationLocales = android.os.LocaleList.forLanguageTags("ru") }
                    waitFor(By.text("Новости"), "the Russian news tab")
                    waitFor(By.text("Музыка"), "the Russian music tab")
                    screenshot("52t-six-tabs-ru")
                } finally {
                    instrumentation.runOnMainSync { locales.applicationLocales = previous }
                }
                waitFor(By.desc("Resume reading"), "English news after restoring the locale")
                waitFor(channel, "news after a locale switch")
            }
            tap(channel)
            waitFor(By.desc("Photos in this chat"), "the source channel")
        } finally {
            app.geeks.update { it.copy(telegramNews = initial.telegramNews, musicLibrary = initial.musicLibrary) }
        }
    }

    @Test
    fun theOverflowMenuOpensSavedMessagesAndProxies() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()

        tap(By.desc("More"))
        tap(By.text("Saved Messages"))
        waitFor(By.text("Message"), "the Saved Messages conversation")
        screenshot("22-saved-messages")
        device.pressBack()

        waitFor(By.text("Material Design"), "the chat list again")
        tap(By.desc("More"))
        tap(By.text("Proxy"))
        tap(By.text("Add proxy"))
        waitFor(By.text("Save and connect"), "the add-proxy sheet")
        // Server, port and secret, in that order down the sheet.
        val fields = device.findObjects(By.clazz("android.widget.EditText"))
        assertTrue("the sheet has ${fields.size} fields", fields.size >= 3)
        fields[0].text = PROXY_SERVER
        fields[1].text = "443"
        fields[2].text = "dd" + "0123456789abcdef".repeat(2)
        device.waitForIdle(IDLE_TIMEOUT)
        tap(By.text("Save and connect"))
        waitFor(By.text("$PROXY_SERVER:443"), "the added proxy")
        waitFor(By.text("Use proxy"), "the switch after adding a proxy")
        waitFor(By.textContains(" ms"), "the proxy's ping")
        screenshot("23-proxy")
    }

    /**
     * Settings → App update → Check for updates asks GitHub and comes back with
     * an answer. Which answer depends on the release page and on whether the
     * emulator is online, so any of the three is a pass — what fails is the
     * row never getting past "Checking", or the app falling over on the way.
     */
    @Test
    fun checkingForUpdatesComesBackWithAnAnswer() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Settings"))
        // Settings itself before anything is looked for in it: the first
        // run went for "the scrollable thing" while the chat list was still
        // leaving, and scrolled a list that was gone by the time it moved.
        waitFor(By.text("Appearance"), "the settings")
        screenshot("41-settings")
        // Its own screen now, as Android's System update is: the row near the
        // bottom of Settings, which may be below the fold on a small screen.
        scrollSettingsTo(By.text("App update"))
        tap(By.text("App update"))
        // One card now, headed for this version or for the one waiting.
        waitFor(By.textStartsWith("What's new in"), "the update screen and its notes")
        // The quiet check at launch may already have found a newer build —
        // on CI it usually has, since the published APK outnumbers the UI
        // workflow's own — in which case the screen offers it and there is
        // nothing to press. Otherwise the button asks, and either outcome is
        // an answer.
        val answer = By.text(Pattern.compile(".*(up to date|is out|is ready|Could not reach GitHub).*"))
        if (!device.wait(Until.hasObject(answer), SHORT_WAIT)) {
            try {
                device.findObject(By.text("Check for updates"))?.click()
            } catch (_: StaleObjectException) {
            }
        }
        waitFor(answer, "an answer from the update check")
        screenshot("25-updates")
    }

    /**
     * Signing in by QR code: out of the account, the phone step's other way
     * in, the code on screen — and in, when the demo "scans" it by itself a
     * few seconds later, the way a phone scanning it would let a live one in.
     */
    @Test
    fun signsInWithAQrCode() {
        signIn()
        logOut()
        // The proxies are reachable before signing in — where Telegram is
        // blocked, nothing else on this screen works without one.
        tap(By.desc("Proxy"))
        waitFor(By.text(Pattern.compile("Add proxy|Use proxy")), "the proxy screen from the login screen")
        device.pressBack()
        waitFor(By.text("Your phone"), "the login screen again")
        tap(By.text("Log in with a QR code"))
        waitFor(By.desc("QR code to sign in"), "the QR code")
        screenshot("26-qr-login")
        waitFor(By.text("Material Design"), "the chat list after the scan")
    }

    /**
     * Signing in where Telegram asks for a login email first: the address,
     * the code sent to it, and the way out for a mailbox that is gone. The
     * demo takes that road for a number ending in five nines, since there is
     * no real account here to be asked.
     */
    @Test
    fun signsInWithALoginEmail() {
        signIn()
        logOut()
        type("+19999999999")
        tap(By.text("Continue"))
        waitFor(By.text("Add a login email"), "the email step")
        type("me@example.org")
        tap(By.text("Send code"))
        waitFor(By.text("Check your email"), "the email code step")
        waitFor(By.textContains("m***@example.org"), "where the code went")
        screenshot("27-email-code")
        // The reset says how long it takes before it is pressed, and what
        // is pending once it has been.
        tap(By.text("Reset email (takes 7 days)"))
        waitFor(By.text("Email resets in 7 days"), "the pending reset")
        type("12345")
        waitFor(By.text("Material Design"), "the chat list after the email code")
    }

    /**
     * Folder tabs, which are a filter and have to be seen to filter.
     *
     * The demo backend seeds three folders with overlapping membership, so
     * this can be checked with no account: tapping "People" should leave the
     * group behind and keep the private chats. A tab strip that switched the
     * indicator and showed the same list would pass every weaker assertion
     * than this one.
     */
    @Test
    fun folderTabsFilterTheChatList() {
        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")
        awaitNoHeadsUp()
        screenshot("10-folders")

        tap(By.text("People"))
        waitFor(By.text("Mom"), "a chat in the People folder")
        assertNull(
            "the group is not in People and should have gone",
            device.findObject(By.text(GROUP_CHAT))
        )
        screenshot("11-folder-people")

        // And back, because a filter you cannot undo is a trap.
        awaitNoHeadsUp()
        tap(By.text("All"))
        waitFor(By.text(GROUP_CHAT), "the whole list again")

        // Sideways on the list itself, because the folders are pages as well
        // as tabs. All, Work, People: one swipe leaves Mom behind, who is
        // only in People, and a second one finds her again and leaves the
        // group, which is only in Work. A pager that moved and showed the
        // same list twice would fail one of the two.
        swipeListLeft()
        assertTrue(
            "one swipe should have reached Work, where Mom is not",
            device.wait(Until.gone(By.text("Mom")), STEP_TIMEOUT)
        )
        waitFor(By.text(GROUP_CHAT), "the group, in Work")
        screenshot("19-folder-swiped")
        // A second swipe carries on past Work: the group, which is only in
        // Work, leaves. Where exactly it lands is not asserted — on the
        // emulator a fling has carried one swipe past People to News, and
        // the loop that tried to steer back from what was on screen missed
        // twice. That the pager moves on each swipe is the point here.
        // Once more if the first one did nothing: a message from the demo's
        // chatter landing mid-gesture can leave the pager where it was.
        //
        // The first try is in the empty space under Work's three chats, the
        // second across the rows themselves, and which one moved the pager
        // is written to evidence/frames/: a swipe on the empty part of a
        // short folder is a thing a person does too.
        val tries = StringBuilder()
        var left = false
        for ((attempt, height) in listOf(0.65, 0.35).withIndex()) {
            swipeListLeft(height)
            left = goneAfterFreshLooks(By.text(GROUP_CHAT), STEP_TIMEOUT / 2)
            tries.append("swipe ${attempt + 1} at ${(height * 100).toInt()}% of the height: ")
                .append(if (left) "left Work" else "stayed on Work").append('\n')
            if (left) break
            screenshot("folder-swipe-${attempt + 1}-stayed")
            // What the accessibility tree still holds, bounds and all: the
            // group's row has been reported with its page off screen.
            TestStorage().openOutputFile("hierarchy-folder-swipe-${attempt + 1}.xml").use { out ->
                device.dumpWindowHierarchy(out)
            }
        }
        TestStorage().openOutputFile("frames-folder-swipe.txt").use { it.write(tries.toString().toByteArray()) }
        assertTrue("the second swipe should have left Work and its group behind", left)
        // And the tabs and pages agree: People by its tab, Mom there.
        tap(By.text("People"))
        waitFor(By.text("Mom"), "Mom, in People")
    }

    /**
     * The header — name, folders, stories — goes as the chats scroll down
     * and comes back as soon as they scroll up.
     *
     * Asserted through the name, which leaves the accessibility tree once the
     * header has shrunk to nothing and faded out. The tick that goes with it
     * is felt, not seen, and nothing here can check it.
     */
    @Test
    fun theHeaderScrollsAwayAndBack() {
        signIn()
        // The pinned chat at the top, not the group further down: groups
        // made by other tests on the same emulator push that below the fold.
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()

        dragList(fromY = 0.75, toY = 0.35)
        assertTrue(
            "scrolling the chats down should take the header away",
            device.wait(Until.gone(By.text(APP_TITLE)), STEP_TIMEOUT)
        )
        screenshot("18-header-hidden")

        dragList(fromY = 0.45, toY = 0.8)
        waitFor(By.text(APP_TITLE), "the header, back after scrolling up")
    }

    /**
     * The plus's panel (2.2), and the tray its photos land in.
     *
     * The panel is only buttons since its strip of recent photos went, so
     * the photos come in by a share instead — the same tray, the same
     * crosses, whichever way they arrived.
     */
    @Test
    fun theAttachmentSheetOpens() {
        // Before anything is signed in, so the pictures are in the library
        // by the time they are shared.
        val photos = seedGallery()

        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")

        tap(By.text(GROUP_CHAT))
        waitFor(GROUP_OPEN, "the group")

        tap(By.desc("Attach"))
        // The plus's panel, in the keyboard's place (2.2), its grid of buttons.
        waitFor(By.desc("Gallery"), "the attach panel")
        waitFor(By.desc("Location"), "the panel's second row")
        screenshot("09-attachments")
        tap(By.desc("Close attachments"))
        device.wait(Until.gone(By.desc("Gallery")), STEP_TIMEOUT)

        // Two photos in the tray inside the field: one large picture each,
        // and a cross on each that takes just that one out. Shared in, as
        // the system's own picker behind Gallery is not this app's to drive.
        sharePhotos(photos.take(2), GROUP_CHAT_ID)
        waitFor(By.desc("Attachments, 2"), "two photos in the composer")
        waitFor(By.desc("Remove attachment"), "a cross on each photo")
        screenshot("09b-attachment-tray")
        tap(By.desc("Remove attachment"))
        waitFor(By.desc("Attachments, 1"), "one taken out of the tray")
        // The one taken out fades as the other closes up (2.0.1), its cross
        // with it: wait for that to finish, so the tap lands on the one left.
        val crossesSettled = SystemClock.uptimeMillis() + STEP_TIMEOUT
        while (device.findObjects(By.desc("Remove attachment")).size != 1 &&
            SystemClock.uptimeMillis() < crossesSettled
        ) {
            SystemClock.sleep(100)
        }
        tap(By.desc("Remove attachment"))
        assertTrue(
            "the tray stayed after its last photo went",
            device.wait(Until.gone(By.descStartsWith("Attachments,")), STEP_TIMEOUT)
        )
    }

    /**
     * A photo edited before it goes (2.2): tapped in the tray, turned and
     * put under a spoiler in the editor, then sent from the send button's
     * held menu — without a sound — and covered in its bubble until tapped.
     */
    @Test
    fun aPhotoIsEditedAndSentUnderASpoiler() {
        val photos = seedGallery()
        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")
        awaitNoHeadsUp()
        sharePhotos(photos.take(1), GROUP_CHAT_ID)
        waitFor(GROUP_OPEN, "the group")
        waitFor(By.desc("Attachments, 1"), "the photo in the composer")

        tap(By.desc("Photo 1"))
        waitFor(By.text("Edit photo"), "the photo editor")
        tap(By.desc("Rotate"))
        tap(By.text("Spoiler"))
        screenshot("100-photo-editor")
        tap(By.text("Done"))
        device.wait(Until.gone(By.text("Edit photo")), STEP_TIMEOUT)
        waitFor(By.desc("Spoiler"), "the spoiler marked on the photo in the tray")

        // Held, send offers its choices; a photo can go as a file.
        val send = By.desc("Send")
        waitFor(send, "the send button")
        device.findObject(send).longClick()
        waitFor(By.text("Send without sound"), "the send menu")
        waitFor(By.text("Send as files"), "Send as files, for photos")
        screenshot("100b-send-menu")
        tap(By.text("Send without sound"))
        assertTrue(
            "the tray stayed after the photo was sent",
            device.wait(Until.gone(By.descStartsWith("Attachments,")), STEP_TIMEOUT)
        )
        // In the bubble, covered: the spoiler's own cover, said as it is.
        waitFor(By.desc("Spoiler"), "the sent photo under its spoiler")
        screenshot("100c-spoiler")
        tap(By.desc("Spoiler"))
        assertTrue(
            "the spoiler did not uncover on a tap",
            device.wait(Until.gone(By.desc("Spoiler")), STEP_TIMEOUT)
        )
    }

    /**
     * Puts a few pictures into the device's library.
     *
     * A fresh emulator has an empty gallery, so the carousel correctly draws
     * nothing and the interesting half of this feature goes unwatched.
     * Inserting through MediaStore needs no permission — an app may always
     * write its own media — and these are owned by the app under test, which
     * is also the one that reads them back.
     *
     * Flat colours rather than anything photographic: what is being proved is
     * that the strip is populated and masked, and a screenshot of three
     * plain squares says that more legibly than a picture would.
     */
    private fun seedGallery(count: Int = 4): List<Uri> {
        val resolver = InstrumentationRegistry.getInstrumentation()
            .targetContext.contentResolver
        val seeded = mutableListOf<Uri>()
        val colours = intArrayOf(
            Color.rgb(0xE9, 0x6D, 0x3F),
            Color.rgb(0x4E, 0x8C, 0xD6),
            Color.rgb(0x6C, 0xC2, 0x77),
            Color.rgb(0xB3, 0x6B, 0xD1)
        )
        repeat(count) { index ->
            val bitmap = Bitmap.createBitmap(720, 960, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).drawColor(colours[index % colours.size])
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "smoke-$index.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            }
            val uri = resolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
            ) ?: return seeded
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            seeded += uri
        }
        return seeded
    }

    /**
     * Shares [photos] into chat [chatId] as another app's share sheet would,
     * through the chat's Direct Share target: they land in its composer's
     * tray. How the tests put photos there since the attach panel's strip of
     * recent ones went (2.2) — the system picker behind Gallery is another
     * app's screen, different on every Android.
     */
    private fun sharePhotos(photos: List<Uri>, chatId: Long) {
        assertTrue("no photos were seeded to share", photos.isNotEmpty())
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.startActivity(
            Intent(Intent.ACTION_SEND_MULTIPLE)
                .setClassName(context.packageName, "com.telegramyou.app.MainActivity")
                .setType("image/png")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(photos))
                .putExtra("android.intent.extra.shortcut.ID", "chat_$chatId")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /**
     * Waits for a heads-up notification to retreat into the status bar.
     *
     * The demo chat speaks every twenty-five seconds, and its heads-up lands
     * across the top of the screen — over the folder tabs. UiAutomator still
     * finds a tab underneath it and still clicks where it is, so the tap goes
     * to the notification and the list never changes: the first run of this
     * test failed on exactly that, with a screenshot of an unfiltered list
     * and a notification across the top of it.
     *
     * Anchored on the Reply action rather than on the chat's name, which the
     * list behind it also carries — waiting for that to go would wait for the
     * whole twenty seconds and then carry on anyway.
     */
    private fun awaitNoHeadsUp() {
        device.wait(
            Until.gone(By.text(Pattern.compile("reply", Pattern.CASE_INSENSITIVE))),
            HEADS_UP_TIMEOUT
        )
        device.waitForIdle(IDLE_TIMEOUT)
    }

    /**
     * Answers the photo permission dialog, if one is up.
     *
     * Android 14 offers three buttons, and "Don't allow" contains the word
     * the notification dialog is matched on — so this matches the whole
     * label rather than a substring, and "Allow all" is the only thing that
     * satisfies it. Granting rather than refusing: a refusal is the path
     * where the carousel draws nothing, which is exactly what an emulator
     * with an empty library shows anyway, so it would prove less.
     *
     * Short, and absence is not a failure: whether the dialog appears at all
     * depends on the platform version and on what an earlier test already
     * granted.
     */
    private fun allowPhotos() {
        val allow = By.text(
            Pattern.compile("allow all|allow", Pattern.CASE_INSENSITIVE)
        )
        if (device.wait(Until.hasObject(allow), DIALOG_TIMEOUT)) {
            device.findObject(allow)?.click()
            device.waitForIdle(IDLE_TIMEOUT)
        }
    }

    /**
     * Replying from the shade, watched rather than reasoned about.
     *
     * This is the oldest debt in ROADMAP.md. The reply path — a `RemoteInput`
     * into a receiver that sends with `goAsync` and takes the notification
     * down only once the message has gone — was written, compiled and ticked
     * without anything ever typing into it. The emulator saw the notification
     * arrive and stopped there.
     *
     * What makes this a real test rather than a screenshot is the last step:
     * it comes back into the app and looks for the text in the conversation.
     * A reply that opened a field, accepted characters and sent nothing would
     * pass every earlier assertion here.
     */
    @Test
    fun repliesFromTheNotificationShade() {
        signIn()
        waitFor(By.text(NOTIFYING_CHAT), "the chat list")

        // Out of the app, so the chat that speaks on a timer is not on screen
        // and its messages are not suppressed.
        device.pressHome()
        device.waitForIdle(IDLE_TIMEOUT)
        waitForNotification()

        openReplyField()
        typeReply(REPLY_TEXT)
        screenshot("07-notification-reply")
        sendReply()

        device.pressBack()
        launchApp()
        waitFor(By.text(NOTIFYING_CHAT), "the chat list")
        tap(By.text(NOTIFYING_CHAT))
        // The whole point, and the only assertion that can prove it. The
        // notification going away would not: the demo chat speaks every
        // twenty-five seconds, so one from the same chat is along shortly
        // whether or not anything was sent — which is what the first version
        // of this test asserted, and why it failed on a working reply path.
        waitFor(By.textContains(REPLY_TEXT), "the reply in the conversation")
        screenshot("08-reply-arrived")
    }

    /**
     * One message, one line in its notification — after the screen has been
     * turned.
     *
     * The activity starts the notification service in onCreate, so each
     * rotation starts it again, and each start used to add another listener
     * for new messages. Two rotations, three listeners, and a message could
     * land in the shade three times over.
     *
     * Read from the app's own notifications rather than from the shade: the
     * shade collapses a conversation to its latest line, so a duplicate can
     * be there and not be on screen. The notification's MessagingStyle holds
     * every line it was given.
     */
    @Test
    fun aMessageIsNotifiedOnceAfterTurningTheScreen() {
        signIn()
        waitFor(By.text(NOTIFYING_CHAT), "the chat list")

        device.setOrientationLeft()
        device.waitForIdle(IDLE_TIMEOUT)
        device.setOrientationNatural()
        device.waitForIdle(IDLE_TIMEOUT)
        waitFor(By.text(NOTIFYING_CHAT), "the chat list, after turning the screen")

        // A clean slate for this chat. The app's process outlives each test,
        // and so do its notifications — an entry left by an earlier test,
        // with the demo's four lines going round, could repeat a line
        // honestly and fail this for nothing.
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSystemService(NotificationManager::class.java)
            .cancel(PostedNotifications.notificationId(NOTIFYING_CHAT_ID))
        PostedNotifications.clear(NOTIFYING_CHAT_ID)

        device.pressHome()
        device.waitForIdle(IDLE_TIMEOUT)
        waitForNotification()
        screenshot("20-notification-after-rotation")

        val lines = notifiedLines(NOTIFYING_CHAT)
        assertTrue("the notification for $NOTIFYING_CHAT has no lines", lines.isNotEmpty())
        assertEquals("a line posted more than once: $lines", lines.distinct(), lines)
    }

    /** The lines of this app's notification for [chatTitle], oldest first. */
    private fun notifiedLines(chatTitle: String): List<String> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val manager = context.getSystemService(NotificationManager::class.java)
        return manager.activeNotifications
            .mapNotNull {
                NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(it.notification)
            }
            .firstOrNull { it.conversationTitle?.toString() == chatTitle }
            ?.messages
            ?.map { it.text.toString() }
            .orEmpty()
    }

    /**
     * Puts [text] into the reply field, and proves it landed there.
     *
     * Not [type]: that takes the first `android.widget.EditText` on screen,
     * and the shade has more than one — the first run of this typed into
     * something else entirely and left the reply field showing its
     * placeholder, which the screenshot showed and no assertion caught. The
     * failure only surfaced two steps later as "the reply was never sent",
     * which is true and unhelpful.
     *
     * So the field is found by what it is — systemui's own id, then whatever
     * has focus, then an EditText — and then read back. A field that accepted
     * nothing fails here, naming itself.
     */
    private fun typeReply(text: String) {
        val field = device.findObject(By.res(SYSTEM_UI, "remote_input_text"))
            ?: device.findObject(By.focused(true).clazz("android.widget.EditText"))
            ?: device.findObject(By.clazz("android.widget.EditText"))
            ?: run {
                screenshot("failed-finding-the-reply-field")
                fail("the notification's reply field was not on screen")
                return
            }
        field.click()
        field.text = text
        device.waitForIdle(IDLE_TIMEOUT)
        assertEquals("the reply field did not take the text", text, field.text)
    }

    /**
     * Sends what was typed.
     *
     * The arrow by its id where systemui offers one, and Enter otherwise. Not
     * Enter alone: whether the key sends or inserts a newline depends on the
     * keyboard, and the arrow is what a person would press.
     */
    private fun sendReply() {
        val send = device.findObject(By.res(SYSTEM_UI, "remote_input_send"))
        if (send != null) send.click() else device.pressEnter()
        device.waitForIdle(IDLE_TIMEOUT)
    }

    /**
     * Opens the notification's reply field, expanding it first if it is shut.
     *
     * A collapsed notification shows no actions at all, and whether it arrives
     * collapsed depends on the version, the shade's state and how many others
     * are up — so the expander is tried rather than assumed, and the action is
     * matched case-insensitively for the reason [allowNotifications] gives
     * about platform strings.
     */
    private fun openReplyField() {
        val reply = By.text(Pattern.compile("reply", Pattern.CASE_INSENSITIVE))
        if (!device.wait(Until.hasObject(reply), DIALOG_TIMEOUT)) {
            device.findObject(By.res("android:id/expand_button"))?.click()
                ?: device.findObject(By.textContains(NOTIFYING_CHAT))?.click()
            device.waitForIdle(IDLE_TIMEOUT)
        }
        if (!device.wait(Until.hasObject(reply), STEP_TIMEOUT)) {
            screenshot("failed-finding-the-reply-action")
            fail("the notification had no Reply action")
        }
        device.findObject(reply)?.click()
        device.waitForIdle(IDLE_TIMEOUT)
    }

    /**
     * Signs in, if signing in is what the app is asking for.
     *
     * The second test to run finds itself already signed in, and that is not
     * a leak to be plugged: `FLAG_ACTIVITY_CLEAR_TASK` in `launchFromCold`
     * clears the activity stack, not the process, and the demo client holds
     * its authentication in `Application`, which outlives both tests. The
     * first version of this waited for the login screen unconditionally and
     * failed with "the login screen never appeared" — a true statement about
     * a working app.
     *
     * So the login screen is looked for rather than expected. Whichever test
     * runs first takes the screenshots of it; JUnit does not promise an
     * order, and it does not matter which one does.
     */
    private fun signIn() {
        // The notification permission granted from the shell before anything
        // asks for it, as location is: answering the system dialog raced it,
        // and on a fresh emulator the dialog could arrive after the look for
        // it had given up, and stand over the chat list for the whole test.
        if (Build.VERSION.SDK_INT >= 33) {
            val app = InstrumentationRegistry.getInstrumentation().targetContext.packageName
            device.executeShellCommand("pm grant $app android.permission.POST_NOTIFICATIONS")
        }
        val loginIsUp = device.wait(
            Until.hasObject(By.text("Your phone")),
            DIALOG_TIMEOUT
        )
        if (!loginIsUp) {
            // Signed in already, by an earlier test in this process — but the
            // permission dialog may still be up if that test failed before
            // answering it, and it covers everything the next test looks for.
            // That is how one flaky test once failed all twelve.
            allowNotifications()
            return
        }
        screenshot("01-login")

        // Into the field, not into its placeholder. Compose publishes a
        // TextField as an EditText in the accessibility tree and the
        // placeholder as a plain TextView beside it — typing into the latter
        // does nothing, silently, which is how the first run of this test
        // "failed to reach the code screen" while the app was working fine.
        type("+10000000000")
        tap(By.text("Continue"))

        waitFor(By.text("Enter code"), "the code screen")
        screenshot("02-code")

        // Sent on its fifth digit, like every Telegram client: the button
        // is only there for a code whose length the server did not give.
        type("12345")
        // Usually gone already: the code goes on its fifth digit, and the
        // button can vanish between being found and being pressed.
        try {
            device.findObject(By.text("Sign in"))?.click()
        } catch (_: StaleObjectException) {
        }

        // The chat list asks for POST_NOTIFICATIONS the moment it appears, and
        // the system dialog covers the very chat the tests wait for. Granting
        // it rather than dismissing it, because a refusal would leave the
        // notification service posting into nothing for the rest of the run.
        allowNotifications()
    }

    /**
     * Opens the shade and waits for the demo chat to appear in it.
     *
     * Reopened on each attempt rather than opened once: the shade can be
     * closed by the system between polls, and a wait against a shade that is
     * no longer up would time out on a notification that did arrive.
     *
     * The timeout has to exceed the demo chat's interval twice over. The
     * first message it sends lands while the conversation is still on screen
     * and is suppressed, so the one this waits for is the second.
     */
    private fun waitForNotification() {
        val entry = By.textContains(NOTIFYING_CHAT)
        val deadline = System.currentTimeMillis() + NOTIFICATION_TIMEOUT
        var polls = 0
        while (System.currentTimeMillis() < deadline) {
            // The demo chat asked to speak now, and again every other poll,
            // rather than waited for on its twenty-five-second timer: that
            // wait, up to twice over, was most of what these tests took.
            if (polls++ % 2 == 0) demoSpeakNow()
            device.openNotification()
            if (device.wait(Until.hasObject(entry), SHADE_POLL)) return
        }
        screenshot("failed-waiting-for-the-notification")
        fail("no notification from $NOTIFYING_CHAT ever arrived")
    }

    /**
     * Saved Messages shown as the chat it also is, for a test of what a
     * conversation does: it opens as notes since 2.9.
     */
    private fun savedMessagesAsChat() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp
        if (app.geeks.settings.value.savedNotes) {
            val showChat = By.desc("Show as chat")
            val showNotes = By.desc("Show as notes")
            waitFor(By.desc(Pattern.compile("Show as (chat|notes)")), "the Saved Messages view toggle")
            if (device.hasObject(showChat)) tap(showChat)
            waitFor(showNotes, "Saved Messages as a chat")
        }
        waitFor(By.desc("Emoji, GIFs and stickers"), "the Saved Messages composer")
    }

    /** The demo chat's next line, now; this test runs in the app's process. */
    private fun demoSpeakNow() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        (app as? TelegramYouApp)?.demoClient?.speakNow()
    }

    /**
     * Answers the notification permission dialog, if one is up.
     *
     * Not a [waitFor]: below Android 13 the permission is granted at install
     * and no dialog appears, so its absence is not a failure. The wait is
     * short for the same reason — this is a look, not an expectation.
     *
     * The button's label is the system's, not ours, so it is matched
     * case-insensitively: it has been "Allow" and "ALLOW" on different
     * versions, and a test that breaks on the capitalisation of a platform
     * string tells nobody anything about this app.
     */
    private fun allowNotifications() {
        val allow = By.text(Pattern.compile("allow", Pattern.CASE_INSENSITIVE))
        if (device.wait(Until.hasObject(allow), DIALOG_TIMEOUT)) {
            device.findObject(allow)?.click()
            device.waitForIdle(IDLE_TIMEOUT)
        }
    }

    /**
     * Scrolls back up the conversation until [selector] is on screen.
     *
     * A chat opens at its newest message, and anything seeded earlier is
     * above the fold — more so here, because the demo chat adds a line every
     * twenty-five seconds while the test is running.
     */
    private fun scrollBackTo(selector: BySelector, what: String) {
        if (device.hasObject(selector)) return
        // Small steps, and plenty of them. The demo chat adds a line every
        // twenty-five seconds, so by the time this test runs the video can be
        // a dozen messages above the fold — and a long stride can carry it
        // past between two checks, which is how this failed while finding it
        // perfectly well one run earlier.
        repeat(14) {
            try {
                device.findObject(By.scrollable(true))?.scroll(Direction.UP, 0.4f)
            } catch (_: StaleObjectException) {
                // A message arriving can replace the accessibility node during the scroll.
            }
            device.waitForIdle(IDLE_TIMEOUT)
            // A moment, not a glance: the list can still be settling after
            // the drag, and a check made mid-glide missed a line that was
            // plainly on screen in the photograph taken straight after.
            if (device.wait(Until.hasObject(selector), 1_000)) return
        }
        screenshot("failed-scrolling-to-${what.replace(' ', '-')}")
        fail("$what never came into view")
    }

    /** A vertical drag through the middle of the screen, which is the list. */
    /** Appearance → Mini player at the top, switched over; back on Settings. */
    private fun setMiniPlayerOnTop() {
        tap(By.text("Settings"))
        waitFor(By.text("Appearance"), "the settings")
        tap(By.text("Appearance"))
        scrollDownTo(By.text("Mini player at the top"))
        tap(By.text("Mini player at the top"))
        device.pressBack()
        waitFor(By.text("Appearance"), "the settings again")
    }

    private fun dragList(fromY: Double, toY: Double) {
        val x = device.displayWidth / 2
        val h = device.displayHeight
        device.swipe(x, (h * fromY).toInt(), x, (h * toY).toInt(), 25)
        device.waitForIdle(IDLE_TIMEOUT)
    }

    /**
     * Right to left across the lower half, over the chats rather than the
     * tabs — the swipe being tested is the one on the list.
     */
    private fun swipeListRight() {
        val y = (device.displayHeight * 0.65).toInt()
        device.swipe(
            (device.displayWidth * 0.15).toInt(), y,
            (device.displayWidth * 0.85).toInt(), y,
            15
        )
        device.waitForIdle(IDLE_TIMEOUT)
    }

    private fun swipeListLeft(height: Double = 0.65) {
        val y = (device.displayHeight * height).toInt()
        device.swipe(
            (device.displayWidth * 0.85).toInt(), y,
            (device.displayWidth * 0.15).toInt(), y,
            15
        )
        device.waitForIdle(IDLE_TIMEOUT)
    }

    private fun waitFor(selector: BySelector, what: String) {
        // Looked for through a fresh tree each time, not waited for through
        // UiAutomator's cache: three times on one day it held a screen
        // without what was plainly on it — "Soft", a chat's header, "31
        // votes" under a poll that had counted the vote — and failed a test
        // on something that had worked.
        val found = lookFresh(selector)
        if (!found) {
            // The shot is taken before failing, because what is on screen
            // instead is the whole question.
            screenshot("failed-waiting-for-${what.replace(' ', '-')}")
        }
        assertTrue("$what never appeared", found)
    }

    /** Whether [selector] turns up within [STEP_TIMEOUT], looked for as waitFor looks. */
    private fun lookFresh(selector: BySelector): Boolean {
        val deadline = SystemClock.uptimeMillis() + STEP_TIMEOUT
        while (SystemClock.uptimeMillis() < deadline) {
            if (Build.VERSION.SDK_INT >= 34) {
                InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
            }
            if (device.wait(Until.hasObject(selector), FRESH_LOOK_MILLIS)) return true
        }
        return false
    }

    /**
     * Taps [selector], retrying once.
     *
     * The retry is not superstition: the demo chat inserts a message every
     * twenty-five seconds, which re-lays out whatever is on screen, and a
     * node found by `wait` can be gone by the time `findObject` asks for it
     * again. That raced twice on the chat header in one evening.
     *
     * And it photographs the screen before giving up, because "nothing to
     * tap" says nothing at all about what was there instead.
     *
     * Looked for through a fresh tree, as waitFor does: the video player's
     * speed button read "0.5×" on screen for forty seconds while the cached
     * tree still said "2×", and a tap on 0.5× found nothing.
     */
    private fun tap(selector: BySelector) {
        repeat(2) {
            lookFresh(selector)
            val node = device.findObject(selector)
            if (node != null) {
                // Gone between being found and being clicked — the button a
                // morph is replacing, as the microphone turns into Send
                // (2.2) — is looked for again rather than failed on.
                val clicked = try {
                    node.click()
                    true
                } catch (_: StaleObjectException) {
                    false
                }
                device.waitForIdle(IDLE_TIMEOUT)
                if (clicked) return
            } else {
                device.waitForIdle(IDLE_TIMEOUT)
            }
        }
        // The selector's own text is full of quotes, backslashes and brackets,
        // which TestStorage refuses as a file name — the first time this
        // fired it threw over the name and hid the failure it was reporting.
        screenshot("failed-tapping-" + selector.toString().filter { it.isLetterOrDigit() })
        error("nothing to tap: $selector")
    }

    /**
     * Types into the one text field on screen.
     *
     * By class rather than by the text in it: the placeholder is a separate
     * node that happens to carry the words, and setting text on that is a
     * no-op that reports success.
     */
    /**
     * Settings' two places to check rather than change: the devices this
     * account is signed in on, one of them ended; and the cache, cleared.
     * The demo has a stranger's client among its sessions and two gigabytes
     * of files, so both have something to act on.
     */
    @Test
    fun devicesAndStorageFromSettings() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Settings"))
        waitFor(By.text("Appearance"), "the settings")

        scrollSettingsTo(By.text("Devices"))
        tap(By.text("Devices"))
        waitFor(By.text("Galaxy S21"), "the unofficial session")
        screenshot("29-devices")
        tap(By.text("Galaxy S21"))
        waitFor(By.text("End this session?"), "the confirmation")
        tap(By.text("End session"))
        assertTrue(
            "the ended session should leave the list",
            device.wait(Until.gone(By.text("Galaxy S21")), STEP_TIMEOUT)
        )
        device.pressBack()
        // The row just left rather than the top: Settings is still scrolled
        // to where Devices was, and Appearance may be above the fold.
        waitFor(By.text("Devices"), "the settings again")

        scrollSettingsTo(By.text("Data and storage"))
        tap(By.text("Data and storage"))
        waitFor(By.text("Videos"), "the cache by kind")
        screenshot("30-storage")
        // The button names its size; the dialog's title ends in a question
        // mark. One pattern: a selector takes a single text condition.
        tap(By.text(Pattern.compile("Clear [0-9.]+ GB")))
        tap(By.text("Clear"))
        // The cleared kinds leaving the list, rather than the snackbar that
        // says so: it is on screen four seconds, and the emulator's slow
        // polls have missed it while the clearing itself had worked.
        assertTrue(
            "the cleared videos should have left the list",
            device.wait(Until.gone(By.text("Videos")), STEP_TIMEOUT)
        )
        assertTrue(
            "the cleared videos should leave the list",
            device.wait(Until.gone(By.text("Videos")), STEP_TIMEOUT)
        )
    }

    /**
     * Privacy: each rule says who it is set to, and choosing another audience
     * in its dialog changes the row. The demo's last-seen rule carries two
     * exceptions made elsewhere, which the row has to show. Text size, now
     * on Appearance, is checked there; this was the place it was offered.
     * checked for being offered; how large is for a person to judge.
     */
    @Test
    fun privacyRulesChangeAndTextSizeIsOffered() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Settings"))
        waitFor(By.text("Appearance"), "the settings")

        scrollSettingsTo(By.text("Privacy"))
        tap(By.text("Privacy"))
        waitFor(By.text("Phone number"), "the privacy rules")
        waitFor(By.text("Everybody (−2)"), "last seen with its exceptions")
        tap(By.text("Phone number"))
        waitFor(By.text("Who can see my phone number"), "the phone number dialog")
        tap(By.text("Nobody"))
        waitFor(By.text("Nobody"), "phone number set to nobody")
        screenshot("32-privacy")
    }

    /** Scrolls the settings down until [selector] is on screen. */
    private fun scrollSettingsTo(selector: BySelector) {
        val width = device.displayWidth
        val height = device.displayHeight
        repeat(6) {
            if (device.wait(Until.hasObject(selector), SHORT_WAIT)) {
                // Found low down, it may be under the mini player, where a
                // tap lands on the player: brought up into the clear first.
                val low = try {
                    (device.findObject(selector)?.visibleBounds?.centerY() ?: 0) > height * 0.7
                } catch (_: StaleObjectException) {
                    false
                }
                if (low) {
                    device.swipe(width / 2, (height * 0.6).toInt(), width / 2, (height * 0.4).toInt(), SETTLED_SWIPE_STEPS)
                    SystemClock.sleep(SETTLE_MS)
                }
                return
            }
            // A finger's swipe up the middle of the screen, which is the
            // page, rather than UiObject2.scroll on "the" scrollable: with a
            // mini player up, the tree held another scrollable that took the
            // scroll, and Settings stayed at its top (the 1.8 runs).
            // Slowly, and then still: a quick swipe flings the list on, and
            // a tap while it is still moving only stops it — the 1.9 run on
            // main tapped For geeks and stayed in Settings.
            device.swipe(width / 2, (height * 0.65).toInt(), width / 2, (height * 0.3).toInt(), SETTLED_SWIPE_STEPS)
            SystemClock.sleep(SETTLE_MS)
        }
    }

    /**
     * Settings → For geeks: two switches turned on, and the conversation
     * showing both — times to the second, and Details in a message's menu
     * with the message's id in it.
     */
    @Test
    fun forGeeksSwitchesReachTheChat() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Settings"))
        waitFor(By.text("Appearance"), "the settings")
        scrollSettingsTo(By.text("For geeks"))
        tap(By.text("For geeks"))
        waitFor(By.text("Seconds in message times"), "the geek settings")
        tap(By.text("Seconds in message times"))
        tap(By.text("Message details"))
        screenshot("33-for-geeks")
        device.pressBack()
        // The row just left, not the top of the list: the settings are still
        // scrolled down to it, with Appearance out of sight above.
        waitFor(By.text("For geeks"), "the settings again")

        tap(By.text("Chats"))
        waitFor(By.text("Material Design"), "the chat list again")
        tap(By.text("Material Design"))
        waitFor(By.text("Welcome to TelegramYou"), "the conversation")
        waitFor(By.text(Pattern.compile("\\d{2}:\\d{2}:\\d{2}")), "a time with seconds")
        // Pressed on a time with seconds, which is inside a bubble and on
        // screen however much the demo chat has said by now. Not on a
        // message's words: "Welcome to TelegramYou" is also the pinned bar's
        // line, first in the hierarchy and with no menu, and any other line
        // may have scrolled away under the chat's own chatter.
        val bubble = By.text(Pattern.compile("\\d{2}:\\d{2}:\\d{2}"))
        waitFor(bubble, "a message to open the menu of")
        repeat(3) {
            if (device.hasObject(By.text("Details"))) return@repeat
            try {
                device.findObject(bubble)?.longClick()
            } catch (_: StaleObjectException) {
            }
            device.wait(Until.hasObject(By.text("Details")), SHORT_WAIT)
        }
        tap(By.text("Details"))
        waitFor(By.text("Message ID"), "the message details")
    }

    /**
     * The rest of For geeks, each where it acts: stories gone from the chat
     * list, the All tab gone and the archive reached from the menu instead,
     * search opening with the keyboard down, a double tap replying, and a
     * forward arriving as a copy with no "Forwarded from".
     *
     * Set through the store rather than tapped one by one — the switches
     * themselves are the screen's, tested above — and put back however the
     * test ends: the tests share one install, and a chat list with no All
     * tab would fail every test after this one.
     */
    @Test
    fun theOtherGeekSwitchesReachTheirScreens() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        val geeks = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp).geeks
        try {
            geeks.update {
                it.copy(
                    hideStories = true,
                    hideAllChatsTab = true,
                    searchWithoutKeyboard = true,
                    doubleTap = com.telegramyou.app.settings.DoubleTapAction.Reply,
                    forwardWithoutQuote = true
                )
            }
            // No stories, and no All: the first folder leads.
            waitFor(By.text("Work"), "the folders without All")
            val gone = SystemClock.uptimeMillis() + STEP_TIMEOUT
            while (SystemClock.uptimeMillis() < gone &&
                (device.hasObject(By.text("My story")) || device.hasObject(By.text("All")))
            ) {
                if (Build.VERSION.SDK_INT >= 34) {
                    InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
                }
                SystemClock.sleep(300)
            }
            screenshot("33b-geeks-no-stories-no-all")
            assertFalse("the stories stayed", device.hasObject(By.text("My story")))
            assertFalse("the All tab stayed", device.hasObject(By.text("All")))

            // The archive, whose row only the All tab carries, from the menu.
            tap(By.desc("More"))
            tap(By.text("Archived chats"))
            waitFor(By.text("Archive"), "the archive from the menu")
            device.pressBack()
            waitFor(By.text("Work"), "the chat list again")

            // Search with the keyboard down.
            tap(By.text("Search"))
            SystemClock.sleep(1_500)
            assertFalse(
                "the keyboard came up although asked not to",
                device.executeShellCommand("dumpsys input_method").contains("mInputShown=true")
            )
            tap(By.text("Chats"))
            waitFor(By.text("Work"), "the chat list after search")

            // A double tap replies; then a forward to the same chat is a copy.
            tap(By.desc("More"))
            tap(By.text("Saved Messages"))
            savedMessagesAsChat()
            val line = By.text("Color tokens & springs")
            waitFor(line, "Saved Messages")
            repeat(3) {
                if (device.hasObject(By.desc("Cancel reply"))) return@repeat
                device.findObject(line)?.visibleCenter?.let { at ->
                    device.click(at.x, at.y)
                    // Past Compose's shortest double tap, well inside its longest.
                    SystemClock.sleep(90)
                    device.click(at.x, at.y)
                }
                device.wait(Until.hasObject(By.desc("Cancel reply")), SHORT_WAIT)
            }
            waitFor(By.desc("Cancel reply"), "the reply a double tap starts")
            screenshot("33c-geeks-double-tap-reply")
            tap(By.desc("Cancel reply"))

            repeat(3) {
                if (device.hasObject(By.text("Forward"))) return@repeat
                try {
                    device.findObject(line)?.longClick()
                } catch (_: StaleObjectException) {
                }
                device.wait(Until.hasObject(By.text("Forward")), SHORT_WAIT)
            }
            tap(By.text("Forward"))
            waitFor(By.text("Forward to…"), "the forward sheet")
            // The sheet's first row, in view without scrolling — Saved
            // Messages, further down, was not, and its name was the title
            // behind the sheet.
            tap(By.text("Material Design"))
            // The app goes on to the chat it went to (1.7), where the copy is
            // the newest line.
            waitFor(line, "the forwarded copy in Material Design")
            waitFor(By.textContains("ButtonGroup"), "Material Design, opened by the forward")
            screenshot("33d-geeks-forward-copy")
            assertFalse(
                "a copy was marked as forwarded",
                device.hasObject(By.text("Forwarded from You"))
            )
            device.pressBack()
        } finally {
            geeks.update {
                it.copy(
                    hideStories = false,
                    hideAllChatsTab = false,
                    searchWithoutKeyboard = false,
                    doubleTap = com.telegramyou.app.settings.DoubleTapAction.Nothing,
                    forwardWithoutQuote = false
                )
            }
        }
    }

    /**
     * A round video message (1.7): the camera button held, the circle up
     * with the front camera in it while the finger stays down, and the
     * message in the chat once it lifts. The emulator's front camera is its
     * emulated one — see the AVD in the UI workflow.
     */
    @Test
    fun aVideoMessageIsRecordedByHoldingTheCamera() {
        signIn()
        waitFor(By.text("Design Circle"), "the chat list")
        awaitNoHeadsUp()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.packageName
        device.executeShellCommand("pm grant $app android.permission.CAMERA")
        device.executeShellCommand("pm grant $app android.permission.RECORD_AUDIO")
        tap(By.text("Design Circle"))
        val camera = By.desc("Camera, hold for a video message")
        waitFor(camera, "the composer's camera button")
        val at = device.findObject(camera).visibleCenter
        var circleUp = false
        holdAt(at.x, at.y, VIDEO_NOTE_HOLD_MS) {
            circleUp = device.hasObject(By.desc("Recording a video message"))
            screenshot("86-video-note-recording")
        }
        assertTrue("no recording circle while the camera was held", circleUp)
        waitFor(VIDEO_NOTE_BUBBLE, "the video message in the chat")
        screenshot("86b-video-note-sent")

        // Slid up while held, it locks: the finger lifts and the recording
        // goes on, with Delete, Switch camera and Send on the circle. The
        // emulator has both cameras, so the switch is there to turn it.
        val sent = device.findObjects(VIDEO_NOTE_BUBBLE).size
        holdAndSlide(at.x, at.y, dy = -VIDEO_NOTE_LOCK_SLIDE_PX)
        waitFor(By.desc("Send video message"), "the locked recording's Send")
        SystemClock.sleep(2_000)
        screenshot("86c-video-note-locked")
        tap(By.desc("Switch camera"))
        SystemClock.sleep(1_500)
        screenshot("86d-video-note-switched")
        tap(By.desc("Send video message"))
        val second = SystemClock.uptimeMillis() + STEP_TIMEOUT
        while (SystemClock.uptimeMillis() < second &&
            device.findObjects(VIDEO_NOTE_BUBBLE).size <= sent
        ) {
            SystemClock.sleep(300)
        }
        assertTrue(
            "the locked recording was not sent",
            device.findObjects(VIDEO_NOTE_BUBBLE).size > sent
        )
        device.pressBack()
    }

    /** Down at [x], [y], held past a long press, slid by [dy], and lifted. */
    private fun holdAndSlide(x: Int, y: Int, dy: Int) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val downAt = SystemClock.uptimeMillis()
        fun touch(action: Int, at: Long, atY: Int) = android.view.MotionEvent.obtain(
            downAt, at, action, x.toFloat(), atY.toFloat(), 0
        ).apply { source = android.view.InputDevice.SOURCE_TOUCHSCREEN }
        automation.injectInputEvent(touch(android.view.MotionEvent.ACTION_DOWN, downAt, y), true)
        SystemClock.sleep(1_500)
        val steps = 15
        for (step in 1..steps) {
            automation.injectInputEvent(
                touch(android.view.MotionEvent.ACTION_MOVE, SystemClock.uptimeMillis(), y + dy * step / steps),
                true
            )
            SystemClock.sleep(20)
        }
        automation.injectInputEvent(touch(android.view.MotionEvent.ACTION_UP, SystemClock.uptimeMillis(), y + dy), true)
    }

    /**
     * A finger held down at [x], [y] for [millis], as UiDevice cannot: its
     * long click lifts by itself, and a swipe in place cannot be looked at
     * while it lasts. [during] runs once, halfway through the hold.
     */
    private fun holdAt(x: Int, y: Int, millis: Long, during: () -> Unit) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val downAt = SystemClock.uptimeMillis()
        fun touch(action: Int, at: Long) = android.view.MotionEvent.obtain(
            downAt, at, action, x.toFloat(), y.toFloat(), 0
        ).apply { source = android.view.InputDevice.SOURCE_TOUCHSCREEN }
        automation.injectInputEvent(touch(android.view.MotionEvent.ACTION_DOWN, downAt), true)
        var looked = false
        while (SystemClock.uptimeMillis() < downAt + millis) {
            if (!looked && SystemClock.uptimeMillis() > downAt + millis / 2) {
                looked = true
                during()
            }
            SystemClock.sleep(50)
        }
        automation.injectInputEvent(touch(android.view.MotionEvent.ACTION_UP, SystemClock.uptimeMillis()), true)
    }

    /**
     * A poll answered with one tap, and a bot's two kinds of buttons: one
     * under its message that asks the bot and shows its answer, and a key of
     * its keyboard under the composer that sends a message it replies to.
     * The demo seeds both, in the chats below the fold, so the list scrolls.
     */
    @Test
    fun aPollIsAnsweredAndABotAnswersItsButtons() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        scrollChatsTo(By.text("Kotlin Night"))
        // Who is typing in a group (2.1), in its row and then in its header.
        waitFor(By.text("Lina and Artem are typing…"), "the group's row naming who types")
        tap(By.text("Kotlin Night"))
        waitFor(By.text("What do you reach for first?"), "the poll")
        waitFor(By.text("Lina and Artem are typing"), "the group's header naming who types")
        screenshot("98-group-typing")
        tap(By.text("SharedTransitionLayout"))
        // The vote counted: one more voter, and it can be taken back.
        waitFor(By.text("31 votes"), "the poll's results")
        screenshot("34-poll")

        device.pressBack()
        waitFor(By.text("Kotlin Night"), "the chat list again")
        scrollChatsTo(By.text("Build Bot"))
        tap(By.text("Build Bot"))
        waitFor(By.text("Changelog"), "the bot's buttons")
        tap(By.text("Changelog"))
        waitFor(By.text("Polls and bot buttons landed"), "the bot's answer")
        tap(By.text("Status"))
        waitFor(By.text("All green ✅"), "the bot's reply to a key")
        screenshot("35-bot")
    }

    /**
     * Search as a section of its own: with nothing typed, the people written
     * to most and the chats found before; with a word, the account's chats
     * and public ones apart, and posts from public channels on request —
     * one of which opens its channel.
     */
    @Test
    fun searchFindsChatsAndPublicPosts() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Search"))
        waitFor(By.text("People"), "the people written to most")
        waitFor(By.text("Recent"), "the chats found before")
        // Ready to type from the first moment: the field has the caret.
        waitFor(By.clazz("android.widget.EditText").focused(true), "the search field, focused")
        screenshot("36-search")
        type("Expressive")
        waitFor(By.text("Global search"), "public chats")
        waitFor(By.text("Expressive Design Weekly"), "a public channel")
        tap(By.text("Posts"))
        tap(By.text("Search posts"))
        waitFor(By.textContains("Shape morphing"), "a public post")
        screenshot("37-post-search")
        tap(By.textContains("Shape morphing"))
        waitFor(By.textContains("springs, not curves"), "the channel the post is in")
    }

    /**
     * The messages pack: a poll written in the group's form and sent, a
     * message scheduled from the held send button and then sent from the
     * scheduled list, and a music file in Saved Messages.
     */
    @Test
    fun aPollIsWrittenAndAMessageScheduled() {
        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")
        awaitNoHeadsUp()
        tap(By.text(GROUP_CHAT))
        waitFor(GROUP_OPEN, "the group")

        tap(By.desc("Attach"))
        // The sheet asks for the photos it shows recent ones from; which test
        // meets that request first depends on how the runner shards them.
        allowPhotos()
        tap(By.desc("Poll"))
        waitFor(By.text("New poll"), "the poll form")
        // By name: the chat's own field is behind the dialog, and a search
        // by class alone finds it first.
        listOf("Poll question" to "Tea or coffee?", "Answer 1" to "Tea", "Answer 2" to "Coffee").forEach { (field, text) ->
            typeInto(field, text)
        }
        screenshot("38-new-poll")
        tap(By.text("Send"))
        waitFor(By.text("Tea or coffee?"), "the poll in the group")

        type("See you at the review")
        val send = By.desc("Send")
        waitFor(send, "the send button")
        device.findObject(send).longClick()
        tap(By.text("Schedule message"))
        tap(By.text("Next"))
        tap(By.text("Schedule"))
        // The clock in the header, not the snackbar: the snackbar sits
        // behind the keyboard and is gone in four seconds, and the clock is
        // what says the chat now has something waiting.
        waitFor(By.desc("Scheduled messages"), "the clock for what is scheduled")
        tap(By.desc("Scheduled messages"))
        waitFor(By.text("See you at the review"), "the message in the scheduled list")
        screenshot("39-scheduled")
        tap(By.desc("Send now"))
        waitFor(By.text("Nothing is waiting to be sent"), "the list emptied")
        device.pressBack()
        waitFor(By.text("See you at the review"), "the message sent into the group")

        // The composer still has the keyboard up from typing, and the
        // first back only puts it away; press until the list is there.
        repeat(3) {
            if (device.hasObject(By.text("Saved Messages"))) return@repeat
            device.pressBack()
            device.wait(Until.hasObject(By.text("Saved Messages")), 2_000)
        }
        waitFor(By.text("Saved Messages"), "the chat list again")
        tap(By.text("Saved Messages"))
        savedMessagesAsChat()
        waitFor(By.text("Expressive Motion"), "the music file")
        // It plays, and while it plays it has a position to drag.
        tap(By.desc("Play Expressive Motion"))
        waitFor(By.desc("Position in Expressive Motion"), "the music playing")
        screenshot("40-audio")
        tap(By.desc("Pause"))
    }

    /**
     * The profile tab: the photo, the name and the three actions; Edit opens
     * the form and a saved bio comes back on the page; the QR code offers to
     * share the demo account's link.
     */
    @Test
    fun theProfileEditsAndSharesItself() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Profile"))
        waitFor(By.text("Set photo"), "the profile's actions")
        waitFor(By.text("@telegramyou"), "the username")
        screenshot("42-profile")

        tap(By.text("Edit"))
        waitFor(By.text("Edit profile"), "the profile form")
        typeInto("Bio", "Built with M3 Expressive")
        tap(By.text("Save"))
        waitFor(By.text("Built with M3 Expressive"), "the saved bio on the profile")

        tap(By.desc("QR code"))
        waitFor(By.text("Share QR code"), "the QR code")
        screenshot("43-profile-qr")
    }

    /**
     * A second account (2.3): added from the profile and given up from its
     * sign-in screen; added again and signed into — the demo's second
     * account is Robin — switched between both ways; and signed out of,
     * which takes it off the phone and goes back to the first. Signed out
     * at the end so the tests after this one, in the same process, are on
     * the first account as they expect.
     */
    /**
     * Every account notifies (2.6): with a second account signed in and the
     * first in use, a message to the second reaches the shade under its
     * name, and the tap switches to it and opens the chat. The second is
     * signed out of at the end, so later tests find one account.
     */
    /**
     * Russian (2.6), picked for the app as Android 13 picks a language for
     * any app: the bar, the settings and a count come back in Russian, and
     * the phone's language is given back at the end, whatever happened.
     */
    /**
     * Stickers looked after (2.6): a sticker in a chat opens its set, which
     * is added from there; the sticker panel's last tab then lists it,
     * moves it down and takes it off again, back among the trending ones —
     * so the account's sets are as they were for whatever runs next.
     */
    @Test
    fun aStickerSetIsAddedFromAChatAndManaged() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        scrollChatsTo(By.text("Send me the apk?"))
        tap(By.text("Send me the apk?"))
        waitFor(By.desc("😊 sticker"), "Artem's sticker")
        awaitNoHeadsUp()
        tap(By.desc("😊 sticker"))
        waitFor(By.text("Add stickers"), "the sticker set's sheet")
        assertTrue("the sheet does not name the set", device.hasObject(By.text("Space")))
        screenshot("49-sticker-set")
        tap(By.text("Add stickers"))
        assertTrue("the sheet stayed after Add", device.wait(Until.gone(By.text("Add stickers")), STEP_TIMEOUT))

        // Looked after where stickers are picked: the panel's last tab.
        tap(By.desc("Emoji, GIFs and stickers"))
        tap(By.text("Stickers"))
        waitFor(By.desc("Recent stickers"), "the sticker tab")
        // The last tab, past the sets: the row scrolled along to it, since
        // with the set just added it runs off the screen's edge.
        val manage = By.desc("Your stickers and trending")
        // Measured once: the first swipe takes Recent itself off the screen.
        val row = device.findObject(By.desc("Recent stickers")).visibleBounds.centerY()
        repeat(4) {
            if (device.hasObject(manage)) return@repeat
            device.swipe((device.displayWidth * 0.85).toInt(), row, (device.displayWidth * 0.15).toInt(), row, 20)
            device.waitForIdle(IDLE_TIMEOUT)
        }
        tap(manage)
        waitFor(By.text("Your stickers"), "the panel's page for the sets")
        waitFor(By.desc("Space options"), "the added set among yours")
        screenshot("49b-stickers")
        tap(By.desc("Space options"))
        tap(By.text("Move down"))
        tap(By.desc("Space options"))
        tap(By.text("Remove"))
        waitFor(By.text("Stickers removed"), "the set taken off")
        assertTrue(
            "the set stayed among yours after Remove",
            device.wait(Until.gone(By.desc("Space options")), STEP_TIMEOUT)
        )
    }

    @Test
    fun theAppSpeaksRussianWhenAskedTo() {
        assumeTrue("a per-app language needs Android 13", Build.VERSION.SDK_INT >= 33)
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val locales = instrumentation.targetContext.getSystemService(android.app.LocaleManager::class.java)
        try {
            instrumentation.runOnMainSync { locales.applicationLocales = android.os.LocaleList.forLanguageTags("ru") }
            waitFor(By.text("Чаты"), "the bar in Russian")
            // Worded on the screen, so they follow the language too, where
            // kept in the view model they stayed English.
            waitFor(By.text("Все"), "the All tab in Russian")
            waitFor(By.textStartsWith("2 чата"), "the archive's line in Russian")
            waitFor(By.text("История"), "the story label in Russian")
            screenshot("120-russian-chats")
            tap(By.text("Настройки"))
            waitFor(By.text("Оформление"), "the settings in Russian")
            scrollSettingsTo(By.text("Язык"))
            screenshot("121-russian-settings")
        } finally {
            instrumentation.runOnMainSync { locales.applicationLocales = android.os.LocaleList.getEmptyLocaleList() }
        }
        waitFor(By.text("Chats"), "the bar in English again")
    }

    @Test
    fun theAccountNotInUseNotifiesToo() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Profile"))
        waitFor(By.text("Set photo"), "the profile")
        scrollDownTo(By.text("Add account"))
        tap(By.text("Add account"))
        waitFor(By.text("Your phone"), "the new account's sign-in")
        type("+15550100100")
        tap(By.text("Continue"))
        waitFor(By.text("Enter code"), "the second account's code screen")
        type("12345")
        waitFor(By.text("Material Design"), "the second account's chats")
        awaitNoHeadsUp()
        // Back on the first: the second is the one not in use.
        tap(By.text("Profile"))
        waitFor(By.text("Robin Material"), "the second account's profile")
        scrollDownTo(By.text("You Expressive"))
        tap(By.text("You Expressive"))
        waitFor(By.text("Material Design"), "the first account's chats")

        // Out of the app, and the second account's chat asked to speak.
        device.pressHome()
        device.waitForIdle(IDLE_TIMEOUT)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as TelegramYouApp
        try {
            // Read off the app's own notifications rather than found in the
            // shade by its words: Android bundles the app's cards there, and
            // shows the account's name only on one opened up.
            val manager = app.getSystemService(android.app.NotificationManager::class.java)
            fun fromSecond() = manager.activeNotifications.firstOrNull {
                it.notification.extras.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT)?.toString() == "Robin Material"
            }
            val deadline = System.currentTimeMillis() + NOTIFICATION_TIMEOUT
            var posted = fromSecond()
            while (posted == null && System.currentTimeMillis() < deadline) {
                app.demoClientFor(1)?.speakNow()
                Thread.sleep(SHADE_POLL)
                posted = fromSecond()
            }
            if (posted == null) {
                device.openNotification()
                screenshot("failed-waiting-for-the-second-account")
                fail("no notification for the account not in use ever arrived")
            }
            device.openNotification()
            device.waitForIdle(IDLE_TIMEOUT)
            screenshot("08-notification-other-account")
            device.pressBack()
            // Its own tap: the intent the card opens, sent as the shade would.
            val automation = instrumentation.uiAutomation
            automation.adoptShellPermissionIdentity("android.permission.START_ACTIVITIES_FROM_BACKGROUND")
            try {
                val options = if (Build.VERSION.SDK_INT >= 34) {
                    android.app.ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(
                            android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                        )
                        .toBundle()
                } else {
                    null
                }
                posted!!.notification.contentIntent.send(app, 0, null, null, null, null, options)
            } finally {
                automation.dropShellPermissionIdentity()
            }
            // Its pinned message: what is at the bottom depends on how much
            // the chat has said, and its GIF had scrolled away by then.
            waitFor(By.text("Welcome to TelegramYou"), "the chat, opened from the other account's notification")
            awaitNoHeadsUp()
            device.pressBack()
            waitFor(By.text("Material Design"), "the chat list")
            tap(By.text("Profile"))
            waitFor(By.text("Robin Material"), "the second account, switched to by the tap")
            assertTrue("the tap did not switch accounts", device.hasObject(By.text("@material1")))
        } finally {
            // Whatever happened above, the second account goes, so the next
            // test finds one: a second left behind failed two more after it.
            if (app.accounts.activeId != 1) {
                instrumentation.runOnMainSync { app.accounts.switchTo(1) }
            }
            launchApp()
            waitFor(By.text("Material Design"), "the second account's chats")
            tap(By.text("Settings"))
            waitFor(By.text("Appearance"), "the settings")
            val logOut = By.text("Log out")
            scrollDownTo(logOut)
            tap(logOut)
            waitFor(By.text("Log out of Telegram?"), "the log-out question")
            device.findObjects(logOut).maxByOrNull { it.visibleBounds.centerX() }!!.click()
            waitFor(By.text("Material Design"), "the first account's chats after signing out of the second")
        }
    }

    @Test
    fun aSecondAccountIsAddedSwitchedToAndSignedOutOf() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Profile"))
        waitFor(By.text("Set photo"), "the profile")
        scrollDownTo(By.text("Add account"))

        // Given up: the sign-in screen's cross goes back to the first.
        tap(By.text("Add account"))
        waitFor(By.text("Your phone"), "the new account's sign-in")
        screenshot("101-add-account")
        tap(By.desc("Cancel adding account"))
        waitFor(By.text("Material Design"), "the first account's chats again")

        // Signed into, as the demo's second account.
        awaitNoHeadsUp()
        tap(By.text("Profile"))
        scrollDownTo(By.text("Add account"))
        tap(By.text("Add account"))
        waitFor(By.text("Your phone"), "the new account's sign-in")
        type("+15550100100")
        tap(By.text("Continue"))
        waitFor(By.text("Enter code"), "the second account's code screen")
        type("12345")
        waitFor(By.text("Material Design"), "the second account's chats")
        awaitNoHeadsUp()
        tap(By.text("Profile"))
        waitFor(By.text("Robin Material"), "the second account's profile")
        scrollDownTo(By.text("You Expressive"))
        screenshot("101b-accounts")

        // Over to the first and back.
        tap(By.text("You Expressive"))
        waitFor(By.text("Material Design"), "the first account's chats")
        awaitNoHeadsUp()
        tap(By.text("Profile"))
        waitFor(By.text("Set photo"), "the first account's profile")
        scrollDownTo(By.text("Robin Material"))
        tap(By.text("Robin Material"))
        waitFor(By.text("Material Design"), "the second account's chats again")

        // Signed out of: off the phone, and back on the first account.
        awaitNoHeadsUp()
        tap(By.text("Settings"))
        waitFor(By.text("Appearance"), "the settings")
        val logOut = By.text("Log out")
        scrollDownTo(logOut)
        tap(logOut)
        waitFor(By.text("Log out of Telegram?"), "the log-out question")
        device.findObjects(logOut).maxByOrNull { it.visibleBounds.centerX() }!!.click()
        waitFor(By.text("Material Design"), "the first account's chats after signing out of the second")
        awaitNoHeadsUp()
        tap(By.text("Profile"))
        waitFor(By.text("Set photo"), "the first account's profile")
        scrollDownTo(By.text("Add account"))
        assertFalse("the signed-out account is still listed", device.hasObject(By.text("Robin Material")))
    }

    /**
     * Whether [selector] leaves the screen, looking at a fresh tree each time.
     *
     * UiAutomator reads through the accessibility cache, and after the folder
     * pager changed page the cache went on holding the old page's rows — the
     * dumps showed Work's chats while the screenshot showed News — until
     * something else on screen changed. Clearing it before each look tells
     * the two apart: if the rows still come back, the app is what reports
     * them, and that would be a bug for TalkBack as well.
     */
    private fun goneAfterFreshLooks(selector: BySelector, timeout: Long): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeout
        do {
            if (Build.VERSION.SDK_INT >= 34) {
                InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
            }
            if (!device.hasObject(selector)) return true
            SystemClock.sleep(500)
        } while (SystemClock.uptimeMillis() < deadline)
        return false
    }

    /**
     * A draft: typed, left behind, marked in the chat list, and back in the
     * field on returning — what Telegram keeps on the server for every chat.
     */
    @Test
    fun aDraftStaysWithItsChat() {
        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")
        awaitNoHeadsUp()
        tap(By.text(GROUP_CHAT))
        waitFor(GROUP_OPEN, "the group")
        type("Half a thought")
        // Back until the list: the first press only puts the keyboard away.
        repeat(3) {
            if (device.hasObject(By.textContains("Draft:"))) return@repeat
            device.pressBack()
            device.wait(Until.hasObject(By.textContains("Draft:")), SHORT_WAIT)
        }
        waitFor(By.textContains("Draft: Half a thought"), "the draft in the chat list")
        screenshot("45-draft")
        tap(By.text(GROUP_CHAT))
        waitFor(By.text("Half a thought"), "the draft back in the field")
    }

    /**
     * A video sticker plays: its description appears only once a frame has
     * come out of the two VP9 decoders, so waiting for it is waiting for the
     * decoding to have worked on this device.
     */
    @Test
    fun aVideoStickerPlays() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        // By the chat's preview, not its name: "Artem" is also a story in
        // the rail above, and a tap there opened his story instead.
        scrollChatsTo(By.text("Send me the apk?"))
        tap(By.text("Send me the apk?"))
        waitFor(By.desc("😊 sticker"), "the video sticker's first frame")
        SystemClock.sleep(700)
        screenshot("46-video-sticker")
    }

    @Test
    fun formattingForwardsAndPins() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        scrollChatsTo(By.text("Kotlin Night"))
        tap(By.text("Kotlin Night"))
        waitFor(By.text("What do you reach for first?"), "the group")
        scrollBackTo(By.text("Forwarded from Android Developers"), "the forwarded message")
        screenshot("44-formatting")

        type("**bold** move")
        tap(By.desc("Send"))
        val sent = By.text("bold move")
        waitFor(sent, "the message, formatted and without its markers")
        repeat(3) {
            if (device.hasObject(By.text("Pin"))) return@repeat
            try {
                device.findObject(sent)?.longClick()
            } catch (_: StaleObjectException) {
            }
            device.wait(Until.hasObject(By.text("Pin")), SHORT_WAIT)
        }
        tap(By.text("Pin"))
        waitFor(By.text("Pinned message"), "the pinned banner")
        repeat(3) {
            if (device.hasObject(By.text("Unpin"))) return@repeat
            try {
                // The pinned banner shows the same text above the message bubble.
                device.findObjects(sent).maxByOrNull { it.visibleBounds.centerY() }?.longClick()
            } catch (_: StaleObjectException) {
            }
            device.wait(Until.hasObject(By.text("Unpin")), SHORT_WAIT)
        }
        waitFor(By.text("Unpin"), "the menu of a pinned message")
        // The quick reactions sit over the menu, with the arrow to the rest.
        waitFor(By.desc("More reactions"), "the reaction row over the menu")
        screenshot("44a-message-menu")
        // Forward is on the message's own menu, not only behind a selection.
        tap(By.text("Forward"))
        waitFor(By.text("Forward to…"), "the forward sheet for one message")
        screenshot("44b-forward-one")
        device.pressBack()
    }

    /**
     * 1.8: a message translated from its menu, and — with For geeks → More
     * in a message's menu on — repeated into the chat. The demo's
     * translator marks the text with the language it was put into.
     */
    @Test
    fun aMessageIsTranslatedAndRepeated() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        // Music an earlier test on this emulator left playing: its mini
        // player sits over the bottom of every page this test scrolls.
        if (device.hasObject(By.desc("Stop music"))) tap(By.desc("Stop music"))
        setMessageExtras()

        tap(By.text("Chats"))
        // A timed arrival in Material Design can move the menu between
        // locating Repeat and tapping it. Use a quiet conversation here.
        scrollChatsTo(By.text("Lina Park"))
        tap(By.text("Lina Park"))
        waitFor(By.desc("Emoji, GIFs and stickers"), "the conversation composer")
        type("Translate me please")
        tap(By.desc("Send"))
        val sent = By.text("Translate me please")
        waitFor(sent, "the message to translate")
        openMenuOf(sent, By.text("Translate"))
        tap(By.text("Translate"))
        waitFor(By.text(Pattern.compile("\\[\\w+] Translate me please")), "the translation")
        screenshot("87-translation")
        tap(By.text("Close"))

        openMenuOf(sent, By.text("Repeat"))
        screenshot("88-message-extras")
        tap(By.text("Repeat"))
        // The copy may come in translated — "[en] Translate me please" — when
        // the chat-translation test ran on this emulator first; it is still
        // the copy.
        val copies = By.text(Pattern.compile("(\\[\\w+] )?Translate me please"))
        val deadline = System.currentTimeMillis() + 15_000L
        while (device.findObjects(copies).size < 2 && System.currentTimeMillis() < deadline) {
            Thread.sleep(250)
        }
        if (device.findObjects(copies).size < 2) {
            screenshot("failed-waiting-for-the-repeat")
            val shown = device.findObjects(By.clazz("android.widget.TextView")).mapNotNull { it.text }.takeLast(12)
            error("the message was not repeated; on screen: $shown")
        }

        // Off again: the tests share one install, and the longer menu would
        // be in every other test's way.
        // Back until the tabs are there: the first press may only close
        // the keyboard, and "Material Design" is the chat's own title too,
        // so it cannot tell the list from the chat.
        repeat(3) {
            if (device.hasObject(By.text("Settings"))) return@repeat
            device.pressBack()
            device.wait(Until.hasObject(By.text("Settings")), SHORT_WAIT)
        }
        setMessageExtras()
    }

    /**
     * 2.0: a chat's Translate messages, turned on in its info — and back in
     * the conversation its incoming messages read translated (the demo's
     * translator marks them), then off again for the tests after.
     */
    @Test
    fun aChatIsTranslatedAsMessagesCome() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        setTranslateChats()
        tap(By.text("Chats"))
        waitFor(By.text("Material Design"), "the chat list again")
        tap(By.text("Material Design"))
        waitFor(By.text("Welcome to TelegramYou"), "the conversation")
        tap(By.text("Material Design"))
        scrollDownTo(By.text("Translate messages"))
        tap(By.text("Translate messages"))
        device.pressBack()
        waitFor(By.text(Pattern.compile("\\[\\w+] .+")), "an incoming message translated")
        screenshot("92-chat-translated")
        // Off again, chat and switch both, for the tests after this one.
        tap(By.text("Material Design"))
        scrollDownTo(By.text("Translate messages"))
        tap(By.text("Translate messages"))
        repeat(3) {
            if (device.hasObject(By.text("Settings"))) return@repeat
            device.pressBack()
            device.wait(Until.hasObject(By.text("Settings")), SHORT_WAIT)
        }
        setTranslateChats()
    }

    /** Settings → For geeks → Translate chats, flipped. */
    private fun setTranslateChats() {
        tap(By.text("Settings"))
        waitFor(By.text("Appearance"), "the settings")
        scrollSettingsTo(By.text("For geeks"))
        tap(By.text("For geeks"))
        scrollDownTo(By.text("Translate chats"))
        tap(By.text("Translate chats"))
        device.pressBack()
        waitFor(By.text("For geeks"), "the settings again")
    }

    /**
     * 2.0: Settings → Notifications — the three kinds of chat, and a switch
     * that greys out the two under it when notifications are turned off.
     */
    @Test
    fun notificationDefaultsAreSetByKindOfChat() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        // Android's own side of the same three kinds (2.1): a channel each.
        val manager = InstrumentationRegistry.getInstrumentation().targetContext
            .getSystemService(NotificationManager::class.java)
        for (id in listOf("telegram_messages", "telegram_messages_groups", "telegram_messages_channels")) {
            assertTrue("no notification channel $id", manager.getNotificationChannel(id) != null)
        }
        tap(By.text("Settings"))
        waitFor(By.text("Appearance"), "the settings")
        tap(By.text("Notifications"))
        waitFor(By.text("Private chats"), "the notification defaults")
        waitFor(By.text("Groups"), "the groups' defaults")
        tap(By.text("Messages from one person"))
        waitFor(By.text("Off for private chats"), "private chats' notifications off")
        screenshot("91-notification-defaults")
        tap(By.text("Off for private chats"))
        waitFor(By.text("Messages from one person"), "private chats' notifications back on")
        device.pressBack()
        waitFor(By.text("Appearance"), "the settings again")
    }

    /**
     * 2.9.2: a video and a photo posted with nothing written on them, with
     * comments and reactions under each. Those used to lose their bubble,
     * and the comments row and the reactions were drawn straight over the
     * conversation and the next post; the bubble stays now. The picture is
     * for a person to judge; this proves the posts and their rows arrive.
     */
    @Test
    fun aChannelsUncaptionedMediaKeepsItsRowsInABubble() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        scrollChatsTo(By.text("TelegramYou News"))
        tap(By.text("TelegramYou News"))
        waitFor(By.text("3 comments"), "the channel")
        scrollBackTo(By.text("2 comments"), "the video post's comments")
        // No caption under either: "🎬 Video" is what an untitled one is called.
        assertFalse("the video drew its placeholder as a caption", device.hasObject(By.text("🎬 Video")))
        assertFalse("the photo drew its placeholder as a caption", device.hasObject(By.text("🖼 Photo")))
        screenshot("103-channel-media")
    }

    /**
     * 2.9.2: a photo's long caption in the viewer sits on a band along the
     * foot, three lines until tapped open, and opened it dims the photo —
     * it used to run over the whole picture in white. Back shuts it before
     * it shuts the viewer.
     */
    @Test
    fun aLongCaptionInTheViewerFoldsAway() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        scrollChatsTo(By.text("TelegramYou News"))
        tap(By.text("TelegramYou News"))
        waitFor(By.text("3 comments"), "the channel")
        val photo = By.desc(LONG_CAPTION)
        scrollBackTo(photo, "the photo with a long caption")
        // The first visible sliver can sit behind the sticky date chip.
        // Bring the picture below it before tapping, rather than opening
        // the date picker at the sliver's centre.
        device.findObject(By.scrollable(true))?.scroll(Direction.UP, 0.25f)
        device.waitForIdle(IDLE_TIMEOUT)
        tap(photo)
        waitFor(By.desc("Close"), "the viewer")
        SystemClock.sleep(600)
        screenshot("104-viewer-caption")
        // The viewer's own, at the foot of the screen: the bubble's is under it.
        device.findObjects(By.text(LONG_CAPTION)).maxByOrNull { it.visibleBounds.bottom }!!.click()
        device.waitForIdle(IDLE_TIMEOUT)
        SystemClock.sleep(600)
        screenshot("104b-viewer-caption-open")
        device.pressBack()
        device.waitForIdle(IDLE_TIMEOUT)
        assertTrue("Back closed the viewer instead of the caption", device.hasObject(By.desc("Close")))
        device.pressBack()
        // Back on the channel where it was, scrolled up to the photo.
        waitFor(By.desc(LONG_CAPTION), "the channel again")
        assertFalse("the viewer stayed open", device.hasObject(By.desc("Close")))
    }

    /**
     * 2.0: a channel post's comments — the count under the post, the thread
     * opened from it with the comments already there, one written, and the
     * count gone up when back on the channel.
     */
    @Test
    fun aChannelPostsCommentsOpenAndTakeOne() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        scrollChatsTo(By.text("TelegramYou News"))
        tap(By.text("TelegramYou News"))
        waitFor(By.text("3 comments"), "the comments under the post")
        // Read, not written in (2.4): no composer in a channel this
        // account does not post to, but Mute or Unmute in its place — its
        // comments below still have one. Muted in the demo; unmuted and
        // muted again, so it is left as it was found.
        assertFalse(
            "a channel this account only reads has a composer",
            device.hasObject(By.clazz("android.widget.EditText"))
        )
        tap(By.text("Unmute"))
        waitFor(By.text("Mute"), "the channel unmuted")
        screenshot("102-channel-footer")
        tap(By.text("Mute"))
        waitFor(By.text("Unmute"), "the channel muted again")
        tap(By.text("3 comments"))
        waitFor(By.text("Finally, comments!"), "the comments in their thread")
        waitFor(By.text("Comments"), "the thread's header")
        // The post itself above its comments, as the official client has it
        // (2.0.3).
        waitFor(By.textStartsWith("TelegramYou 2.0 is on its way"), "the post at the top of its thread")
        screenshot("90-comments")
        type("Count me in")
        tap(By.desc("Send"))
        waitFor(By.text("Count me in"), "the comment just written")
        device.pressBack()
        if (!device.wait(Until.hasObject(By.text("4 comments")), SHORT_WAIT)) device.pressBack()
        waitFor(By.text("4 comments"), "the post counting the new comment")

        // A post nobody has commented on yet opens too — onto itself, with
        // the field under it for the first comment (2.0.3: it used to open
        // onto nothing).
        tap(By.text("Leave a comment"))
        waitFor(By.text("Comments"), "the empty thread's header")
        waitFor(By.text("Which screen should be redesigned next?"), "the post in its empty thread")
        screenshot("90b-comments-empty")
        backTo(By.text("4 comments"), "the channel again")
    }

    /**
     * 2.1: something shared from another app. With the app itself chosen in
     * the share sheet, a list asks which chat; through a chat's own Direct
     * Share target, that chat opens with the words already in its composer,
     * to be sent or not — never sent unseen.
     */
    @Test
    fun somethingSharedLandsInAComposer() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun share(text: String, chatId: Long?) = Intent(Intent.ACTION_SEND)
            .setClassName(context.packageName, "com.telegramyou.app.MainActivity")
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
            .apply { chatId?.let { putExtra("android.intent.extra.shortcut.ID", "chat_$it") } }
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        context.startActivity(share("Shared from elsewhere", chatId = null))
        waitFor(By.text("Share to…"), "the chat picker for a share")
        screenshot("96-share-to")
        // Back until it goes: the first may only put the search's keyboard away.
        repeat(3) {
            if (!device.hasObject(By.text("Share to…"))) return@repeat
            device.pressBack()
            device.wait(Until.gone(By.text("Share to…")), SHORT_WAIT)
        }
        assertFalse("the picker stayed", device.hasObject(By.text("Share to…")))

        context.startActivity(share("Shared into Saved Messages", chatId = SAVED_MESSAGES_ID))
        val field = By.clazz("android.widget.EditText").text("Shared into Saved Messages")
        waitFor(field, "the shared words in Saved Messages' composer")
        screenshot("96b-shared-into-chat")
        // Not left as a draft for the tests after this one to find.
        device.findObject(field)?.text = ""
    }

    /**
     * 2.1: a conversation's bubble — the screen Android floats for one chat.
     * Started here as its notification would start it: the chat, alone, and
     * Back leaves it rather than going on to the chat list behind.
     */
    @Test
    fun aBubbleIsOneChatAndBackFoldsIt() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = context.applicationContext as TelegramYouApp
        val notificationId = PostedNotifications.notificationId(1L, app.accounts.activeId)
        val manager = context.getSystemService(NotificationManager::class.java)
        // A real system bubble depends on its notification staying alive.
        // Launching only the activity used to miss its immediate cancellation.
        manager.notify(notificationId, NotificationCompat.Builder(context, TelegramYouApp.CHANNEL_MESSAGES)
            .setSmallIcon(com.telegramyou.app.R.drawable.ic_launcher_foreground)
            .setContentTitle("Bubble notification regression")
            .setSilent(true)
            .build())
        try {
            // Posting a notification crosses into system_server. It may not
            // have reached the active list when notify() returns.
            val deadline = SystemClock.uptimeMillis() + 3_000L
            while (manager.activeNotifications.none { it.id == notificationId } && SystemClock.uptimeMillis() < deadline) {
                SystemClock.sleep(50)
            }
            assertTrue("the supporting notification was not posted", manager.activeNotifications.any { it.id == notificationId })
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setClassName(context.packageName, "com.telegramyou.app.BubbleActivity")
                    .putExtra("com.telegramyou.app.EXTRA_CHAT_ID", 1L)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            )
            waitFor(By.text("Welcome to TelegramYou"), "the chat in its bubble's screen")
            assertTrue("the bubble's activity is not in front", bubbleInFront())
            assertTrue(
                "opening the bubble cancelled the notification that keeps it alive",
                manager.activeNotifications.any { it.id == notificationId }
            )
            screenshot("97-bubble-chat")
            // Back until it has gone — past the keyboard, if the field took
            // focus. Had the chat had Home under it, Back would land there and
            // the bubble's activity would still be in front.
            repeat(3) {
                if (!bubbleInFront()) return@repeat
                device.pressBack()
                SystemClock.sleep(SETTLE_MS * 2)
            }
            assertFalse("Back from the bubble's chat went somewhere else in it", bubbleInFront())
        } finally {
            manager.cancel(notificationId)
        }
    }

    /** Whether the bubble's activity is the one resumed. */
    private fun bubbleInFront(): Boolean {
        var front = false
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            front = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)
                .any { it is BubbleActivity }
        }
        return front
    }

    /**
     * 1.9: a text longer than Telegram takes in one message is sent as
     * several, cut between words, rather than refused as "too long".
     */
    @Test
    fun aLongMessageIsSentInParts() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Material Design"))
        waitFor(By.text("Welcome to TelegramYou"), "the conversation")
        val long = "Part one " + "and then some more words ".repeat(190) + "the very end"
        type(long)
        // The field grown to its five lines: the plus, the smiley and the
        // camera stay down by the last of them (2.0.3).
        screenshot("89a-long-message-typed")
        tap(By.desc("Send"))
        val tail = By.textEndsWith("the very end")
        waitFor(tail, "the last part of the long message")
        val last = device.findObject(tail).text
        screenshot("89-long-message")
        assertTrue("the last part is the whole text: ${last.length}", last.length < long.length)
        assertTrue("the last part is over the limit: ${last.length}", last.length <= 4096)
    }

    /**
     * An inline bot and a Mini App (2.0). "@expressive mo" in the composer
     * brings the bot's answers over it, and the one tapped is sent. The
     * Build Bot's Mini App button opens its page, which sets up its main
     * button through the bridge — the button appearing is the proof the
     * page reached the client — and pressing it has the page close itself
     * through the bridge the other way.
     */
    @Test
    fun anInlineBotAnswersAndAMiniAppOpens() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Material Design"))
        waitFor(By.text("Welcome to TelegramYou"), "the conversation")
        type("@expressive mo")
        waitFor(By.text("Motion scheme"), "the inline bot's answer")
        screenshot("93-inline-bot")
        tap(By.text("Motion scheme"))
        waitFor(By.textStartsWith("Motion scheme — "), "the answer sent")

        backTo(By.text("Chats"), "the chat list again")
        // Music left playing by a test before this one puts the mini player
        // where the drag that scrolls the list starts, and the list never
        // moved; stopped first.
        if (device.hasObject(By.desc("Stop music"))) tap(By.desc("Stop music"))
        scrollChatsTo(By.text("Build Bot"))
        tap(By.text("Build Bot"))
        waitFor(By.text("Open builds"), "the Mini App button")
        tap(By.text("Open builds"))
        waitFor(By.text("Done"), "the Mini App's main button, set up by the page")
        // The page paints a moment after it has spoken.
        SystemClock.sleep(1_000)
        screenshot("94-mini-app")
        tap(By.text("Done"))
        assertTrue(
            "the Mini App closed itself",
            device.wait(Until.gone(By.text("Done")), STEP_TIMEOUT)
        )
        waitFor(By.text("Open builds"), "the bot's chat again")
    }

    /** Settings → For geeks → More in a message's menu, flipped. */
    private fun setMessageExtras() {
        tap(By.text("Settings"))
        waitFor(By.text("Appearance"), "the settings")
        scrollSettingsTo(By.text("For geeks"))
        tap(By.text("For geeks"))
        scrollDownTo(By.text("More in a message's menu"))
        tap(By.text("More in a message's menu"))
        device.pressBack()
        waitFor(By.text("For geeks"), "the settings again")
    }

    /** Long-presses [message] until its menu shows [item]. */
    private fun openMenuOf(message: BySelector, item: BySelector) {
        repeat(3) {
            if (device.hasObject(item)) return
            try {
                device.findObjects(message).lastOrNull()?.longClick()
            } catch (_: StaleObjectException) {
            }
            device.wait(Until.hasObject(item), SHORT_WAIT)
        }
        waitFor(item, "the message's menu")
    }

    /**
     * The home screen's widgets with the demo's chats in them (2.2): the
     * chats, the player as a card and as a row with music playing, and the
     * contact photo — set up on the way, as a launcher has it set up when it
     * is placed. Shown on WidgetBoard, the debug builds' stand-in home
     * screen. Pictures for a person to judge; WidgetTest, which the Release
     * check runs against the release, is the assertion that each draws.
     */
    @Test
    fun widgetsOnAHomeScreen() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val app = context.applicationContext as TelegramYouApp
        instrumentation.runOnMainSync { app.music.playSaved(SAVED_MESSAGES_ID) }
        device.executeShellCommand("appwidget grantbind --package ${context.packageName} --user 0")
        val manager = AppWidgetManager.getInstance(context)
        val host = AppWidgetHost(context, WIDGET_HOST_ID)
        val bound = mutableListOf<Int>()
        fun bind(receiver: String): Int = host.allocateAppWidgetId().also { id ->
            bound += id
            val provider = ComponentName(context.packageName, "com.telegramyou.app.widgets.$receiver")
            assertTrue("Could not bind $receiver", manager.bindAppWidgetIdIfAllowed(id, provider))
        }
        try {
            val chats = bind("RecentChatsWidgetReceiver")
            val card = bind("NowPlayingWidgetReceiver")
            val row = bind("NowPlayingWidgetReceiver")
            val person = bind("PersonWidgetReceiver")
            context.startActivity(PersonWidget.setupIntent(context, person))
            waitFor(By.text("Photo on the home screen"), "the contact photo's setup")
            tap(By.text("Lina Park"))
            tap(By.desc("Clover"))
            screenshot("99a-contact-photo-setup")
            tap(By.text("Add to home screen"))
            device.wait(Until.gone(By.text("Photo on the home screen")), STEP_TIMEOUT)
            context.startActivity(
                Intent()
                    .setClassName(context, "com.telegramyou.app.WidgetBoard")
                    .putExtra("host", WIDGET_HOST_ID)
                    .putExtra("ids", intArrayOf(chats, card, row, person))
                    .putExtra("heights", intArrayOf(300, 150, 72, 170))
                    .putExtra("widths", intArrayOf(0, 0, 0, 170))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            waitFor(By.desc("Widget board"), "the stand-in home screen")
            waitFor(By.text("Lina Park"), "the chats widget's list")
            device.wait(Until.hasObject(By.desc("Pause")), STEP_TIMEOUT)
            screenshot("99b-widgets")
            device.pressBack()
        } finally {
            instrumentation.runOnMainSync { bound.forEach(host::deleteAppWidgetId) }
            instrumentation.runOnMainSync { if (app.music.state.value.isPlaying) app.music.toggle() }
        }
    }

    /**
     * The music library, switched on under For geeks and reached from My
     * music: its front page, an album — four tracks posted together — and
     * that album played from its first track as posted.
     */
    @Test
    fun theMusicLibraryPlaysAnAlbum() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Settings"))
        waitFor(By.text("Appearance"), "the settings")
        scrollSettingsTo(By.text("For geeks"))
        tap(By.text("For geeks"))
        scrollDownTo(By.text("Music library"))
        tap(By.text("Music library"))
        device.pressBack()
        waitFor(By.text("For geeks"), "the settings again")
        tap(By.text("Chats"))
        waitFor(By.text("Material Design"), "the chat list again")
        // With the library on, it is a tab of its own, and Saved Messages —
        // where a person keeps their music — leads its front page.
        tap(By.text("Music"))
        waitFor(By.text("Saved Messages"), "Saved Messages first in the library")
        waitFor(By.text("Just arrived"), "the library's front page")
        screenshot("84-library")
        // Scrolled, for how the large title folds; then each page, for how
        // they look — pictures for a person to judge, not assertions.
        dragList(0.75, 0.3)
        screenshot("84b-library-scrolled")
        dragList(0.3, 0.75)
        tap(By.text("Playlists"))
        waitFor(By.text("Saved Messages"), "the playlists")
        screenshot("84c-library-playlists")
        tap(By.text("Artists"))
        waitFor(By.text("Shape Shifters"), "the artists")
        screenshot("84d-library-artists")
        tap(By.text("Tracks"))
        waitFor(By.text("Morning Light"), "the tracks")
        screenshot("84e-library-tracks")
        tap(By.text("Albums"))
        tap(By.text("Shape Shifters"))
        waitFor(By.textStartsWith("Album · 4 tracks"), "the album's page")
        screenshot("85-album")
        tap(By.text("Play"))
        waitFor(By.desc("Now playing: Wavy Line"), "the album from its first track")
        // Back on the tab, with the mini player at its foot.
        device.pressBack()
        waitFor(By.text("Albums"), "the library's tabs again")
        screenshot("85b-library-playing")
        // Scrolled: the tabs take the bar's scrolled colour with it, and the
        // page runs on under the mini player rather than stopping above it
        // (1.6.9). Pictures for a person to judge, not assertions.
        dragList(0.75, 0.3)
        screenshot("85c-library-playing-scrolled")
        // The chats run on under it too, with no band of background round it.
        tap(By.text("Chats"))
        waitFor(By.text("Material Design"), "the chat list with the mini player")
        dragList(0.75, 0.45)
        screenshot("85d-chats-playing")
        // With the mini player at the top, it takes the head's colour as well.
        setMiniPlayerOnTop()
        tap(By.text("Music"))
        waitFor(By.text("Albums"), "the library's tabs with the mini player on top")
        dragList(0.75, 0.3)
        screenshot("85e-library-player-on-top")

        // Off again: the tests share one install, and with the library on
        // "My music" opens the library instead of the list another test
        // expects. Stopped first, so no music runs into the next test — if
        // the album has not already played out on a slow emulator.
        if (device.hasObject(By.desc("Stop music"))) tap(By.desc("Stop music"))
        setMiniPlayerOnTop()
        scrollSettingsTo(By.text("For geeks"))
        tap(By.text("For geeks"))
        scrollDownTo(By.text("Music library"))
        tap(By.text("Music library"))
        device.pressBack()
        waitFor(By.text("For geeks"), "the settings again")
    }

    /**
     * Voice messages as a run and as the app's: two of Lina's in a row play
     * one after the other, the speed changes from the bar, and the bar — and
     * the voice — stay when the chat is left, until stopped there.
     */
    @Test
    fun voiceMessagesPlayInARowAndOutliveTheChat() {
        signIn()
        waitFor(By.text("Lina Park"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Lina Park"))
        scrollBackTo(By.desc("Play voice message"), "Lina's voice messages")
        // Scrolling up, the second of the two comes into view first; both
        // on screen, and the upper one tapped, so there is one to follow.
        repeat(4) {
            if (device.findObjects(By.desc("Play voice message")).size >= 2) return@repeat
            dragList(0.4, 0.6)
        }
        tapTopmost(By.desc("Play voice message"))
        waitFor(By.text("Voice message · 1 more"), "the bar saying another follows")
        tap(By.desc("Voice speed 1×"))
        waitFor(By.desc("Voice speed 1.5×"), "the speed changed from the bar")
        screenshot("83-voice-bar")
        // The first ends by itself — twelve seconds at 1.5× — and the
        // second follows with nothing more to come.
        assertTrue(
            "the second voice message did not follow the first",
            device.wait(Until.hasObject(By.text("Voice message")), 30_000)
        )
        // Paused from the bar, so it is still there to be seen from the chat
        // list: eight seconds at 1.5× can run out on the way back to it.
        tap(By.desc("Pause the voice bar"))
        waitFor(By.desc("Resume the voice bar"), "the voice message paused")
        backTo(By.text("Material Design"), "the chat list")
        waitFor(By.descStartsWith("Voice message from"), "the bar over the chat list")
        tap(By.desc("Stop voice message"))
        assertTrue(
            "the bar stayed after Stop",
            device.wait(Until.gone(By.descStartsWith("Voice message from")), STEP_TIMEOUT)
        )
    }

    /**
     * Voice to text (2.7): a voice message written down from its own
     * button, the words under it, and put away by the same button.
     */
    @Test
    fun aVoiceMessageIsWrittenDown() {
        signIn()
        waitFor(By.text("Lina Park"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Lina Park"))
        scrollBackTo(By.desc("Voice to text"), "a voice message's Voice to text")
        tapTopmost(By.desc("Voice to text"))
        // Whichever of Lina's two was topmost: both are written down in the demo.
        val words = By.text(java.util.regex.Pattern.compile(".*(tram just stopped|ten minutes late).*"))
        waitFor(words, "the voice message written down")
        screenshot("125-voice-to-text")
        // The bubble grew by the words, upwards in a list laid out from the
        // bottom, and can take its button past the top.
        val hide = By.desc("Hide text")
        if (!device.hasObject(hide)) scrollBackTo(hide, "the voice message's Hide text")
        tap(hide)
        assertTrue(
            "the words stayed after Hide text",
            device.wait(Until.gone(words), STEP_TIMEOUT)
        )
    }

    /**
     * The download manager, from the chat list's menu: a finished file and a
     * paused one, as the demo seeds them; the paused one resumed and paused
     * again from its row, the whole queue from the bar, and a finished file
     * taken off the list without being deleted.
     */
    @Test
    fun downloadsArePausedResumedAndCleared() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.desc("More"))
        tap(By.text("Downloads"))
        waitFor(By.text("Expressive-guidelines.pdf"), "a paused download")
        waitFor(By.textStartsWith("Paused"), "the paused one saying so")
        waitFor(By.text("release-notes.txt"), "a finished download")
        screenshot("82-downloads")

        tap(By.desc("Resume Expressive-guidelines.pdf"))
        waitFor(By.desc("Pause Expressive-guidelines.pdf"), "the download running again")
        tap(By.desc("Pause Expressive-guidelines.pdf"))
        waitFor(By.desc("Resume Expressive-guidelines.pdf"), "the download paused again")
        // Everything paused: the bar offers to resume the lot, then to pause it.
        tap(By.desc("Resume all"))
        waitFor(By.desc("Pause all"), "the queue running")
        tap(By.desc("Pause all"))
        waitFor(By.desc("Resume all"), "the queue paused")

        tap(By.desc("More for release-notes.txt"))
        waitFor(By.text("Delete from phone"), "deleting offered apart from removing")
        tap(By.text("Remove from list"))
        waitFor(By.textStartsWith("Taken off the list"), "said to be still on the phone")
        assertTrue(
            "the finished file stayed on the list",
            device.wait(Until.gone(By.text("release-notes.txt")), STEP_TIMEOUT)
        )
    }

    /**
     * Listening through a music channel: a track tapped plays in the app's
     * player; the mini player follows; the full player opens from it; its
     * queue is the channel's whole music and another track starts from it
     * without the list moving; and Stop takes the mini player away.
     */
    @Test
    fun musicPlaysThroughAChannel() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        scrollChatsTo(By.text(MUSIC_CHANNEL))
        tap(By.text(MUSIC_CHANNEL))
        waitFor(By.desc("Play Morning Light"), "the newest track")
        tap(By.desc("Play Morning Light"))
        waitFor(By.desc("Now playing: Morning Light"), "the mini player")
        screenshot("77-mini-player")
        // And the system's own player, in the shade — which 1.6.3 to 1.6.5
        // never had, because the session was not the service's (see
        // PlaybackService). Looked for in System UI only: the app's own
        // mini player says the same under the shade. By the channel's
        // performers rather than one title: a twelve-second track can end
        // while the shade comes down, and the next one is as good a proof.
        device.openNotification()
        assertTrue(
            "the music is not in the shade's player",
            device.wait(
                Until.hasObject(By.pkg(SYSTEM_UI).text(Pattern.compile(".*(Tonal Collective|Shape Shifters|Material Sound).*"))),
                STEP_TIMEOUT
            )
        )
        screenshot("77b-shade-player")
        device.pressBack()
        device.waitForIdle(IDLE_TIMEOUT)

        // Whatever is playing by now: a twelve-second track can have ended
        // and handed over to the next while the shade was open.
        tap(By.descStartsWith("Now playing"))
        waitFor(By.text("Sleep timer"), "the full player")
        waitFor(By.desc("Pause"), "the track playing")
        // Each track round and round from here, before one is picked from
        // the queue: the demo's are twelve seconds long, and the one picked
        // is saved and looked for again later, by which time it would have
        // ended and handed over. Set this late, it once caught the queue
        // passing through Repeat all and wrapping round to another track.
        tap(By.desc("Repeat off"))
        tap(By.desc("Repeat all"))
        waitFor(By.desc("Repeat one"), "the track on repeat")
        screenshot("78-player")

        // Share hands the track to Android's share sheet (1.7): the app
        // leaves the foreground for it, and Back returns to the player.
        tap(By.desc("More"))
        tap(By.text("Share"))
        val app = InstrumentationRegistry.getInstrumentation().targetContext.packageName
        val sheetBy = SystemClock.uptimeMillis() + STEP_TIMEOUT
        while (SystemClock.uptimeMillis() < sheetBy && device.currentPackageName == app) {
            SystemClock.sleep(200)
        }
        screenshot("78c-player-share")
        assertTrue("Share opened nothing", device.currentPackageName != app)
        device.pressBack()
        waitFor(By.text("Queue"), "the player after sharing")

        tap(By.text("Queue"))
        waitFor(By.textContains("12 tracks"), "the channel's whole music in the queue")
        // The oldest track is at the far end of the queue: found by its
        // search rather than by scrolling to it.
        type("Tonal")
        waitFor(By.text("Tonal Spot"), "the queue searched")
        // The keyboard down first: up, it can stand over the row found, and
        // the tap landed on its comma key — "Tonal," and nothing played.
        hideKeyboard()
        tap(By.text("Tonal Spot"))
        // The queue stays open; the new track is the one playing.
        waitFor(By.desc("Playing"), "the new track marked playing in the queue")
        screenshot("79-queue")
        // Back past the keyboard, then the sheet — until the sheet has
        // gone, not a fixed number of times: it once stayed up after three,
        // and the player's track was then "found" in the queue's own list,
        // which the test went on to drive as if it were the player.
        val queueSheet = By.textContains("12 tracks")
        repeat(5) {
            if (!device.hasObject(queueSheet)) return@repeat
            device.pressBack()
            device.wait(Until.gone(queueSheet), SHORT_WAIT)
        }
        assertTrue("the queue stayed up", device.wait(Until.gone(queueSheet), STEP_TIMEOUT))
        waitFor(By.text("Tonal Spot"), "the player on the new track")

        // Three ways through the queue, from one button's menu.
        tap(By.desc("Order: In order"))
        waitFor(By.text("Reversed"), "the order menu")
        screenshot("78b-order")
        tap(By.text("Reversed"))
        waitFor(By.desc("Order: Reversed"), "the queue reversed")

        // Kept in Saved Messages, which then plays as the queue — the same
        // track, carrying on — and a sleep timer for the end of the track.
        tap(By.desc("More"))
        tap(By.text("Save to Saved Messages"))
        waitFor(By.text("Saved to Saved Messages"), "the track saved")
        tap(By.text("Play saved"))
        waitFor(By.text("Saved Messages"), "the player on Saved Messages' music")
        waitFor(By.text("Tonal Spot"), "the saved track playing")
        // Fifteen minutes rather than the end of the track: the demo's track
        // is twelve seconds long, and by now it can have ended, taking an
        // end-of-track timer with it before the chip could be seen.
        tap(By.text("Sleep timer"))
        tap(By.text("15 minutes"))
        waitFor(By.text("Sleep timer: 15 minutes"), "the sleep timer set")

        // Closed by pulling it down from the cover, not by the arrow at the
        // top: the reach a one-handed phone asked for.
        dragList(0.3, 0.8)
        waitFor(By.desc("Now playing: Tonal Spot"), "the mini player on the new track")
        // The cross stops it. A sideways swipe did too in 1.6.8, and went
        // for missing more often than it landed on a phone.
        tap(By.desc("Stop music"))
        // Looked for fresh, as waitFor looks: through UiAutomator's cache
        // a mini player that had changed stayed "there" for twenty seconds.
        val stopBy = SystemClock.uptimeMillis() + STEP_TIMEOUT
        var gone = false
        while (!gone && SystemClock.uptimeMillis() < stopBy) {
            if (Build.VERSION.SDK_INT >= 34) {
                InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
            }
            gone = !device.hasObject(By.descStartsWith("Now playing"))
            if (!gone) SystemClock.sleep(300)
        }
        if (!gone) screenshot("failed-stopping-the-mini-player")
        assertTrue("the mini player stayed after Stop", gone)

        // Every chat's music in one place, from the chat list's menu. The
        // bottom bar's Chats, not a chat's name: the list comes back scrolled
        // to the channel, low down, with the top chats out of view.
        backTo(By.text("Chats"), "the chat list")
        // The list comes back scrolled to where the channel was, low down,
        // with the collapsing header — and its menu — scrolled away above.
        repeat(4) {
            if (device.wait(Until.hasObject(By.desc("More")), SHORT_WAIT)) return@repeat
            try {
                device.findObjects(By.scrollable(true))
                    .maxByOrNull { it.visibleBounds.height() }
                    ?.scroll(Direction.UP, 0.8f)
            } catch (_: StaleObjectException) {
            }
        }
        tap(By.desc("More"))
        tap(By.text("My music"))
        waitFor(By.text("Morning Light"), "the channel's tracks in My music")
        waitFor(By.textContains("from Material Sound"), "where each came from")
        screenshot("80-my-music")
        tap(By.desc("Play Morning Light"))
        waitFor(By.desc("Now playing: Morning Light"), "the mini player over My music")

        // And from search, on its Music tab.
        device.pressBack()
        tap(By.text("Search"))
        waitFor(By.clazz("android.widget.EditText").focused(true), "the search field")
        type("Tonal")
        // The fifth tab: past the edge on a phone until the row scrolls.
        repeat(4) {
            if (device.wait(Until.hasObject(By.text("Music")), SHORT_WAIT)) return@repeat
            try {
                device.findObjects(By.scrollable(true))
                    .minByOrNull { it.visibleBounds.height() }
                    ?.scroll(Direction.RIGHT, 0.8f)
            } catch (_: StaleObjectException) {
            }
        }
        tap(By.text("Music"))
        waitFor(By.textContains("from Material Sound"), "a track found in every chat's music")
        screenshot("81-search-music")
        tap(By.desc("Play Tonal Spot"))
        // The mini player is at the foot of the page since 1.6.7, under the
        // keyboard while there is one: the keyboard goes down first. Back
        // only while it is up — without it, Back clears the query.
        if (device.executeShellCommand("dumpsys input_method").contains("mInputShown=true")) {
            device.pressBack()
        }
        waitFor(By.desc("Now playing: Tonal Spot"), "the mini player under search")
    }

    @Test
    fun connectingTitleOpensProxyAndRecovers() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp
        val locales = if (Build.VERSION.SDK_INT >= 33) app.getSystemService(android.app.LocaleManager::class.java) else null
        val originalLocales = if (Build.VERSION.SDK_INT >= 33) locales?.applicationLocales else null
        val originalTheme = app.appearance.settings.value.theme
        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")
        try {
            app.appearance.setTheme(com.telegramyou.app.settings.ThemeChoice.Dark)
            tap(By.desc("More"))
            waitFor(By.text("Light theme"), "the home page using dark colours")
            device.pressBack()
            app.demoClient?.simulateConnection(false, waitingForNetwork = true)
            waitFor(By.text("Waiting for network…"), "the offline home title")
            screenshot("162-waiting-for-network")
            tap(By.text("Waiting for network…"))
            waitFor(By.text(Pattern.compile("Add proxy|Use proxy")), "proxies from the offline title")
            device.pressBack()
            waitFor(By.text("Waiting for network…"), "the offline state retained on return")
            app.demoClient?.simulateConnection(false)
            waitFor(By.text("Connecting…"), "the connection state in the home title")
            screenshot("154-connecting")
            tap(By.text("Connecting…"))
            waitFor(By.text(Pattern.compile("Add proxy|Use proxy")), "the proxy page from the connection title")
            screenshot("155-proxy-dark")
            app.demoClient?.simulateConnection(true)
            device.pressBack()
            waitFor(By.text("TelegramYou"), "the recovered connection title")
            app.appearance.setTheme(com.telegramyou.app.settings.ThemeChoice.Light)
            tap(By.desc("More"))
            waitFor(By.text("Dark theme"), "the home page using light colours")
            tap(By.text("Proxy"))
            waitFor(By.text(Pattern.compile("Add proxy|Use proxy")), "the light proxy page")
            screenshot("156-proxy-light")
            device.pressBack()
            app.appearance.setTheme(com.telegramyou.app.settings.ThemeChoice.Dark)
            tap(By.desc("More"))
            waitFor(By.text("Light theme"), "dark colours restored before changing language")
            device.pressBack()
            if (Build.VERSION.SDK_INT >= 33 && locales != null) {
                app.demoClient?.simulateConnection(false)
                locales.applicationLocales = android.os.LocaleList.forLanguageTags("ru")
                waitFor(By.text("Подключение…"), "the Russian connection title")
                app.demoClient?.simulateConnection(false, waitingForNetwork = true)
                waitFor(By.text("Ожидание сети…"), "the Russian offline title")
                tap(By.text("Ожидание сети…"))
                waitFor(By.text(Pattern.compile("Добавить прокси|Использовать прокси")), "the Russian proxy controls")
                screenshot("161-proxy-russian")
                locales.applicationLocales = originalLocales ?: android.os.LocaleList.getEmptyLocaleList()
                waitFor(By.text(Pattern.compile("Add proxy|Use proxy")), "the original app language restored")
            }
        } finally {
            app.demoClient?.simulateConnection(true)
            app.appearance.setTheme(originalTheme)
            if (Build.VERSION.SDK_INT >= 33 && locales != null) {
                locales.applicationLocales = originalLocales ?: android.os.LocaleList.getEmptyLocaleList()
            }
        }
    }

    @Test
    fun ownProfileHeaderCollapsesAndKeepsItsActions() {
        signIn()
        tap(By.text("Profile"))
        waitFor(By.text("Set photo"), "the own profile")
        screenshot("151-own-profile-expanded")
        device.swipe(device.displayWidth / 2, device.displayHeight * 4 / 5,
            device.displayWidth / 2, device.displayHeight / 3, 30)
        assertTrue("the expanded status stayed in the compact header", device.wait(Until.gone(By.text("online")), STEP_TIMEOUT))
        waitFor(By.desc("QR code"), "QR still available in the compact header")
        waitFor(By.desc("More"), "the compact profile menu")
        screenshot("152-own-profile-collapsed")
        try {
            device.executeShellCommand("settings put system font_scale 1.6")
            waitFor(By.desc("QR code"), "the profile after increasing the system font")
            screenshot("152b-own-profile-large-font")
        } finally {
            device.executeShellCommand("settings put system font_scale 1.0")
        }
    }

    @Test
    fun commonGroupsReturnThroughTheContactProfile() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        // Earlier tests can create chats above Lina; find her actual row
        // instead of assuming it is still inside the first viewport.
        if (device.hasObject(By.text("All"))) tap(By.text("All"))
        scrollChatsTo(By.text("Lina Park"))
        tap(By.text("Lina Park"))
        waitFor(By.text("Message"), "Lina's conversation")
        tapTopmost(By.text("Lina Park"))
        waitFor(By.text("Info"), "Lina's profile")
        // A selected tab brings its neighbours into view as the profile's pager settles.
        for (page in listOf("Files", "Links", "GIFs")) {
            tap(By.text(page))
            waitFor(By.selected(true).hasDescendant(By.text(page)), "the selected $page profile tab")
        }
        waitFor(By.text("Common groups"), "the last profile tab")
        // The demo's shared groups follow the current chat list. Groups made
        // in other scenarios can replace Design Circle in its first page.
        val repository = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp)
            .telegramRepository
        val commonGroup = kotlinx.coroutines.runBlocking {
            val person = checkNotNull(repository.personInChat(2L))
            repository.commonGroups(person.user.id).groups.first { !it.isForum }
        }
        tap(By.text("Common groups"))
        waitFor(By.text(commonGroup.title), "a common group returned by the backend")
        screenshot("153-common-groups")
        tap(By.text(commonGroup.title))
        waitFor(By.desc("Attach"), "the group opened from common groups")
        tapTopmost(By.text(commonGroup.title))
        waitFor(By.text("Info"), "the common group's profile")
        device.pressBack()
        waitFor(By.desc("Attach"), "the common group again")
        device.pressBack()
        waitFor(By.text("Common groups"), "the same common-groups list")
        waitFor(By.text(commonGroup.title), "the group retained in that list")
        waitFor(By.selected(true).hasDescendant(By.text("Common groups")), "the retained common-groups tab")
        for (page in listOf("Links", "Files")) {
            tap(By.text(page))
            waitFor(By.selected(true).hasDescendant(By.text(page)), "the selected $page profile tab")
        }
        tap(By.text("Info"))
        waitFor(By.selected(true).hasDescendant(By.text("Info")), "the contact's own Info tab")
    }

    @Test
    fun expandedCaptionAndGlobalMediaSearchKeepTheirContext() {
        val photos = seedGallery(1)
        signIn()
        sharePhotos(photos, GROUP_CHAT_ID)
        waitFor(By.desc("Attachments, 1"), "the pending caption test's photo")
        val initial = "Part two caption regression. " + "A longer caption stays editable. ".repeat(6)
        type(initial)
        tap(By.desc("Expand caption"))
        waitFor(By.text("Caption"), "the expanded caption editor")
        val caption = "Part two caption regression. " + "The edited text survives keyboard dismissal. ".repeat(6)
        type(caption)
        device.pressBack()
        waitFor(By.text("Done"), "the editor after the keyboard is hidden")
        tap(By.text("Done"))
        waitFor(By.desc("Attachments, 1"), "the photo after closing its caption editor")
        assertEquals("closing the editor lost part of the caption", caption,
            device.findObject(By.clazz("android.widget.EditText")).text)
        screenshot("157-expanded-caption-returned")
        tap(By.desc("Send"))
        assertTrue(device.wait(Until.gone(By.descStartsWith("Attachments,")), STEP_TIMEOUT))
        backTo(By.text("Material Design"), "the chat list after sending the caption")
        waitFor(By.text("Search"), "the home navigation")
        tap(By.text("Search"))
        type("Part two caption")
        waitFor(By.text("Posts"), "the search category strip")
        val tab = device.findObject(By.text("Posts")) ?: error("the search category strip is missing")
        device.swipe(device.displayWidth * 9 / 10, tab.visibleCenter.y,
            device.displayWidth / 5, tab.visibleCenter.y, 25)
        tap(By.text("Media"))
        val mediaResult = By.textContains("Part two caption regression.")
        waitFor(mediaResult, "the caption found by the global media filter")
        screenshot("158-global-media")
        tap(mediaResult)
        waitFor(GROUP_OPEN, "the result's own conversation")
        waitFor(mediaResult, "the result in its original history")
        device.pressBack()
        waitFor(By.selected(true).hasDescendant(By.text("Media")), "the same search category after returning")
        assertEquals("the media query was reset", "Part two caption",
            device.findObject(By.clazz("android.widget.EditText")).text)
        tap(By.text("Files"))
        type("Expressive")
        waitFor(By.textContains("Expressive-guidelines.pdf"), "a document found across all chats")
        screenshot("159-global-files")
        tap(By.textContains("Expressive-guidelines.pdf"))
        waitFor(GROUP_OPEN, "the file's conversation")
        waitFor(By.text("Expressive-guidelines.pdf"), "the file's original message")
    }

    @Test
    fun videoPreviewDecodesTheLocalClip() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val clip = java.io.File(context.cacheDir, "seek-preview-check.mp4")
        context.resources.openRawResource(R.raw.demo_video).use { input -> clip.outputStream().use { input.copyTo(it) } }
        val frames = com.telegramyou.app.ui.chat.VideoPreviewFrames(context, clip.absolutePath)
        try {
            val frame = kotlinx.coroutines.runBlocking { frames.frame(2) }
            if (Build.VERSION.SDK_INT < 27) {
                assertNull("Android 8 keeps a time-only preview", frame)
            } else {
                assertTrue("the real video decoder returned no preview frame", frame != null)
                assertTrue("preview dimensions must remain bounded", frame!!.width in 1..320 && frame.height in 1..180)
            }
        } finally {
            frames.close()
            clip.delete()
        }
    }

    @Test
    fun videoScrubbingShowsItsDestinationBeforeRelease() {
        signIn()
        tap(By.text(NOTIFYING_CHAT))
        waitFor(By.textContains("ButtonGroup"), "the video conversation")
        tap(By.desc("Photos in this chat"))
        val poster = By.descContains(VIDEO_CAPTION)
        waitFor(poster, "the video in the media grid")
        tap(poster)
        waitFor(By.desc("Pause"), "the playing video")
        assertTrue("the gallery thumbnails stayed on the video",
            device.wait(Until.gone(By.descStartsWith("Item ")), STEP_TIMEOUT))
        tap(By.desc("Pause"))
        waitFor(By.desc("Play"), "the paused video")
        val bounds = device.findObject(By.desc("Video position")).visibleBounds
        val y = bounds.centerY()
        val startX = bounds.left + bounds.width() / 4
        val endX = bounds.left + bounds.width() * 3 / 4
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val downAt = SystemClock.uptimeMillis()
        fun touch(action: Int, x: Int) {
            val event = android.view.MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, x.toFloat(), y.toFloat(), 0)
            event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
            try { assertTrue(automation.injectInputEvent(event, true)) } finally { event.recycle() }
        }
        touch(android.view.MotionEvent.ACTION_DOWN, startX)
        try {
            for (step in 1..18) {
                touch(android.view.MotionEvent.ACTION_MOVE, startX + (endX - startX) * step / 18)
                SystemClock.sleep(20)
            }
            waitFor(By.descStartsWith("Video preview at "), "the destination preview while the finger is held")
            val badge = device.findObject(By.descStartsWith("Video preview at ")).visibleBounds
            assertTrue("the time badge still reserves thumbnail width", badge.width() < device.displayWidth / 3)
            screenshot("160-video-seek-preview")
        } finally {
            touch(android.view.MotionEvent.ACTION_UP, endX)
        }
        assertTrue("the scrub preview stayed open after release",
            device.wait(Until.gone(By.descStartsWith("Video preview at ")), STEP_TIMEOUT))
        waitFor(By.desc("Play"), "the video still paused after scrubbing")
        val time = device.findObject(By.textContains(" / "))?.text
        assertTrue("scrubbing did not leave the beginning of the clip: $time", time != null && !time.startsWith("0:00"))
        val edgeX = device.displayWidth * 8 / 10
        device.swipe(edgeX, device.displayHeight / 2, edgeX, device.displayHeight / 2, 130)
        waitFor(By.desc("Play"), "the video remains paused after a long press")
        val timeAfterHold = device.findObject(By.textContains(" / "))?.text
        assertEquals("a long press must not seek", time, timeAfterHold)

    }

    /** A real PDF, rather than the demo's named placeholder document. */
    private fun pdfFixture(): java.io.File {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = java.io.File(context.cacheDir, "camera/viewer-regression.pdf")
        file.parentFile!!.mkdirs()
        val pdf = android.graphics.pdf.PdfDocument()
        try {
            listOf(Color.RED, Color.GREEN, Color.BLUE).forEachIndexed { index, colour ->
                val page = pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(600, 800, index + 1).create())
                page.canvas.drawColor(colour)
                pdf.finishPage(page)
            }
            file.outputStream().use(pdf::writeTo)
        } finally { pdf.close() }
        return file
    }

    @Test
    fun pdfRendererReadsTheFirstAndLastPages() {
        val file = pdfFixture()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val reader = com.telegramyou.app.ui.chat.PdfDocument(context, file.path)
        try {
            kotlinx.coroutines.runBlocking {
                assertEquals(3, reader.dimensions().size)
                val first = reader.page(0, 320)
                val last = reader.page(2, 320)
                assertEquals(Color.RED, first.getPixel(first.width / 2, first.height / 2))
                assertEquals(Color.BLUE, last.getPixel(last.width / 2, last.height / 2))
                assertTrue(first.width.toLong() * first.height <= 2_000_000)
            }
        } finally { reader.close() }
    }

    @Test
    fun pdfOpensInsideTheClientAndRemembersItsPage() {
        val file = pdfFixture()
        signIn()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(Intent(Intent.ACTION_SEND).setClassName(context.packageName, "com.telegramyou.app.MainActivity")
            .setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra("android.intent.extra.shortcut.ID", "chat_$GROUP_CHAT_ID")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
        waitFor(By.desc("Send"), "the shared PDF waiting to be sent")
        tap(By.desc("Send"))
        val document = By.desc("Open viewer-regression.pdf")
        waitFor(document, "the sent PDF in its conversation")
        tap(document)
        waitFor(By.desc("Zoom in"), "the client's PDF viewer")
        waitFor(By.text("1 of 3"), "the first PDF page")
        tap(By.desc("Zoom in"))
        screenshot("163-pdf-viewer")
        // Small pages can leave a sliver of the preceding one on screen;
        // use the page counter, rather than a single fixed swipe distance.
        repeat(6) {
            if (!device.hasObject(By.text("3 of 3"))) {
                device.swipe(device.displayWidth / 2, device.displayHeight * 4 / 5,
                    device.displayWidth / 2, device.displayHeight / 4, 30)
                device.waitForIdle(IDLE_TIMEOUT)
            }
        }
        waitFor(By.text("3 of 3"), "the last PDF page")
        device.pressBack()
        waitFor(document, "the PDF's conversation")
        tap(document)
        waitFor(By.text("3 of 3"), "the restored PDF page")
    }

    @Test
    fun mediaMenuRepliesInItsOriginalConversation() {
        signIn()
        waitFor(By.text(NOTIFYING_CHAT), "the media's conversation on the list")
        tap(By.text(NOTIFYING_CHAT))
        waitFor(By.textContains("ButtonGroup"), "the video conversation")
        tap(By.desc("Photos in this chat"))
        waitFor(By.descContains(VIDEO_CAPTION), "the video's poster")
        tap(By.descContains(VIDEO_CAPTION))
        waitFor(By.desc("Pause"), "the video player")
        tap(By.desc("More"))
        waitFor(By.text("Share"), "permitted media actions")
        waitFor(By.text("Reply"), "reply from the media viewer")
        screenshot("164-media-menu")
        tap(By.text("Reply"))
        waitFor(By.desc("Cancel reply"), "a reply in the original chat")
        tap(By.desc("Cancel reply"))
    }

    /** A profile keeps its tabs, gallery and position in one navigation entry (3.0). */
    @Test
    fun aProfileKeepsItsMediaTabWhenReopened() {
        val photos = seedGallery(1)
        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")
        awaitNoHeadsUp()
        sharePhotos(photos, GROUP_CHAT_ID)
        waitFor(By.desc("Attachments, 1"), "the profile test's photo")
        type("Profile gallery regression")
        tap(By.desc("Send"))
        assertTrue("the test photo stayed in the composer", device.wait(Until.gone(By.descStartsWith("Attachments,")), STEP_TIMEOUT))
        tapTopmost(By.text(GROUP_CHAT))
        waitFor(By.text("Info"), "the profile information tab")
        screenshot("146-profile-info")
        tap(By.desc("View group photo"))
        waitFor(By.desc("Close"), "the group photo viewer")
        awaitPhotoScale("Photo", "Original size")
        tap(By.desc("Close"))
        waitFor(By.text("Info"), "the profile after closing the group photo")
        // Scrolling the information collapses the stock top bar. Tabs must
        // stay available without navigating to another screen.
        scrollDownTo(By.text("Shared media"))
        device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4,
            device.displayWidth / 2, device.displayHeight / 2, 20)
        tap(By.text("Media"))
        val photo = By.desc("Profile gallery regression")
        waitFor(photo, "the photo in the profile's grid")
        screenshot("147-profile-media")
        val recording = recordScreen()
        try {
            tap(photo)
            waitFor(By.desc("Close"), "the profile's media viewer")
            assertEquals("more than one cached profile page opened a viewer", 1, device.findObjects(By.desc("Close")).size)
            awaitPhotoScale("Profile gallery regression", "Original size")
            val x = (device.displayWidth * 0.3f).toInt()
            val y = device.displayHeight / 2
            doubleTapAt(x, y)
            awaitPhotoScale("Profile gallery regression", "Zoomed in")
            SystemClock.sleep(700)
            screenshot("147b-profile-viewer-zoom")
            doubleTapAt(x, y)
            awaitPhotoScale("Profile gallery regression", "Original size")
            device.pressBack()
            waitFor(photo, "the same profile grid after the viewer closes")
        } finally {
            stopRecording(recording, "150-profile-media")
        }
        tap(By.text("Files"))
        waitFor(By.text("Expressive-guidelines.pdf"), "files inside the profile")
        screenshot("148-profile-files")
        device.setOrientationLeft()
        waitFor(By.text("Expressive-guidelines.pdf"), "the profile tab after rotation")
        device.setOrientationNatural()
        waitFor(By.text("Expressive-guidelines.pdf"), "the profile tab upright again")
        device.pressBack()
        waitFor(GROUP_OPEN, "the conversation after leaving its profile")
        tapTopmost(By.text(GROUP_CHAT))
        waitFor(By.text("Expressive-guidelines.pdf"), "the restored profile files tab")
        waitFor(By.selected(true).hasDescendant(By.text("Files")), "Files still selected in this profile")
        assertFalse("the restored Files tab reopened with the expanded profile header",
            device.hasObject(By.text("42 members")))
        screenshot("149-profile-restored")
        device.pressBack()
        backTo(By.text("Material Design"), "the chat list")
        tap(By.text("Lina Park"))
        waitFor(By.text("Message"), "Lina's conversation")
        tapTopmost(By.text("Lina Park"))
        waitFor(By.selected(true).hasDescendant(By.text("Info")), "another person's own profile state")
        assertFalse("another chat inherited the group's media files", device.hasObject(By.text("Expressive-guidelines.pdf")))
    }

    /** Android rejects a second down before its minimum double-tap interval. */
    private fun doubleTapAt(x: Int, y: Int) {
        assertTrue(device.click(x, y))
        SystemClock.sleep(80)
        assertTrue(device.click(x, y))
    }

    /** Read the same image state TalkBack announces, not a pixel comparison. */
    private fun awaitPhotoScale(caption: String, expected: String) {
        if (Build.VERSION.SDK_INT < 30) return
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        fun contains(node: android.view.accessibility.AccessibilityNodeInfo?): Boolean {
            if (node == null) return false
            if (node.contentDescription?.toString() == caption && node.stateDescription?.toString() == expected) return true
            return (0 until node.childCount).any { contains(node.getChild(it)) }
        }
        val deadline = SystemClock.uptimeMillis() + STEP_TIMEOUT
        while (SystemClock.uptimeMillis() < deadline) {
            if (Build.VERSION.SDK_INT >= 34) automation.clearCache()
            if (contains(automation.rootInActiveWindow)) return
            SystemClock.sleep(150)
        }
        screenshot("failed-photo-scale")
        fail("the loaded photo never reached $expected")
    }

    /**
     * A chat's shared media, a tab per kind: its files, one of them opened in
     * whatever the phone reads it with; its links; and a tab with nothing in
     * it saying so rather than spinning.
     */
    @Test
    fun sharedMediaHasATabPerKind() {
        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")
        awaitNoHeadsUp()
        tap(By.text(GROUP_CHAT))
        waitFor(GROUP_OPEN, "the group")
        awaitNoHeadsUp()
        tapTopmost(By.text(GROUP_CHAT))
        waitFor(By.text("Info"), "the info screen")
        scrollDownTo(By.text("Shared media"))
        tap(By.text("Shared media"))
        waitFor(By.text("Files"), "the tabs")

        tap(By.text("Files"))
        waitFor(By.text("Expressive-guidelines.pdf"), "the group's files")
        screenshot("76-shared-files")
        // Opened in another app — or, on an emulator with nothing that reads
        // text, said so. Either way, not a crash, and back to the tab.
        tap(By.text("release-notes.txt"))
        SystemClock.sleep(2_500)
        screenshot("76b-file-opened")
        backTo(By.text("Expressive-guidelines.pdf"), "the files tab again")

        tap(By.text("Music"))
        waitFor(By.text("No music here yet"), "an empty tab saying so")

        // Swipe through both pages, waiting for each transition to settle.
        for (page in listOf("Voice", "Links")) {
            val selected = By.selected(true).hasDescendant(By.text(page))
            repeat(2) {
                if (device.hasObject(selected)) return@repeat
                device.swipe(
                    (device.displayWidth * 0.85).toInt(), device.displayHeight / 2,
                    (device.displayWidth * 0.15).toInt(), device.displayHeight / 2,
                    20
                )
                device.wait(Until.hasObject(selected), SHORT_WAIT)
                device.waitForIdle(IDLE_TIMEOUT)
            }
            waitFor(selected, "the selected $page tab after swiping")
        }
        waitFor(By.text("m3.material.io"), "the link Noor sent")
        screenshot("76c-shared-links")
    }

    /**
     * Running a group as its owner: a member made admin from their menu,
     * what members may do switched on the permissions screen, and a link
     * made that lasts a day and lets ten in.
     */
    @Test
    fun aGroupIsRunByItsOwner() {
        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")
        awaitNoHeadsUp()
        tap(By.text(GROUP_CHAT))
        waitFor(GROUP_OPEN, "the group")
        awaitNoHeadsUp()
        tapTopmost(By.text(GROUP_CHAT))
        waitFor(By.text("Info"), "the info screen")
        scrollDownTo(By.text("Members"))
        // Nadia is an admin, and says so by her title.
        scrollDownTo(By.text("Motion"))
        scrollDownTo(By.desc("Manage Pavel Gromov"))
        tap(By.desc("Manage Pavel Gromov"))
        tap(By.text("Make admin"))
        // His rights first, in a sheet: one more switched on, then saved.
        waitFor(By.text("Make Pavel Gromov an admin"), "the admin rights sheet")
        tap(By.text("Add new admins"))
        screenshot("70b-admin-rights")
        tap(By.text("Make admin"))
        waitFor(By.text("Pavel Gromov is an admin now"), "Pavel made an admin")
        screenshot("70-group-members")

        // The members found by name, the rest out of the list meanwhile.
        // The keyboard comes up over the results, so it goes first.
        type("orl")
        device.pressBack()
        scrollDownTo(By.text("Nadia Orlova"))
        assertTrue(
            "Pavel still listed while searching for Nadia",
            device.wait(Until.gone(By.text("Pavel Gromov")), SHORT_WAIT)
        )
        device.findObject(By.clazz("android.widget.EditText"))?.text = ""
        device.waitForIdle(IDLE_TIMEOUT)

        // Two people asked to join through a link that asks first.
        scrollBackTo(By.text("Join requests"), "the join requests row")
        tap(By.text("Join requests"))
        waitFor(By.text("Ilya Brand"), "Ilya's request")
        screenshot("72b-join-requests")
        tap(By.text("Add to group"))
        waitFor(By.textEndsWith("joined the group"), "somebody let in")
        backTo(By.text("Info"), "the info screen again")

        scrollBackTo(By.text("Permissions"), "the permissions row")
        tap(By.text("Permissions"))
        waitFor(By.text("What members can do"), "the permissions screen")
        tap(By.text("Send polls"))
        screenshot("71-group-permissions")
        backTo(By.text("Info"), "the info screen again")

        scrollBackTo(By.text("Invite links"), "the invite links row")
        tap(By.text("Invite links"))
        waitFor(By.text("Design review"), "the group's links")
        tap(By.desc("New link"))
        waitFor(By.text("New invite link"), "the new link dialog")
        tap(By.text("1 day"))
        tap(By.text("10"))
        tap(By.text("Create"))
        waitFor(By.text("Link created"), "the link made")
        screenshot("72-invite-links")
    }

    /**
     * A forum opens onto its topics, a topic onto its own messages and not
     * the others', what is written there stays there, and a topic can be
     * started.
     */
    @Test
    fun aForumOpensOnItsTopics() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        scrollChatsTo(By.text(FORUM_CHAT))
        tap(By.text(FORUM_CHAT))
        waitFor(By.desc("New topic"), "the forum's topics")
        waitFor(By.text("General"), "General among them")
        screenshot("73-forum-topics")

        tap(By.text("Releases"))
        // Not the topic's newest line, which the topic list shows too.
        waitFor(By.textContains("custom emoji and sending a location"), "the topic's messages")
        assertNull(
            "another topic's message in this one",
            device.findObject(By.textContains("keyboard opens on Android 12"))
        )
        type("Screenshots next")
        tap(By.desc("Send"))
        waitFor(By.text("Screenshots next"), "the message sent into the topic")
        screenshot("74-forum-topic")
        // Half a thought left in the field is the topic's draft, and the
        // topic list says so. Past the second the draft waits to be kept.
        type("Half a thought")
        SystemClock.sleep(1_800)

        backTo(By.desc("New topic"), "the topics again")
        waitFor(By.text("Draft: Half a thought"), "the topic's draft in the list")
        tap(By.desc("New topic"))
        waitFor(By.text("Topic name"), "the new topic dialog")
        type("Screenshots")
        tap(By.text("Create"))
        // Its menu button, not the name: "Screenshots" is also the dialog's
        // own field until the dialog has gone, and the tap that followed it
        // once found no menu yet.
        waitFor(By.desc("Manage Screenshots"), "the new topic in the list")

        // Its admin can close it from its menu.
        tap(By.desc("Manage Screenshots"))
        tap(By.text("Close topic"))
        waitFor(By.text("Screenshots is closed"), "the topic closed")
        waitFor(By.desc("Closed"), "the closed mark on it")
    }

    /**
     * A contact's birthday: the card over the chat list names Lina, whose
     * birthday the demo keeps on today; a tap writes to her, and her info
     * shows the day with her emoji status and profile colour. The cross
     * puts the card away. Your own profile shows yours.
     */
    @Test
    fun aContactsBirthdayIsOnTheListAndTheirProfile() {
        // The card given back, and the app started again to read it: the
        // chat list's state holder went with the task.
        setBirthdayCardHidden(false)
        device.pressHome()
        launchApp()
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        waitFor(By.text("It's Lina's birthday today"), "the birthday card")
        screenshot("03b-birthday-card")
        tap(By.text("It's Lina's birthday today"))
        waitFor(By.desc("GIF"), "Lina's chat, from the card")
        awaitNoHeadsUp()
        tapTopmost(By.text("Lina Park"))
        waitFor(By.text("Mobile"), "Lina's info")
        assertTrue("no emoji status on Lina's profile", device.hasObject(By.desc("Emoji status")))
        assertTrue("no profile colour on Lina's profile", device.hasObject(By.desc("Profile colour")))
        scrollDownTo(By.text("Birthday · today"))
        screenshot("48b-birthday-profile")

        backTo(By.text("Material Design"), "the chat list")
        tap(By.desc("Hide birthdays"))
        assertTrue(
            "the birthday card stayed after the cross",
            device.wait(Until.gone(By.text("It's Lina's birthday today")), STEP_TIMEOUT)
        )

        // Announced in the shade too, once: the service keeps who it posted.
        val notices = InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences("birthday-notices", android.content.Context.MODE_PRIVATE)
        val linaToday = "${java.time.LocalDate.now()}:11"
        val deadline = System.currentTimeMillis() + LAUNCH_TIMEOUT
        while (System.currentTimeMillis() < deadline &&
            linaToday !in notices.getStringSet("announced", emptySet()).orEmpty()
        ) {
            Thread.sleep(250)
        }
        assertTrue(
            "Lina's birthday was never posted to the shade",
            linaToday in notices.getStringSet("announced", emptySet()).orEmpty()
        )

        // Your own: the birthday kept without its year, a colour and a
        // status chosen — the demo's account is a Premium one.
        tap(By.text("Profile"))
        waitFor(By.text("Set photo"), "the profile")
        scrollDownTo(By.textStartsWith("14 March 1994"))
        tap(By.textStartsWith("14 March 1994"))
        waitFor(By.text("Show year"), "the birthday picker")
        screenshot("42b-birthday-picker")
        tap(By.text("Show year"))
        tap(By.text("Save"))
        waitFor(By.text("14 March"), "the birthday without its year")

        scrollDownTo(By.text("Profile colour"))
        tap(By.text("Profile colour"))
        waitFor(By.desc("Colour 1"), "the profile colours")
        tap(By.desc("Colour 1"))
        assertTrue("the colours stayed open", device.wait(Until.gone(By.desc("Colour 1")), STEP_TIMEOUT))

        scrollDownTo(By.text("Emoji status"))
        tap(By.text("Emoji status"))
        waitFor(By.desc("Emoji status 1"), "the emoji statuses")
        screenshot("42c-emoji-status")
        tap(By.desc("Emoji status 1"))
        assertTrue("the statuses stayed open", device.wait(Until.gone(By.text("Done")), STEP_TIMEOUT))
        assertTrue("no emoji status on your profile", device.hasObject(By.text("After your name")))
    }

    /**
     * Other people. A group member tapped opens their profile; a private
     * chat's info says who the person is — number, username, bio — and
     * blocks them; Settings → Privacy → Blocked users lists them and gives
     * them back. Unblocked at the end, so no later test in this process
     * meets a blocked Lina.
     */
    @Test
    fun peopleHaveProfilesAndCanBeBlocked() {
        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")
        awaitNoHeadsUp()
        tap(By.text(GROUP_CHAT))
        waitFor(GROUP_OPEN, "the group")
        awaitNoHeadsUp()
        tapTopmost(By.text(GROUP_CHAT))
        waitFor(By.text("Info"), "the info screen")
        scrollDownTo(By.text("Members"))
        scrollDownTo(By.text("Nadia Orlova"))
        tap(By.text("Nadia Orlova"))
        waitFor(By.text("Send message"), "Nadia's profile")
        waitFor(By.text("Motion and springs"), "her bio")
        // And the id Telegram knows her by, last, as the forks show it.
        scrollDownTo(By.text("ID"))
        screenshot("47-person")

        backTo(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Lina Park"))
        waitFor(By.desc("GIF"), "Lina's chat")
        awaitNoHeadsUp()
        // The header, not one of the "Lina Park" labels over her messages:
        // the topmost of them.
        tapTopmost(By.text("Lina Park"))
        waitFor(By.text("Mobile"), "Lina's number")
        waitFor(By.textContains("Swims at dawn"), "her bio")
        tap(By.desc("View profile photos"))
        waitFor(By.text("1 of 2"), "the first profile photo")
        device.swipe(device.displayWidth * 4 / 5, device.displayHeight / 2,
            device.displayWidth / 5, device.displayHeight / 2, 30)
        waitFor(By.text("2 of 2"), "the older profile photo")
        tap(By.desc("Close"))
        waitFor(By.text("Mobile"), "the same profile after closing its photos")
        screenshot("48-private-info")
        scrollDownTo(By.text("Block user"))
        tap(By.text("Block user"))
        waitFor(By.text("Block Lina?"), "the block question")
        tap(By.text("Block"))
        waitFor(By.text("Unblock user"), "Lina blocked")

        backTo(By.text("Material Design"), "the chat list")
        tap(By.text("Settings"))
        waitFor(By.text("Appearance"), "the settings")
        scrollSettingsTo(By.text("Privacy"))
        tap(By.text("Privacy"))
        waitFor(By.text("Phone number"), "the privacy rules")
        scrollDownTo(By.text("Blocked users"))
        tap(By.text("Blocked users"))
        waitFor(By.text("Lina Park"), "Lina in the block list")
        screenshot("49-blocked")
        tap(By.text("Unblock"))
        waitFor(By.text("Nobody is blocked"), "the list empty again")
    }

    /**
     * Contacts, from the chat list's menu: one added by number, whose chat
     * opens at once — and that chat then cleared and deleted from the list's
     * long-press menu. A chat of its own making, so no other test's chat
     * is taken away from it.
     */
    @Test
    fun aContactIsAddedAndTheirChatClearedAndDeleted() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.desc("More"))
        tap(By.text("Contacts"))
        waitFor(By.text("Lina Park"), "the contacts")
        screenshot("50-contacts")

        tap(By.desc("Add contact"))
        waitFor(By.text("Phone number"), "the add-contact dialog")
        val fields = By.clazz("android.widget.EditText")
        device.wait(Until.hasObject(fields), STEP_TIMEOUT)
        val (phone, first, last) = device.findObjects(fields)
        phone.text = "+15550109999"
        first.text = "Tess"
        last.text = "Probe"
        device.waitForIdle(IDLE_TIMEOUT)
        waitFor(By.text("Tess"), "the name kept beside the number")
        tap(By.text("Add"))
        waitFor(By.text("Tess Probe"), "the chat with the new contact")
        type("Hello, Tess")
        tap(By.desc("Send"))
        waitFor(By.text("Hello, Tess"), "the message sent")

        backTo(By.text("Material Design"), "the chat list")
        scrollChatsTo(By.text("Tess Probe"))
        longPressChat("Tess Probe", "Clear history")
        tap(By.text("Clear history"))
        waitFor(By.text("Clear history?"), "the clear question")
        tap(By.text("Clear"))
        assertTrue(
            "the cleared chat should lose its last message",
            device.wait(Until.gone(By.textContains("Hello, Tess")), STEP_TIMEOUT)
        )

        longPressChat("Tess Probe", "Delete chat")
        tap(By.text("Delete chat"))
        waitFor(By.text("Delete the chat with Tess?"), "the delete question")
        waitFor(By.text("Also delete for Tess"), "the choice to delete for both")
        screenshot("51-delete-chat")
        tap(By.text("Delete"))
        assertTrue(
            "the deleted chat should leave the list",
            device.wait(Until.gone(By.text("Tess Probe")), STEP_TIMEOUT)
        )
    }

    @Test
    fun chatFeedRespectsSpoilersAndKeepsTheFolderTabs() {
        val message = org.json.JSONObject("""
            {"content":{"@type":"messagePhoto","caption":{"text":"A caption",
                "entities":[{"type":{"@type":"textEntityTypeSpoiler"}}]}}}
        """.trimIndent())
        val masked = checkNotNull(com.telegramyou.app.telegram.tdlib.feedPreview(message))
        assertFalse(masked.excerpt.orEmpty().contains("A caption"))
        assertNull(masked.photoPath)
        message.getJSONObject("content").getJSONObject("caption").remove("entities")
        assertEquals("A caption", com.telegramyou.app.telegram.tdlib.feedPreview(message)?.excerpt)

        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp
        val prior = app.appearance.settings.value.chatFeed
        try {
            signIn()
            waitFor(By.text("Material Design"), "the chat list")
            awaitNoHeadsUp()
            tap(By.text("Settings"))
            tap(By.text("Appearance"))
            val option = By.text("Chat feed")
            scrollDownTo(option)
            assertFalse(device.hasObject(By.desc("Preview Chat feed")))
            assertEquals(prior, app.appearance.settings.value.chatFeed)
            if (!app.appearance.settings.value.chatFeed) tap(option)
            assertTrue(app.appearance.settings.value.chatFeed)
            device.pressBack()
            tap(By.text("Chats"))
            waitFor(By.text("Material Design"), "the feed")
            screenshot("52n-chat-feed")
            tap(By.text("Work"))
            waitFor(By.text("Material Design"), "the work folder feed")
            screenshot("52o-work-feed")
            tap(By.text("All"))
            waitFor(By.text("All"), "the all chats feed")
            dragList(0.78, 0.39)
            screenshot("52p-feed-scroll")
            dragList(0.78, 0.45)
            screenshot("52q-feed-next")
            if (Build.VERSION.SDK_INT >= 33) {
                val instrumentation = InstrumentationRegistry.getInstrumentation()
                val locales = instrumentation.targetContext.getSystemService(android.app.LocaleManager::class.java)
                val previous = locales.applicationLocales
                try {
                    instrumentation.runOnMainSync { locales.applicationLocales = android.os.LocaleList.forLanguageTags("ru") }
                    waitFor(By.text("Чаты"), "the Russian feed")
                    screenshot("52r-feed-ru")
                } finally {
                    instrumentation.runOnMainSync { locales.applicationLocales = previous }
                }
            }
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync { app.appearance.setChatFeed(prior) }
        }
    }

    @Test
    fun materialGlassCanBeEnabledForChatListMenus() {
        if (Build.VERSION.SDK_INT < 34) return
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp
        val prior = app.appearance.settings.value.materialGlass
        try {
            signIn()
            waitFor(By.text("Material Design"), "the chat list")
            awaitNoHeadsUp()
            tap(By.text("Settings"))
            tap(By.text("Appearance"))
            val option = By.text("Material Glass")
            scrollDownTo(option)
            if (!app.appearance.settings.value.materialGlass) tap(option)
            assertTrue("Material Glass was not enabled", app.appearance.settings.value.materialGlass)
            val top = device.findObject(option)?.visibleBounds?.top ?: 0
            if (top > device.displayHeight * .52) dragList(.72, .42)
            screenshot("52d-material-glass-setting")
            device.pressBack()
            tap(By.text("Chats"))
            waitFor(By.text("Material Design"), "the chat list again")
            waitFor(By.desc("Compose"), "the glass compose button")
            screenshot("52f-material-glass-fab")
            tap(By.desc("More"))
            waitFor(By.text("Proxy"), "the glass chat list menu")
            screenshot("52k-material-glass-context-menu")
            device.pressBack()
            assertTrue(
                "the glass chat list menu should close",
                device.wait(Until.gone(By.text("Proxy")), STEP_TIMEOUT)
            )
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync { app.appearance.setMaterialGlass(prior) }
        }
    }

    @Test
    fun chatSurfacesFollowEveryThemeWithAndWithoutGlass() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as TelegramYouApp
        val initial = app.appearance.settings.value
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        checkNotNull(app.demoClient).simulateUnreadReaction()
        scrollChatsTo(By.text("Lina Park"))
        tap(By.text("Lina Park"))
        val heart = By.desc("Unread reactions")
        waitFor(heart, "the reaction jump")
        try {
            for (glass in listOf(false, true)) {
                if (glass && Build.VERSION.SDK_INT < 34) continue
                for (mode in listOf("light", "dark", "amoled")) {
                    instrumentation.runOnMainSync {
                        app.appearance.setTheme(if (mode == "light") com.telegramyou.app.settings.ThemeChoice.Light
                            else com.telegramyou.app.settings.ThemeChoice.Dark)
                        app.appearance.setPureBlack(mode == "amoled")
                        app.appearance.setMaterialGlass(glass)
                    }
                    SystemClock.sleep(600)
                    waitFor(heart, "the reaction jump after changing colours")
                    screenshot("171-$mode-" + if (glass) "glass" else "native")
                }
            }
        } finally {
            instrumentation.runOnMainSync {
                app.appearance.setTheme(initial.theme)
                app.appearance.setPureBlack(initial.pureBlack)
                app.appearance.setMaterialGlass(initial.materialGlass)
            }
        }
    }

    @Test
    fun glassReactionBadgeRemainsVisibleUntilOpened() {
        if (Build.VERSION.SDK_INT < 34) return
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp
        val prior = app.appearance.settings.value.materialGlass
        try {
            InstrumentationRegistry.getInstrumentation().runOnMainSync { app.appearance.setMaterialGlass(true) }
            checkNotNull(app.demoClient).simulateUnreadReaction()
            scrollChatsTo(By.text("Lina Park"))
            tap(By.text("Lina Park"))
            val heart = By.desc("Unread reactions")
            waitFor(heart, "the glass heart")
            waitFor(By.text("1"), "the reaction count")
            device.waitForIdle(IDLE_TIMEOUT)
            screenshot("147-glass-reactions")
            tap(heart)
            waitFor(By.text("Yes — and the split send button feels great."), "the message reacted to")
            assertTrue(device.wait(Until.gone(heart), STEP_TIMEOUT))
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync { app.appearance.setMaterialGlass(prior) }
        }
    }

    @Test
    fun glassReplyOpensHistoryAndJumpStaysPut() {
        if (Build.VERSION.SDK_INT < 34) return
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp
        val demo = checkNotNull(app.demoClient)
        val prior = app.appearance.settings.value.materialGlass
        val text = "Reply to the first design sketch"
        val id = kotlinx.coroutines.runBlocking {
            val added = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(10_000) {
                    demo.messageUpdates.filterIsInstance<MessageUpdate.Added>()
                        .first { it.message.chatId == 3L && it.message.text == text }.message.id
                }
            }
            demo.sendQuotedReply(3L, text, 3000L, "first sketches", 9)
            added.await()
        }
        try {
            InstrumentationRegistry.getInstrumentation().runOnMainSync { app.appearance.setMaterialGlass(true) }
            scrollChatsTo(By.text(GROUP_CHAT))
            tap(By.text(GROUP_CHAT))
            waitFor(By.text(text), "the new reply")
            tap(By.textContains("first sketches"))
            waitFor(By.textContains("Kickoff: first sketches"), "the original outside the loaded messages")
            val jump = By.desc("Return to reply")
            waitFor(jump, "the glass arrow")
            device.waitForIdle(IDLE_TIMEOUT)
            val bounds = checkNotNull(device.findObject(jump)).visibleBounds
            SystemClock.sleep(1_300)
            assertEquals("the arrow moved or disappeared", bounds, device.findObject(jump)?.visibleBounds)
            screenshot("52l-glass-history")
            tap(jump)
            waitFor(By.text(text), "the latest reply again")
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync { app.appearance.setMaterialGlass(prior) }
            kotlinx.coroutines.runBlocking { demo.deleteMessage(3L, id, forEveryone = true) }
        }
    }

    @Test
    fun holdingAReactionOpensItsAuthors() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp
        val demo = checkNotNull(app.demoClient)
        val chatId = 1L
        val text = "Reaction authors fixture"
        val id = kotlinx.coroutines.runBlocking {
            val added = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(10_000) {
                    demo.messageUpdates.filterIsInstance<MessageUpdate.Added>()
                        .first { it.message.chatId == chatId && it.message.text == text }.message
                }
            }
            demo.sendText(chatId, text, replyToId = null, sendAt = null)
            added.await().id.also { demo.toggleReaction(chatId, it, "👍") }
        }
        try {
            tap(By.text("Material Design"))
            waitFor(By.text(text), "the reaction fixture")
            val reaction = By.text("👍")
            waitFor(reaction, "the thumbs-up reaction")
            repeat(3) {
                if (device.hasObject(By.text("Who reacted"))) return@repeat
                try {
                    device.findObject(reaction)?.longClick()
                } catch (_: StaleObjectException) {
                    // A refreshed message can replace this chip between lookup and touch.
                }
                device.wait(Until.hasObject(By.text("Who reacted")), SHORT_WAIT)
            }
            waitFor(By.text("Who reacted"), "the reaction authors")
            waitFor(By.text("You"), "the author of the reaction")
            screenshot("52g-reaction-authors")
        } finally {
            kotlinx.coroutines.runBlocking { demo.deleteMessage(chatId, id, forEveryone = true) }
        }
    }

    @Test
    fun chatPreviewLeavesUnreadStateAlone() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp
        val demo = checkNotNull(app.demoClient)
        val avatar = By.desc("Preview Lina Park")
        scrollChatsTo(avatar)
        val unread = demo.chats.value.first { it.id == 2L }.unreadCount
        checkNotNull(device.findObject(avatar)).longClick()
        waitFor(By.text("Open chat"), "read-only chat preview")
        val latest = kotlinx.coroutines.runBlocking { demo.peekMessages(2L).last() }
        waitFor(By.descEndsWith(", ${latest.timeLabel}"), "latest cached bubble in the preview")
        screenshot("52m-chat-preview")
        device.pressBack()
        waitFor(avatar, "the same chat row")
        assertEquals(unread, demo.chats.value.first { it.id == 2L }.unreadCount)
    }

    @Test
    fun telegramWallpaperUsesTheDocumentAndNeverDisplaysPartialFiles() {
        val value = org.json.JSONObject("""
            {"dark_theme_dimming":130,"background":{
              "type":{"@type":"backgroundTypeWallpaper","is_blurred":true},
              "document":{"document":{"id":17,"local":{"path":"/partial","is_downloading_completed":false}}}
            }}
        """.trimIndent())
        val wallpaper = checkNotNull(com.telegramyou.app.telegram.tdlib.conversationBackground(value))
        assertEquals(17, wallpaper.fileId)
        assertTrue(wallpaper.blurred)
        assertEquals(100, wallpaper.dimPercent)
        assertNull(wallpaper.path)
        assertNull(com.telegramyou.app.telegram.tdlib.conversationBackground(null))
        value.getJSONObject("background").getJSONObject("document").getJSONObject("document")
            .getJSONObject("local").put("path", "/done").put("is_downloading_completed", true)
        assertEquals("/done", com.telegramyou.app.telegram.tdlib.conversationBackground(value)?.path)
    }

    @Test
    fun telegramPatternKeepsItsFillAndReadsCompressedPaths() {
        val value = org.json.JSONObject("""
            {"background":{"type":{"@type":"backgroundTypePattern","intensity":150,"is_inverted":true,
                "fill":{"@type":"backgroundFillSolid","color":123}},
                "document":{"document":{"id":25,"local":{"path":"/partial","is_downloading_completed":false}}}}}
        """.trimIndent())
        val bg = checkNotNull(com.telegramyou.app.telegram.tdlib.conversationBackground(value))
        assertEquals(25, bg.fileId)
        assertEquals(listOf(123), bg.colors)
        assertEquals(100, bg.patternIntensity)
        assertTrue(bg.inverted)
        assertNull(bg.path)
        val file = java.io.File.createTempFile("pattern", ".tgv", InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)
        try {
            java.util.zip.GZIPOutputStream(file.outputStream()).bufferedWriter().use {
                it.write("""<svg viewBox="0 0 100 50"><path d="M0 0H50V50H0Z"/></svg>""")
            }
            val mask = checkNotNull(com.telegramyou.app.ui.chat.readPattern(file))
            assertEquals(255, android.graphics.Color.alpha(mask.getPixel(10, 10)))
            assertEquals(0, android.graphics.Color.alpha(mask.getPixel(mask.width - 10, 10)))
            file.writeText("broken")
            assertNull(com.telegramyou.app.ui.chat.readPattern(file))
        } finally {
            file.delete()
        }
    }

    @Test
    fun motionPhotosKeepTheirStillAndVideoSeparate() {
        val content = org.json.JSONObject("""
            {"@type":"messagePhoto","video":{"width":720,"height":960,"video":{"id":17}}}
        """.trimIndent())
        val motion = checkNotNull(com.telegramyou.app.telegram.tdlib.motionVideoOf(content))
        assertEquals(17, motion.fileId)
        assertEquals(.75f, motion.aspect, .001f)
        assertNull(com.telegramyou.app.telegram.tdlib.videoContent(content))
        content.put("is_secret", true)
        assertNull(com.telegramyou.app.telegram.tdlib.motionVideoOf(content))
        content.remove("video")
        content.remove("is_secret")
        assertNull(com.telegramyou.app.telegram.tdlib.motionVideoOf(content))
    }

    @Test
    fun richCardsKeepTableRowsFilesAndButtonActions() {
        val content = org.json.JSONObject("""
            {"@type":"messageRichMessage","message":{"blocks":[
              {"@type":"pageBlockTable","cells":[[{"text":{"@type":"richTextPlain","text":"A"}},
                {"text":{"@type":"richTextSpoiler","text":{"@type":"richTextPlain","text":"secret"}}}]]},
              {"@type":"pageBlockDocument","document":{"document":{"id":12},"file_name":"notes.md"}},
              {"@type":"pageBlockButtonRow","buttons":[{"text":{"@type":"richTextPlain","text":"Copy"},
                "type":{"@type":"inlineKeyboardButtonTypeCopyText","text":"example"}}]}
            ]}}
        """.trimIndent())
        val cards = com.telegramyou.app.telegram.tdlib.richMessageBlocks(content)
        assertEquals(3, cards.size)
        assertEquals("A", cards.first().rows.single().first())
        assertFalse(cards.toString().contains("secret"))
        assertEquals("notes.md", cards[1].file?.name)
        assertEquals(com.telegramyou.app.telegram.model.ButtonAction.CopyText("example"), cards[2].buttons.single().action)

        val message = content.getJSONObject("message")
        val nested = org.json.JSONObject().put("@type", "pageBlockDetails")
            .put("header", org.json.JSONObject().put("@type", "richTextPlain").put("text", "More"))
            .put("blocks", message.getJSONArray("blocks"))
        message.put("blocks", org.json.JSONArray().put(nested))
        val expanded = com.telegramyou.app.telegram.tdlib.richMessageBlocks(content)
        assertEquals("More", expanded.first().text)
        assertTrue(expanded.first().heading)
        assertEquals(cards, expanded.drop(1))
        val item = org.json.JSONObject().put("has_checkbox", true).put("is_checked", true)
            .put("blocks", org.json.JSONArray().put(nested))
        val list = org.json.JSONObject().put("@type", "pageBlockList").put("items", org.json.JSONArray().put(item))
        val slideshow = org.json.JSONObject().put("@type", "pageBlockSlideshow")
            .put("blocks", org.json.JSONArray().put(list))
        message.put("blocks", org.json.JSONArray().put(slideshow))
        val nestedCards = com.telegramyou.app.telegram.tdlib.richMessageBlocks(content)
        assertEquals("☑ More", nestedCards.first().text)
        assertEquals(cards, nestedCards.drop(1))

        message.put("blocks", org.json.JSONArray("""
            [{"@type":"pageBlockPhoto","photo":{"sizes":[{"width":16,"height":10,"photo":{"id":10}},
              {"width":80,"height":60,"photo":{"id":20}}]}},
             {"@type":"pageBlockVideo","has_spoiler":true,"video":{"file_name":"hidden.mp4","video":{"id":33}}},
             {"@type":"pageBlockVoiceNote","voice_note":{"voice":{"id":44}}}]
        """.trimIndent()))
        val media = com.telegramyou.app.telegram.tdlib.richMessageBlocks(content)
        assertEquals(listOf(20, null, 44), media.map { it.file?.id })
        assertFalse(media.toString().contains("hidden.mp4"))
    }

    @Test
    fun richMessageShowsTextAndKeepsSpoilersHidden() {
        val content = org.json.JSONObject("""
            {"@type":"messageRichMessage","message":{"blocks":[
              {"@type":"pageBlockTitle","title":{"@type":"richTextPlain","text":"Release notes"}},
              {"@type":"pageBlockParagraph","text":{"@type":"richTexts","texts":[
                {"@type":"richTextBold","text":{"@type":"richTextPlain","text":"Hello"}},
                {"@type":"richTextSpoiler","text":{"@type":"richTextPlain","text":"secret"}}
              ]}}
            ]}}
        """.trimIndent())
        val visible = com.telegramyou.app.telegram.tdlib.contentText(content).orEmpty()
        assertTrue(visible.startsWith("Release notes\n\nHello"))
        assertFalse(visible.contains("secret"))
        assertEquals("Release notes", com.telegramyou.app.telegram.tdlib.previewText(
            org.json.JSONObject().put("content", content)
        ))
    }

    /**
     * Settings → Appearance: its own screen, with the preview on top. The
     * wallpaper's colour off, an accent chosen, colours from the avatar on,
     * the shapes wallpaper, soft bubbles, two-line previews and less motion
     * — and a chat opened in all that, out of a row that no longer opens
     * out — and everything put back, since
     * these settings outlive the test and would recolour every screenshot
     * after it.
     */
    @Test
    fun appearanceHasItsOwnScreen() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Settings"))
        waitFor(By.text("Appearance"), "the settings")
        tap(By.text("Appearance"))
        waitFor(By.desc("Preview"), "the preview")
        waitFor(By.text("Accent colour"), "the accents")
        tap(By.text("Colour from your wallpaper"))
        // The swatches answer only once the wallpaper's colour is off, which
        // the accent row's summary says by naming the accent.
        waitFor(By.text("Teal"), "the accents enabled")
        tap(By.desc("Pink"))
        waitFor(By.text("Pink"), "Pink as the accent")
        SystemClock.sleep(700)
        screenshot("52-appearance")
        scrollDownTo(By.text("Colours from the avatar"))
        tap(By.text("Colours from the avatar"))
        // The four chat backgrounds, one row, the last of them in view.
        scrollDownTo(By.text("Grid"))
        tap(By.text("Dots"))
        screenshot("52c-appearance-chat-background")
        // Below the wallpaper cards, which push it off a phone's screen.
        scrollDownTo(By.text("Soft"))
        tap(By.text("Soft"))
        screenshot("52b-appearance-wallpapers")
        scrollDownTo(By.text("Two-line previews"))
        tap(By.text("Two-line previews"))
        scrollDownTo(By.text("Less motion"))
        tap(By.text("Less motion"))
        // The player's cover, which Less motion holds still: its switch says so.
        // To the summary itself, not the switch's title: the title can be
        // the last line on screen with its summary still below the edge,
        // and out of a lazy list's tree.
        scrollDownTo(By.text("Held still by Less motion"))
        waitFor(By.text("Held still by Less motion"), "the cover switch answering Less motion")

        // Back lands on the Settings tab, and back again would leave the
        // app: the chat list is its own tab.
        device.pressBack()
        tap(By.text("Chats"))
        waitFor(By.text("Material Design"), "the chat list")
        tap(By.text("Lina Park"))
        waitFor(By.desc("GIF"), "Lina's chat, in her colours")
        screenshot("53-chat-avatar-colours")

        // Put back: each tap undoes one above, in the same order. Not in a
        // finally — a toggle is blind, and undoing steps that never ran
        // would set what the failure left alone.
        backTo(By.text("Material Design"), "the chat list")
        tap(By.text("Settings"))
        tap(By.text("Appearance"))
        waitFor(By.text("Accent colour"), "the accents again")
        tap(By.desc("Teal"))
        waitFor(By.text("Teal"), "Teal again")
        tap(By.text("Colour from your wallpaper"))
        scrollDownTo(By.text("Colours from the avatar"))
        tap(By.text("Colours from the avatar"))
        scrollDownTo(By.text("Plain"))
        tap(By.text("Plain"))
        scrollDownTo(By.text("Accent"))
        tap(By.text("Accent"))
        scrollDownTo(By.text("Two-line previews"))
        tap(By.text("Two-line previews"))
        scrollDownTo(By.text("Less motion"))
        tap(By.text("Less motion"))
        device.pressBack()
        tap(By.text("Chats"))
        waitFor(By.text("Material Design"), "the chat list")
    }

    /**
     * Settings → Chat folders: a folder made from a name and a type of chat,
     * found in the list with the chats it took in, opened again and
     * deleted — so no later test meets a fourth tab.
     */
    @Test
    fun aFolderIsMadeAndDeleted() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Settings"))
        waitFor(By.text("Chat folders"), "the settings")
        tap(By.text("Chat folders"))
        waitFor(By.text("Work"), "the demo's folders")
        fun dragFolder(from: String, to: String) {
            val start = checkNotNull(device.findObject(By.text(from))).visibleBounds
            val end = checkNotNull(device.findObject(By.text(to))).visibleBounds
            device.drag(start.centerX(), start.centerY(), start.centerX(), end.centerY(), 36)
            val deadline = SystemClock.elapsedRealtime() + STEP_TIMEOUT
            do {
                SystemClock.sleep(150)
                val moved = device.findObject(By.text(from))?.visibleBounds ?: continue
                if (kotlin.math.abs(moved.centerY() - end.centerY()) < start.height()) return
            } while (SystemClock.elapsedRealtime() < deadline)
            screenshot("failed-folder-drag")
            fail("Folder did not move to $to")
        }
        dragFolder("Work", "News")
        screenshot("folders-reordered")
        dragFolder("Work", "People")
        tap(By.desc("New folder"))
        waitFor(By.text("New folder"), "the folder editor")
        typeInto("Folder name", "Friends")
        scrollDownTo(By.text("Groups"))
        tap(By.text("Groups"))
        tap(By.text("Save"))
        // Gone first: "Friends" is also in the editor's own name field, and
        // waiting for the text alone found it there and tapped the field.
        assertTrue(
            "the editor did not close after saving",
            device.wait(Until.gone(By.desc("Folder name")), STEP_TIMEOUT)
        )
        waitFor(By.text("Your folders"), "the folder list")
        waitFor(By.text("Friends"), "the new folder in the list")
        screenshot("56-folders")

        tap(By.text("Friends"))
        waitFor(By.text("Edit folder"), "the folder opened again")
        scrollDownTo(By.text("Delete folder"))
        tap(By.text("Delete folder"))
        tap(By.text("Delete"))
        waitFor(By.text("Work"), "the folder list")
        assertTrue(
            "the folder is still listed after deleting it",
            device.wait(Until.gone(By.text("Friends")), STEP_TIMEOUT)
        )
        device.pressBack()
        tap(By.text("Chats"))
        waitFor(By.text("Material Design"), "the chat list")
    }

    /**
     * The smiley opens emoji, GIFs and stickers in the keyboard's place; the
     * keyboard key that replaces it brings the keyboard back. A GIF sent
     * from the panel arrives in the conversation.
     */
    @Test
    fun emojiGifsAndStickersShareAPanel() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Lina Park"))
        waitFor(By.desc("Emoji, GIFs and stickers"), "the composer's smiley")
        tap(By.desc("Emoji, GIFs and stickers"))
        // Its own button, not the picker: the picker is an Android View,
        // and the description set on its Compose wrapper is not published.
        waitFor(By.desc("Backspace"), "the emoji tab")
        waitFor(By.desc("Keyboard"), "the keyboard key in the smiley's place")
        screenshot("57-panel-emoji")
        // Pulled taller by its handle, and back.
        tap(By.desc("Expand panel"))
        waitFor(By.desc("Collapse panel"), "the panel taller")
        SystemClock.sleep(700)
        screenshot("57b-panel-expanded")
        tap(By.desc("Collapse panel"))
        waitFor(By.desc("Expand panel"), "the panel back to size")
        SystemClock.sleep(500)

        // The account's custom-emoji set, over the standard ones: its emoji
        // go into the field as their plain ones, and backspace takes one out.
        tap(By.desc("TelegramYou"))
        waitFor(By.desc("🦄 custom emoji"), "the custom emoji set")
        screenshot("57c-panel-custom-emoji")
        tap(By.desc("🦄 custom emoji"))
        waitFor(By.clazz("android.widget.EditText").textContains("🦄"), "the custom emoji in the field")
        tap(By.desc("Backspace"))
        tap(By.desc("Standard emoji"))
        waitFor(By.desc("Backspace"), "the standard emoji again")

        tap(By.text("GIFs"))
        waitFor(By.desc("GIF"), "a GIF in the panel")
        screenshot("58-panel-gifs")
        // Sent, it shows in the conversation — above the panel, where no
        // GIF was before: Lina's own is further up, out of sight.
        val panelTop = device.findObject(By.text("GIFs")).visibleBounds.top
        // The GIFs play, and a node can go stale between being found and
        // being asked where it is; asked again, then.
        var sent = false
        repeat(3) {
            if (sent) return@repeat
            try {
                device.findObjects(By.desc("GIF")).first { it.visibleBounds.top > panelTop }.click()
                sent = true
            } catch (_: StaleObjectException) {
            }
        }
        assertTrue("no GIF in the panel could be tapped", sent)
        val deadline = SystemClock.uptimeMillis() + STEP_TIMEOUT
        var arrived = false
        while (!arrived && SystemClock.uptimeMillis() < deadline) {
            if (Build.VERSION.SDK_INT >= 34) {
                InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
            }
            arrived = try {
                device.findObjects(By.desc("GIF")).any { it.visibleBounds.bottom <= panelTop }
            } catch (_: StaleObjectException) {
                false
            }
            if (!arrived) SystemClock.sleep(250)
        }
        assertTrue("the GIF never arrived in the chat", arrived)

        tap(By.text("Stickers"))
        waitFor(By.desc("Recent stickers"), "the sticker tab")
        screenshot("59-panel-stickers")

        tap(By.desc("Keyboard"))
        waitFor(By.desc("Emoji, GIFs and stickers"), "the smiley back, with the keyboard")
        backTo(By.text("Material Design"), "the chat list")
    }

    /**
     * A photo opens among the chat's others, and a swipe goes to the next —
     * the album in Kotlin Night, three photos, counted at the top.
     */
    @Test
    fun photosAreASwipeApart() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        scrollChatsTo(By.text("Kotlin Night"))
        tap(By.text("Kotlin Night"))
        waitFor(By.text("What do you reach for first?"), "the group")
        scrollBackTo(By.text("Photos from the meetup"), "the album")
        val source = By.textStartsWith("Forwarded from Android Developers — Material Design")
        scrollBackTo(source, "the long source of the forwarded album")
        val sourceBounds = device.findObject(source).visibleBounds
        val albumPhoto = device.findObjects(By.desc("Photo")).firstOrNull { it.visibleBounds.top >= sourceBounds.top }
        assertTrue("the forwarded album overlapped its source",
            albumPhoto != null && sourceBounds.bottom <= albumPhoto.visibleBounds.top)
        screenshot("60a-album-caption")
        tapTopmost(By.desc("Photo"))
        // Whichever photo the tap landed on — the album lays its cells out
        // by their shapes, so "topmost" is not always the first.
        waitFor(By.textEndsWith(" of 3"), "the gallery on one of the album's photos")
        waitFor(By.descStartsWith("Item "), "the photo gallery thumbnails")
        screenshot("60-gallery")
        val opened = device.findObject(By.textEndsWith(" of 3")).text.substringBefore(" of").toInt()
        val width = device.displayWidth
        val middle = device.displayHeight / 2
        val next = if (opened < 3) opened + 1 else opened - 1
        if (next > opened) {
            device.swipe((width * 0.85).toInt(), middle, (width * 0.15).toInt(), middle, 12)
        } else {
            device.swipe((width * 0.15).toInt(), middle, (width * 0.85).toInt(), middle, 12)
        }
        waitFor(By.text("$next of 3"), "the neighbouring photo after a swipe")
        // Back until the chat is there, not one press: the system keyboard,
        // up earlier in this process, can leave its back callback behind
        // while hidden, and the first press goes to it — "Back callback
        // invoked on a hidden IME" in the log of the run that failed here.
        backTo(By.text("Photos from the meetup"), "the chat, the gallery closed")

        // Record both directions at normal speed while the rest of the suite
        // keeps system animations disabled. Use a fitted tile from the lower row.
        val tile = checkNotNull(device.findObjects(By.desc("Photo")).maxByOrNull { it.visibleBounds.centerY() })
        val bounds = tile.visibleBounds
        val animationScale = device.executeShellCommand("settings get global animator_duration_scale").trim()
        device.executeShellCommand("settings put global animator_duration_scale 1")
        try {
            val video = recordScreen(size = "720x1600")
            try {
                SystemClock.sleep(350)
                device.click(bounds.centerX(), bounds.centerY())
                waitFor(By.desc("Close"), "the reopened gallery")
                SystemClock.sleep(400)
                tap(By.desc("Close"))
                waitFor(By.text("Photos from the meetup"), "the album after closing the viewer")
                SystemClock.sleep(400)
            } finally {
                stopRecording(video, "60b-open-close-gallery")
            }
        } finally {
            if (animationScale == "null" || animationScale.isBlank()) {
                device.executeShellCommand("settings delete global animator_duration_scale")
            } else {
                device.executeShellCommand("settings put global animator_duration_scale $animationScale")
            }
        }
    }

    /**
     * Settings → Privacy → App lock: a PIN set twice, the app left and
     * opened again to the lock, the PIN typed on its keypad, and the lock
     * turned off again so no later test in this process meets it.
     */
    @Test
    fun theAppLocksBehindAPin() {
        try {
            locksBehindAPin()
        } finally {
            // Off whatever happened, or every later test on this emulator
            // meets the lock instead of the chat list — a failure here once
            // took eleven more down with it.
            val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp
            InstrumentationRegistry.getInstrumentation().runOnMainSync { app.appLock.disable() }
        }
    }

    private fun locksBehindAPin() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Settings"))
        waitFor(By.text("Appearance"), "the settings")
        scrollSettingsTo(By.text("Privacy"))
        tap(By.text("Privacy"))
        scrollDownTo(By.text("App lock"))
        tap(By.text("App lock"))
        waitFor(By.text("Lock with a PIN"), "the app lock settings")
        tap(By.text("Lock with a PIN"))
        // Chosen on the lock's own keypad (2.4.1), then repeated.
        waitFor(By.text("Choose a PIN"), "the PIN keypad")
        "1234".forEach { digit -> tap(By.desc("Digit $digit")) }
        waitFor(By.desc("4 digits"), "the four digits as dots")
        screenshot("61a-app-lock-choose")
        tap(By.text("Continue"))
        waitFor(By.text("Repeat the PIN"), "the PIN asked again")
        "1234".forEach { digit -> tap(By.desc("Digit $digit")) }
        waitFor(By.text("Change PIN"), "the lock on")
        // Hidden from Recents with FLAG_SECURE (issue #2), on by default:
        // Android 13's own switch left the live tile showing the chats.
        assertTrue("the lock on did not hide the app from Recents", awaitSecureWindow(true))
        // Off again, so the screenshots of the lock below are not blank.
        scrollDownTo(By.text("Hide in recent apps"))
        tap(By.text("Hide in recent apps"))
        assertTrue("Hide in recent apps, turned off, still hid the app", awaitSecureWindow(false))
        screenshot("61-app-lock-settings")

        device.pressHome()
        launchApp()
        waitFor(By.desc("0 of 4 digits"), "the lock screen")
        screenshot("62-app-lock")
        "1234".forEach { digit -> tap(By.desc("Digit $digit")) }
        waitFor(By.text("Material Design"), "the chat list, unlocked")
        // The lock zooms away over the app before it lets taps through.
        assertTrue(
            "the lock stayed over the app after unlocking",
            device.wait(Until.gone(By.desc("Digit 1")), STEP_TIMEOUT)
        )

        tap(By.text("Settings"))
        scrollSettingsTo(By.text("Privacy"))
        tap(By.text("Privacy"))
        scrollDownTo(By.text("App lock"))
        tap(By.text("App lock"))
        waitFor(By.text("Change PIN"), "the lock settings again")
        // Off only with the PIN (2.4): a wrong one is refused, the right
        // one turns the lock off.
        tap(By.text("Lock with a PIN"))
        waitFor(By.text("Enter your PIN to turn the lock off"), "the PIN asked before turning off")
        "9999".forEach { digit -> tap(By.desc("Digit $digit")) }
        waitFor(By.text("Wrong PIN, try again"), "a wrong PIN refused")
        // Waited for: the dots empty a beat after the words appear.
        assertTrue(
            "a wrong PIN turned the lock off",
            device.wait(Until.hasObject(By.desc("0 of 4 digits")), STEP_TIMEOUT)
        )
        screenshot("62b-app-lock-check")
        "1234".forEach { digit -> tap(By.desc("Digit $digit")) }
        assertTrue(
            "the lock did not turn off",
            device.wait(Until.gone(By.text("Change PIN")), STEP_TIMEOUT)
        )
        backTo(By.text("Appearance"), "the settings")
        tap(By.text("Chats"))
        waitFor(By.text("Material Design"), "the chat list")
    }

    /**
     * Selecting messages: Select from one's menu, then a tap on the empty
     * part of another's row — beside the bubble, not on it — adds that one
     * too, and the count says two. The row was not a target before, only
     * the bubble, which the owner found by missing it.
     */
    @Test
    fun messagesAreSelectedByTheirWholeRow() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Lina Park"))
        val first = By.text("Yes — and the split send button feels great.")
        val second = By.text("Did you try the expressive loading indicator?")
        scrollBackTo(second, "the two messages")
        repeat(3) {
            if (device.hasObject(By.text("Select"))) return@repeat
            try {
                device.findObject(first)?.longClick()
            } catch (_: StaleObjectException) {
            }
            device.wait(Until.hasObject(By.text("Select")), SHORT_WAIT)
        }
        // One's own message, read: when, over the menu (2.0).
        waitFor(By.textStartsWith("Read "), "when it was read, at the top of the menu")
        screenshot("95-read-at")
        tap(By.text("Select"))
        waitFor(By.desc("Clear selection"), "the selection toolbar")
        // Lina's message sits at the start of its row; the far end of the
        // row, well clear of the bubble, is empty conversation.
        val row = device.findObject(second).visibleBounds.centerY()
        device.click((device.displayWidth * 0.94).toInt(), row)
        waitFor(By.text("2"), "two selected")
        SystemClock.sleep(600)
        screenshot("65-selection")
        tap(By.desc("Clear selection"))
        waitFor(By.text("Message"), "the composer back")
        backTo(By.text("Material Design"), "the chat list")
    }

    /** A GIF in a message kept among the saved ones, from its menu. */
    @Test
    fun aGifIsAddedToGifs() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Lina Park"))
        val repository = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp)
            .telegramRepository
        val savedBefore = kotlinx.coroutines.runBlocking { repository.savedGifs().map { it.id }.toSet() }
        scrollBackTo(By.desc("GIF"), "the GIF")
        repeat(3) {
            if (device.hasObject(By.text("Add to GIFs"))) return@repeat
            try {
                device.findObject(By.desc("GIF"))?.longClick()
            } catch (_: StaleObjectException) {
            }
            device.wait(Until.hasObject(By.text("Add to GIFs")), SHORT_WAIT)
        }
        tap(By.text("Add to GIFs"))
        // UiAutomator can spend the entire short snackbar lifetime waiting
        // for an accessibility snapshot. Verify the lasting result of the
        // menu action, including the saved animation itself.
        val deadline = SystemClock.uptimeMillis() + STEP_TIMEOUT
        var added = false
        while (!added && SystemClock.uptimeMillis() < deadline) {
            added = kotlinx.coroutines.runBlocking { repository.savedGifs().any { it.id !in savedBefore } }
            if (!added) SystemClock.sleep(100)
        }
        assertTrue("the GIF was not added to saved GIFs", added)
        backTo(By.text("Material Design"), "the chat list")
    }

    /**
     * A contact card and a place, in Lina's chat: the place with its Open in
     * Maps, the card with Add, which saves the shared contact.
     */
    @Test
    fun contactsAndPlacesShowAsCards() {
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Lina Park"))
        scrollBackTo(By.text("Blue Bottle Coffee"), "the place")
        waitFor(By.text("Open in Maps"), "the place's button")
        scrollBackTo(By.text("Sasha Kim"), "the contact card")
        screenshot("63-contact-and-place")
        val repository = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TelegramYouApp)
            .telegramRepository
        fun contactWasSaved() = kotlinx.coroutines.runBlocking {
            repository.contacts().any { it.phoneNumber?.filter(Char::isDigit) == "15550100" }
        }
        assertFalse("the shared contact should start out outside Contacts", contactWasSaved())

        // "Add" is also the story label behind the chat. Use the card's
        // button and verify the saved contact after tapping it. The transient
        // snackbar can disappear while UiAutomator waits for a fresh tree.
        var saved = false
        repeat(3) {
            if (saved) return@repeat
            try {
                val below = device.findObject(By.text("Sasha Kim"))?.visibleBounds?.bottom
                if (below != null) {
                    device.findObjects(By.text("Add"))
                        .filter { it.visibleBounds.top > below }
                        .minByOrNull { it.visibleBounds.top }
                        ?.click()
                }
            } catch (_: StaleObjectException) {
            }
            val deadline = SystemClock.uptimeMillis() + ANSWER_WAIT
            do {
                saved = contactWasSaved()
                if (!saved) SystemClock.sleep(100)
            } while (!saved && SystemClock.uptimeMillis() < deadline)
        }
        assertTrue("the shared contact was not saved", saved)
        // Above them, a message that is one emoji, drawn large.
        scrollBackTo(By.text("🎉"), "the lone emoji")
        screenshot("66-jumbo-emoji")
        backTo(By.text("Material Design"), "the chat list")
    }

    /**
     * Sending where you are: the paperclip's Location, with the permission
     * already granted from the shell so no system dialog stands in the way,
     * opens "Send your location?". The emulator may or may not have a fix,
     * so the test stops at the dialog and cancels.
     */
    @Test
    fun locationIsOfferedFromThePaperclip() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.packageName
        device.executeShellCommand("pm grant $app android.permission.ACCESS_FINE_LOCATION")
        device.executeShellCommand("pm grant $app android.permission.ACCESS_COARSE_LOCATION")
        signIn()
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Lina Park"))
        tap(By.desc("Attach"))
        // The sheet asks for photos first, whichever test meets it first.
        allowPhotos()
        // On screen with the sheet all the way up, as Poll is in the poll
        // test: scrolling for it would drag the sheet itself away.
        tap(By.desc("Location"))
        waitFor(By.text("Send your location?"), "the location dialog")
        SystemClock.sleep(1_500)
        screenshot("67-send-location")
        tap(By.text("Cancel"))
        backTo(By.text("Material Design"), "the chat list")
    }

    /** A group's invite link, revoked for a new one from the info screen. */
    @Test
    fun anInviteLinkIsRevokedForANewOne() {
        signIn()
        waitFor(By.text(GROUP_CHAT), "the chat list")
        awaitNoHeadsUp()
        tap(By.text(GROUP_CHAT))
        waitFor(GROUP_OPEN, "the group")
        awaitNoHeadsUp()
        tap(By.text(GROUP_CHAT))
        waitFor(By.text("Info"), "the info screen")
        scrollDownTo(By.text("Revoke"))
        // Pressed until the dialog is up, not once: the info screen opens
        // out of the header, and a press while it is still moving lands
        // where the button was a moment before — which on 2.0.2's run on
        // main pressed nothing, 0.4s after the header was tapped.
        repeat(3) {
            if (device.hasObject(By.text("Revoke the link?"))) return@repeat
            device.waitForIdle(IDLE_TIMEOUT)
            try {
                device.findObject(By.text("Revoke"))?.click()
            } catch (_: StaleObjectException) {
            }
            device.wait(Until.hasObject(By.text("Revoke the link?")), SHORT_WAIT)
        }
        waitFor(By.text("Revoke the link?"), "the revoke dialog")
        tap(By.text("Revoke link"))
        waitFor(By.textContains("x1"), "the new link")
        screenshot("64-invite-link")
        // Deleting everything this account said in the group, offered and
        // confirmed — and cancelled here: the demo's messages live as long
        // as the process, and later tests read the group's.
        scrollDownTo(By.text("Delete all my messages"))
        tap(By.text("Delete all my messages"))
        waitFor(By.text("Delete all your messages?"), "the delete-all dialog")
        tap(By.text("Cancel"))
        backTo(By.text(GROUP_CHAT), "the chat list")
    }

    /** Taps the highest of several matches — a screen's header over its content. */
    private fun tapTopmost(selector: BySelector) {
        // A fresh tree first: straight after a screen changes, UiAutomator's
        // accessibility cache can still hold the screen before, and the
        // header it was asked for "is not there" while it is on screen —
        // which is how this test once failed on a chat that had opened fine.
        if (Build.VERSION.SDK_INT >= 34) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
        }
        device.wait(Until.hasObject(selector), STEP_TIMEOUT)
        val node = device.findObjects(selector).minByOrNull { it.visibleBounds.top }
            ?: error("nothing to tap: $selector")
        node.click()
        device.waitForIdle(IDLE_TIMEOUT)
    }

    /** Long-presses the row titled [title] until its menu shows [entry]. */
    private fun longPressChat(title: String, entry: String) {
        repeat(3) {
            if (device.hasObject(By.text(entry))) return
            try {
                device.findObject(By.text(title))?.longClick()
            } catch (_: StaleObjectException) {
            }
            device.wait(Until.hasObject(By.text(entry)), SHORT_WAIT)
        }
        waitFor(By.text(entry), "the menu's $entry")
    }

    /**
     * Back, one press at a time, until [selector] is on screen — never one
     * press past it, which on the chat list would leave the app.
     */
    private fun backTo(selector: BySelector, what: String) {
        repeat(6) {
            if (device.wait(Until.hasObject(selector), SHORT_WAIT)) return
            device.pressBack()
        }
        waitFor(selector, what)
    }

    /** The chat list scrolled back up to its collapsing header, where the menu is. */
    private fun scrollBackToChatMenu() {
        repeat(4) {
            if (device.wait(Until.hasObject(By.desc("More")), SHORT_WAIT)) return
            try {
                device.findObjects(By.scrollable(true))
                    .maxByOrNull { it.visibleBounds.height() }
                    ?.scroll(Direction.UP, 0.8f)
            } catch (_: StaleObjectException) {
            }
        }
    }

    /** Scrolls whatever scrolls on screen down until [selector] shows. */
    private fun scrollDownTo(selector: BySelector) {
        repeat(5) {
            // A fresh tree each look, as tapTopmost takes: Appearance once
            // had "Soft" on screen and UiAutomator's cache still without it.
            if (Build.VERSION.SDK_INT >= 34) {
                InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
            }
            if (device.wait(Until.hasObject(selector), SHORT_WAIT)) return
            try {
                // The tallest thing that scrolls, which is the page: a row
                // that scrolls sideways — the wallpaper cards — is scrollable
                // too, and scrolling it down does nothing.
                device.findObjects(By.scrollable(true))
                    .maxByOrNull { it.visibleBounds.height() }
                    ?.scroll(Direction.DOWN, 0.6f)
            } catch (_: StaleObjectException) {
            }
        }
        waitFor(selector, selector.toString().filter { it.isLetterOrDigit() })
    }

    /**
     * Types into the field named [description]. The name sits on the
     * field's wrapper, not on the EditText inside it, and setting text on the
     * wrapper does nothing — so the field is tapped, and the text goes into
     * whichever EditText then has focus.
     */
    private fun typeInto(description: String, text: String) {
        tap(By.desc(description))
        val focused = By.clazz("android.widget.EditText").focused(true)
        waitFor(focused, "the $description field focused")
        device.findObject(focused).text = text
        device.waitForIdle(IDLE_TIMEOUT)
    }

    /** Drags the chat list up until [selector] is on screen. */
    private fun scrollChatsTo(selector: BySelector) {
        repeat(8) {
            if (device.hasObject(selector)) return
            dragList(0.8, 0.45)
        }
        waitFor(selector, selector.toString().filter { it.isLetterOrDigit() })
    }

    /** From the chat list to the login screen, through Settings. */
    private fun logOut() {
        waitFor(By.text("Material Design"), "the chat list")
        awaitNoHeadsUp()
        tap(By.text("Settings"))
        waitFor(By.text("Appearance"), "the settings")
        val logOut = By.text("Log out")
        repeat(3) {
            if (device.wait(Until.hasObject(logOut), SHORT_WAIT)) return@repeat
            try {
                device.findObject(By.scrollable(true))?.scroll(Direction.DOWN, 0.8f)
            } catch (_: StaleObjectException) {
            }
        }
        tap(logOut)
        // The row asks first. Its dialog's button has the row's own words,
        // so it is picked as the one further right: a dialog's buttons sit
        // at the end, the row's title just after its icon.
        waitFor(By.text("Log out of Telegram?"), "the log-out question")
        device.findObjects(logOut).maxByOrNull { it.visibleBounds.centerX() }!!.click()
        waitFor(By.text("Your phone"), "the login screen")
    }

    private fun type(text: String) {
        val field = By.clazz("android.widget.EditText")
        device.wait(Until.hasObject(field), STEP_TIMEOUT)
        val node = device.findObject(field) ?: error("no text field on screen")
        node.click()
        node.text = text
        device.waitForIdle(IDLE_TIMEOUT)
    }

    /**
     * Through TestStorage, so the file outlives the app.
     *
     * The obvious place — the app's own external files — is deleted when
     * Gradle uninstalls the APK at the end of the run, which happens before
     * anything can copy it off the device. TestStorage is served by a separate
     * APK that is still there afterwards, and AGP collects what it holds into
     * build/outputs.
     */
    /**
     * The screen once it has stopped moving. Taken straight away, the front
     * page's pictures caught transitions half-way — the tabs of the page
     * before showing through Settings, a tablet layout half drawn, a sheet
     * on its way up. Two frames a moment apart that agree are taken as
     * still; something that never stops (a video, a typing indicator over a
     * large area) is taken as it is after a few seconds.
     */
    /** The keyboard put away, when it is up; Back does it, and only it, while it is. */
    private fun hideKeyboard() {
        val up = InstrumentationRegistry.getInstrumentation().uiAutomation.windows
            .any { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        if (up) {
            device.pressBack()
            device.waitForIdle(IDLE_TIMEOUT)
        }
    }

    /**
     * The screen recorded, from now until [stopRecording], with Android's
     * own screenrecord — as the shell, which may, into its own space; the
     * file is copied out through TestStorage after, as screenshots go.
     */
    private fun recordScreen(size: String = "1472x1766"): android.os.ParcelFileDescriptor =
        InstrumentationRegistry.getInstrumentation().uiAutomation
            // The default fits the unfolded Pixel Fold. Phone tests can use
            // their own aspect ratio as long as both sides fit the encoder.
            .executeShellCommand("screenrecord --size $size --bit-rate 8000000 --time-limit 180 $VIDEO_ON_DEVICE")

    private fun stopRecording(recording: android.os.ParcelFileDescriptor, name: String) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        // Interrupted, not killed, so it writes the file's index and the
        // video plays; read to its end, which is screenrecord exiting.
        device.executeShellCommand("pkill -INT screenrecord")
        runCatching { android.os.ParcelFileDescriptor.AutoCloseInputStream(recording).use { it.readBytes() } }
        val file = automation.executeShellCommand("cat $VIDEO_ON_DEVICE")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(file).use { input ->
            TestStorage().openOutputFile("$name.mp4").use { output -> input.copyTo(output) }
        }
        device.executeShellCommand("rm -f $VIDEO_ON_DEVICE")
    }

    private fun screenshot(name: String) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        device.waitForIdle(IDLE_TIMEOUT)
        var shot = automation.takeScreenshot()
        val deadline = SystemClock.uptimeMillis() + SCREENSHOT_SETTLE_MS
        while (shot != null && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(SCREENSHOT_FRAME_GAP_MS)
            val next = automation.takeScreenshot() ?: break
            val still = looksTheSame(shot, next)
            shot.recycle()
            shot = next
            if (still) break
        }
        shot?.writeToTestStorage(name)
    }

    /** Whether two frames differ in no more than a sliver: a clock, a cursor, a typing dot. */
    private fun looksTheSame(a: android.graphics.Bitmap, b: android.graphics.Bitmap): Boolean {
        if (a.width != b.width || a.height != b.height) return false
        val w = a.width / 8
        val h = a.height / 8
        val small = android.graphics.Bitmap.createScaledBitmap(a, w, h, false)
        val other = android.graphics.Bitmap.createScaledBitmap(b, w, h, false)
        val first = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
        val second = IntArray(w * h).also { other.getPixels(it, 0, w, 0, 0, w, h) }
        small.recycle()
        other.recycle()
        val differing = first.indices.count { first[it] != second[it] }
        return differing <= first.size / 200
    }

    private companion object {
        // Thirty rather than twenty: a cold start on a CI emulator that has
        // just rebuilt every window is slower than one on an idle device,
        // and the difference was a failure rather than a wait.
        const val LAUNCH_TIMEOUT = 30_000L
        const val STEP_TIMEOUT = 20_000L
        /** The demo's Saved Messages, as its chat id; see DemoTelegramClient. */
        const val SAVED_MESSAGES_ID = 6L

        /** The widgets' host in widgetsOnAHomeScreen, shared with WidgetBoard. */
        const val WIDGET_HOST_ID = 0x7e1e

        /** How long one look through a fresh tree waits before the next. */
        const val FRESH_LOOK_MILLIS = 1_000L

        /** A look rather than a wait: whether something is already there. */
        const val SHORT_WAIT = 2_000L

        /** Long enough to see a snackbar that the button's answer is. */
        const val ANSWER_WAIT = 5_000L

        const val IDLE_TIMEOUT = 5_000L

        /**
         * The group open: its header, not a message in it. A message can be
         * pushed off screen by whatever earlier tests on the same emulator
         * sent there — two round videos did, and two tests failed.
         */
        val GROUP_OPEN: BySelector = By.text("42 members")

        /** The longest a screenshot waits for the screen to stop moving. */
        const val SCREENSHOT_SETTLE_MS = 3_000L

        /** Between the two frames compared for stillness. */
        const val SCREENSHOT_FRAME_GAP_MS = 300L

        /** A swipe slow enough not to fling, about half a second; see scrollSettingsTo. */
        const val SETTLED_SWIPE_STEPS = 100

        /** Long enough for a list to come to rest after a swipe. */
        const val SETTLE_MS = 600L

        /**
         * Short, because a missing permission dialog is a valid outcome —
         * below Android 13 there is none — and this would otherwise add
         * twenty seconds of waiting for nothing to every run.
         */
        const val DIALOG_TIMEOUT = 4_000L

        /**
         * The chat the demo backend's timer writes to — the first unmuted one
         * it finds, which is the seeded "Material Design".
         */
        const val NOTIFYING_CHAT = "Material Design"
        /** Long enough past Telegram's one-second shortest video message, with the camera's opening in it. */
        const val VIDEO_NOTE_HOLD_MS = 6_000L
        /** A sent video message's bubble, by its length — any length: a locked one runs past ten seconds. */
        val VIDEO_NOTE_BUBBLE: BySelector = By.desc(Pattern.compile("Video message, \\d+:\\d{2}"))
        /** Well past the composer's 72 dp to lock, on a Pixel 6's 2.625 density. */
        const val VIDEO_NOTE_LOCK_SLIDE_PX = 320
        /** Its id in the demo backend, where it is the first chat seeded. */
        const val NOTIFYING_CHAT_ID = 1L

        /** systemui, which owns the shade and the reply field in it. */
        const val SYSTEM_UI = "com.android.systemui"

        /** Distinctive enough that finding it cannot be a coincidence. */
        const val REPLY_TEXT = "Replied from the shade"

        /**
         * Long enough for a four-second clip to leave its first second
         * behind, short enough that a stalled player is still a quick answer.
         */
        const val PLAYBACK_TIMEOUT = 6_000L

        /**
         * The caption on the demo video that has a file behind it, which is
         * also what its poster is published as.
         */
        const val VIDEO_CAPTION = "Expressive motion, slowed down"

        /** The demo's long-captioned channel photo (DEMO_LONG_CAPTION in the demo client). */
        const val LONG_CAPTION = "Field notes from the redesign week. " +
            "The team spent five days rebuilding the conversation screen around Material 3 Expressive: " +
            "springs instead of curves for every motion, shapes that morph as a button is pressed, " +
            "and colour taken from the wallpaper rather than from a palette of our own. " +
            "What came out of it is a list of small things that add up: bubbles that group by sender, " +
            "a composer that floats, and a viewer that keeps its words out of the picture. " +
            "More next week, with the screens side by side."

        /** Distinctive enough that finding it in the list cannot be luck. */
        const val NEW_GROUP_NAME = "Smoke test crit"

        /** The seeded group with more than one person talking in it. */
        const val GROUP_CHAT = "Design Circle"
        /** Where screenrecord writes, in the shell's own space. */
        const val VIDEO_ON_DEVICE = "/data/local/tmp/telegramyou-film.mp4"
        /** How long the film rests on each step, for a person to see it. */
        const val VIDEO_BEAT = 1_500L
        /** Lina Park's chat in the demo. */
        const val LINA_CHAT_ID = 2L
        const val GROUP_CHAT_ID = 3L
        const val FORUM_CHAT = "Compose Forum"
        const val MUSIC_CHANNEL = "Material Sound"

        /** The start of the demo group's oldest line; see DEMO_ARCHIVE_FIRST_LINE. */
        const val OLD_HIT_QUERY = "Kickoff"

        /**
         * A circle in the demo's stories rail, and its story's caption.
         * "Circle" rather than a person: every person in the rail also has a
         * chat of the same name, and a tap by that name can land on the row.
         */
        const val STORY_AUTHOR = "Circle"

        /** A proxy the demo pretends to reach. */
        const val PROXY_SERVER = "proxy.example.org"
        const val STORY_CAPTION = "Palette drop"
        const val APP_TITLE = "TelegramYou"

        /**
         * Long enough for a heads-up notification to retreat into the status
         * bar, which Android does after a few seconds by itself.
         */
        const val HEADS_UP_TIMEOUT = 10_000L

        /**
         * Longer than twice the demo chat's twenty-five second interval,
         * because the first message it sends arrives while the conversation
         * is still open and is deliberately suppressed.
         */
        const val NOTIFICATION_TIMEOUT = 70_000L

        /** One look at the shade before reopening it and looking again. */
        const val SHADE_POLL = 5_000L
    }

    /**
     * Whether the app's window comes to carry FLAG_SECURE ([secure]) within
     * a step's time — read off the resumed activity itself, the test running
     * in the app's process; a screenshot cannot tell, since UiAutomation's
     * may capture secure windows anyway.
     */
    private fun awaitSecureWindow(secure: Boolean): Boolean {
        val until = System.currentTimeMillis() + STEP_TIMEOUT
        while (System.currentTimeMillis() < until) {
            var flagged: Boolean? = null
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                val activity = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)
                    .firstOrNull()
                flagged = activity?.window?.attributes?.flags?.let {
                    it and android.view.WindowManager.LayoutParams.FLAG_SECURE != 0
                }
            }
            if (flagged == secure) return true
            Thread.sleep(200)
        }
        return false
    }
}
