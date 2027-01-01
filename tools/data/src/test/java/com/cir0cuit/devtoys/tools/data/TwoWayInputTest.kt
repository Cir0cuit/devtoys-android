package com.cir0cuit.devtoys.tools.data

import androidx.compose.runtime.mutableStateOf
import com.cir0cuit.devtoys.core.ui.UiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Switching the direction of a converter must never lose the document or what the user typed on the other side. */
class TwoWayInputTest {

    private val valid = Converted("converted")
    private val invalid = Converted("", UiText.Plain("broken"))

    @Test
    fun validResultIsCarriedOverUnlessTheUserTypedThere() {
        assertEquals("converted", carriedInput("doc", true, valid, target = "", targetTyped = false))
        assertEquals("converted", carriedInput("doc", true, valid, target = "carried before", targetTyped = false))
        assertEquals("converted", carriedInput("doc", true, valid, target = " ", targetTyped = true))
        assertNull(carriedInput("doc", true, valid, target = "mine", targetTyped = true))
    }

    @Test
    fun carriedTextDoesNotOverwriteWhereItCameFrom() {
        assertNull(carriedInput("carried", false, valid, target = "sample", targetTyped = false))
    }

    @Test
    fun invalidDocumentMovesOverUnlessTheUserTypedThere() {
        assertEquals("doc", carriedInput("doc", true, invalid, target = "carried before", targetTyped = false))
        assertNull(carriedInput("doc", true, invalid, target = "mine", targetTyped = true))
        assertNull(carriedInput("doc", false, invalid, target = "carried before", targetTyped = false))
        assertEquals("doc", carriedInput("doc", true, invalid, target = "", targetTyped = false))
        assertNull(carriedInput("", true, Converted(""), target = "", targetTyped = false))
    }

    private fun input(sample: String, block: (TwoWayInput) -> Unit) = runBlocking {
        val scope = CoroutineScope(coroutineContext + Dispatchers.Unconfined)
        block(TwoWayInput(mutableStateOf(sample), mutableStateOf(""), mutableStateOf(false), mutableStateOf(false), mutableStateOf(false), scope))
    }

    private fun convert(text: String, reversed: Boolean) = Converted(if (reversed) text.lowercase() else text.uppercase())
    private fun TwoWayInput.switchTo(reversed: Boolean) = select(reversed, Conversion(current, this.reversed, convert(current, this.reversed)), ::convert)

    @Test
    fun switchingBackAndForthFollowsTheEditedSide() = input("sample") { io ->
        io.type("Doc")
        io.switchTo(true)
        assertEquals("DOC", io.current)
        io.switchTo(false)
        assertEquals("Doc", io.current) // the original, not the converted copy
        io.type("Doc 2")
        io.switchTo(true)
        assertEquals("DOC 2", io.current)
        io.type("MINE")
        io.switchTo(false)
        io.switchTo(true)
        assertEquals("MINE", io.current)
    }

    @Test
    fun untouchedSampleIsReplacedByWhatWasTypedOnTheOtherSide() = input("sample") { io ->
        io.switchTo(true)
        io.type("NEW")
        io.switchTo(false)
        assertEquals("new", io.current)
    }
}
