package com.nandi.assistant.license

import java.security.SecureRandom

/**
 * One-time activation codes, handed out by the owner. Eight characters from an alphabet without look-alikes (no 0, O, 1,
 * I, L), shown as NANDI-XXXX-XXXX. The stored and compared form is the eight characters only.
 */
object ActivationCode {
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val LENGTH = 8
    private const val PREFIX = "NANDI"

    fun generate(random: SecureRandom = SecureRandom()): String =
        buildString { repeat(LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }

    /** Turns what a person typed or pasted into the stored form, or null if it cannot be a code. */
    fun normalise(typed: String): String? {
        var letters = typed.uppercase().filter { it.isLetterOrDigit() }
        if (letters.startsWith(PREFIX) && letters.length == PREFIX.length + LENGTH) letters = letters.removePrefix(PREFIX)
        return letters.takeIf { it.length == LENGTH && it.all { c -> c in ALPHABET } }
    }

    /** The form shown to people and shared by the owner. */
    fun display(code: String): String = "$PREFIX-${code.take(4)}-${code.drop(4)}"
}
