package rk.powermilk.search.service

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SearchApiServiceTest {

    private val api = SearchApiService()

    @Test
    fun `should return list of results`() = runTest {
        val query = "hello"
        val result = api.search(query)

        assertEquals(3, result.size)
        assertTrue(result.all { it.contains(query) })
    }
}

