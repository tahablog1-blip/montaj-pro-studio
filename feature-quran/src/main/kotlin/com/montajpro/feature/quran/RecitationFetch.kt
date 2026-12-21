package com.montajpro.feature.quran

import com.montajpro.core.quran.Reciter
import com.montajpro.media.quran.RecitationStore
import com.montajpro.media.stock.StockException
import com.montajpro.media.stock.StockFailure
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A few at a time: quick enough, and gentle with a server that asks not to be hammered. */
private const val PARALLEL = 3
private const val TRIES = 4

/**
 * Brings those of [numbers] that are not on the device yet, trying each a few times. [progress] is
 * told how many of [numbers] are there. Throws the [StockException] of the first that cannot be had.
 */
internal suspend fun RecitationStore.fetchAll(
    reciter: Reciter,
    numbers: Collection<Int>,
    progress: suspend (done: Int, total: Int) -> Unit,
) {
    val wanted = numbers.toSet()
    val missing = withContext(Dispatchers.IO) { wanted - downloaded(reciter) }
    val done = AtomicInteger(wanted.size - missing.size)
    progress(done.get(), wanted.size)
    coroutineScope {
        val queue = Channel<Int>(Channel.UNLIMITED)
        missing.sorted().forEach { queue.trySend(it) }
        queue.close()
        repeat(PARALLEL) {
            launch {
                for (number in queue) {
                    fetchPatiently(reciter, number)
                    progress(done.incrementAndGet(), wanted.size)
                }
            }
        }
    }
}

private suspend fun RecitationStore.fetchPatiently(reciter: Reciter, number: Int) {
    var attempt = 0
    while (true) {
        try {
            fetch(reciter, number)
            return
        } catch (e: StockException) {
            attempt++
            // A full disk will not have emptied itself in a few seconds.
            if (attempt >= TRIES || e.failure == StockFailure.STORAGE) throw e
            delay(attempt * if (e.failure == StockFailure.RATE_LIMITED) 20_000L else 1_500L)
        }
    }
}
