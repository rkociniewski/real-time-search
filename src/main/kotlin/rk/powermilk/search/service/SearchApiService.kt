package rk.powermilk.search.service

import kotlinx.coroutines.delay

class SearchApiService {
    suspend fun search(query: String): List<String> {
        delay(500)
        if (query == "error") throw RuntimeException("Server error")
        return listOf("$query result 1", "$query result 2", "$query result 3")
    }
}

