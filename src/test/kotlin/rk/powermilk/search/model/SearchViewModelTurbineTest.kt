package rk.powermilk.search.model

import app.cash.turbine.test
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import rk.powermilk.search.service.SearchApiService
import rk.powermilk.search.state.SearchState
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTurbineTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var api: SearchApiService
    private lateinit var viewModel: SearchViewModel

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        api = mockk()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `should start in Idle state`() = runTest {
        viewModel = SearchViewModel(api, CoroutineScope(testDispatcher))

        viewModel.searchResults.test {
            assertEquals(SearchState.Idle, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `should emit Loading then Success for valid query`() = runTest {
        coEvery { api.search("test") } returns listOf("result1", "result2")
        viewModel = SearchViewModel(api, CoroutineScope(testDispatcher))

        viewModel.searchResults.test {
            // Initial state
            assertEquals(SearchState.Idle, awaitItem())

            // Trigger search
            viewModel.updateQuery("test")
            advanceTimeBy(400) // Wait for debounce

            // Should emit Loading then Success
            assertEquals(SearchState.Loading, awaitItem())
            assertEquals(
                SearchState.Success(listOf("result1", "result2")),
                awaitItem()
            )

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `should not emit for short queries`() = runTest {
        viewModel = SearchViewModel(api, CoroutineScope(testDispatcher))

        viewModel.searchResults.test {
            assertEquals(SearchState.Idle, awaitItem())

            viewModel.updateQuery("ab") // Only 2 chars
            advanceTimeBy(400)
            advanceUntilIdle()

            // Should not emit anything - stays Idle
            expectNoEvents()

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `should cancel previous search on new query`() = runTest {
        coEvery { api.search("hel") } coAnswers {
            delay(500)
            listOf("hel result")
        }
        coEvery { api.search("hello") } returns listOf("hello result")

        viewModel = SearchViewModel(api, CoroutineScope(testDispatcher))

        viewModel.searchResults.test {
            assertEquals(SearchState.Idle, awaitItem())

            // First query
            viewModel.updateQuery("hel")
            advanceTimeBy(400)
            assertEquals(SearchState.Loading, awaitItem())

            // Second query before first completes
            viewModel.updateQuery("hello")
            advanceTimeBy(400)

            // Should only get result for "hello"
            assertEquals(
                SearchState.Success(listOf("hello result")),
                awaitItem()
            )

            // Verify "hel" was called but cancelled
            coVerify(exactly = 1) { api.search("hello") }

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `should emit Error state when API throws`() = runTest {
        coEvery { api.search("error") } throws IOException("Network error")

        val policy = RetryPolicy(maxRetries = 0) // No retry for this test
        viewModel = SearchViewModel(api, CoroutineScope(testDispatcher), policy)

        viewModel.searchResults.test {
            assertEquals(SearchState.Idle, awaitItem())

            viewModel.updateQuery("error")
            advanceTimeBy(400)

            assertEquals(SearchState.Loading, awaitItem())

            val errorState = awaitItem()
            assertTrue(errorState is SearchState.Error)
            assertEquals("Network error", (errorState as SearchState.Error).message)
            assertEquals("error", errorState.query)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `should debounce rapid input changes`() = runTest {
        coEvery { api.search("hello") } returns listOf("hello result")
        viewModel = SearchViewModel(api, CoroutineScope(testDispatcher))

        viewModel.searchResults.test {
            assertEquals(SearchState.Idle, awaitItem())

            // Rapid fire updates
            viewModel.updateQuery("h")
            advanceTimeBy(100)
            viewModel.updateQuery("he")
            advanceTimeBy(100)
            viewModel.updateQuery("hel")
            advanceTimeBy(100)
            viewModel.updateQuery("hell")
            advanceTimeBy(100)
            viewModel.updateQuery("hello")

            // Wait for debounce
            advanceTimeBy(400)

            // Should only search once for "hello"
            assertEquals(SearchState.Loading, awaitItem())
            assertEquals(
                SearchState.Success(listOf("hello result")),
                awaitItem()
            )

            coVerify(exactly = 1) { api.search("hello") }

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `should trim whitespace before searching`() = runTest {
        coEvery { api.search("query") } returns listOf("result")
        viewModel = SearchViewModel(api, CoroutineScope(testDispatcher))

        viewModel.searchResults.test {
            assertEquals(SearchState.Idle, awaitItem())

            viewModel.updateQuery("  query  ")
            advanceTimeBy(400)

            assertEquals(SearchState.Loading, awaitItem())
            assertEquals(
                SearchState.Success(listOf("result")),
                awaitItem()
            )

            // Verify trimmed query was used
            coVerify { api.search("query") }

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `should not emit duplicate states with distinctUntilChanged`() = runTest {
        coEvery { api.search("test") } returns listOf("result")
        viewModel = SearchViewModel(api, CoroutineScope(testDispatcher))

        viewModel.searchResults.test {
            assertEquals(SearchState.Idle, awaitItem())

            viewModel.updateQuery("test")
            advanceTimeBy(400)
            assertEquals(SearchState.Loading, awaitItem())
            assertEquals(SearchState.Success(listOf("result")), awaitItem())

            // Update with same query
            viewModel.updateQuery("test")
            advanceTimeBy(400)
            advanceUntilIdle()

            // Should not trigger new search
            expectNoEvents()

            coVerify(exactly = 1) { api.search("test") }

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `should retry automatically with RetryPolicy`() = runTest {
        var attemptCount = 0
        coEvery { api.search("test") } coAnswers {
            attemptCount++
            if (attemptCount < 3) throw IOException("Network error")
            listOf("test result")
        }

        val policy = RetryPolicy(
            maxRetries = 3,
            initialDelay = 100L,
            backoffMultiplier = 1.5
        )
        viewModel = SearchViewModel(api, CoroutineScope(testDispatcher), policy)

        viewModel.searchResults.test {
            assertEquals(SearchState.Idle, awaitItem())

            viewModel.updateQuery("test")
            advanceTimeBy(400)

            assertEquals(SearchState.Loading, awaitItem())

            // Should eventually succeed after retries
            advanceUntilIdle()

            assertEquals(
                SearchState.Success(listOf("test result")),
                awaitItem()
            )

            assertEquals(3, attemptCount)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `should fail after max retries exhausted`() = runTest {
        coEvery { api.search("fail") } throws IOException("Persistent error")

        val policy = RetryPolicy(
            maxRetries = 2,
            initialDelay = 100L
        )
        viewModel = SearchViewModel(api, CoroutineScope(testDispatcher), policy)

        viewModel.searchResults.test {
            assertEquals(SearchState.Idle, awaitItem())

            viewModel.updateQuery("fail")
            advanceTimeBy(400)

            assertEquals(SearchState.Loading, awaitItem())

            advanceUntilIdle()

            val errorState = awaitItem()
            assertTrue(errorState is SearchState.Error)
            assertEquals("Persistent error", (errorState as SearchState.Error).message)

            // Verify it tried maxRetries + 1 times (initial + retries)
            coVerify(exactly = 3) { api.search("fail") }

            cancelAndIgnoreRemainingEvents()
        }
    }
}
