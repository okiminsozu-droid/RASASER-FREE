package com.rasaser.launcher
fun main() {
    check(PremiumUiRules.landscapeTileDp(278f)==120f)
    check(PremiumUiRules.landscapeTileDp(238f)==100f)
    check(PremiumUiRules.landscapeTileDp(170f)==80f)
    check(PremiumUiRules.landscapeTileDp(Float.NaN)==96f)
    listOf("tr","en","de","es","ar","ja").forEach { lang ->
        check(PremiumUiRules.label(lang,"vehicle").isNotBlank())
        check(PremiumUiRules.label(lang,"radarNote").isNotBlank())
    }
    println("Premium two-row landscape sizing and text rules OK")
}
