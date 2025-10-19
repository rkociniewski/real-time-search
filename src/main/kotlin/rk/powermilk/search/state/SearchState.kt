package rk.powermilk.search.state

/**
 * Represents the various UI states of a search operation.
 */
sealed class SearchState {

    /** The idle state — no active search or input yet. */
    object Idle : SearchState()

    /** The loading state — data is currently being fetched. */
    object Loading : SearchState()

    /**
     * The success state — search completed successfully.
     *
     * @property results The list of items returned by the API.
     */
    data class Success(val results: List<String>) : SearchState()

    /**
     * The error state — indicates a failure during the search process.
     *
     * @property message The error message describing the failure.
     */
    data class Error(val message: String, val query: String? = null, val retryCount: Int = 0) : SearchState()
}
