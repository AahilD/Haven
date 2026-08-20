package com.haven.app.llm

/**
 * Bounds how much of a conversation is replayed to the model.
 *
 * The budget is in characters, not messages: prefill is charged per token, and one long answer runs
 * ~3,000 characters on its own, so a message count says little about cost.
 *
 * Trimming moves in [CHUNK]-sized steps because every change to the replayed prefix invalidates
 * GhostProvider's cached session — a window sliding by one message per turn would force a ~29s
 * rebuild every turn, worse than not trimming at all.
 */
object HistoryWindow {

    /**
     * Roughly 4 characters per token, so ~1,500 tokens. Keeps a rebuild to a few seconds while
     * carrying several turns. Long-term facts live in Ghost's memory store, not here.
     */
    const val MAX_CHARS = 6_000

    /** A hard ceiling for many short messages, which the character budget alone wouldn't catch. */
    const val MAX_MESSAGES = 20

    /** How many messages are dropped at once once a limit is passed. */
    const val CHUNK = 8

    /**
     * How many of the oldest messages to drop, given each message's length in characters
     * (oldest first).
     *
     * The newest message is never dropped — it is the question being asked.
     */
    fun dropCount(lengths: List<Int>): Int {
        val size = lengths.size
        if (size <= 1) return 0

        // By count.
        var needed = (size - MAX_MESSAGES).coerceAtLeast(0)

        // By size: walk forward from the oldest until what remains fits the budget.
        var remaining = lengths.sum()
        var dropped = 0
        while (dropped < size - 1 && remaining > MAX_CHARS) {
            remaining -= lengths[dropped]
            dropped++
        }
        needed = maxOf(needed, dropped)
        if (needed == 0) return 0

        // Round up to a whole chunk so the trim point stays put for several turns, but never take
        // the newest message.
        val chunked = ((needed + CHUNK - 1) / CHUNK) * CHUNK
        return minOf(chunked, size - 1)
    }

    /** Applies [dropCount] to a real history, using [lengthOf] to measure each message. */
    fun <T> trim(history: List<T>, lengthOf: (T) -> Int): List<T> =
        history.drop(dropCount(history.map(lengthOf)))
}
