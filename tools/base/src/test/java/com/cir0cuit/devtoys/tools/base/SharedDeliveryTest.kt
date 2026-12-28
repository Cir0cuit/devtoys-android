package com.cir0cuit.devtoys.tools.base

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedDeliveryTest {
    @Test
    fun everyHandlerTakesAShareOnce() {
        val first = SharedDelivery(SharedContent.Text("a"))
        assertTrue(first.take(1))
        assertTrue(first.take(2))
        assertFalse(first.take(1))
        assertFalse(first.take(2))
    }

    @Test
    fun sharingTheSameContentAgainIsANewDelivery() {
        SharedDelivery(SharedContent.Text("a")).take(1)
        assertTrue(SharedDelivery(SharedContent.Text("a")).take(1))
    }
}
