package rk.powermilk.search.model

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import rk.powermilk.search.constant.Numbers
import rk.powermilk.search.service.SearchApiService
import rk.powermilk.search.state.SearchState
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * Unit tests for [SearchViewModel].
 *
 * These tests verify the ViewModel's behavior when handling user input,
 * debounce timing, error conditions, and interaction with [SearchApiService].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var api: SearchApiService
    private lateinit var viewModel: SearchViewModel

    /**
     * Sets up the test environment by providing a test dispatcher
     * and initializing the ViewModel with a mocked API service.
     */
    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        api = mockk()
        viewModel = SearchViewModel(api, CoroutineScope(testDispatcher))
    }

    /**
     * Resets the main dispatcher after each test.
     */
    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /**
     * Ensures that short queries (less than three characters)
     * do not trigger API calls, even after debounce delay.
     */
    @Test
    fun `should not trigger API for short queries`() = runTest {
        coEvery { api.search(any()) } returns emptyList()

        viewModel.updateQuery("he")

        advanceTimeBy(400) // debounce time
        runCurrent()

        coVerify(exactly = 0) { api.search(any()) }
    }

    /**
     * Ensures that when multiple queries are entered in quick succession,
     * previous API calls are cancelled and only the latest one completes.
     */
    @Test
    fun `should cancel previous searches and emit only latest result`() = runTest {
        coEvery { api.search("hel") } coAnswers {
            delay(500)
            listOf("hel result")
        }
        coEvery { api.search("hello") } returns listOf("hello result")

        viewModel.updateQuery("he")
        advanceTimeBy(200)
        viewModel.updateQuery("hel")
        advanceTimeBy(200)
        viewModel.updateQuery("hello")
        advanceTimeBy(400) // debounce done

        runCurrent()

        val finalState = viewModel.searchResults.value
        assertTrue { finalState is SearchState.Success }
        assertEquals(listOf("hello result"), (finalState as SearchState.Success).results)

        coVerify(exactly = 1) { api.search("hello") }
    }

    /**
     * Verifies that a valid query eventually leads to a [SearchState.Success] state
     * containing the expected search results.
     */
    @Test
    fun `should end with Success state`() = runTest {
        coEvery { api.search("test") } returns listOf("a", "b")

        viewModel.updateQuery("test")
        advanceTimeBy(400)
        advanceUntilIdle()

        assertEquals(SearchState.Success(listOf("a", "b")), viewModel.searchResults.value)
    }

    /**
     * Verifies that if the API throws an exception, the ViewModel
     * emits a [SearchState.Error] with the correct error message.
     */
    @Test
    fun `should emit Error state when API throws`() = runTest {
        coEvery { api.search("error") } throws RuntimeException("Server error")

        viewModel.updateQuery("error")
        advanceTimeBy(400)
        runCurrent()

        val state = viewModel.searchResults.value
        assertTrue { state is SearchState.Error }
        assertEquals("Server error", (state as SearchState.Error).message)
    }

    /**
     * Ensures that whitespace in the search query is trimmed before sending it to the API.
     */
    @Test
    fun `should trim whitespace before searching`() = runTest {
        coEvery { api.search("query") } returns listOf("ok")

        viewModel.updateQuery("  query  ")
        advanceTimeBy(400)
        runCurrent()

        coVerify { api.search("query") }
    }

    /**
     * Verifies that the ViewModel starts in an [SearchState.Idle] state before any queries are made.
     */
    @Test
    fun `should start in Idle state`() {
        assertEquals(SearchState.Idle, viewModel.searchResults.value)
    }

    /**
     * Verifies that if the API throws an exception during search,
     * the ViewModel correctly transitions to an [SearchState.Error] state.
     */
    @Test
    fun `should emit Error when API throws exception`() = runTest {
        coEvery { api.search("fail") } throws RuntimeException("Network error")

        val states = mutableListOf<SearchState>()
        val job = launch { viewModel.searchResults.collect { states += it } }

        viewModel.updateQuery("fail")
        advanceTimeBy(400)
        runCurrent()

        assertEquals(SearchState.Error("Network error", "fail"), viewModel.searchResults.value)

        job.cancel()
    }

    @Test
    fun `should not trigger search for identical consecutive queries`() = runTest {
        coEvery { api.search("test") } returns listOf("result")

        viewModel.updateQuery("test")
        advanceTimeBy(Numbers.FOUR_HUNDRED)
        viewModel.updateQuery("test")
        advanceTimeBy(Numbers.FOUR_HUNDRED)
        runCurrent()

        coVerify(exactly = 1) { api.search("test") }
    }

    @Test
    fun `should emit Idle before Success`() = runTest {
        coEvery { api.search("test") } returns listOf("result")

        val states = mutableListOf<SearchState>()
        val job = launch {
            viewModel.searchResults.collect { states += it }
        }

        viewModel.updateQuery("test")
        advanceTimeBy(Numbers.FOUR_HUNDRED)
        advanceUntilIdle()

        assertTrue { states.contains(SearchState.Idle) }
        assertTrue { states.last() is SearchState.Success }

        job.cancel()
    }

    @Test
    fun `should emit Loading before Success`() = runTest {
        coEvery { api.search("test") } coAnswers {
            delay(Numbers.ONE_THOUSAND)
            listOf("result")
        }

        val states = mutableListOf<SearchState>()


        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.searchResults.collect {
                states += it
                println("State collected: $it") // Debug
            }
        }

        runCurrent()

        viewModel.updateQuery("test")
        advanceTimeBy(Numbers.FOUR_HUNDRED)
        runCurrent()

        advanceUntilIdle()

        assertTrue { states[0] is SearchState.Idle }
        assertTrue { states.any { it is SearchState.Loading } }
        assertTrue { states.last() is SearchState.Success }

        job.cancel()
    }

    @Test
    fun `should retry failed search automatically`() = runTest {
        var attemptCount = 0
        coEvery { api.search("test") } coAnswers {
            attemptCount++
            if (attemptCount < 3) {
                throw IOException("Network error")
            }
            listOf("test result")
        }

        val policy = RetryPolicy(maxRetries = 3, initialDelay = 100L)
        val viewModel = SearchViewModel(api, CoroutineScope(testDispatcher), policy)

        viewModel.updateQuery("test")
        advanceTimeBy(400) // Debounce
        advanceUntilIdle()

        assertEquals(3, attemptCount) // Próbował 3 razy
        assertTrue { viewModel.searchResults.value is SearchState.Success }
    }

    @Test
    fun `should fail after max retries`() = runTest {
        coEvery { api.search("fail") } throws IOException("Persistent error")

        val policy = RetryPolicy(maxRetries = 2, initialDelay = 100L)
        val viewModel = SearchViewModel(api, CoroutineScope(testDispatcher), policy)

        viewModel.updateQuery("fail")
        advanceTimeBy(400)
        advanceUntilIdle()

        val state = viewModel.searchResults.value
        assertTrue { state is SearchState.Error }
        assertEquals("Persistent error", (state as SearchState.Error).message)
    }

    @Test
    fun `should not retry on non-retryable errors`() = runTest {
        var attemptCount = 0
        coEvery { api.search("test") } coAnswers {
            attemptCount++
            throw IllegalArgumentException("Validation error") // Non-retryable
        }

        val policy = RetryPolicy(3, shouldRetry = { it is IOException })
        val viewModel = SearchViewModel(api, CoroutineScope(testDispatcher), policy)

        viewModel.updateQuery("test")
        advanceTimeBy(400)
        advanceUntilIdle()

        assertEquals(1, attemptCount) // Nie retry dla IllegalArgumentException
        assertTrue { viewModel.searchResults.value is SearchState.Error }
    }

    @Test
    fun `should use different retry policies for different scenarios`() = runTest {
        var attemptCount = 0
        coEvery { api.search("test") } coAnswers {
            attemptCount++
            if (attemptCount < 5) throw IOException("Network error")
            listOf("success")
        }

        val aggressivePolicy = RetryPolicy(5, 50L, backoffMultiplier = 1.5)
        val viewModel = SearchViewModel(api, CoroutineScope(testDispatcher), aggressivePolicy)

        viewModel.updateQuery("test")
        advanceTimeBy(400)
        advanceUntilIdle()

        assertTrue { viewModel.searchResults.value is SearchState.Success }
        assertEquals(5, attemptCount)
    }
}
