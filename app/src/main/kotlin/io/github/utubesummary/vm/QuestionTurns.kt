package io.github.utubesummary.vm

import io.github.utubesummary.model.HistoryQuestion

/** A kept question as a turn of the conversation on screen. */
fun HistoryQuestion.toTurn() = ChatTurn(
    question = question,
    answer = answer,
    summaryOnly = fromSummary,
    textCut = textCut,
    textShortened = shortened,
    id = id,
    askedAt = askedAt,
    provider = provider,
    model = model,
)
