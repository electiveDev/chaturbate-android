package io.github.electivedev.chaturbateandroid.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One-shot text notices from the browser layer to the Compose UI. */
class MessageBus {

    var message: String? by mutableStateOf(null)
        private set

    fun show(text: String) {
        message = text
    }

    fun consume() {
        message = null
    }
}
