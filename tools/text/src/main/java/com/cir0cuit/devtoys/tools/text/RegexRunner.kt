package com.cir0cuit.devtoys.tools.text

import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.uiText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException
import kotlin.concurrent.thread

/** Show [text] to the user, never the message. */
internal class SlowRegexException(val text: UiText) : RuntimeException(text.toString())

internal val SLOW_REGEX: UiText = uiText(R.string.text_shared_regex_slow)
internal val DEEP_REGEX: UiText = uiText(R.string.text_shared_regex_too_deep)

/** Shorter searches do not exhaust the matcher's memory and are not repeated. */
private const val LONG_SEARCH = 10_000

/**
 * Whether a search for [pattern] in [text] from [from] that found nothing was cut short. Android's matcher reports
 * running out of memory as "no match", so the search is repeated with an alternative that matches at the end of any text.
 */
internal fun searchGaveUp(pattern: Pattern, text: String, from: Int = 0): Boolean {
    if (text.length - from < LONG_SEARCH) return false
    val probe = try {
        Pattern.compile("(?:${pattern.pattern()})|\\z", pattern.flags())
    } catch (e: PatternSyntaxException) {
        return false // an open \Q or a comment swallows the added part
    }
    return try { !probe.matcher(text).find(from) } catch (e: RuntimeException) { true }
}

/**
 * Runs user patterns on their own threads. Android's native matcher cannot be interrupted, so a match such as
 * (a+)+$ may run for hours; on a shared dispatcher a few of those would stop every tool. Matches run one at a
 * time, and after [maxStuck] endless ones new matches are refused.
 */
internal class RegexRunner(private val maxStuck: Int = 3) {
    private val mutex = Mutex()
    private val stuck = AtomicInteger()

    /** Result of [block], or a [SlowRegexException] with a text for the user. */
    suspend fun <T> run(timeoutMs: Long = 2_000, block: () -> T): T = mutex.withLock {
        if (stuck.get() >= maxStuck) throw SlowRegexException(uiText(R.string.text_shared_regex_stuck))
        // Not cancellable: a new edit must wait for this match to end or time out instead of adding a thread beside it.
        val result = withContext(NonCancellable) {
            val done = CompletableDeferred<Result<T>>()
            val worker = thread(isDaemon = true, name = "user-regex") {
                if (!done.complete(runCatching(block))) stuck.decrementAndGet()
            }
            if (withTimeoutOrNull(timeoutMs) { done.join() } == null) {
                stuck.incrementAndGet()
                if (done.complete(Result.failure(SlowRegexException(SLOW_REGEX)))) worker.priority = Thread.MIN_PRIORITY
                else stuck.decrementAndGet()
            }
            done.await()
        }
        currentCoroutineContext().ensureActive()
        result.getOrThrow()
    }
}

internal val regexRunner = RegexRunner()
