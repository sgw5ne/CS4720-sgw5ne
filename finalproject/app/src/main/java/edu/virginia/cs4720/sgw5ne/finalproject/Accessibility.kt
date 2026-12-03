package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * Names an ExtendedFloatingActionButton for TalkBack. In this Material 3 version the button
 * hides its own text from accessibility, so without this it's announced only as "Button".
 */
fun Modifier.fabLabel(label: String): Modifier = semantics { contentDescription = label }
