package rk.powermilk.search.model

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import rk.powermilk.search.constant.Numbers
import rk.powermilk.search.service.SearchApiService
import rk.powermilk.search.state.SearchState

class SearchViewModel(
    private val api: SearchApiService,
    private val scope: CoroutineScope
) {
    private val searchQuery = MutableStateFlow("")

    private val _searchResults = MutableStateFlow<SearchState>(SearchState.Idle)
    val searchResults: StateFlow<SearchState> = _searchResults.asStateFlow()

    init {
        observeSearchQuery()
    }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private fun observeSearchQuery() {
        scope.launch {
            searchQuery
                .debounce(Numbers.THREE_HUNDRED)
                .map { it.trim() }
                .filter { it.length >= Numbers.THREE }
                .distinctUntilChanged()
                .flatMapLatest {
                    flow {
                        emit(SearchState.Loading)
                        val results = api.search(it)
                        emit(SearchState.Success(results))
                    }.catch { e ->
                        emit(SearchState.Error(e.message ?: "Unknown error"))
                    }
                }
                .collect { _searchResults.value = it }
        }
    }

    fun updateQuery(query: String) {
        searchQuery.value = query
    }
}
