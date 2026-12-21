package com.traffic.escape.compat.audio

import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.Gdx

enum class MusicTrack(val assetPath: String) {
    HOME("audio/music/Main menu music.mp3"),
    GAMEPLAY("audio/music/Gameplay background music.mp3"),
    VICTORY("audio/music/Victory music.mp3")
}

enum class AudioCue(val assetPath: String, val durationSeconds: Float) {
    BUTTON_CLICK("audio/sfx/Button click.mp3", 0.496f),
    VEHICLE_MOVED("audio/sfx/Car movement.mp3", 6.864f),
    INVALID_MOVE("audio/sfx/Invalid move.mp3", 2.116f),
    VEHICLE_DRIVING("audio/sfx/car acceleration.mp3", 28.56f),
    VEHICLE_BUMP("audio/sfx/Car collision.mp3", 5.068f),
    VEHICLE_EXIT("audio/sfx/Car exit.mp3", 3.624f),
    LEVEL_COMPLETE("audio/sfx/Level complete.mp3", 3.312f),
    VICTORY("audio/sfx/Star reward.mp3", 3.344f),
    COIN_REWARD("audio/sfx/Coin collection.mp3", 2.088f),
    BOOSTER_ACTIVATION("audio/sfx/Hint activation.mp3", 5.042f)
}

object AudioAssetCatalog {
    val musicPaths = MusicTrack.entries.associateWith(MusicTrack::assetPath)
    val cuePaths = AudioCue.entries.associateWith(AudioCue::assetPath)

    fun queue(manager: AssetManager) {
        musicPaths.values.distinct().forEach { path ->
            if (isAvailable(path)) {
                manager.load(path, Music::class.java)
            } else {
                warnMissing(path)
            }
        }
        cuePaths.values.distinct().forEach { path ->
            if (isAvailable(path)) {
                manager.load(path, Sound::class.java)
            } else {
                warnMissing(path)
            }
        }
    }

    fun loadedMusic(manager: AssetManager): Map<MusicTrack, Music> =
        musicPaths.mapNotNull { (track, path) ->
            if (!manager.isLoaded(path, Music::class.java)) {
                null
            } else {
                track to manager.get(path, Music::class.java)
            }
        }.toMap()

    fun loadedCues(manager: AssetManager): Map<AudioCue, Sound> =
        cuePaths.mapNotNull { (cue, path) ->
            if (!manager.isLoaded(path, Sound::class.java)) {
                null
            } else {
                cue to manager.get(path, Sound::class.java)
            }
        }.toMap()

    private fun isAvailable(path: String): Boolean =
        Gdx.files?.internal(path)?.exists() ?: true

    private fun warnMissing(path: String) {
        Gdx.app?.error("AudioAssetCatalog", "Missing optional audio asset '$path'; related audio is disabled.")
    }
}
