package io.github.utubesummary.llm

/**
 * The context window, in tokens, that the app knows for [model] of this provider (from the provider's model list),
 * or null for a model the app does not know (one the user typed in) or one without a size in the list.
 */
fun AIProvider.knownContextTokens(model: String?): Int? {
    val name = model?.takeIf { it.isNotBlank() } ?: return null
    val size: Long? = models.find { it.id == name }?.contextLength
    return size?.takeIf { it > 0 }?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt()
}
