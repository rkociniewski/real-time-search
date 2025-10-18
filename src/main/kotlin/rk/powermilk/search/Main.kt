package rk.powermilk.search

import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import rk.powermilk.search.constant.Numbers
import rk.powermilk.search.model.SearchViewModel
import rk.powermilk.search.service.SearchApiService

fun main() = runBlocking {
    val api = SearchApiService()
    val viewModel = SearchViewModel(api, this)

    val job = launch {
        viewModel.searchResults.collectLatest {
            println("STATE: $it")
        }
    }

    viewModel.updateQuery("h")
    delay(Numbers.TWO_HUNDRED)
    viewModel.updateQuery("he")
    delay(Numbers.TWO_HUNDRED)
    viewModel.updateQuery("hel")
    delay(Numbers.FOUR_HUNDRED)

    delay(Numbers.ONE_THOUSAND)
    viewModel.updateQuery("hello")
    delay(Numbers.ONE_THOUSAND)
    viewModel.updateQuery("error")
    delay(Numbers.ONE_THOUSAND)

    job.cancelAndJoin()
}


