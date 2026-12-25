package my.hana.meena

import my.hana.meena.data.finance.FinanceHolding
import my.hana.meena.data.finance.FinanceRepositoryCore
import my.hana.meena.ui.widgets.WidgetState
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.buffer
import okio.source
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class FinanceRepositoryTest {
    private val holding = FinanceHolding("one", "ABC", "Alpha", 2.0, 1.0, 3.0)
    private val link = "https://example.org/sheet"
    private var saved = emptyList<FinanceHolding>() to ""
    private var attempted = saved
    private var fail = false
    private val repo = FinanceRepositoryCore { holdings, url ->
        attempted = holdings.toList() to url
        if (!fail) saved = attempted
        !fail
    }

    private fun reject(next: List<FinanceHolding>, url: String, edit: () -> Boolean) {
        val before = saved
        val state = repo.state.value
        fail = true
        assertFalse(edit())
        assertEquals(next to url, attempted)
        assertEquals(before, saved)
        assertEquals(before.second, repo.getSheetUrl())
        assertSame(state, repo.state.value)
        fail = false
        assertTrue(repo.addHolding(holding.copy(id = "probe")))
        assertEquals(before.first + holding.copy(id = "probe") to before.second, saved)
    }

    @Test fun failedAddKeepsEmptyPortfolio() {
        reject(listOf(holding), "") { repo.addHolding(holding) }
    }

    @Test fun throwingPersistenceReturnsFalseWithoutPublishing() {
        val isolated = FinanceRepositoryCore { _, _ -> throw IOException() }
        assertFalse(isolated.addHolding(holding))
        assertSame(WidgetState.NeedsSetup, isolated.state.value)
    }

    @Test fun failedReplacementKeepsOriginalHolding() {
        assertTrue(repo.addHolding(holding))
        val updated = holding.copy(shares = 5.0)
        reject(listOf(updated), "") { repo.addHolding(updated) }
    }

    @Test fun failedRemoveKeepsHoldingAndLink() {
        assertTrue(repo.addHolding(holding))
        assertTrue(repo.setSheetUrl(link))
        reject(emptyList(), link) { repo.removeHolding(holding.id) }
    }

    @Test fun failedLinkKeepsPortfolioUnlinked() {
        assertTrue(repo.addHolding(holding))
        reject(listOf(holding), link) { repo.setSheetUrl(" $link ") }
    }

    @Test fun failedUnlinkKeepsSheetAndQuotes() {
        assertTrue(repo.setSheetUrl(link))
        repo.refreshSheetInternal { request ->
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("symbol,price\nABC,3".toResponseBody()).build()
        }
        assertEquals("ABC", (repo.state.value as WidgetState.Ready).data.watchlist.single().symbol)
        repo.refreshSheetInternal { throw IOException() }
        assertEquals("ABC", (repo.state.value as WidgetState.Stale).data.watchlist.single().symbol)
        reject(emptyList(), "") { repo.setSheetUrl("") }
    }

    @Test fun lateHttpErrorAfterUnlinkIsIgnoredAndClosed() {
        assertTrue(repo.setSheetUrl(link))
        var closed = false
        val stream = object : ByteArrayInputStream(byteArrayOf(1)) {
            override fun close() { closed = true }
        }
        repo.refreshSheetInternal { request ->
            assertTrue(repo.setSheetUrl(""))
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(503).message("Unavailable")
                .body(stream.source().buffer().asResponseBody()).build()
        }
        assertTrue(closed)
        assertSame(WidgetState.NeedsSetup, repo.state.value)
    }

    @Test fun currentFailureWithoutCachedDataShowsError() {
        assertTrue(repo.setSheetUrl(link))
        repo.refreshSheetInternal { throw IOException() }
        assertTrue(repo.state.value is WidgetState.Error)
    }

    @Test fun lateExceptionAfterRelinkingSameUrlIsIgnored() {
        assertTrue(repo.setSheetUrl(link))
        repo.refreshSheetInternal {
            assertTrue(repo.setSheetUrl(""))
            assertTrue(repo.setSheetUrl(link))
            throw IOException()
        }
        assertEquals(link, (repo.state.value as WidgetState.Ready).data.sheetUrl)
    }
}
