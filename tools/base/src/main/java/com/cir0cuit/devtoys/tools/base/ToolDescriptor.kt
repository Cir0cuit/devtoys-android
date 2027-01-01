package com.cir0cuit.devtoys.tools.base

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector

data class ToolDescriptor(
    val id: String,                  // stable, e.g. "json-formatter"; used for favorites and recents
    @StringRes val title: Int,
    @StringRes val description: Int,  // one line, plain language
    val icon: ImageVector,
    val category: ToolCategory,
    @StringRes val keywords: Int,    // more words the search finds the tool by, separated by commas
    val accepts: Set<ShareKind> = emptySet(),  // content this tool can receive from the share sheet
    val fileTypes: Set<String> = emptySet()    // file extensions it opens; "*" = any file (used only as a fallback)
)
