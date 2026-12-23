package com.jarvis.assistant

import android.graphics.Color

class JTheme(val name: String, val bg1: Int, val bg2: Int, val c1: Int, val c2: Int, val rainbow: Boolean = false)

object Themes {
    private fun t(n: String, b1: String, b2: String, c1: String, c2: String, rb: Boolean = false): JTheme =
        JTheme(n, Color.parseColor(b1), Color.parseColor(b2), Color.parseColor(c1), Color.parseColor(c2), rb)

    // Ordem importa: os índices 0..5 já estavam salvos nas versões anteriores.
    val list: List<JTheme> = listOf(
        t("Stark Azul", "#020B1A", "#0A2540", "#00E5FF", "#2979FF"),
        t("Neon Rosa", "#12001F", "#2B0A3D", "#FF2BD6", "#7C4DFF"),
        t("Matrix Verde", "#000A03", "#04210F", "#00FF66", "#00B84A"),
        t("Mark Ouro", "#140B00", "#2E1A00", "#FFC400", "#FF6D00"),
        t("Iron Vermelho", "#14030A", "#2E0A14", "#FF1744", "#FF9100"),
        t("Gelo Branco", "#06121C", "#12303F", "#E0F7FA", "#4DD0E1"),
        t("Arco-íris (muitas cores)", "#05070F", "#0E1030", "#FF4081", "#40C4FF", true),
        t("Cores do estilo (automático)", "#020B1A", "#0A2540", "#00E5FF", "#2979FF")
    )
    const val AUTO_INDEX = 7

    val styles: List<String> = listOf(
        "Orbe", "Reator Arc", "Ondas", "Pulso", "Partículas", "Galáxia", "Holograma", "Hexágonos", "Radar"
    )

    // Paleta própria de cada estilo (usada no tema "Cores do estilo").
    val stylePalettes: List<JTheme> = listOf(
        t("Orbe", "#020B1A", "#0A2540", "#00E5FF", "#2979FF"),
        t("Reator Arc", "#000A03", "#04210F", "#00FF66", "#00E5FF"),
        t("Ondas", "#12001F", "#2B0A3D", "#FF2BD6", "#7C4DFF"),
        t("Pulso", "#140B00", "#2E1A00", "#FFC400", "#FF6D00"),
        t("Partículas", "#0B0318", "#1E0B3A", "#B388FF", "#EA80FC"),
        t("Galáxia", "#05030F", "#140A35", "#7C4DFF", "#00B0FF"),
        t("Holograma", "#00100F", "#002B2A", "#00FFD5", "#00B8D4"),
        t("Hexágonos", "#14030A", "#2E0A14", "#FF5252", "#FFAB40"),
        t("Radar", "#021005", "#06260F", "#76FF03", "#00E676")
    )

    fun resolve(theme: Int, style: Int): JTheme {
        val ti = theme.coerceIn(0, list.size - 1)
        if (ti == AUTO_INDEX) return stylePalettes[style.coerceIn(0, stylePalettes.size - 1)]
        return list[ti]
    }
}
