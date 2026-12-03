package com.nandi.assistant.license

import java.security.SecureRandom

/**
 * One-time activation codes, handed out by the owner. Twelve random characters from an alphabet without look-alikes
 * (no 0, O, 1, I, L), shown as NANDI-XXXX-XXXX-XXXX. The person must type the whole code, including NANDI. The stored
 * and compared form is the twelve characters only.
 */
object ActivationCode {
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val LENGTH = 12
    private const val PREFIX = "NANDI"

    fun generate(random: SecureRandom = SecureRandom()): String =
        buildString { repeat(LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }

    /** Turns what a person typed or pasted into the stored form. The NANDI prefix is required. Null if it cannot be a code. */
    fun normalise(typed: String): String? {
        val letters = typed.uppercase().filter { it.isLetterOrDigit() }
        if (!letters.startsWith(PREFIX)) return null
        val body = letters.removePrefix(PREFIX)
        return body.takeIf { it.length == LENGTH && it.all { c -> c in ALPHABET } }
    }

    /** Live formatting while typing or pasting: capitals, no stray characters, dashes after NANDI and every four characters. */
    fun formatTyping(typed: String): String {
        val letters = typed.uppercase().filter { it.isLetterOrDigit() }.take(PREFIX.length + LENGTH)
        val head = letters.take(PREFIX.length)
        val groups = letters.drop(PREFIX.length).chunked(4)
        return (listOf(head) + groups).filter { it.isNotEmpty() }.joinToString("-")
    }

    /** The form shown to people and shared by the owner. */
    fun display(code: String): String = (listOf(PREFIX) + code.chunked(4)).joinToString("-")
}
