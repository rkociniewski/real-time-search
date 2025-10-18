package rk.powermilk.search.service

import kotlinx.coroutines.delay
import rk.powermilk.search.constant.Numbers

class SearchApiService {
    suspend fun search(query: String): List<String> {
        delay(Numbers.FIVE_HUNDRED)
        if (query == "error") throw UnsupportedOperationException("Server error")
        return listOf("$query result 1", "$query result 2", "$query result 3")
    }
}

