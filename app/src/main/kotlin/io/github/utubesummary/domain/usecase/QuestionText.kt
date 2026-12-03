package io.github.utubesummary.domain.usecase

import io.github.utubesummary.exception.SummaryException
import io.github.utubesummary.exception.toSummaryException
import io.github.utubesummary.llm.LlmGateway
import io.github.utubesummary.llm.MAX_HISTORY_EXCHANGES
import io.github.utubesummary.model.ChatExchange
import io.github.utubesummary.model.UserPreferences
import io.github.utubesummary.model.estimateTokens
import io.github.utubesummary.model.fitToTokens
import io.github.utubesummary.model.modelContextKey
import io.github.utubesummary.model.textBudgetTokens
import kotlinx.coroutines.CancellationException
import java.util.Locale

/** A text with more estimated tokens than this is "large": the answer gets more time and the user a hint. */
internal const val LARGE_TEXT_TOKENS = 100_000

/** A text this small is never cut again after a "too long" refusal (the refusal is about something else). */
private const val MIN_TOKENS_TO_RETRY = 2_000

/**
 * The context window to respect for the active model: the one the user entered, else the one the app knows for it
 * (see [LlmGateway.contextTokens]), else null: unknown, so nothing is cut beforehand.
 */
internal fun ActiveProvider.contextWindow(prefs: UserPreferences, gateway: LlmGateway): Int? {
    val name = model ?: return null
    return prefs.modelContextTokens[modelContextKey(provider.name, name)] ?: gateway.contextTokens(provider, name)
}

/** The source text as it will be sent, whether it was shortened, and its estimated tokens. */
internal data class FittedQuestion(val text: String, val shortened: Boolean, val tokens: Int)

/**
 * Cuts [sourceText] to what fits in [windowTokens] next to the earlier exchanges and the question. With no window
 * (unknown) the text is sent whole.
 */
internal fun fitQuestion(
    sourceText: String,
    history: List<ChatExchange>,
    question: String,
    windowTokens: Int?,
): FittedQuestion {
    if (windowTokens == null) return FittedQuestion(sourceText, false, estimateTokens(sourceText))
    val extraTokens = history.takeLast(MAX_HISTORY_EXCHANGES).sumOf { estimateTokens(it.question) + estimateTokens(it.answer) } +
        estimateTokens(question)
    val fitted = fitToTokens(sourceText, textBudgetTokens(windowTokens, extraTokens))
    return FittedQuestion(fitted.text, fitted.cut, estimateTokens(fitted.text))
}

/** What a question got: the answer, whether the text was shortened to get it, and the tokens of the text sent. */
internal data class AskedAnswer(val text: String, val shortened: Boolean, val sentTokens: Int)

/**
 * Asks the question with the text fitted to [windowTokens]. When the provider still refuses it as too long (the
 * window was a guess, or the estimate was low), asks once more with half the text.
 */
internal suspend fun LlmGateway.askFitted(
    active: ActiveProvider,
    appLanguage: Locale,
    sourceText: String,
    history: List<ChatExchange>,
    question: String,
    windowTokens: Int?,
): AskedAnswer {
    suspend fun ask(text: String) = askQuestion(
        provider = active.provider,
        apiKey = active.apiKey,
        baseUrl = active.baseUrl,
        model = active.model,
        appLanguage = appLanguage,
        sourceText = text,
        history = history,
        question = question,
    )

    val first = fitQuestion(sourceText, history, question, windowTokens)
    try {
        return AskedAnswer(ask(first.text), first.shortened, first.tokens)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        if (e.toSummaryException() !is SummaryException.ContextLengthException || first.tokens < MIN_TOKENS_TO_RETRY) throw e
        val half = fitToTokens(first.text, first.tokens / 2)
        return AskedAnswer(ask(half.text), true, estimateTokens(half.text))
    }
}
