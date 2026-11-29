package com.calcsuite.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * Computes [compute] away from the main thread, after a short pause in typing.
 *
 * The last answer is kept while a new one is being worked out, so a screen
 * never jumps to an empty state on every keystroke. The effect belongs to the
 * composition: leaving the screen cancels the work, and a new [key] cancels the
 * old run before the new answer is published. Callers must include every input
 * of [compute] in the key.
 */
@Composable
fun <T> rememberBackground(key: Any?, compute: () -> T): T? {
    var value by remember { mutableStateOf<T?>(null) }
    LaunchedEffect(key) {
        delay(150L)
        val caller = currentCoroutineContext()
        val next = withContext(Dispatchers.Default) { compute() }
        if (caller.isActive) value = next
    }
    return value
}
