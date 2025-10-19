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
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import rk.powermilk.search.service.SearchApiService
import rk.powermilk.search.state.SearchState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var api: SearchApiService
    private lateinit var viewModel: SearchViewModel

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        api = mockk()
        viewModel = SearchViewModel(api, CoroutineScope(testDispatcher))
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `should not trigger API for short queries`() = runTest {
        coEvery { api.search(any()) } returns emptyList()

        viewModel.updateQuery("he")

        advanceTimeBy(400) // debounce time
        runCurrent()

        coVerify(exactly = 0) { api.search(any()) }
    }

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

    @Test
    fun `should end with Success state`() = runTest {
        coEvery { api.search("test") } returns listOf("a", "b")

        viewModel.updateQuery("test")
        advanceTimeBy(400)
        advanceUntilIdle()

        assertEquals(SearchState.Success(listOf("a", "b")), viewModel.searchResults.value)
    }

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

    @Test
    fun `should trim whitespace before searching`() = runTest {
        coEvery { api.search("query") } returns listOf("ok")

        viewModel.updateQuery("  query  ")
        advanceTimeBy(400)
        runCurrent()

        coVerify { api.search("query") }
    }

    @Test
    fun `should start in Idle state`() {
        assertEquals(SearchState.Idle, viewModel.searchResults.value)
    }

    @Test
    fun `should emit Error when API throws exception`() = runTest {
        coEvery { api.search("fail") } throws RuntimeException("Network error")

        val states = mutableListOf<SearchState>()
        val job = launch { viewModel.searchResults.collect { states += it } }

        viewModel.updateQuery("fail")
        advanceTimeBy(400)
        runCurrent()

        assertEquals(SearchState.Error("Network error"), viewModel.searchResults.value)

        job.cancel()
    }
}
