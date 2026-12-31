package org.cashero.ai.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.cashero.ai.domain.StatementFileFormat
import org.cashero.ai.domain.StatementImportJob
import org.cashero.ai.domain.StatementImportStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementImportStateTest {

    private fun baseJob(
        jobId: String = "job-1",
        status: StatementImportStatus = StatementImportStatus.RUNNING,
        completedChunks: Int = 1,
        totalChunks: Int = 4,
        statusMessage: String = "Finished chunk 1",
        updatedAt: Long = 1000L,
        isHidden: Boolean = false,
    ): StatementImportJob = StatementImportJob(
        jobId = jobId,
        fileName = "statement.pdf",
        format = StatementFileFormat.PDF,
        currency = "USD",
        status = status,
        statusMessage = statusMessage,
        completedChunks = completedChunks,
        totalChunks = totalChunks,
        updatedAt = updatedAt,
        isHidden = isHidden,
    )

    @Test
    fun sameDisplayState_ignoresUpdatedAtOnlyChanges() {
        val a = baseJob(updatedAt = 1000L)
        val b = baseJob(updatedAt = 9999L)
        assertTrue(a.sameDisplayState(b))
    }

    @Test
    fun sameDisplayState_detectsMeaningfulChanges() {
        val base = baseJob()
        assertFalse(base.sameDisplayState(null))
        assertFalse(base.sameDisplayState(baseJob(completedChunks = 2)))
        assertFalse(base.sameDisplayState(baseJob(statusMessage = "Reading chunk 2")))
        assertFalse(base.sameDisplayState(baseJob(isHidden = true)))
        assertFalse(base.sameDisplayState(baseJob(status = StatementImportStatus.AWAITING_REVIEW)))
    }

    @Test
    fun liveBus_publishesAndClearsScopedToUser() = runBlocking {
        val userA = "user_live_a"
        val userB = "user_live_b"
        val job = baseJob(jobId = "job-live-1", completedChunks = 2, totalChunks = 5)

        StatementImportLiveBus.publish(userA, job)

        val seenA = StatementImportLiveBus.observeForUser(userA).first()
        val seenB = StatementImportLiveBus.observeForUser(userB).first()
        assertEquals(2, seenA["job-live-1"]?.completedChunks)
        assertNull(seenB["job-live-1"])

        StatementImportLiveBus.clear(userA, "job-live-1")
        val afterClear = StatementImportLiveBus.observeForUser(userA).first()
        assertTrue(afterClear.isEmpty())
    }
}
