package my.hana.meena

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import my.hana.meena.ui.hubs.ReviewFile
import my.hana.meena.ui.hubs.reviewFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LargeFileReviewTest {
    @Test fun sortsKnownSizesBeforeUnknownAndCountsEachSelectionOnce() = runBlocking {
        val sizes = listOf(null, 0L, -1L, 7L, 5_000_000_000L)
        val review = reviewFiles(sizes.indices.toList() + 3) { ReviewFile(it.toString(), sizes[it]) }
        assertEquals(listOf(5_000_000_000L, 7L, 0L, null, null), review.page(0).map { it.bytes })
        assertEquals(5_000_000_007L.toBigInteger(), review.knownBytes)
    }

    @Test fun unavailableFilesDoNotDiscardOtherResults() = runBlocking {
        val review = reviewFiles(listOf(1, 2, 3)) {
            when (it) {
                1 -> throw SecurityException()
                2 -> null
                else -> ReviewFile("report", 42L)
            }
        }
        assertEquals(2, review.unavailable)
        assertEquals("report", review.page(0).single().name)
        assertEquals(42L.toBigInteger(), review.knownBytes)
    }

    @Test fun unknownOnlyIsNotZeroBytes() = runBlocking {
        assertNull(reviewFiles(listOf(1)) { ReviewFile(null, null) }.knownBytes)
        assertEquals(0L.toBigInteger(), reviewFiles(listOf(1)) { ReviewFile(null, 0) }.knownBytes)
    }

    @Test fun pagesReachEveryFileWithoutTruncatingTheTotal() = runBlocking {
        val review = reviewFiles((1..51).toList()) { ReviewFile(null, it.toLong()) }
        val pages = (0 until review.pageCount).map(review::page)
        assertEquals(6, pages.size)
        assertEquals(10, pages.first().size)
        assertEquals((51L downTo 1L).toList(), pages.flatten().map { it.bytes })
        assertEquals(1326L.toBigInteger(), review.knownBytes)
    }

    @Test fun providerSizesCannotWrapTheTotal() = runBlocking {
        val review = reviewFiles(listOf(1, 2)) { ReviewFile(null, Long.MAX_VALUE) }
        assertEquals(Long.MAX_VALUE.toBigInteger() * 2.toBigInteger(), review.knownBytes)
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsNotAProviderFailure() {
        runBlocking { reviewFiles(listOf(1)) { throw CancellationException() } }
    }
}
