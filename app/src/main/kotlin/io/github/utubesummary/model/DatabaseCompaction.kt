package io.github.utubesummary.model

/** The database is compacted when more than this share of its file is free pages... */
const val COMPACT_FREE_PERCENT = 20L

/** ...or when this many bytes of it are free pages. */
const val COMPACT_FREE_BYTES = 5L * 1024 * 1024

/** Whether the free pages of the database file are enough to make rewriting the file worth it. */
fun isCompactionWorthIt(pageCount: Long, freePages: Long, pageSize: Long): Boolean {
    if (pageCount <= 0L || freePages <= 0L) return false
    return freePages * 100 > pageCount * COMPACT_FREE_PERCENT || freePages * pageSize > COMPACT_FREE_BYTES
}
