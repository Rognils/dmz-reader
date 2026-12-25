package se.c64.dmzreader.offline

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import se.c64.dmzreader.data.offline.QueueOutcome
import se.c64.dmzreader.data.search.IndexRunOutcome

class TransferRunTest {
    private var queueRuns = 0
    private var indexRuns = 0
    private var queued = 0
    private var indexPending = false

    private suspend fun run(
        queue: () -> QueueOutcome = { QueueOutcome.EMPTY },
        index: () -> IndexRunOutcome = { IndexRunOutcome.NOTHING },
    ) = runTransfers(
        runQueue = { check(++queueRuns < 10) { "loop mot arkivet" }; queue() },
        queuedCount = { queued },
        runIndex = { check(++indexRuns < 10) { "loop" }; index() },
        hasPendingIndex = { indexPending },
    )

    @Test
    fun `an archive that is down is asked once, and the index is still fetched`() = runTest {
        queued = 1
        indexPending = true
        val result = run(
            queue = { QueueOutcome.NETWORK_LOST },
            index = { indexPending = false; IndexRunOutcome.DONE },
        )
        assertEquals(1, queueRuns)
        assertEquals(1, indexRuns)
        assertEquals(IndexRunOutcome.DONE, result.index)
        assertTrue("PDF-kön ska försökas igen", result.retry)
    }

    @Test
    fun `an index ordered during a failing run does not restart the queue`() = runTest {
        queued = 1
        val result = run(queue = { QueueOutcome.NETWORK_LOST }, index = { indexPending = true; IndexRunOutcome.NOTHING })
        assertEquals(1, queueRuns)
        assertTrue(result.retry)
    }

    @Test
    fun `an issue queued while the run was ending is fetched in the same run`() = runTest {
        queued = 1
        val result = run(queue = { if (queueRuns == 2) queued = 0; QueueOutcome.EMPTY })
        assertEquals(2, queueRuns)
        assertFalse(result.retry)
    }

    @Test
    fun `an index ordered while the run was ending is fetched in the same run`() = runTest {
        val result = run(index = {
            indexPending = indexRuns == 1
            if (indexRuns == 1) IndexRunOutcome.NOTHING else IndexRunOutcome.DONE
        })
        assertEquals(2, indexRuns)
        assertEquals(IndexRunOutcome.DONE, result.index)
        assertFalse(result.retry)
    }

    @Test
    fun `an index that waits for the network is tried again later, not at once`() = runTest {
        indexPending = true
        for (outcome in listOf(IndexRunOutcome.NETWORK_LOST, IndexRunOutcome.WAITING_FOR_WIFI, IndexRunOutcome.WAITING_FOR_NETWORK)) {
            indexRuns = 0
            queueRuns = 0
            assertTrue(run(index = { outcome }).retry)
            assertEquals(1, indexRuns)
        }
    }

    @Test
    fun `a finished run is not tried again`() = runTest {
        for (outcome in listOf(IndexRunOutcome.NOTHING, IndexRunOutcome.DONE, IndexRunOutcome.FAILED, IndexRunOutcome.CANCELLED)) {
            assertFalse(run(index = { outcome }).retry)
        }
    }
}
