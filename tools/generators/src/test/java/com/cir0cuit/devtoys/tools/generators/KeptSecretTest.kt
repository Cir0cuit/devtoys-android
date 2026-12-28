package com.cir0cuit.devtoys.tools.generators

import androidx.compose.runtime.mutableStateOf
import org.junit.Assert.assertEquals
import org.junit.Test

class KeptSecretTest {
    @Test
    fun secretIsKeptUntilAnInputChanges() {
        val store = mutableStateOf("")
        var made = 0
        val generate = { "secret ${++made}" }
        assertEquals("secret 1", keptSecret(store, listOf("PIN", 6, 0), generate))
        assertEquals("secret 1", keptSecret(store, listOf("PIN", 6, 0), generate))
        assertEquals("secret 2", keptSecret(store, listOf("PIN", 6, 1), generate))
        assertEquals("secret 3", keptSecret(store, listOf("PIN", 6, 0), generate))
    }
}
