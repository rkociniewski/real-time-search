package rk.powermilk.search.model

import java.io.IOException
import java.util.concurrent.TimeoutException

data class RetryPolicy(
    val maxRetries: Int = 3,
    val initialDelay: Long = 1000L,
    val maxDelay: Long = 10000L,
    val backoffMultiplier: Double = 2.0,
    val shouldRetry: (Throwable) -> Boolean = {
        it is IOException || it is TimeoutException
    }
)
