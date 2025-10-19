package rk.powermilk.search.model

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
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

/**
 * ViewModel responsible for handling search logic and managing UI state.
 *
 * It observes user input in real-time, debounce frequent changes,
 * and triggers network search requests through [SearchApiService].
 * The result of each query is exposed as a [StateFlow] of [SearchState].
 *
 * @property api The API service used to perform search requests.
 * @property scope The [CoroutineScope] in which asynchronous operations are launched.
 * @property retryPolicy The [RetryPolicy] for retry policy.
 */
class SearchViewModel(
    private val api: SearchApiService,
    private val scope: CoroutineScope,
    private val retryPolicy: RetryPolicy = RetryPolicy(),
) {
    /** Holds the current search query entered by the user. */
    private val searchQuery = MutableStateFlow("")

    /** Backing property for [searchResults]. */
    private val _searchResults = MutableStateFlow<SearchState>(SearchState.Idle)

    /**
     * A [StateFlow] representing the current UI state of the search screen.
     * Possible states include [SearchState.Idle], [SearchState.Loading],
     * [SearchState.Success], and [SearchState.Error].
     */
    val searchResults: StateFlow<SearchState> = _searchResults.asStateFlow()

    init {
        observeSearchQuery()
    }

    /**
     * Observes the [searchQuery] and reacts to changes.
     * - Applies a debounced to prevent unnecessary API calls.
     * - Filters out short or identical queries.
     * - Emits [SearchState.Loading] before fetching results.
     * - Emits [SearchState.Success] or [SearchState.Error] depending on outcome.
     */
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private fun observeSearchQuery() {
        scope.launch {
            searchQuery
                .debounce(Numbers.THREE_HUNDRED)
                .map { it.trim() }
                .filter { it.length >= Numbers.THREE }
                .distinctUntilChanged()
                .flatMapLatest { query ->
                    flow {
                        emit(SearchState.Loading)
                        val results = api.search(query)
                        emit(SearchState.Success(results))
                    }
                        .retryWithPolicy(retryPolicy)
                        .catch { e ->
                            emit(
                                SearchState.Error(
                                    message = e.message ?: "Unknown error",
                                    query = query
                                )
                            )
                        }
                }
                .collect { _searchResults.value = it }
        }
    }

    /**
     * Updates the current search query.
     * Calling this method triggers the reactive search process.
     *
     * @param query The new query string provided by the user.
     */
    fun updateQuery(query: String) {
        searchQuery.value = query
    }

    fun retryLastSearch() {
        val currentState = _searchResults.value
        if (currentState is SearchState.Error && currentState.query != null) {
            updateQuery(currentState.query)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun <T> Flow<T>.retryWithPolicy(policy: RetryPolicy): Flow<T> = flow {
        var currentDelay = policy.initialDelay
        var attempt = 0

        while (true) {
            try {
                collect { value -> emit(value) }
                break
            } catch (e: Throwable) {
                if (attempt >= policy.maxRetries || !policy.shouldRetry(e)) {
                    throw e
                }

                attempt++
                delay(currentDelay)
                currentDelay = (currentDelay * policy.backoffMultiplier)
                    .toLong()
                    .coerceAtMost(policy.maxDelay)
            }
        }
    }
}
