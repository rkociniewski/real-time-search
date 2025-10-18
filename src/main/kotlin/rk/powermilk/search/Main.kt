package rk.powermilk.search

import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import rk.powermilk.search.model.SearchViewModel
import rk.powermilk.search.service.SearchApiService

fun main() = runBlocking {
    val api = SearchApiService()
    val viewModel = SearchViewModel(api, this)

    val job = launch {
        viewModel.searchResults.collectLatest { state ->
            println("STATE: $state")
        }
    }

    viewModel.updateQuery("h")
    delay(200)
    viewModel.updateQuery("he")
    delay(200)
    viewModel.updateQuery("hel")
    delay(400)

    delay(1000)
    viewModel.updateQuery("hello")
    delay(1000)
    viewModel.updateQuery("error")
    delay(1000)

    job.cancelAndJoin()
}


