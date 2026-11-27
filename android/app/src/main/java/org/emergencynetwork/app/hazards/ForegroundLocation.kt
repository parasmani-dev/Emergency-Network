package org.emergencynetwork.app.hazards

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.*
import android.os.*

/** User-initiated, foreground, one-fix request with timeout. Nothing is broadcast. */
class ForegroundLocation(private val context:Context) {
    private val handler=Handler(Looper.getMainLooper())
    private var listener:LocationListener?=null
    private var timeout:Runnable?=null
    private var manager:LocationManager?=null
    private var delivered=false
    private var generation=0
    fun request(result:(GeoEstimate?,String)->Unit) = request(false, result)

    @SuppressLint("MissingPermission")
    fun request(networkFallback: Boolean, result:(GeoEstimate?,String)->Unit) {
        cancel();delivered=false
        val token=generation
        val fine=context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
        val coarse=context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED
        if(!fine && !coarse){result(null,"Location permission not granted; manual coordinates remain available.");return}
        val lm=context.getSystemService(LocationManager::class.java);manager=lm
        val provider=when {
            fine && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)->LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)->LocationManager.NETWORK_PROVIDER
            else->{result(null,"No permitted location provider enabled for the granted accuracy. Manual input remains available; no fix is fabricated.");return}
        }
        fun finish(location:Location?,message:String) {
            if(delivered || token!=generation)return
            delivered=true;cancel()
            if(location==null){result(null,message);return}
            val ageNanos=SystemClock.elapsedRealtimeNanos()-location.elapsedRealtimeNanos
            if(ageNanos<0 || !location.hasAccuracy() || !location.accuracy.isFinite() || location.accuracy<1){result(null,"Fix has unknown age or accuracy; use manual uncertainty.");return}
            val ageMs=ageNanos/1_000_000
            val now=System.currentTimeMillis()
            @Suppress("DEPRECATION") val mock=if(Build.VERSION.SDK_INT>=31)location.isMock else location.isFromMockProvider
            val source=if(mock)FixSource.MOCK else if(location.provider==LocationManager.GPS_PROVIDER)FixSource.GPS else FixSource.NETWORK
            val estimate=GeoEstimate(location.latitude,location.longitude,location.accuracy.toDouble(),(now-ageMs).coerceAtLeast(0),source,location.elapsedRealtimeNanos/1_000_000)
            runCatching{estimate.validate()}.onSuccess{result(estimate,"$source fix, age ${ageMs/1000}s, claimed accuracy ±${location.accuracy.toInt()}m. Coordinates may drift or be spoofed. Not shared until you confirm.")}
                .onFailure{result(null,"Invalid fix; no position assumed.")}
        }
        val providers = mutableSetOf(provider)
        if (networkFallback && lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) providers.add(LocationManager.NETWORK_PROVIDER)
        val l=object:LocationListener {
            override fun onLocationChanged(location: Location) {
                if (networkFallback) {
                    val age = SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos
                    @Suppress("DEPRECATION")
                    val mock = if (Build.VERSION.SDK_INT >= 31) location.isMock else location.isFromMockProvider
                    if (mock || age !in 0L..30_000_000_000L || !location.hasAccuracy() || location.accuracy !in 0f..100_000f) return
                    if (location.accuracy < 1) {
                        finish(Location(location).apply { accuracy = 1f }, "Received")
                        return
                    }
                }
                finish(location, "Received")
            }
            @Deprecated("Legacy provider callback") override fun onStatusChanged(provider:String?,status:Int,extras:Bundle?){}
            override fun onProviderEnabled(provider:String){}
            override fun onProviderDisabled(provider:String){
                providers.remove(provider)
                if (providers.isEmpty()) finish(null,"Location provider disabled.")
            }
        }
        listener=l
        val timer=Runnable{finish(null,"No fresh fix within 20 seconds. Position remains unknown; do not assume the last known location is current.")};timeout=timer
        handler.postDelayed(timer,20_000)
        val registered = providers.filter { source ->
            runCatching { lm.requestLocationUpdates(source, 0L, 0f, l, Looper.getMainLooper()) }.isSuccess
        }
        providers.retainAll(registered.toSet())
        if (providers.isEmpty()) finish(null,"Location request failed. Permission/provider may have changed.")
    }
    fun cancel(){generation++;timeout?.let(handler::removeCallbacks);timeout=null;listener?.let {runCatching{manager?.removeUpdates(it)}};listener=null;manager=null}
}
