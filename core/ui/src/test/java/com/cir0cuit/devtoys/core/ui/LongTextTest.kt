package com.cir0cuit.devtoys.core.ui

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LongTextTest {
    @get:Rule val tmp = TemporaryFolder()

    private val scope = object : SaverScope {
        override fun canBeSaved(value: Any) = true
    }

    private fun LongTextSaver.saved(state: MutableState<String>): Any = with(this) { scope.save(state) }

    @Test
    fun textUpToTheLimitIsSavedInline() {
        val text = "x".repeat(MAX_INLINE_CHARS)
        assertEquals(text, LongTextSaver(LongTextStore(Runnable::run), tmp.root).saved(mutableStateOf(text)))
    }

    @Test
    fun longTextSurvivesProcessDeath() {
        val text = "zażółć 😀\r\n".repeat(5_000)
        val saved = LongTextSaver(LongTextStore(Runnable::run), tmp.root).saved(mutableStateOf(text))
        assertFalse(saved is String)
        // A new store stands for a new process: only the file is left.
        assertEquals(text, LongTextSaver(LongTextStore(Runnable::run), tmp.root).restore(saved).value)
    }

    @Test
    fun secretLongTextIsNeverWritten() {
        val store = LongTextStore(Runnable::run)
        val saved = LongTextSaver(store, null).saved(mutableStateOf("s".repeat(30_000)))
        assertEquals(0, tmp.root.listFiles()!!.size)
        assertEquals("s".repeat(30_000), LongTextSaver(store, null).restore(saved).value)
        assertEquals("", LongTextSaver(LongTextStore(Runnable::run), null).restore(saved).value)
    }

    @Test
    fun unchangedTextKeepsItsFileAndChangedTextReplacesIt() {
        val saver = LongTextSaver(LongTextStore(Runnable::run), tmp.root)
        val state = mutableStateOf("a".repeat(30_000))
        assertEquals(saver.saved(state), saver.saved(state))
        state.value = "b".repeat(30_000)
        saver.saved(state)
        assertEquals(1, tmp.root.listFiles()!!.size)
        state.value = "short"
        assertEquals("short", saver.saved(state))
        assertEquals(0, tmp.root.listFiles()!!.size)
    }

    @Test
    fun clearForgetsOnlyTextsOfThisProcess() {
        val other = LongTextStore(Runnable::run).put("another window", tmp.root)
        val store = LongTextStore(Runnable::run)
        val id = store.put("mine", tmp.root)
        store.clear()
        assertEquals(null, store.get(id, tmp.root))
        assertEquals("another window", store.get(other, tmp.root))
    }

    @Test
    fun textIsStoredAgainWhenTheCacheWasCleared() {
        val saver = LongTextSaver(LongTextStore(Runnable::run), tmp.root)
        val state = mutableStateOf("c".repeat(30_000))
        saver.saved(state)
        tmp.root.listFiles()!!.forEach { it.delete() }
        val saved = saver.saved(state)
        assertEquals(state.value, LongTextSaver(LongTextStore(Runnable::run), tmp.root).restore(saved).value)
    }

    @Test
    fun previewNeverSplitsASurrogatePair() {
        assertEquals("a", previewOf("a😀b", 2))
        assertEquals("a😀", previewOf("a😀b", 3))
        assertEquals("ab", previewOf("ab", 3))
    }

    @Test
    fun decodesTextByItsByteOrderMark() {
        assertEquals("id,ż", decodeText("\uFEFFid,ż".toByteArray()))
        assertEquals("id,ż", decodeText("\uFEFFid,ż".toByteArray(Charsets.UTF_16LE)))
        assertEquals("id,ż", decodeText("\uFEFFid,ż".toByteArray(Charsets.UTF_16BE)))
        assertEquals("", decodeText(ByteArray(0)))
        assertTrue(decodeText(byteArrayOf(0x41)) == "A")
    }
}
