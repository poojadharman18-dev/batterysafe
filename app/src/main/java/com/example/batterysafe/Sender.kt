package com.example.batterysafe

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.telephony.SmsManager

object Sender {
    private fun p(c: Context) = c.getSharedPreferences("p", Context.MODE_PRIVATE)

    fun numbers(c: Context) = (1..5).map { p(c).getString("c$it", "") ?: "" }.filter { it.isNotBlank() }

    fun lastLoc(c: Context): Location? {
        if (c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return try { lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time } } catch (e: Exception) { null }
    }

    // trail: newest first, "lat,lng;lat,lng;lat,lng"
    fun saveTrail(c: Context, l: Location) {
        val s = "${l.latitude},${l.longitude}"
        val old = (p(c).getString("trail", "") ?: "").split(";").filter { it.isNotBlank() }
        if (old.firstOrNull() == s) return
        p(c).edit().putString("trail", (listOf(s) + old).take(3).joinToString(";")).apply()
    }

    fun text(c: Context): String {
        val trail = (p(c).getString("trail", "") ?: "").split(";").filter { it.isNotBlank() }
        val cur = lastLoc(c)?.let { "${it.latitude},${it.longitude}" } ?: trail.firstOrNull()
        val sb = StringBuilder(p(c).getString("msg", "I'm safe.") ?: "")
        sb.append("\nLocation: ").append(if (cur != null) "https://maps.google.com/?q=$cur" else "(kidaikala)")
        val prev = trail.filter { it != cur }.take(2)
        if (prev.isNotEmpty()) {
            sb.append("\nMunnadi irundha idam:")
            prev.forEachIndexed { i, t -> sb.append("\n${i + 1}) https://maps.google.com/?q=$t") }
        }
        return sb.toString()
    }

    fun sendSms(c: Context, nums: List<String>) {
        if (p(c).getBoolean("sent", false)) return
        p(c).edit().putBoolean("sent", true).apply()
        val t = text(c)
        @Suppress("DEPRECATION") val sms = SmsManager.getDefault()
        nums.forEach { n ->
            try { sms.sendMultipartTextMessage("+$n", null, sms.divideMessage(t), null, null) } catch (_: Exception) {}
        }
    }
}
