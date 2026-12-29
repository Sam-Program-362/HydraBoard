package com.hydraboard.ime.voice

import android.content.Context
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.inputmethod.InputMethodManager

/**
 * Pure-Kotlin representation of an installed IME subtype candidate for unit testing.
 */
data class VoiceImeCandidate(
    val imeId: String,
    val subtypeMode: String,
    val label: String = imeId,
)

sealed interface VoiceHandoffResult {
    data class Switched(val imeId: String, val label: String) : VoiceHandoffResult
    data class Unavailable(val message: String) : VoiceHandoffResult
}

/**
 * Finds and switches to an enabled Android system voice-input IME/subtype.
 * Never blocks typing and never crashes when no voice IME is installed.
 */
object VoiceTypingHelper {
    private const val VOICE_MODE = "voice"
    private const val SELF_PACKAGE = "com.hydraboard.ime"

    /**
     * Pure selector for unit tests: picks an enabled `"voice"` IME subtype,
     * excluding HydraBoard itself and preferring Google/system voice typing.
     */
    fun pickVoiceIme(
        candidates: List<VoiceImeCandidate>,
        selfPackagePrefix: String = SELF_PACKAGE,
    ): VoiceImeCandidate? {
        val voiceCandidates = candidates.filter { candidate ->
            candidate.subtypeMode.equals(VOICE_MODE, ignoreCase = true) &&
                !candidate.imeId.startsWith(selfPackagePrefix)
        }
        if (voiceCandidates.isEmpty()) return null
        return voiceCandidates.firstOrNull {
            it.imeId.contains("google", ignoreCase = true) ||
                it.imeId.contains("voice", ignoreCase = true)
        } ?: voiceCandidates.first()
    }

    /**
     * Performs the handoff from HydraBoard to the system voice-typing IME.
     */
    fun handoffToSystemVoiceInput(
        context: Context,
        service: InputMethodService,
    ): VoiceHandoffResult {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            ?: return VoiceHandoffResult.Unavailable("Voice input service is unavailable on this device.")

        return runCatching {
            val enabledList = imm.enabledInputMethodList
            val candidates = mutableListOf<VoiceImeCandidate>()
            val subtypeLookup = mutableMapOf<String, android.view.inputmethod.InputMethodSubtype>()

            for (imi in enabledList) {
                val subtypes = imm.getEnabledInputMethodSubtypeList(imi, true)
                for (sub in subtypes) {
                    if (sub.mode.equals(VOICE_MODE, ignoreCase = true)) {
                        val key = "${imi.id}|${sub.hashCode()}"
                        subtypeLookup[key] = sub
                        candidates.add(
                            VoiceImeCandidate(
                                imeId = imi.id,
                                subtypeMode = sub.mode,
                                label = imi.loadLabel(context.packageManager).toString(),
                            )
                        )
                    }
                }
            }

            val chosen = pickVoiceIme(candidates)
                ?: return@runCatching VoiceHandoffResult.Unavailable(
                    "No voice typing keyboard is enabled. Enable Google Voice Typing in Android Settings."
                )

            val chosenSubtype = subtypeLookup.entries.firstOrNull {
                it.key.startsWith("${chosen.imeId}|")
            }?.value

            if (chosenSubtype != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                service.switchInputMethod(chosen.imeId, chosenSubtype)
            } else {
                service.switchInputMethod(chosen.imeId)
            }
            VoiceHandoffResult.Switched(chosen.imeId, chosen.label)
        }.getOrElse { err ->
            VoiceHandoffResult.Unavailable(err.message ?: "Could not switch to voice input.")
        }
    }
}
