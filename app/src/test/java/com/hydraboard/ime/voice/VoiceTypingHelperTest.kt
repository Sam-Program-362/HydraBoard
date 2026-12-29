package com.hydraboard.ime.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceTypingHelperTest {

    @Test
    fun prefersGoogleVoiceImeAndIgnoresSelfAndNonVoice() {
        val candidates = listOf(
            VoiceImeCandidate("com.hydraboard.ime/.service.HydraInputMethodService", "voice", "HydraBoard"),
            VoiceImeCandidate("com.example.other/.VoiceIme", "keyboard", "Other Keyboard"),
            VoiceImeCandidate("com.thirdparty.dictate/.DictateService", "voice", "ThirdParty"),
            VoiceImeCandidate("com.google.android.tts/com.google.android.apps.speech.tts.googletts.settings.asr.voiceime.VoiceInputMethodService", "voice", "Google Voice Typing"),
        )
        val picked = VoiceTypingHelper.pickVoiceIme(candidates)
        assertEquals("Google Voice Typing", picked?.label)
    }

    @Test
    fun fallsBackToFirstEnabledExternalVoiceIme() {
        val candidates = listOf(
            VoiceImeCandidate("org.example.whisper/.WhisperIme", "voice", "Whisper IME"),
        )
        assertEquals("org.example.whisper/.WhisperIme", VoiceTypingHelper.pickVoiceIme(candidates)?.imeId)
    }

    @Test
    fun returnsNullWhenNoExternalVoiceImeIsEnabled() {
        val candidates = listOf(
            VoiceImeCandidate("com.hydraboard.ime/.service.HydraInputMethodService", "voice", "HydraBoard"),
            VoiceImeCandidate("com.example.kb/.KbService", "keyboard", "Keyboard"),
        )
        assertNull(VoiceTypingHelper.pickVoiceIme(candidates))
    }
}
