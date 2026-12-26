package io.github.utubesummary.llm

import kotlinx.coroutines.CancellationException
import ai.koog.agents.core.agent.context.AIAgentLLMContext
import ai.koog.agents.core.agent.entity.AIAgentGraphStrategy
import ai.koog.agents.core.dsl.builder.node
import ai.koog.agents.core.dsl.builder.strategy
import ai.koog.agents.core.dsl.builder.subgraph
import ai.koog.prompt.executor.model.StructureFixingParser
import ai.koog.prompt.llm.LLMCapability
import ai.koog.prompt.llm.LLModel
import io.github.utubesummary.domain.provider.LlmDebugLog
import io.github.utubesummary.domain.provider.NoLlmDebugLog
import io.github.utubesummary.exception.SummaryException
import io.github.utubesummary.exception.toSummaryException
import io.github.utubesummary.llm.tools.Article
import io.github.utubesummary.llm.tools.ArticleExtractorTool
import io.github.utubesummary.llm.tools.BiliBiliSubtitleTool
import io.github.utubesummary.llm.tools.BiliBiliVideo
import io.github.utubesummary.llm.tools.File
import io.github.utubesummary.llm.tools.FileExtractorTool
import io.github.utubesummary.llm.tools.YouTubeTranscript
import io.github.utubesummary.llm.tools.YouTubeTranscriptTool
import io.github.utubesummary.model.ExtractedContent
import io.github.utubesummary.model.LlmSummaryResponse
import io.github.utubesummary.model.SummarizationPhase
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.SummaryOutput
import io.github.utubesummary.model.SummarySource
import kotlinx.serialization.json.Json

data class ExtractedPayload(
    val content: ExtractedContent,
    val sourceLink: String? = null,
    val isYoutube: Boolean = false,
    val isBiliBili: Boolean = false,
)

/** The summary plus the extracted text it was made from (kept in memory for follow-up questions). */
data class SummarizationOutcome(
    val summary: SummaryOutput,
    val sourceText: String,
    /** What was extracted (title, author, language, text); kept so the same input is not extracted again. */
    val extracted: ExtractedContent? = null,
)

/**
 * The payload for a source whose text was already extracted: the same link and flags that the
 * extraction nodes would have produced for [source]'s original input.
 */
internal fun payloadForExtracted(source: SummarySource.Extracted): ExtractedPayload =
    when (val original = source.original) {
        is SummarySource.Video -> ExtractedPayload(
            content = source.content,
            sourceLink = original.url,
            isYoutube = YouTubeTranscriptTool.isYouTubeLink(original.url),
            isBiliBili = BiliBiliSubtitleTool.isBiliBiliLink(original.url),
        )
        is SummarySource.Article -> ExtractedPayload(content = source.content, sourceLink = original.url)
        is SummarySource.Document -> ExtractedPayload(content = source.content, sourceLink = original.uri)
        else -> ExtractedPayload(content = source.content)
    }

data class SummarizationResult(
    val summaryText: String,
    val structured: LlmSummaryResponse? = null,
)

fun createSummarizationStrategy(
    provider: AIProvider,
    summaryLength: SummaryLength,
    model: LLModel,
    articleExtractorTool: ArticleExtractorTool,
    youTubeTranscriptTool: YouTubeTranscriptTool,
    bilibiliSubtitleTool: BiliBiliSubtitleTool,
    fileExtractorTool: FileExtractorTool,
    structuredOutput: Boolean = true,
    preferredTranscriptLanguage: String? = null,
    onPhase: (phase: SummarizationPhase, characters: Int, model: String, previousSeconds: Int) -> Unit = { _, _, _, _ -> },
    /** The system prompt of this agent and the debug log: only used to record what is sent to the model. */
    systemPrompt: String = "",
    debugLog: LlmDebugLog = NoLlmDebugLog,
): AIAgentGraphStrategy<SummarySource, SummarizationOutcome> =
    strategy("summarization_router_strategy") {
        val contentExtractorSubgraph by subgraph<SummarySource, ExtractedPayload>("content_extractor") {
            val nodeExtractArticle by node<SummarySource.Article, ExtractedPayload>("extract_article") { source ->
                onPhase(SummarizationPhase.FETCHING_PAGE, 0, "", 0)
                val content = try {
                    withRequestTimeout(EXTRACTION_TIMEOUT_MILLIS) { articleExtractorTool.execute(Article(source.url)) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    throw e.toSummaryException()
                }
                ExtractedPayload(content = content, sourceLink = source.url)
            }

            val nodeExtractYoutube by node<SummarySource.Video, ExtractedPayload>("extract_youtube") { source ->
                onPhase(SummarizationPhase.FETCHING_TRANSCRIPT, 0, "", 0)
                val content = try {
                    withRequestTimeout(EXTRACTION_TIMEOUT_MILLIS) {
                        youTubeTranscriptTool.execute(YouTubeTranscript(source.url, preferredTranscriptLanguage))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    throw e.toSummaryException()
                }
                ExtractedPayload(content = content, sourceLink = source.url, isYoutube = true)
            }

            val nodeExtractBiliBili by node<SummarySource.Video, ExtractedPayload>("extract_bilibili") { source ->
                onPhase(SummarizationPhase.FETCHING_TRANSCRIPT, 0, "", 0)
                val content = try {
                    withRequestTimeout(EXTRACTION_TIMEOUT_MILLIS) { bilibiliSubtitleTool.execute(BiliBiliVideo(source.url)) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    throw e.toSummaryException()
                }
                ExtractedPayload(content = content, sourceLink = source.url, isBiliBili = true)
            }

            val nodeExtractFile by node<SummarySource.Document, ExtractedPayload>("extract_file") { source ->
                onPhase(SummarizationPhase.READING_DOCUMENT, 0, "", 0)
                val content = try {
                    withRequestTimeout(FILE_EXTRACTION_TIMEOUT_MILLIS) { fileExtractorTool.execute(File(source.uri)) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    throw e.toSummaryException()
                }
                ExtractedPayload(content = content, sourceLink = source.uri)
            }

            val nodeUseExtracted by node<SummarySource.Extracted, ExtractedPayload>("use_extracted_content") { source ->
                onPhase(SummarizationPhase.PREPARING_TEXT, 0, "", 0)
                payloadForExtracted(source)
            }

            val nodePreparePlainText by node<SummarySource.Text, ExtractedPayload>("prepare_plain_text") { source ->
                onPhase(SummarizationPhase.PREPARING_TEXT, 0, "", 0)
                ExtractedPayload(content = ExtractedContent("Text Input", "", source.content))
            }

            edge(
                nodeStart forwardTo nodeExtractArticle
                        onCondition { it is SummarySource.Article }
                        transformed { it as SummarySource.Article }
            )
            edge(
                nodeStart forwardTo nodeExtractYoutube
                        onCondition {
                    it is SummarySource.Video && YouTubeTranscriptTool.isYouTubeLink(it.url)
                }
                        transformed { it as SummarySource.Video }
            )
            edge(
                nodeStart forwardTo nodeExtractBiliBili
                        onCondition {
                    it is SummarySource.Video && BiliBiliSubtitleTool.isBiliBiliLink(it.url)
                }
                        transformed { it as SummarySource.Video }
            )
            edge(
                nodeStart forwardTo nodeExtractFile
                        onCondition { it is SummarySource.Document }
                        transformed { it as SummarySource.Document }
            )
            edge(
                nodeStart forwardTo nodePreparePlainText
                        onCondition { it is SummarySource.Text }
                        transformed { it as SummarySource.Text }
            )

            edge(
                nodeStart forwardTo nodeUseExtracted
                        onCondition { it is SummarySource.Extracted }
                        transformed { it as SummarySource.Extracted }
            )

            edge(nodeExtractArticle forwardTo nodeFinish)
            edge(nodeExtractYoutube forwardTo nodeFinish)
            edge(nodeExtractBiliBili forwardTo nodeFinish)
            edge(nodeExtractFile forwardTo nodeFinish)
            edge(nodeUseExtracted forwardTo nodeFinish)
            edge(nodePreparePlainText forwardTo nodeFinish)
        }

        val nodeSummarize by node<ExtractedPayload, SummarizationOutcome>("summarize_extracted_text") { payload ->
            val textToSummarize = payload.content.content
            if (textToSummarize.isBlank()) {
                throw SummaryException.NoContentException()
            }
            onPhase(SummarizationPhase.WAITING_FOR_MODEL, textToSummarize.length, model.id, 0)

            val supportsStructured = model.supports(LLMCapability.Schema.JSON.Standard) ||
                    model.supports(LLMCapability.Schema.JSON.Basic)

            // Free-form mode lets the system prompt (profile) define the output format.
            val structuredRequest = structuredOutput && supportsStructured
            val result = try {
                retryOnceIfDropped(
                    what = "Summary request",
                    onRetry = { seconds -> onPhase(SummarizationPhase.RETRYING, 0, model.id, seconds) },
                ) {
                    withRequestTimeout(MODEL_TIMEOUT_MILLIS) {
                        if (structuredRequest) {
                            requestStructuredSummary(llm, textToSummarize, model) {
                                onPhase(SummarizationPhase.ASKING_AGAIN, 0, model.id, 0)
                            }
                        } else {
                            requestPlainTextSummary(llm, textToSummarize)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (debugLog.isEnabled) {
                    debugLog.append(
                        "Summary request FAILED",
                        describeSummaryRequest(provider, model, summaryLength, structuredRequest, systemPrompt, textToSummarize) +
                            "\n--- Error ---\n" + e.toString(),
                    )
                }
                throw e
            }
            if (debugLog.isEnabled) {
                debugLog.append(
                    "Summary request",
                    describeSummaryRequest(provider, model, summaryLength, structuredRequest, systemPrompt, textToSummarize) +
                        "\n--- Reply ---\n" + describeSummaryReply(structuredRequest, result),
                )
            }

            val summaryText = result.summaryText
            if (summaryText.isBlank() || summaryText.startsWith("Error:", ignoreCase = true)) {
                throw SummaryException.fromMessage(summaryText)
            }

            val structuredResult = result.structured
            val (finalTitle, finalAuthor) = resolveTitleAndAuthor(
                structuredTitle = structuredResult?.title,
                structuredAuthor = structuredResult?.author,
                extractedTitle = payload.content.title,
                extractedAuthor = payload.content.author,
                sourceLink = payload.sourceLink,
            )

            val output = SummaryOutput(
                title = finalTitle,
                author = finalAuthor,
                summary = summaryText.trim(),
                sourceLink = payload.sourceLink,
                isYoutubeLink = payload.isYoutube,
                isBiliBiliLink = payload.isBiliBili,
                length = summaryLength,
                provider = provider.name,
                model = model.id,
                overview = structuredResult?.overview,
                keyPoints = structuredResult?.keyPoints.orEmpty().map(::cleanKeyPoint).filter { it.isNotBlank() },
                tags = structuredResult?.tags ?: emptyList(),
                detectedLanguage = structuredResult?.detectedLanguage,
                errorReason = structuredResult?.errorReason,
            )

            SummarizationOutcome(summary = output, sourceText = textToSummarize, extracted = payload.content)
        }

        edge(nodeStart forwardTo contentExtractorSubgraph)
        edge(contentExtractorSubgraph forwardTo nodeSummarize)
        edge(nodeSummarize forwardTo nodeFinish)
    }

private suspend fun requestStructuredSummary(
    llmContext: AIAgentLLMContext,
    textToSummarize: String,
    model: LLModel,
    onFallback: () -> Unit = {},
): SummarizationResult {
    val result = llmContext.writeSession {
        appendPrompt {
            user(textToSummarize)
        }
        requestLLMStructured<LlmSummaryResponse>(
            fixingParser = StructureFixingParser(model = model, retries = 2)
        )
    }
    val structured = result.getOrNull()?.data
    return if (structured != null && structured.bodySummary.isNotBlank()) {
        SummarizationResult(
            summaryText = structured.bodySummary,
            structured = structured,
        )
    } else {
        // The structured answer could not be used: the plain-text request is a second round trip.
        onFallback()
        requestPlainTextSummary(llmContext, textToSummarize)
    }
}

private suspend fun requestPlainTextSummary(
    llmContext: AIAgentLLMContext,
    textToSummarize: String,
): SummarizationResult {
    val response = llmContext.writeSession {
        appendPrompt {
            user(textToSummarize)
        }
        requestLLMWithoutTools()
    }
    return SummarizationResult(summaryText = response.textContent())
}

private val debugLogJson = Json { prettyPrint = true; encodeDefaults = true }

/** What the model was sent: settings, the whole system prompt and the start and end of the text. */
private fun describeSummaryRequest(
    provider: AIProvider,
    model: LLModel,
    length: SummaryLength,
    structured: Boolean,
    systemPrompt: String,
    text: String,
): String = buildString {
    appendLine("Provider: ${provider.name}, model: ${model.id}, length: $length")
    appendLine(if (structured) STRUCTURED_SCHEMA_NOTE else "Free-form mode: the system prompt alone defines the output format.")
    appendLine("--- System prompt (${systemPrompt.length} characters) ---")
    appendLine(systemPrompt)
    appendLine("--- User message (${text.length} characters; start and end only) ---")
    append(cutForDebugLog(text))
}

/** What came back; a structured request that fell back to plain text says so. */
private fun describeSummaryReply(structuredRequest: Boolean, result: SummarizationResult): String {
    val structured = result.structured
    return when {
        structured != null -> debugLogJson.encodeToString(LlmSummaryResponse.serializer(), structured)
        structuredRequest -> "(the structured reply could not be used; plain text fallback)\n" + result.summaryText
        else -> result.summaryText
    }
}
