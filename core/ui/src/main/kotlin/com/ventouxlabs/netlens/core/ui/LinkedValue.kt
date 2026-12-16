package com.ventouxlabs.netlens.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * Applies the value a link carries when a second link reaches a screen that is already open.
 * The first value is left to the screen's own initial state, and recreating the screen does not
 * re-apply one, so what the user typed since is kept.
 */
@Composable
fun OnNewLinkedValue(value: String?, apply: (String) -> Unit) {
    var seen by rememberSaveable { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (value != seen) {
            seen = value
            if (value != null) apply(value)
        }
    }
}
