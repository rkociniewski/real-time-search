package rk.powermilk.search.state

sealed class SearchState {
    object Idle : SearchState()
    object Loading : SearchState()
    data class Success(val results: List<String>) : SearchState()
    data class Error(val message: String) : SearchState()
}
