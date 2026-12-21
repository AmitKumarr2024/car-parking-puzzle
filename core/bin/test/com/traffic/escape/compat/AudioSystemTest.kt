package com.traffic.escape.compat

import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.traffic.escape.compat.audio.AudioAssetCatalog
import com.traffic.escape.compat.audio.AudioCue
import com.traffic.escape.compat.audio.AudioLifecyclePolicy
import com.traffic.escape.compat.audio.AudioSettings
import com.traffic.escape.compat.audio.AudioSettingsRepository
import com.traffic.escape.compat.audio.AudioSettingsStore
import com.traffic.escape.compat.audio.GameAudioManager
import com.traffic.escape.compat.audio.MusicTrack
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AudioSystemTest {
    @Test
    fun `audio settings validate and persist across repository recreation`() {
        val store = MemoryAudioSettingsStore()
        val repository = AudioSettingsRepository(store)
        val updated = AudioSettings(
            musicEnabled = false,
            sfxEnabled = true,
            musicVolume = 0.35f,
            sfxVolume = 0.6f
        )
        repository.update(updated)

        assertEquals(updated, AudioSettingsRepository(store).settings)
        assertFailsWith<IllegalArgumentException> { AudioSettings(musicVolume = 1.01f) }
        assertFailsWith<IllegalArgumentException> { AudioSettings(sfxVolume = -0.01f) }
    }

    @Test
    fun `catalog maps every requested screen and gameplay sound to existing assets`() {
        assertEquals(
            setOf(
                "audio/music/Main menu music.mp3",
                "audio/music/Gameplay background music.mp3",
                "audio/music/Victory music.mp3"
            ),
            AudioAssetCatalog.musicPaths.values.toSet()
        )
        assertEquals(
            setOf(
                "audio/sfx/Button click.mp3",
                "audio/sfx/Car movement.mp3",
                "audio/sfx/Invalid move.mp3",
                "audio/sfx/car acceleration.mp3",
                "audio/sfx/Car collision.mp3",
                "audio/sfx/Car exit.mp3",
                "audio/sfx/Level complete.mp3",
                "audio/sfx/Star reward.mp3",
                "audio/sfx/Coin collection.mp3",
                "audio/sfx/Hint activation.mp3"
            ),
            AudioAssetCatalog.cuePaths.values.toSet()
        )
        assertEquals(3, MusicTrack.entries.size)
    }

    @Test
    fun `music uses one continuous looping instance and same-track requests do not restart it`() {
        val home = FakeMusic()
        val manager = manager(music = mapOf(MusicTrack.HOME to home.proxy))

        manager.playMusic(MusicTrack.HOME)
        repeat(12) {
            manager.update(0.35f)
            manager.playMusic(MusicTrack.HOME)
        }

        assertTrue(home.looping)
        assertEquals(1, home.playCount)
        assertEquals(0, home.stopCount)
    }

    @Test
    fun `switching tracks stops the old instance before starting the next`() {
        val home = FakeMusic()
        val gameplay = FakeMusic()
        val manager = manager(
            music = mapOf(
                MusicTrack.HOME to home.proxy,
                MusicTrack.GAMEPLAY to gameplay.proxy
            )
        )

        manager.playMusic(MusicTrack.HOME)
        manager.update(0.35f)
        manager.playMusic(MusicTrack.GAMEPLAY)
        manager.update(0.35f)

        assertFalse(home.playing)
        assertEquals(1, home.stopCount)
        assertTrue(gameplay.playing)
        assertEquals(1, gameplay.playCount)
    }

    @Test
    fun `music pause preserves its position while UI sound effects remain available`() {
        val home = FakeMusic()
        val click = FakeSound()
        val manager = manager(
            music = mapOf(MusicTrack.HOME to home.proxy),
            sounds = mapOf(AudioCue.BUTTON_CLICK to click.proxy)
        )
        manager.playMusic(MusicTrack.HOME)
        manager.pauseMusic()

        manager.play(AudioCue.BUTTON_CLICK)
        assertEquals(1, click.playCount)
        assertFalse(home.playing)

        manager.resumeMusic()
        assertTrue(home.playing)
        assertEquals(2, home.playCount)
    }

    @Test
    fun `application pause and resume restores playback without creating another music instance`() {
        val home = FakeMusic()
        val manager = manager(music = mapOf(MusicTrack.HOME to home.proxy))
        manager.playMusic(MusicTrack.HOME)
        manager.pause()

        assertFalse(home.playing)
        manager.resume()

        assertTrue(home.playing)
        assertEquals(2, home.playCount)
        assertEquals(0, home.stopCount)
    }

    @Test
    fun `music and sfx volume and mute controls apply independently and persist`() {
        val store = MemoryAudioSettingsStore()
        val home = FakeMusic()
        val click = FakeSound()
        val manager = manager(
            music = mapOf(MusicTrack.HOME to home.proxy),
            sounds = mapOf(AudioCue.BUTTON_CLICK to click.proxy),
            store = store
        )
        manager.playMusic(MusicTrack.HOME)
        manager.update(0.35f)
        manager.play(AudioCue.BUTTON_CLICK)

        manager.setMusicVolume(0.25f)
        manager.setSfxVolume(0.4f)
        manager.setMusicEnabled(false)

        assertEquals(0.25f, home.volume)
        assertEquals(0.4f, click.lastVolume)
        assertFalse(home.playing)
        assertEquals(1, click.playCount)
        assertEquals(
            AudioSettings(musicEnabled = false, sfxEnabled = true, musicVolume = 0.25f, sfxVolume = 0.4f),
            AudioSettingsRepository(store).settings
        )

        manager.setSfxEnabled(false)
        assertEquals(1, click.stopAllCount)
        assertFalse(AudioSettingsRepository(store).settings.sfxEnabled)
    }

    @Test
    fun `one-shot effects replace predecessors without overlapping playback`() {
        val click = FakeSound()
        val coin = FakeSound()
        val manager = manager(
            sounds = mapOf(
                AudioCue.BUTTON_CLICK to click.proxy,
                AudioCue.COIN_REWARD to coin.proxy
            )
        )

        manager.play(AudioCue.BUTTON_CLICK)
        manager.play(AudioCue.BUTTON_CLICK)
        manager.play(AudioCue.COIN_REWARD)

        assertEquals(0, click.activeCount)
        assertEquals(2, click.playCount)
        assertEquals(1, coin.playCount)
        assertEquals(1, coin.activeCount)
    }

    @Test
    fun `coin reward resumes after completion cue without overlapping effects`() {
        val coin = FakeSound()
        val victory = FakeSound()
        val manager = manager(
            sounds = mapOf(
                AudioCue.COIN_REWARD to coin.proxy,
                AudioCue.VICTORY to victory.proxy
            )
        )

        manager.play(AudioCue.COIN_REWARD)
        manager.play(AudioCue.VICTORY)

        assertEquals(0, coin.activeCount)
        assertEquals(1, victory.activeCount)
        manager.update(AudioCue.VICTORY.durationSeconds + 0.1f)

        assertEquals(1, coin.activeCount)
        assertEquals(0, victory.activeCount)
        assertEquals(2, coin.playCount)
    }

    @Test
    fun `missing music and sound assets are skipped without failing gameplay`() {
        val manager = manager(music = emptyMap(), sounds = emptyMap())

        manager.playMusic(MusicTrack.HOME)
        manager.play(AudioCue.BUTTON_CLICK)
        manager.update(0.016f)

        assertTrue(manager.settings.musicEnabled)
        assertTrue(manager.settings.sfxEnabled)
    }

    @Test
    fun `disposal stops active resources and is idempotent`() {
        val home = FakeMusic()
        val click = FakeSound()
        val driving = FakeSound()
        val manager = manager(
            music = mapOf(MusicTrack.HOME to home.proxy),
            sounds = mapOf(
                AudioCue.BUTTON_CLICK to click.proxy,
                AudioCue.VEHICLE_DRIVING to driving.proxy
            )
        )
        manager.playMusic(MusicTrack.HOME)
        manager.play(AudioCue.BUTTON_CLICK)
        manager.startVehicleDrivingSound("vehicle-a")

        manager.dispose()
        manager.dispose()

        assertEquals(1, home.stopCount)
        assertEquals(1, click.stopAllCount)
        assertEquals(1, driving.stopAllCount)
        assertFailsWith<IllegalStateException> { manager.play(AudioCue.BUTTON_CLICK) }
    }

    @Test
    fun `lifecycle resumes only enabled music that was playing before pause`() {
        assertTrue(AudioLifecyclePolicy.shouldResumeMusic(musicEnabled = true, wasPlayingBeforePause = true))
        assertFalse(AudioLifecyclePolicy.shouldResumeMusic(musicEnabled = false, wasPlayingBeforePause = true))
        assertFalse(AudioLifecyclePolicy.shouldResumeMusic(musicEnabled = true, wasPlayingBeforePause = false))
    }

    private fun manager(
        music: Map<MusicTrack, Music> = emptyMap(),
        sounds: Map<AudioCue, Sound> = emptyMap(),
        store: AudioSettingsStore = MemoryAudioSettingsStore()
    ) = GameAudioManager(music, sounds, store)

    private class MemoryAudioSettingsStore : AudioSettingsStore {
        private var value = AudioSettings()

        override fun load(): AudioSettings = value

        override fun save(settings: AudioSettings) {
            value = settings
        }
    }

    private class FakeMusic : InvocationHandler {
        var playing = false
        var looping = false
        var volume = 0f
        var playCount = 0
        var stopCount = 0
        val proxy: Music = Proxy.newProxyInstance(
            Music::class.java.classLoader,
            arrayOf(Music::class.java),
            this
        ) as Music

        override fun invoke(proxy: Any, method: Method, args: Array<out Any?>?): Any? {
            val arguments = args.orEmpty()
            when (method.name) {
                "play" -> {
                    playing = true
                    playCount++
                }
                "pause" -> playing = false
                "stop" -> {
                    playing = false
                    stopCount++
                }
                "isPlaying" -> return playing
                "setLooping" -> looping = arguments[0] as Boolean
                "isLooping" -> return looping
                "setVolume" -> volume = arguments[0] as Float
                "getVolume" -> return volume
                "hashCode" -> return System.identityHashCode(proxy)
                "equals" -> return proxy === arguments.firstOrNull()
                "toString" -> return "FakeMusic"
            }
            return defaultValue(method.returnType)
        }
    }

    private class FakeSound : InvocationHandler {
        private var nextId = 0L
        private val playingIds = mutableSetOf<Long>()
        var playCount = 0
        var stopAllCount = 0
        var lastVolume = 0f
        val activeCount: Int
            get() = playingIds.size
        val proxy: Sound = Proxy.newProxyInstance(
            Sound::class.java.classLoader,
            arrayOf(Sound::class.java),
            this
        ) as Sound

        override fun invoke(proxy: Any, method: Method, args: Array<out Any?>?): Any? {
            val arguments = args.orEmpty()
            when (method.name) {
                "play", "loop" -> {
                    val id = ++nextId
                    playingIds += id
                    playCount++
                    lastVolume = arguments.firstOrNull() as? Float ?: 1f
                    return id
                }
                "isPlaying" -> return if (arguments.isEmpty()) {
                    playingIds.isNotEmpty()
                } else {
                    arguments[0] as Long in playingIds
                }
                "stop" -> {
                    if (arguments.isEmpty()) {
                        playingIds.clear()
                        stopAllCount++
                    } else {
                        playingIds.remove(arguments[0] as Long)
                    }
                }
                "setVolume" -> lastVolume = arguments.last() as Float
                "pause", "resume" -> Unit
                "hashCode" -> return System.identityHashCode(proxy)
                "equals" -> return proxy === arguments.firstOrNull()
                "toString" -> return "FakeSound"
            }
            return defaultValue(method.returnType)
        }

    }

    private companion object {
        fun defaultValue(type: Class<*>): Any? = when (type) {
            java.lang.Boolean.TYPE -> false
            java.lang.Long.TYPE -> 0L
            java.lang.Integer.TYPE -> 0
            java.lang.Float.TYPE -> 0f
            java.lang.Double.TYPE -> 0.0
            java.lang.Void.TYPE -> null
            else -> null
        }
    }
}
