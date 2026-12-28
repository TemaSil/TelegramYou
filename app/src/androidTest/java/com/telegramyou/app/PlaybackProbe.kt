package com.telegramyou.app

import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** Timed PCM silence, no account, network or audio recording. Measures player events, not speaker output. */
@UnstableApi
internal fun measureMusicStartup() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val rate = 48000
    val bytesPerSecond = rate * 4
    val size = bytesPerSecond * 3
    val wav = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray())
        putInt(16).putShort(1).putShort(2).putInt(rate).putInt(bytesPerSecond)
        putShort(4).putShort(16).put("data".toByteArray()).putInt(size)
    }.array()
    val report = StringBuilder("startupBufferMs,cachedBytes,startMs,transitionMs,uncachedBytesAtSecondStart\n")
    for (buffer in listOf(1000, 500)) {
        for (prefix in listOf(0, 512 * 1024)) {
            val done = CountDownLatch(1)
            val transferred = AtomicLong()
            val source = DataSource.Factory {
                val delegate = ByteArrayDataSource(wav)
                object : DataSource by delegate {
                    var position = 0L
                    var start = 0L
                    var bytes = 0L
                    override fun open(dataSpec: DataSpec): Long {
                        position = dataSpec.position
                        start = SystemClock.elapsedRealtime()
                        bytes = 0
                        return delegate.open(dataSpec)
                    }
                    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                        val count = delegate.read(buffer, offset, minOf(length, 8192))
                        if (count > 0) {
                            val remote = (position + count - maxOf(position, prefix.toLong())).coerceAtLeast(0)
                            bytes += remote
                            position += count
                            val delay = start + bytes * 1000 / (bytesPerSecond * 2) - SystemClock.elapsedRealtime()
                            if (delay > 0) Thread.sleep(delay)
                            transferred.addAndGet(remote)
                        }
                        return count
                    }
                }
            }
            lateinit var player: ExoPlayer
            var failure: PlaybackException? = null
            var began = 0L
            var first = -1L
            var gap = -1L
            var second = false
            instrumentation.runOnMainSync {
                player = ExoPlayer.Builder(instrumentation.targetContext)
                    .setMediaSourceFactory(DefaultMediaSourceFactory(source))
                    .setLoadControl(DefaultLoadControl.Builder()
                        .setBufferDurationsMsForStreaming(50000, 50000, buffer, 2000).build())
                    .build()
                fun start() {
                    began = SystemClock.elapsedRealtime()
                    player.setMediaItem(MediaItem.fromUri("https://example.invalid/probe-$second.wav"))
                    player.prepare()
                    player.play()
                }
                player.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        failure = error
                        done.countDown()
                    }
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (!isPlaying) return
                        val elapsed = SystemClock.elapsedRealtime() - began
                        if (!second && first < 0) first = elapsed
                        if (second && gap < 0) {
                            gap = elapsed
                            report.appendLine("$buffer,$prefix,$first,$gap,${transferred.get()}")
                            done.countDown()
                        }
                    }
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_ENDED && !second) {
                            second = true
                            transferred.set(0)
                            start()
                        }
                    }
                })
                start()
            }
            try {
                check(done.await(25, TimeUnit.SECONDS)) { "Playback probe timed out" }
                failure?.let { throw it }
                check(first >= 0 && gap >= 0)
            } finally {
                instrumentation.runOnMainSync { player.release() }
            }
        }
    }
    TestStorage().openOutputFile("frames-music-startup.txt").use { it.write(report.toString().toByteArray()) }
}
