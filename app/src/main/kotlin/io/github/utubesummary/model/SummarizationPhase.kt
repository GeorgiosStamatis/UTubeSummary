package io.github.utubesummary.model

/** Where a running summarization currently is. */
enum class SummarizationPhase {
    /** The request is accepted and the first step has not started yet. */
    STARTING,

    /** Getting the transcript of a YouTube or BiliBili video. */
    FETCHING_TRANSCRIPT,

    /** Reading a web page. */
    FETCHING_PAGE,

    /** Reading a document or recognizing the text of an image. */
    READING_DOCUMENT,

    /** The text is there (pasted, or already read before) and is made ready for the model. */
    PREPARING_TEXT,

    /** The text was sent and the answer of the language model is awaited. */
    WAITING_FOR_MODEL,

    /** The answer could not be used as it was, so the model is asked again. */
    ASKING_AGAIN,

    /** The connection was lost; the same request is sent once more. */
    RETRYING,
}

/**
 * The step of the running summarization as the screen shows it: the [phase], when it began ([startedAt], so the screen can
 * count the seconds), and what the text of the step says ([characters] sent to [model]; [previousSeconds] a lost
 * request had run before [SummarizationPhase.RETRYING]).
 */
data class SummarizationStep(
    val phase: SummarizationPhase,
    val startedAt: Long,
    val characters: Int = 0,
    val model: String = "",
    val previousSeconds: Int = 0,
)
