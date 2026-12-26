package com.example.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AudioSessionBridge {
    private val _audioSessionId = MutableStateFlow(0)
    val audioSessionId: StateFlow<Int> = _audioSessionId.asStateFlow()

    fun updateSessionId(id: Int) {
        if (id > 0 && _audioSessionId.value != id) {
            _audioSessionId.value = id
        }
    }

    fun clear() {
        _audioSessionId.value = 0
    }
}
