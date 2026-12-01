package io.github.utubesummary.model

/** How much the saved source texts take: how many and how many bytes on the device. */
data class SavedTextsUsage(val count: Int = 0, val bytes: Long = 0L)
