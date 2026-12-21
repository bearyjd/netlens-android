package com.ventouxlabs.netlens.core.network.export

import com.ventouxlabs.netlens.core.network.DisplayText

/**
 * Quotes a cell (RFC 4180) and stops a spreadsheet from evaluating it: a value that starts like a
 * formula gets a leading apostrophe. Flattening first removes the tabs, line breaks and invisible
 * characters that could otherwise hide that first character.
 */
fun csvCell(value: String): String {
    val flat = DisplayText.flatten(value).orEmpty()
    val safe = if (flat.firstOrNull() in FORMULA_PREFIXES) "'$flat" else flat
    return "\"" + safe.replace("\"", "\"\"") + "\""
}

// The last four are the full-width forms, which some spreadsheets also read as operators.
private val FORMULA_PREFIXES = setOf('=', '+', '-', '@', '\uFF1D', '\uFF0B', '\uFF0D', '\uFF20')
