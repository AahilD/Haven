package com.haven.app.llm

/**
 * Bounds how much of a conversation is replayed to the model.
 *
 * Measured on-device, this is the single largest cost in a turn. A reused KV cache prefills in
 * ~1.3s; a rebuild replaying ~20 messages costs **~29s**. Prefill is charged per token, so the
 * budget below is in characters rather than messages: a conversation containing one long answer
 * (a detailed explanation runs ~3,000 characters on its own) costs far more to replay than a
 * message count suggests. An earlier version capped at 24 messages regardless of size and let
 * exactly that happen.
 *
 * Trimming moves in [CHUNK]-sized steps, and that matters as much as the budget. Every change to
 * the replayed prefix invalidates GhostProvider's cached session, so a window that slid by one
 * message per turn would force a ~29s rebuild *every turn* — worse than not trimming at all.
 * Dropping a block holds the prefix steady for several turns between trims.
 */
object HistoryWindow {

    /**
     * Roughly 4 characters per token, so ~1,500 tokens of conversation.
     *
     * Chosen against the measurement above: replaying ~20 mixed messages cost ~29s, so this keeps a
     * rebuild to a few seconds while still carrying several turns of context. Long-term facts don't
     * depend on this — they live in Ghost's memory store and are fetched on demand.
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
