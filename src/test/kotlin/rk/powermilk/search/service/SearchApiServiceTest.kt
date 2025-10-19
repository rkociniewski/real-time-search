package rk.powermilk.search.service

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Unit tests for [SearchApiService].
 *
 * These tests confirm that the fake API service behaves as expected
 * by returning mocked search results and handling error cases.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchApiServiceTest {

    private val api = SearchApiService()

    /**
     * Ensures that the service returns a list of results containing
     * the query text when a normal search request is made.
     */
    @Test
    fun `should return list of results`() = runTest {
        val query = "hello"
        val result = api.search(query)

        assertEquals(3, result.size)
        assertTrue { result.all { it.contains(query) } }
    }
}

