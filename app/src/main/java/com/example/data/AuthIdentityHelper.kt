package com.example.data

import java.util.Locale

/**
 * Single source of truth for User ID normalization, synthetic Firebase Auth email formatting,
 * and login candidate resolution so Sign Up and Log In can never drift apart.
 */
object AuthIdentityHelper {
    const val SYNTHETIC_DOMAIN = "chatapp.local"

    /**
     * Normalizes a Morgan User ID by trimming whitespace, stripping an optional leading '@',
     * lowercasing, and removing any spaces.
     */
    fun normalizeUserId(input: String): String =
        input.trim().removePrefix("@").lowercase(Locale.US).replace(" ", "")

    /**
     * Returns true only when [input] is a real email address (has characters both before and after '@'),
     * so a handle typed with a leading '@' (e.g. "@rahul_07") is treated as a User ID.
     */
    fun isEmailInput(input: String): Boolean {
        val clean = input.trim().lowercase(Locale.US)
        val atIndex = clean.indexOf('@')
        return atIndex > 0 && atIndex < clean.lastIndex
    }

    /**
     * Converts a raw User ID or email input into the canonical Firebase Auth email string.
     * - If the cleaned input is an email address (e.g. "alice@gmail.com"), returns it trimmed & lowercased.
     * - Otherwise formats it as "<normalizedUserId>@chatapp.local".
     */
    fun toSyntheticEmail(input: String): String {
        val clean = input.trim().lowercase(Locale.US)
        return if (isEmailInput(clean)) {
            clean
        } else {
            "${normalizeUserId(clean)}@$SYNTHETIC_DOMAIN"
        }
    }

    /**
     * Builds an ordered, deduplicated list of candidate Firebase Auth emails for Log In.
     * - For direct email inputs, tries only the cleaned email.
     * - For User ID inputs (with or without a leading '@'), prioritizes stored `authEmail` and
     *   `pendingEmail` (if present in Firestore), and ALWAYS includes `<normalizedUserId>@chatapp.local`
     *   as a fallback candidate.
     */
    fun buildLoginEmailCandidates(
        rawInput: String,
        storedAuthEmail: String? = null,
        storedPendingEmail: String? = null
    ): List<String> {
        val clean = rawInput.trim().lowercase(Locale.US)
        if (clean.isEmpty()) return emptyList()
        if (isEmailInput(clean)) return listOf(clean)

        val candidates = linkedSetOf<String>()
        storedAuthEmail
            ?.trim()
            ?.lowercase(Locale.US)
            ?.takeIf { isEmailInput(it) }
            ?.let { candidates.add(it) }

        storedPendingEmail
            ?.trim()
            ?.lowercase(Locale.US)
            ?.takeIf { isEmailInput(it) }
            ?.let { candidates.add(it) }

        val normalizedUserId = normalizeUserId(clean)
        if (normalizedUserId.isNotBlank()) {
            candidates.add("$normalizedUserId@$SYNTHETIC_DOMAIN")
        }
        return candidates.toList()
    }
}
