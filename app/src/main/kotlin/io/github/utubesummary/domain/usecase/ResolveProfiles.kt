package io.github.utubesummary.domain.usecase

import io.github.utubesummary.llm.builtInProfilePrompts
import io.github.utubesummary.llm.defaultSystemPromptPlaceholder
import io.github.utubesummary.llm.supportsAdditionalInstructions
import io.github.utubesummary.llm.supportsLengthOptions
import io.github.utubesummary.model.DEFAULT_PROFILE_ID
import io.github.utubesummary.model.SummaryProfile
import io.github.utubesummary.model.UserPreferences

/**
 * Merges the built-in profiles with the user's stored entries: edited built-ins override the
 * shipped prompt/name, remaining entries are user-created profiles. The Default profile always
 * comes first and is edited through the legacy base prompt setting.
 */
fun resolveProfiles(prefs: UserPreferences): List<SummaryProfile> {
    val entries = prefs.profileEntries.associateBy { it.id }
    val default = SummaryProfile(
        id = DEFAULT_PROFILE_ID,
        name = null,
        basePrompt = if (!prefs.isAppendMode && prefs.customBasePrompt.isNotBlank()) {
            prefs.customBasePrompt
        } else {
            defaultSystemPromptPlaceholder
        },
        isBuiltIn = true,
        structuredOutput = true,
    )
    val builtIns = builtInProfilePrompts.map { (id, prompt) ->
        val entry = entries[id]
        SummaryProfile(
            id = id,
            name = entry?.name?.takeIf { it.isNotBlank() },
            basePrompt = entry?.basePrompt?.takeIf { it.isNotBlank() } ?: prompt,
            isBuiltIn = true,
            isModified = entry != null,
            structuredOutput = entry?.structuredOutput ?: false,
        )
    }
    val custom = prefs.profileEntries
        .filter { it.id != DEFAULT_PROFILE_ID && it.id !in builtInProfilePrompts }
        .map {
            SummaryProfile(it.id, it.name, it.basePrompt, isBuiltIn = false, structuredOutput = it.structuredOutput)
        }
    return listOf(default) + builtIns + custom
}

/** Returns the profile with [profileId], falling back to the Default profile. */
fun resolveProfile(prefs: UserPreferences, profileId: String?): SummaryProfile {
    val profiles = resolveProfiles(prefs)
    return profiles.firstOrNull { it.id == (profileId ?: prefs.selectedProfileId) } ?: profiles.first()
}

/**
 * Only the Default profile, which is built for it, returns the structured card (overview, key points, tags). Every
 * other profile returns free-form text so the output follows the format its own prompt defines; the card has fixed
 * fields and would replace that format. A stored `structuredOutput` flag of a profile (older versions had a switch)
 * is kept in the files but not used.
 */
fun usesStructuredOutput(profile: SummaryProfile): Boolean = profile.id == DEFAULT_PROFILE_ID

/** Whether the length options (Short, Middle, Long) apply to this profile: its text has a place for them. */
fun supportsLength(profile: SummaryProfile): Boolean = supportsLengthOptions(profile.basePrompt)

/** Whether the user's additional instructions reach this profile (its text has the additional-instructions token or it is the Default). */
fun acceptsAdditionalInstructions(profile: SummaryProfile): Boolean =
    profile.id == DEFAULT_PROFILE_ID || supportsAdditionalInstructions(profile.basePrompt)
