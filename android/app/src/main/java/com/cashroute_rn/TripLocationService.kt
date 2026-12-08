package com.cashroute_rn

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import org.json.JSONObject

class TripLocationService : Service(), LocationListener {
    private data class Session(val reference: String, val url: String, val token: String)
    private val executor = Executors.newSingleThreadScheduledExecutor()
    private lateinit var locationManager: LocationManager
    private var uploadTask: ScheduledFuture<*>? = null
    @Volatile private var session: Session? = null
    @Volatile private var lastFix: Location? = null

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(LocationManager::class.java)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val start = intent ?: return stopInvalidStart()
        val reference = start.getStringExtra("reference") ?: return stopInvalidStart()
        val url = start.getStringExtra("url") ?: return stopInvalidStart()
        val token = start.getStringExtra("token") ?: return stopInvalidStart()
        val next = Session(reference, url, token)

        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            if (session == next) return START_NOT_STICKY

            uploadTask?.cancel(false)
            locationManager.removeUpdates(this)
            session = next
            lastFix = null
            upload = null
            val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .filter(locationManager::isProviderEnabled)
                .filter { it != LocationManager.GPS_PROVIDER ||
                    checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED }
            if (providers.isEmpty()) return stopInvalidStart()
            for (provider in providers) {
                locationManager.requestLocationUpdates(provider, 3000L, 0f, this, Looper.getMainLooper())
            }
            uploadTask = executor.scheduleWithFixedDelay({ sendLatest(next) }, 0, 10, TimeUnit.SECONDS)
        } catch (_: SecurityException) {
            return stopInvalidStart()
        } catch (_: IllegalArgumentException) {
            return stopInvalidStart()
        }
        return START_NOT_STICKY
    }

    override fun onLocationChanged(location: Location) {
        val previous = lastFix
        // Prefer a recent GPS fix over the coarser network provider.
        if (previous?.provider == LocationManager.GPS_PROVIDER && location.provider != LocationManager.GPS_PROVIDER
            && location.elapsedRealtimeNanos - previous.elapsedRealtimeNanos < TimeUnit.SECONDS.toNanos(15)) return
        lastFix = location
    }

    override fun onProviderEnabled(provider: String) = Unit
    override fun onProviderDisabled(provider: String) = Unit
    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    private fun sendLatest(active: Session) {
        if (session !== active) return
        val fix = lastFix?.takeIf {
            SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos <= TimeUnit.SECONDS.toNanos(30)
        }
        var connection: HttpURLConnection? = null
        try {
            val endpoint = if (fix == null) active.url.removeSuffix("/location") else active.url
            connection = URL(endpoint).openConnection() as HttpURLConnection
            connection.requestMethod = if (fix == null) "GET" else "POST"
            connection.connectTimeout = 6000
            connection.readTimeout = 6000
            connection.instanceFollowRedirects = false
            connection.doOutput = fix != null
            connection.setRequestProperty("Authorization", "Bearer ${active.token}")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Content-Type", "application/json")
            if (fix != null) {
                val data = JSONObject().put("latitude", fix.latitude).put("longitude", fix.longitude)
                    .put("accuracy", if (fix.hasAccuracy()) fix.accuracy.toDouble() else JSONObject.NULL)
                connection.outputStream.use { it.write(data.toString().toByteArray(Charsets.UTF_8)) }
            }
            when (connection.responseCode) {
                in 200..299 -> {
                    if (fix != null && session === active) upload = Pair(active.reference, System.currentTimeMillis())
                    if (fix == null) {
                        val detail = connection.inputStream.bufferedReader().use { it.readText() }
                        val status = JSONObject(detail).optJSONObject("data")?.optString("status")
                        if (status == "Completed" || status == "Cancelled") stopSession(active)
                    }
                }
                401, 403, 404, 409 -> stopSession(active)
            }
        } catch (_: IOException) {
            // Retry on the next interval.
        } catch (_: org.json.JSONException) {
            // A proxy may return a non-API response.
        } finally {
            connection?.disconnect()
        }
    }

    private fun stopSession(active: Session) {
        Handler(Looper.getMainLooper()).post {
            if (session === active) stopSelf()
        }
    }

    private fun notification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Live trip tracking", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("CashRoute is sharing trip location")
            .setContentText("Tap to return to your trip")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    private fun stopInvalidStart(): Int {
        stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        session = null
        upload = null
        executor.shutdownNow()
        locationManager.removeUpdates(this)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "cashroute_live_trip"
        private const val NOTIFICATION_ID = 412
        @Volatile private var upload: Pair<String, Long>? = null

        fun lastUpload(reference: String): Long = upload?.takeIf { it.first == reference }?.second ?: 0
    }
}
