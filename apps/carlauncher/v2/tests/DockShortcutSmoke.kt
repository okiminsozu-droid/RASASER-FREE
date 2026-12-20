package com.rasaser.launcher
fun main() {
    check(DockShortcutRules.decode(null).isEmpty())
    val a="com.example.first"; val b="com.example.second"; val c="com.example.third"
    check(DockShortcutRules.decode("$a|$b|$a||invalid| $c ") == listOf(a,b,c))
    check(DockShortcutRules.add(listOf(a,b),a) == listOf(a,b))
    check(DockShortcutRules.add(listOf(a,b),c) == listOf(a,b,c))
    check(DockShortcutRules.decode(DockShortcutRules.encode(listOf(c,b,a))) == listOf(c,b,a))
    check(DockShortcutRules.remove(listOf(a,b,c),b) == listOf(a,c))
    val many=(1..100).map { "com.example.app$it" }
    check(DockShortcutRules.decode(DockShortcutRules.encode(many))==many)
    println("V532 dock order, deduplication, persistence and removal checks passed")
}
