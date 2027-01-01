package com.cir0cuit.devtoys.tools.base

import androidx.annotation.StringRes

enum class ToolCategory(@StringRes val label: Int) {
    CONVERTERS(R.string.category_converters),
    ENCODERS_DECODERS(R.string.category_encoders_decoders),
    FORMATTERS(R.string.category_formatters),
    GENERATORS(R.string.category_generators),
    CRYPTOGRAPHY(R.string.category_cryptography),
    TEXT(R.string.category_text),
    NETWORK_SYSTEM(R.string.category_network_system),
    GRAPHICS(R.string.category_graphics)
}
