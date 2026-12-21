package com.traffic.escape.compat.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound

internal object AudioLifecyclePolicy {
    fun shouldResumeMusic(musicEnabled: Boolean, wasPlayingBeforePause: Boolean): Boolean =
        musicEnabled && wasPlayingBeforePause
}

class GameAudioManager internal constructor(
    private val musicAssets: Map<MusicTrack, Music>,
    private val soundAssets: Map<AudioCue, Sound>,
    private val settingsStore: AudioSettingsStore
) {
    private enum class MusicTransition {
        NONE,
        FADING_OUT,
        FADING_IN
    }

    constructor(assetManager: AssetManager, settingsStore: AudioSettingsStore) : this(
        AudioAssetCatalog.loadedMusic(assetManager),
        AudioAssetCatalog.loadedCues(assetManager),
        settingsStore
    )

    private val settingsRepository = AudioSettingsRepository(settingsStore)
    private val activeDrivingVehicles = linkedSetOf<String>()
    private val missingAssetWarnings = mutableSetOf<String>()
    private var drivingSoundId: Long? = null
    private var activeCue: AudioCue? = null
    private var activeCueId: Long? = null
    private var activeCueRemaining = 0f
    private var pendingCoinReward = false
    private var currentMusic: Music? = null
    private var currentTrack: MusicTrack? = null
    private var requestedTrack: MusicTrack? = null
    private var pendingTrack: MusicTrack? = null
    private var transition = MusicTransition.NONE
    private var transitionElapsed = 0f
    private var applicationPaused = false
    private var musicPaused = false
    private var wasPlayingBeforeApplicationPause = false
    private var wasPlayingBeforeMusicPause = false
    private var disposed = false

    val settings: AudioSettings
        get() = settingsRepository.settings

    fun setMusicEnabled(enabled: Boolean) {
        checkNotDisposed()
        if (settings.musicEnabled == enabled) return
        saveSettings(settings.copy(musicEnabled = enabled))
        if (enabled) {
            if (!applicationPaused && !musicPaused) requestedTrack?.let(::playMusic)
        } else {
            stopCurrentMusic(clearRequest = false)
        }
    }

    fun setSfxEnabled(enabled: Boolean) {
        checkNotDisposed()
        if (settings.sfxEnabled == enabled) return
        saveSettings(settings.copy(sfxEnabled = enabled))
        if (!enabled) {
            stopAllSounds()
            activeCue = null
            activeCueId = null
            activeCueRemaining = 0f
            pendingCoinReward = false
            drivingSoundId = null
        } else {
            startDrivingSoundIfNeeded()
        }
    }

    fun setMusicVolume(volume: Float) {
        checkNotDisposed()
        saveSettings(settings.copy(musicVolume = volume))
        applyMusicVolume()
    }

    fun setSfxVolume(volume: Float) {
        checkNotDisposed()
        saveSettings(settings.copy(sfxVolume = volume))
        activeCue?.let { cue ->
            val id = activeCueId
            val sound = soundAssets[cue]
            if (id != null && sound != null) sound.setVolume(id, settings.sfxVolume)
        }
        drivingSoundId?.let { id ->
            soundAssets[AudioCue.VEHICLE_DRIVING]?.setVolume(id, settings.sfxVolume)
        }
    }

    fun playMusic(track: MusicTrack) {
        checkNotDisposed()
        val nextMusic = musicAssets[track]
        if (nextMusic == null) {
            warnMissing(track.assetPath)
            return
        }
        requestedTrack = track
        if (!settings.musicEnabled || applicationPaused || musicPaused) return
        if (pendingTrack == track) return

        if (currentTrack == track && currentMusic?.isPlaying == true) {
            pendingTrack = null
            if (transition == MusicTransition.FADING_OUT) {
                transition = MusicTransition.FADING_IN
                transitionElapsed = TRANSITION_SECONDS - transitionElapsed
            }
            return
        }

        pendingTrack = track
        if (currentMusic?.isPlaying == true) {
            transition = MusicTransition.FADING_OUT
            transitionElapsed = 0f
        } else {
            startPendingMusic()
        }
    }

    fun stopMusic() {
        checkNotDisposed()
        stopCurrentMusic(clearRequest = true)
    }

    fun pauseMusic() {
        checkNotDisposed()
        if (musicPaused) return
        musicPaused = true
        wasPlayingBeforeMusicPause = currentMusic?.isPlaying == true
        currentMusic?.pause()
    }

    fun resumeMusic() {
        checkNotDisposed()
        if (!musicPaused) return
        musicPaused = false
        if (settings.musicEnabled && !applicationPaused) {
            val requested = requestedTrack
            if (requested != null && requested != currentTrack) {
                playMusic(requested)
            } else if (AudioLifecyclePolicy.shouldResumeMusic(
                    settings.musicEnabled,
                    wasPlayingBeforeMusicPause
                )
            ) {
                currentMusic?.play()
            } else if (currentMusic == null) {
                requested?.let(::playMusic)
            }
        }
        wasPlayingBeforeMusicPause = false
    }

    fun pauseDrivingSound() {
        checkNotDisposed()
        stopDrivingSound()
    }

    fun resumeDrivingSound() {
        checkNotDisposed()
        startDrivingSoundIfNeeded()
    }

    fun play(cue: AudioCue) {
        checkNotDisposed()
        if (!settings.sfxEnabled || applicationPaused) return
        if (soundAssets[cue] == null) {
            warnMissing(cue.assetPath)
            return
        }
        if (activeCue == AudioCue.COIN_REWARD && cue in COMPLETION_CUES) {
            pendingCoinReward = true
        } else if (cue !in COMPLETION_CUES) {
            pendingCoinReward = false
        }
        stopActiveOneShot()
        startOneShot(cue)
    }

    fun startVehicleDrivingSound(vehicleId: String) {
        checkNotDisposed()
        require(vehicleId.isNotBlank())
        if (activeDrivingVehicles.add(vehicleId)) startDrivingSoundIfNeeded()
    }

    fun stopVehicleDrivingSound(vehicleId: String) {
        checkNotDisposed()
        activeDrivingVehicles.remove(vehicleId)
        if (activeDrivingVehicles.isEmpty()) stopDrivingSound()
    }

    fun update(delta: Float) {
        checkNotDisposed()
        require(delta >= 0f)
        if (!applicationPaused && !musicPaused) updateMusicTransition(delta)
        if (!applicationPaused && settings.sfxEnabled) updateOneShot(delta)
    }

    fun pause() {
        checkNotDisposed()
        if (applicationPaused) return
        applicationPaused = true
        wasPlayingBeforeApplicationPause = currentMusic?.isPlaying == true
        currentMusic?.pause()
        soundAssets.values.distinct().forEach { it.pause() }
    }

    fun resume() {
        checkNotDisposed()
        if (!applicationPaused) return
        applicationPaused = false
        if (settings.sfxEnabled) {
            soundAssets.values.distinct().forEach { it.resume() }
            startDrivingSoundIfNeeded()
        }
        if (!musicPaused && AudioLifecyclePolicy.shouldResumeMusic(
                settings.musicEnabled,
                wasPlayingBeforeApplicationPause
            )
        ) {
            currentMusic?.play()
        } else if (!musicPaused && settings.musicEnabled && currentMusic == null) {
            requestedTrack?.let(::playMusic)
        }
        wasPlayingBeforeApplicationPause = false
    }

    fun dispose() {
        if (disposed) return
        stopCurrentMusic(clearRequest = true)
        stopAllSounds()
        activeDrivingVehicles.clear()
        activeCue = null
        activeCueId = null
        activeCueRemaining = 0f
        pendingCoinReward = false
        drivingSoundId = null
        // The shared AssetManager owns the Music and Sound resources.
        disposed = true
    }

    private fun updateMusicTransition(delta: Float) {
        when (transition) {
            MusicTransition.NONE -> Unit
            MusicTransition.FADING_OUT -> {
                transitionElapsed = (transitionElapsed + delta).coerceAtMost(TRANSITION_SECONDS)
                applyMusicVolume()
                if (transitionElapsed >= TRANSITION_SECONDS) {
                    currentMusic?.stop()
                    currentMusic = null
                    currentTrack = null
                    transition = MusicTransition.NONE
                    startPendingMusic()
                }
            }
            MusicTransition.FADING_IN -> {
                transitionElapsed = (transitionElapsed + delta).coerceAtMost(TRANSITION_SECONDS)
                applyMusicVolume()
                if (transitionElapsed >= TRANSITION_SECONDS) {
                    transition = MusicTransition.NONE
                    applyMusicVolume()
                }
            }
        }
    }

    private fun startDrivingSoundIfNeeded() {
        if (!settings.sfxEnabled || applicationPaused ||
            activeDrivingVehicles.isEmpty() || drivingSoundId != null
        ) return
        val sound = soundAssets[AudioCue.VEHICLE_DRIVING]
        if (sound == null) {
            warnMissing(AudioCue.VEHICLE_DRIVING.assetPath)
            return
        }
        drivingSoundId = sound.loop(settings.sfxVolume)
    }

    private fun stopDrivingSound() {
        val id = drivingSoundId ?: return
        soundAssets[AudioCue.VEHICLE_DRIVING]?.stop(id)
        drivingSoundId = null
    }

    private fun startOneShot(cue: AudioCue) {
        val sound = soundAssets[cue]
        if (sound == null) {
            warnMissing(cue.assetPath)
            return
        }
        activeCueId = sound.play(settings.sfxVolume)
        activeCue = cue
        activeCueRemaining = cue.durationSeconds + SOUND_END_GUARD_SECONDS
    }

    private fun updateOneShot(delta: Float) {
        if (activeCue == null) return
        activeCueRemaining = (activeCueRemaining - delta).coerceAtLeast(0f)
        if (activeCueRemaining > 0f) return

        val completedCue = activeCue
        stopActiveOneShot()
        if (pendingCoinReward && completedCue in COMPLETION_CUES) {
            pendingCoinReward = false
            startOneShot(AudioCue.COIN_REWARD)
        } else {
            pendingCoinReward = false
        }
    }

    private fun stopActiveOneShot() {
        val cue = activeCue
        val id = activeCueId
        if (cue != null && id != null) soundAssets[cue]?.stop(id)
        activeCue = null
        activeCueId = null
        activeCueRemaining = 0f
    }

    private fun stopAllSounds() {
        soundAssets.values.distinct().forEach { it.stop() }
    }

    private fun startPendingMusic() {
        val nextTrack = pendingTrack ?: return
        val nextMusic = musicAssets[nextTrack]
        if (nextMusic == null) {
            warnMissing(nextTrack.assetPath)
            pendingTrack = null
            return
        }
        pendingTrack = null
        currentMusic?.stop()
        currentTrack = nextTrack
        currentMusic = nextMusic
        transition = MusicTransition.FADING_IN
        transitionElapsed = 0f
        nextMusic.isLooping = true
        nextMusic.volume = 0f
        nextMusic.play()
    }

    private fun stopCurrentMusic(clearRequest: Boolean) {
        currentMusic?.stop()
        currentMusic = null
        currentTrack = null
        pendingTrack = null
        transition = MusicTransition.NONE
        transitionElapsed = 0f
        wasPlayingBeforeApplicationPause = false
        wasPlayingBeforeMusicPause = false
        if (clearRequest) requestedTrack = null
    }

    private fun applyMusicVolume() {
        val multiplier = when (transition) {
            MusicTransition.NONE -> 1f
            MusicTransition.FADING_OUT ->
                1f - (transitionElapsed / TRANSITION_SECONDS).coerceIn(0f, 1f)
            MusicTransition.FADING_IN ->
                (transitionElapsed / TRANSITION_SECONDS).coerceIn(0f, 1f)
        }
        currentMusic?.volume = settings.musicVolume * multiplier
    }

    private fun saveSettings(next: AudioSettings) {
        settingsRepository.update(next)
    }

    private fun warnMissing(path: String) {
        if (missingAssetWarnings.add(path)) {
            Gdx.app?.error("GameAudioManager", "Missing optional audio asset '$path'; playback was skipped.")
        }
    }

    private fun checkNotDisposed() {
        check(!disposed) { "Audio manager has been disposed." }
    }

    private companion object {
        const val TRANSITION_SECONDS = 0.35f
        const val SOUND_END_GUARD_SECONDS = 0.08f
        val COMPLETION_CUES = setOf(AudioCue.LEVEL_COMPLETE, AudioCue.VICTORY)
    }
}
