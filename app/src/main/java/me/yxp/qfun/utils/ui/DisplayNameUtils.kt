package me.yxp.qfun.utils.ui

fun sanitizeDisplayName(name: String): String =
    name.replace(Regex("[\\r\\n]+"), " ").trim()
