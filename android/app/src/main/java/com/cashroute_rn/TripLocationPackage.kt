package com.cashroute_rn

import android.content.Intent
import androidx.core.content.ContextCompat
import com.facebook.react.ReactPackage
import com.facebook.react.bridge.NativeModule
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.uimanager.ViewManager

class TripLocationPackage : ReactPackage {
    override fun createNativeModules(context: ReactApplicationContext): List<NativeModule> =
        listOf(TripLocationModule(context))

    override fun createViewManagers(context: ReactApplicationContext): List<ViewManager<*, *>> =
        emptyList()
}

private class TripLocationModule(private val context: ReactApplicationContext) :
    ReactContextBaseJavaModule(context) {
    override fun getName(): String = "CashRouteTripLocation"

    @ReactMethod
    fun start(reference: String, url: String, token: String, promise: Promise) {
        try {
            val intent = Intent(context, TripLocationService::class.java)
                .putExtra("reference", reference)
                .putExtra("url", url)
                .putExtra("token", token)
            ContextCompat.startForegroundService(context, intent)
            promise.resolve(null)
        } catch (error: RuntimeException) {
            promise.reject("TRACKING_START", error)
        }
    }

    @ReactMethod
    fun stop() {
        context.stopService(Intent(context, TripLocationService::class.java))
    }

    @ReactMethod
    fun lastUpload(reference: String, promise: Promise) {
        promise.resolve(TripLocationService.lastUpload(reference).toDouble())
    }
}
