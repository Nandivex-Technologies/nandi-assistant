package com.nandi.assistant.license

/** What the activation code says about its owner and their plan, as shown on the Profile page. Times are in ms. */
data class LicenseProfile(
    val code: String,
    val name: String? = null,
    val email: String? = null,
    val phone: String? = null,
    /** "trial", "free" or "paid" as the server wrote it; older codes have none. */
    val plan: String? = null,
    val note: String? = null,
    val createdAt: Long? = null,
    val activatedAt: Long? = null,
    /** End of the plan; null for a code that never expires. */
    val validUntil: Long? = null
) {
    /** The saved address, or the one inside the note the website writes as "Website: Name <address>". */
    val contactEmail: String?
        get() = email ?: note?.takeIf { it.startsWith(WEBSITE_NOTE) || it.startsWith(TRIAL_NOTE) }
            ?.substringAfter('<', "")?.substringBefore('>')?.takeIf { '@' in it }

    val planName: String
        get() = when {
            plan == "trial" -> "Free trial"
            plan == "paid" -> "Paid"
            plan == "free" -> "Complimentary"
            // A trial that was paid for later keeps its note, so the length of the period tells the two apart.
            note?.startsWith(TRIAL_NOTE) == true && validUntil != null && createdAt != null &&
                validUntil - createdAt <= 10 * DAY_MS -> "Free trial"
            note?.startsWith(TRIAL_NOTE) == true || note?.startsWith(WEBSITE_NOTE) == true -> "Paid"
            validUntil == null -> "Lifetime"
            else -> "Standard"
        }

    /** How long the plan still runs, counting a started day as a day, and in hours during the last one. */
    fun timeLeft(now: Long): String {
        val left = (validUntil ?: return "No end date") - now
        return when {
            left <= 0 -> "Ended"
            left < DAY_MS -> count((left + HOUR_MS - 1) / HOUR_MS, "hour")
            else -> count((left + DAY_MS - 1) / DAY_MS, "day")
        }
    }

    private fun count(n: Long, unit: String) = "$n $unit${if (n == 1L) "" else "s"} left"

    private companion object {
        const val WEBSITE_NOTE = "Website:"
        const val TRIAL_NOTE = "Free trial:"
        const val HOUR_MS = 60L * 60 * 1000
        const val DAY_MS = 24 * HOUR_MS
    }
}
