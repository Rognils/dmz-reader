package se.c64.dmzreader.offline

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Android 8–13: bara i förgrunden och på ett nät som inställningen tillåter. */
class InAppDownloadScheduler(
    scope: CoroutineScope,
    networkAllowed: Flow<Boolean>,
    /** En körning av nedladdningarna. Sant om något står kvar efter ett nätfel och ska försökas igen. */
    private val run: suspend () -> Boolean,
) : DownloadScheduler {
    override val runsInBackground = false
    private val foreground = MutableStateFlow(false)
    private val generation = MutableStateFlow(0L)
    private val requests = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            combine(foreground, networkAllowed, generation) { visible, allowed, version ->
                (visible && allowed) to version
            }.distinctUntilChanged().collectLatest { (allowed, _) ->
                // collectLatest inväntar avbrottets städning innan nästa körning startar.
                if (!allowed) return@collectLatest
                var failures = 0
                while (true) {
                    if (run()) {
                        // Arkivet svarar inte, fast nätet är anslutet. Försök igen efter en allt längre
                        // paus, eller direkt när användaren ber om en ny nedladdning.
                        val pause = RETRY_PAUSES_MILLIS[failures.coerceAtMost(RETRY_PAUSES_MILLIS.lastIndex)]
                        failures++
                        withTimeoutOrNull(pause) { requests.receive() }
                    } else {
                        failures = 0
                        requests.receive()
                    }
                }
            }
        }
    }

    override fun setForeground(foreground: Boolean) {
        this.foreground.value = foreground
    }

    override fun start(restart: Boolean) {
        if (restart) generation.update { it + 1 } else requests.trySend(Unit)
    }

    private companion object {
        val RETRY_PAUSES_MILLIS = longArrayOf(30_000, 60_000, 120_000, 300_000)
    }
}
