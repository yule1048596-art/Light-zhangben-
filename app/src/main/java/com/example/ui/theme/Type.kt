package com.example.ui.theme

import androidx.compose.ui.text.TextStyle

/** Applies tabular lining numerals (`tnum`) onto any Mochi typography token without altering its scale. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
