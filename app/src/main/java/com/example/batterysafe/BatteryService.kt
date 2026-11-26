package com.example.batterysafe

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

const val CH_SVC = "svc"
const val CH_ALERT = "alert"

class BatteryService : Service() {

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / scale
            val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
            val p = getSharedPreferences("p", MODE_PRIVATE)
            if (charging || level > 15) {
                p.edit().putBoolean("asked", false).putInt("ans", 0).putBoolean("fired", false)
                    .putBoolean("sent", false).putBoolean("cancelAuto", false).putString("trail", "").apply()
                stopTrail()
                return
            }
            if (level <= 10) startTrail()
            if (level <= 10 && !p.getBoolean("asked", false)) {
                p.edit().putBoolean("asked", true).apply()
                askYesNo()
            }
            if (level <= 2 && p.getInt("ans", 0) == 1 && !p.getBoolean("fired", false)) {
                p.edit().putBoolean("fired", true).apply()
                openAlert()
            }
        }
    }

    private var tracking = false
    private val locListener = LocationListener { l: Location -> Sender.saveTrail(this, l) }

    private fun startTrail() {
        if (tracking) return
        if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        try {
            Sender.lastLoc(this)?.let { Sender.saveTrail(this, it) }
            lm.getProviders(true).forEach { lm.requestLocationUpdates(it, 60000L, 100f, locListener, Looper.getMainLooper()) }
            tracking = true
        } catch (_: Exception) {}
    }

    private fun stopTrail() {
        if (!tracking) return
        try { (getSystemService(LOCATION_SERVICE) as LocationManager).removeUpdates(locListener) } catch (_: Exception) {}
        tracking = false
    }

    private fun nm() = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
    private val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    private fun answerIntent(ans: Int) = PendingIntent.getBroadcast(
        this, ans, Intent(this, AnswerReceiver::class.java).putExtra("ans", ans), flags)

    private fun askYesNo() {
        val n = Notification.Builder(this, CH_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Battery 10% - Emergency alert ready ah?")
            .setContentText("Yes sonna, 2% la contacts ku location + I'm safe msg anuppalam.")
            .addAction(Notification.Action.Builder(null, "YES", answerIntent(1)).build())
            .addAction(Notification.Action.Builder(null, "NO", answerIntent(2)).build())
            .setAutoCancel(true).build()
        nm().notify(2, n)
    }

    private fun openAlert() {
        val pi = PendingIntent.getActivity(this, 9,
            Intent(this, AlertActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags)
        val n = Notification.Builder(this, CH_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Battery 2%! Yaruku anuppanum?")
            .setContentText("Tap pannunga")
            .setCategory(Notification.CATEGORY_ALARM)
            .setFullScreenIntent(pi, true).setContentIntent(pi).setAutoCancel(true).build()
        nm().notify(3, n)
        // Auto-send fallback: 35 sec la yaarum edhuvum thattala na thaanaave anuppum
        Handler(Looper.getMainLooper()).postDelayed({
            val p = getSharedPreferences("p", MODE_PRIVATE)
            if (!p.getBoolean("sent", false) && !p.getBoolean("cancelAuto", false)) Sender.sendSms(this, Sender.numbers(this))
        }, 35000L)
    }

    override fun onCreate() {
        super.onCreate()
        nm().createNotificationChannel(NotificationChannel(CH_SVC, "Monitor", NotificationManager.IMPORTANCE_MIN))
        nm().createNotificationChannel(NotificationChannel(CH_ALERT, "Alerts", NotificationManager.IMPORTANCE_HIGH))
        val n = Notification.Builder(this, CH_SVC).setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle("Battery Safe running").build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        else startForeground(1, n)
        registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    override fun onStartCommand(i: Intent?, f: Int, s: Int) = START_STICKY
    override fun onBind(i: Intent?): IBinder? = null
    override fun onDestroy() { stopTrail(); unregisterReceiver(receiver); super.onDestroy() }
}

class AnswerReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        c.getSharedPreferences("p", Context.MODE_PRIVATE).edit().putInt("ans", i.getIntExtra("ans", 2)).apply()
        (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(2)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        try { c.startForegroundService(Intent(c, BatteryService::class.java)) } catch (_: Exception) {}
    }
}
