package com.jarvis.assistant

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.telephony.SmsManager
import org.json.JSONObject

// Pede ajuda: manda SMS com a localização e liga para o contato de emergência.
object Emergency {
    private fun lastLocation(ctx: Context): Location? {
        return try {
            val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            var best: Location? = null
            for (p in lm.getProviders(true)) {
                val l = try { lm.getLastKnownLocation(p) } catch (e: SecurityException) { null }
                val b = best
                if (l != null && (b == null || l.time > b.time)) best = l
            }
            best
        } catch (e: Exception) {
            null
        }
    }

    // devolve a frase que a Etit deve falar
    fun trigger(ctx: Context): String {
        val prefs = Prefs(ctx)
        val target = prefs.sosContact
        if (target.isBlank()) return "Não há contato de emergência configurado."
        val a = Actions(ctx)
        val num = a.phoneFor(target) ?: return "Não achei o contato de emergência."
        var sent = false
        try {
            val loc = lastLocation(ctx)
            var msg = "EMERGÊNCIA: preciso de ajuda. Por favor, ligue para mim."
            if (loc != null) msg += " Minha localização: https://maps.google.com/?q=" + loc.latitude + "," + loc.longitude
            val sm = SmsManager.getDefault()
            sm.sendMultipartTextMessage(num, null, sm.divideMessage(msg), null, null)
            sent = true
        } catch (e: Exception) {
        }
        a.run(JSONObject().put("type", "call").put("target", target))
        return if (sent) "Pedi ajuda. Mandei uma mensagem com a localização e estou ligando." else "Estou ligando para o contato de emergência."
    }
}
