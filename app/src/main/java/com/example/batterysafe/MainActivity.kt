package com.example.batterysafe

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("p", MODE_PRIVATE)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 80, 48, 48) }
        root.addView(TextView(this).apply { text = "Battery Safe"; textSize = 26f })
        root.addView(TextView(this).apply {
            text = "Emergency contacts (country code-oda, + illama. Eg: 919876543210)"
            setPadding(0, 24, 0, 24)
        })
        val inputs = (1..5).map { i ->
            EditText(this).apply {
                hint = "Contact $i number"
                inputType = InputType.TYPE_CLASS_PHONE
                setText(prefs.getString("c$i", ""))
            }.also { root.addView(it) }
        }
        val msg = EditText(this).apply {
            hint = "Message"
            setText(prefs.getString("msg", "I'm safe. Phone charge theerndhu off aaga pogudhu. Idhu en last location."))
        }
        root.addView(TextView(this).apply { text = "Message"; setPadding(0, 24, 0, 0) })
        root.addView(msg)
        val btn = Button(this).apply { text = "Save & Start" }
        root.addView(btn)
        root.addView(TextView(this).apply {
            text = "10% la: Yes/No notification varum.\n2% la: Yes sonna, yaruku anuppanum nu kekum. SMS + WhatsApp la pogum."
            gravity = Gravity.START; setPadding(0, 32, 0, 0)
        })
        setContentView(ScrollView(this).apply { addView(root) })

        btn.setOnClickListener {
            val e = prefs.edit()
            inputs.forEachIndexed { idx, et -> e.putString("c${idx + 1}", et.text.toString().filter { it.isDigit() }) }
            e.putString("msg", msg.text.toString()).putBoolean("asked", false).putInt("ans", 0).putBoolean("fired", false).putBoolean("sent", false).putBoolean("cancelAuto", false).apply()
            val perms = mutableListOf(Manifest.permission.SEND_SMS, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
            requestPermissions(perms.toTypedArray(), 1)
        }
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(code, p, r)
        startForegroundService(Intent(this, BatteryService::class.java))
        Toast.makeText(this, "Started! Battery monitor ON", Toast.LENGTH_LONG).show()
    }
}
