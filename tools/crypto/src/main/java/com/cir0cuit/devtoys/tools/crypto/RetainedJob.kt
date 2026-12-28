package com.cir0cuit.devtoys.tools.crypto

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cir0cuit.devtoys.core.ui.findActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A slow computation and its result, kept in memory only. Both survive rotation; [rememberRetainedJob]
 * drops them when the tool closes. A result belongs to the inputs it was started with.
 */
internal class RetainedJob<T> : ViewModel() {
    private var inputs by mutableStateOf<Any?>(null)
    private var outcome by mutableStateOf<Result<T>?>(null)
    private var job: Job? = null

    fun start(inputs: Any, compute: () -> T) {
        clear()
        this.inputs = inputs
        job = viewModelScope.launch {
            // A cancelled run throws here, so it never replaces the result of a newer one.
            outcome = withContext(Dispatchers.Default) { runCatching(compute) }
        }
    }

    fun isRunning(inputs: Any) = this.inputs == inputs && outcome == null

    fun result(inputs: Any): Result<T>? = outcome?.takeIf { this.inputs == inputs }

    /** Stops the run and forgets the result when they belong to other inputs. */
    fun clearUnless(inputs: Any) {
        if (this.inputs != inputs) clear()
    }

    fun clear() {
        job?.cancel()
        inputs = null
        outcome = null
    }
}

@Composable
internal fun <T> rememberRetainedJob(key: String): RetainedJob<T> {
    val activity = LocalContext.current.findActivity()
    val job: RetainedJob<T> = viewModel(key = key)
    DisposableEffect(job) {
        onDispose { if (activity?.isChangingConfigurations != true) job.clear() }
    }
    return job
}
