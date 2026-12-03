package com.amkumirab.solostudying.data

import android.content.Context
import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.data.dao.SoloStudyingDao
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SessionHistoryPagingTest {
    @Test
    fun `pages preserve every row across equal timestamps and a short last page`() = runBlocking {
        withDao { dao ->
            val older = (1..11).map { session(it, 1000) }
            val newer = (12..71).map { session(it, 2000) }
            (older + newer).asReversed().forEach { dao.insertSession(it) }
            val source = dao.sessionHistoryPagingSource()
            val first = source.load(LoadParams.Refresh(null, 30, true)).page()
            val second = source.load(LoadParams.Append(requireNotNull(first.nextKey), 30, true)).page()
            val third = source.load(LoadParams.Append(requireNotNull(second.nextKey), 30, true)).page()

            assertEquals(listOf(30, 30, 11), listOf(first.data.size, second.data.size, third.data.size))
            assertEquals(newer + older, first.data + second.data + third.data)
            assertNull(third.nextKey)
        }
    }

    @Test
    fun `empty history has no additional page`() = runBlocking {
        withDao { dao ->
            val page = dao.sessionHistoryPagingSource().load(LoadParams.Refresh(null, 30, true)).page()
            assertEquals(emptyList<StudySessionEntity>(), page.data)
            assertNull(page.nextKey)
        }
    }

    @Test
    fun `editing a note invalidates the loaded source and preserves the session`() = runBlocking {
        withDao { dao ->
            val original = session(1, 2000)
            dao.insertSession(original)
            val source = dao.sessionHistoryPagingSource()
            val invalidated = CompletableDeferred<Unit>()
            source.registerInvalidatedCallback { invalidated.complete(Unit) }
            assertEquals(listOf(original), source.load(LoadParams.Refresh(null, 30, true)).page().data)

            dao.updateSessionNote(1, "Updated note")
            withTimeout(5_000) { invalidated.await() }

            val refreshed = dao.sessionHistoryPagingSource().load(LoadParams.Refresh(null, 30, true)).page()
            assertEquals(listOf(original.copy(note = "Updated note")), refreshed.data)
        }
    }

    private suspend fun withDao(block: suspend (SoloStudyingDao) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        try {
            block(db.soloStudyingDao())
        } finally {
            db.close()
        }
    }

    private fun LoadResult<Int, StudySessionEntity>.page(): LoadResult.Page<Int, StudySessionEntity> =
        this as? LoadResult.Page ?: error("Expected a loaded page, found $this")

    private fun session(id: Int, timestamp: Long) = StudySessionEntity(
        id = id, bossId = null, bossName = "Physics", durationSeconds = 600,
        xpEarned = 10, goldEarned = 5, wasCompleted = true, timestamp = timestamp, note = "Note $id",
    )
}
