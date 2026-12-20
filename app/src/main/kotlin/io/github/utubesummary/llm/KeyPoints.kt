package io.github.utubesummary.llm

private val listMarker = Regex("""^\s*(?:[-*\u2022\u2013]\s+)+""")

/**
 * A key point as shown in the card: models often start each item with their own bullet ("- text"), which the card
 * would show as a second bullet.
 */
fun cleanKeyPoint(point: String): String = point.replace(listMarker, "").trim()
