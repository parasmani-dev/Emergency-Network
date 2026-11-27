package org.emergencynetwork.app.radar

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.webkit.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream

/** Only local scripts run. The optional online layer requests tiles for the visible area. */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class StreetMapView(context: Context, private val ready: (Boolean) -> Unit) : WebView(context) {
    private val origin = "appassets.androidplatform.net"
    private var loaded = false
    private var failed = false
    private val assetUrl = "https://$origin/street-map/map.html"
    private var pins = emptyList<MapMarker>()
    init {
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.userAgentString += " EmergencyNetwork/0.27 (+https://github.com/parasmani-dev/Emergency-Network)"
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val uri = request.url
                if (uri.scheme == "https" && uri.host == "tile.openstreetmap.org" && !request.isForMainFrame) return null
                val file = uri.path?.removePrefix("/street-map/")
                if (uri.scheme == "https" && uri.host == origin && file in setOf("map.html","map.js","leaflet.js","leaflet.css")) {
                    val mime = when (file) { "map.html" -> "text/html"; "leaflet.css" -> "text/css"; else -> "application/javascript" }
                    return WebResourceResponse(mime, "utf-8", context.assets.open("street-map/$file"))
                }
                return WebResourceResponse("text/plain","utf-8",ByteArrayInputStream(byteArrayOf()))
            }
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (request.hasGesture() && request.url.toString() == "https://www.openstreetmap.org/copyright")
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                return true
            }
            override fun onPageFinished(view: WebView, url: String) {
                if (failed || url != assetUrl) return
                evaluateJavascript("typeof window.updateMap === 'function'", { value ->
                    if (failed) return@evaluateJavascript
                    if (value != "true") { reportFailure(); return@evaluateJavascript }
                    loaded = true
                    drawPins()
                    ready(true)
                })
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) reportFailure()
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                reportFailure()
                return true
            }
        }
        setOnTouchListener { _, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> parent?.requestDisallowInterceptTouchEvent(true)
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL ->
                    parent?.requestDisallowInterceptTouchEvent(false)
            }
            false
        }
        loadUrl(assetUrl)
    }
    private fun reportFailure() {
        if (failed) return
        failed = true
        ready(false)
    }

    fun dispose() {
        failed = true
        stopLoading()
        destroy()
    }

    fun update(points: List<MapMarker>) { if (points != pins) { pins = points; drawPins() } }
    private fun drawPins() {
        if (!loaded) return
        val data = JSONArray()
        pins.forEach { data.put(JSONObject().put("lat",it.pin.latitude).put("lon",it.pin.longitude)
            .put("accuracy",it.pin.accuracy).put("own",it.own).put("label",it.label).put("name",it.name).put("id",it.id)) }
        val hindi = resources.configuration.locales[0].language == "hi"
        evaluateJavascript("window.updateMap && window.updateMap($data,$hindi)", null)
    }
}
