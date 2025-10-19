package rk.powermilk.search.service

import kotlinx.coroutines.delay
import rk.powermilk.search.constant.Numbers
import java.io.IOException

/**
 * A simple  API service that simulates search requests.
 *
 * In a real-world application, this would connect to a backend service.
 */
class SearchApiService {

    /**
     * Simulates a network request with an artificial delay.
     *
     * @param query The search term.
     * @return A list of fake search results.
     * @throws UnsupportedOperationException If the query equals `"error"`.
     */
    suspend fun search(query: String): List<String> {
        delay(Numbers.FIVE_HUNDRED)
        if (query == "error") throw IOException("Server error")
        return listOf("$query result 1", "$query result 2", "$query result 3")
    }
}

