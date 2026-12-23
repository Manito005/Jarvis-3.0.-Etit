package com.jarvis.assistant

import java.text.Normalizer

object AppState {
    // quantas telas do app estão visíveis (0 = app em segundo plano)
    var started: Int = 0
}

object Wake {
    fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    // Se o texto tiver a palavra de chamada, devolve o que veio depois dela (pode ser vazio).
    fun find(text: String, extra: String): String? {
        val n = " " + norm(text) + " "
        val vs = ArrayList<String>(listOf("etit", "etiti", "etite", "e tit", "e titi", "eti t", "etichi", "etch it"))
        for (x in extra.split(",")) {
            val nx = norm(x)
            if (nx.isNotEmpty()) vs.add(nx)
        }
        var best = -1
        var bestLen = 0
        for (v in vs) {
            val i = n.indexOf(" $v ")
            if (i >= 0 && (best < 0 || i < best)) {
                best = i
                bestLen = v.length
            }
        }
        if (best < 0) return null
        return n.substring(best + bestLen + 2).trim()
    }
}
