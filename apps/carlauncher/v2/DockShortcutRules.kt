package com.rasaser.launcher

/** Ordered, package-only preferences; never duplicates an app or modifies legacy shortcuts. */
object DockShortcutRules {
    private val packagePattern = Regex("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+")
    fun normalize(packages: List<String>): List<String> =
        packages.map { it.trim() }.filter { packagePattern.matches(it) }.distinct()
    fun decode(saved: String?): List<String> = normalize(saved.orEmpty().split('|'))
    fun encode(packages: List<String>): String = normalize(packages).joinToString("|")
    fun add(packages: List<String>, pkg: String): List<String> = normalize(packages + pkg)
    fun remove(packages: List<String>, pkg: String): List<String> = normalize(packages).filterNot { it == pkg }
}
