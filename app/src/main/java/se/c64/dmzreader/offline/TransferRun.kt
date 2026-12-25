package se.c64.dmzreader.offline

import se.c64.dmzreader.data.offline.QueueOutcome
import se.c64.dmzreader.data.search.IndexRunOutcome

/** Vad en körning av nedladdningarna gav. [retry] är sant om något står kvar och ska försökas igen senare. */
data class TransferRunResult(val queue: QueueOutcome, val index: IndexRunOutcome, val retry: Boolean)

/**
 * En körning av nedladdningarna: PDF-kön, och därefter en beställd hämtning av sökindexet.
 * Används av UIDT-jobbet på Android 14 och senare och av [InAppDownloadScheduler] på äldre.
 *
 * Sökindexet ligger på GitHub och inte i arkivet. Det hämtas därför även när arkivet inte svarar.
 *
 * Funktionen börjar bara om när nytt arbete hann komma medan den höll på att sluta. Efter ett
 * nätfel börjar den aldrig om själv: då säger [TransferRunResult.retry] att någon ska försöka
 * senare, med en paus emellan. Arkivet körs på en privat uppkoppling och får inte frågas i en loop (ADR 0026).
 */
suspend fun runTransfers(
    runQueue: suspend () -> QueueOutcome,
    queuedCount: suspend () -> Int,
    runIndex: suspend () -> IndexRunOutcome,
    hasPendingIndex: () -> Boolean,
): TransferRunResult {
    while (true) {
        val queue = runQueue()
        val index = runIndex()
        val moreToDo = queue == QueueOutcome.EMPTY && queuedCount() > 0 ||
            index == IndexRunOutcome.NOTHING && hasPendingIndex()
        if (queue != QueueOutcome.NETWORK_LOST && moreToDo) continue
        val indexRemains = hasPendingIndex() && when (index) {
            IndexRunOutcome.NETWORK_LOST, IndexRunOutcome.WAITING_FOR_WIFI, IndexRunOutcome.WAITING_FOR_NETWORK -> true
            else -> false
        }
        return TransferRunResult(queue, index, retry = queue == QueueOutcome.NETWORK_LOST || indexRemains)
    }
}
