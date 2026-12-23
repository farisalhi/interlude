package com.farisalhi.interlude

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.Locale

/**
 * Reads words aloud with the phone's own text-to-speech, offline only: it picks
 * an English voice that's installed on the device and never asks the engine to
 * synthesise over the network. If there's no such voice (or no engine), it says
 * it isn't [available] and the speak button stays hidden.
 */
internal class Speaker(context: Context) {
    var available by mutableStateOf(false)
        private set
    var speaking by mutableStateOf(false)
        private set
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            val engine = tts ?: return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) return@TextToSpeech
            val voice = offlineEnglishVoice(engine)
            if (voice != null) engine.voice = voice
            else if (engine.setLanguage(Locale.US) < TextToSpeech.LANG_AVAILABLE) return@TextToSpeech
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { main.post { speaking = true } }
                override fun onDone(utteranceId: String?) { main.post { speaking = false } }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { main.post { speaking = false } }
                override fun onStop(utteranceId: String?, interrupted: Boolean) { main.post { speaking = false } }
            })
            main.post { available = true }
        }
    }

    /** An installed English voice that doesn't need the network, US first. */
    private fun offlineEnglishVoice(engine: TextToSpeech): Voice? {
        val voices = runCatching { engine.voices }.getOrNull().orEmpty().filter { voice ->
            voice.locale.language == "en" &&
                !voice.isNetworkConnectionRequired &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voice.features
        }
        return voices.sortedWith(
            compareByDescending<Voice> { it.locale.country == "US" }.thenByDescending { it.quality }
        ).firstOrNull()
    }

    fun speak(text: String) {
        val engine = tts ?: return
        val params = Bundle().apply {
            // Never fall back to network synthesis.
            putString(TextToSpeech.Engine.KEY_FEATURE_NETWORK_SYNTHESIS, "false")
        }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "word")
    }

    fun stop() {
        tts?.stop()
        speaking = false
    }

    fun shutdown() {
        tts?.shutdown()
        tts = null
    }
}

@Composable
internal fun rememberSpeaker(): Speaker {
    val context = LocalContext.current
    val speaker = remember { Speaker(context) }
    DisposableEffect(speaker) { onDispose { speaker.shutdown() } }
    return speaker
}

/**
 * Says [text] aloud; tapped while speaking, it stops. Shows a sound wave while
 * it talks. Nothing at all when the phone has no offline English voice.
 */
@Composable
internal fun SpeakButton(text: String, modifier: Modifier = Modifier, speaker: Speaker = rememberSpeaker()) {
    val haptics = rememberAppHaptics()
    // The engine takes a moment to say it's ready. The button's space is kept for it,
    // so it fades in beside the text rather than nudging it.
    androidx.compose.foundation.layout.Box(modifier.size(48.dp)) {
    androidx.compose.animation.AnimatedVisibility(speaker.available, enter = androidx.compose.animation.fadeIn()) {
    FilledTonalIconButton(
        onClick = {
            haptics(Haptic.Tick)
            if (speaker.speaking) speaker.stop() else speaker.speak(text)
        },
        colors = if (speaker.speaking) IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) else IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    ) {
        Crossfade(speaker.speaking, label = "Speak icon") { speaking ->
            Icon(
                if (speaking) Icons.Rounded.GraphicEq else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = if (speaking) "Stop" else "Say “$text”",
                modifier = Modifier.size(22.dp)
            )
        }
    }
    }
    }
}
