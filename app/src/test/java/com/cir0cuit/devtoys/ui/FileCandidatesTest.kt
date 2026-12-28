package com.cir0cuit.devtoys.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.cir0cuit.devtoys.tools.base.ShareKind
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import org.junit.Assert.assertEquals
import org.junit.Test

class FileCandidatesTest {
    private fun tool(id: String, accepts: Set<ShareKind>, vararg fileTypes: String) = object : Tool {
        override val descriptor = ToolDescriptor(id, id, "", Icons.Default.Build, ToolCategory.TEXT, emptyList(), accepts, fileTypes.toSet())
        @Composable
        override fun Content(modifier: Modifier) = Unit
    }

    private val tools = listOf(
        tool("json", setOf(ShareKind.TEXT), "json"),
        tool("xml", setOf(ShareKind.TEXT), "xml", "svg"),
        tool("lines", setOf(ShareKind.TEXT), "txt"),
        tool("gzip", setOf(ShareKind.FILE), "gz"),
        tool("hash", setOf(ShareKind.TEXT, ShareKind.FILE), "*"),
        tool("image", setOf(ShareKind.IMAGE)),
        tool("qr", setOf(ShareKind.TEXT, ShareKind.IMAGE)),
        tool("uuid", emptySet()),
    )
    private val textTools = listOf("json", "xml", "lines", "hash", "qr")

    private fun candidates(extension: String, type: String?) = fileCandidates(tools, extension, type).map { it.descriptor.id }

    @Test
    fun aKnownExtensionDecidesWhateverTheType() {
        assertEquals(listOf("json"), candidates("json", "application/octet-stream"))
        assertEquals(listOf("gzip"), candidates("gz", null))
    }

    @Test
    fun anUnknownExtensionOffersEveryTextTool() {
        assertEquals(textTools, candidates("ini", "text/plain"))
        assertEquals(textTools, candidates("py", "text/x-python"))
        assertEquals(textTools, candidates("", "application/octet-stream"))
        assertEquals(textTools, candidates("env", null))
    }

    @Test
    fun aTypeThatIsNotTextOffersOnlyToolsForAnyFile() {
        assertEquals(listOf("hash"), candidates("bin", "application/gzip"))
    }

    @Test
    fun anSvgGoesToMarkupAndImageToolsButNotToTheScanner() {
        assertEquals(listOf("xml", "image"), candidates("svg", "image/svg+xml"))
        assertEquals(listOf("xml", "image"), candidates("", "image/svg+xml"))
    }
}
