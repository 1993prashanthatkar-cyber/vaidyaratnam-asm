package com.example.ui.components

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.util.concurrent.atomic.AtomicLong

/**
 * Thread-safe tap debouncer ensuring a single tap triggers at most one action
 * within [debounceMillis] (default 500ms).
 */
class TapDebouncer(
    private val debounceMillis: Long = 500L,
    private val timeSource: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private val lastTapTimeMs = AtomicLong(Long.MIN_VALUE)

    fun tryAcquire(): Boolean {
        while (true) {
            val now = timeSource()
            val prev = lastTapTimeMs.get()
            if (prev != Long.MIN_VALUE && now - prev < debounceMillis) {
                return false
            }
            if (lastTapTimeMs.compareAndSet(prev, now)) {
                return true
            }
        }
    }

    inline fun run(action: () -> Unit) {
        if (tryAcquire()) {
            action()
        }
    }
}

@Composable
fun rememberTapDebouncer(debounceMillis: Long = 500L): TapDebouncer =
    remember(debounceMillis) { TapDebouncer(debounceMillis) }

@Composable
fun rememberDebouncedClick(
    debounceMillis: Long = 500L,
    debouncer: TapDebouncer = rememberTapDebouncer(debounceMillis),
    enabled: Boolean = true,
    onClick: () -> Unit
): () -> Unit {
    val latestOnClick by rememberUpdatedState(onClick)
    val latestEnabled by rememberUpdatedState(enabled)
    return remember(debouncer) {
        {
            if (latestEnabled && debouncer.tryAcquire()) {
                latestOnClick()
            }
        }
    }
}

@Composable
fun SavingButtonContent(
    label: String,
    color: Color = MaterialTheme.colorScheme.onPrimary
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = color,
            strokeWidth = 2.dp
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = label)
    }
}
