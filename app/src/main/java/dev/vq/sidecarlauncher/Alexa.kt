package dev.vq.sidecarlauncher

// Alexa smart-home devices for the Home widget (experimental). Amazon has no public API for this: like
// Home Assistant's alexa_media_player we sign in on Amazon's own page (WebView), keep the session
// cookies and use the endpoints of the Alexa web app: GraphQL "endpoints" for the device list,
// /api/phoenix/state for states and on/off. Amazon can change them any time.

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Alexa {
    val ui = MutableStateFlow(HomeUi(false))
    /** Last check, in words, for the settings row ("Checking…", "Signed in · 3 devices", or what failed). */
    val status = MutableStateFlow<String?>(null)
    /** Amazon site of the account: "it", "com", "de", "co.uk", "fr", "es". */
    val DOMAINS = listOf("it", "com", "de", "co.uk", "fr", "es")
    private lateinit var sp: SharedPreferences
    private val lock = Mutex()
    private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36"
    private val jar = LinkedHashMap<String, String>()

    fun init(ctx: Context) {
        if (::sp.isInitialized) return
        sp = ctx.applicationContext.getSharedPreferences("alexa", Context.MODE_PRIVATE)
        parseInto(sp.getString("cookies", "").orEmpty())
        ui.value = HomeUi(signedIn = jar.isNotEmpty())
    }

    val domain get() = if (::sp.isInitialized) sp.getString("domain", "it")!! else "it"
    private val base get() = "https://alexa.amazon.$domain"

    /** Amazon's normal sign-in for that site (the Alexa app's own handle gives an error page in a browser). */
    fun loginUrl(d: String): String {
        val handle = when (d) { "com" -> "usflex"; "co.uk" -> "gbflex"; "de" -> "deflex"; "fr" -> "frflex"; "es" -> "esflex"; else -> "itflex" }
        val id = "http%3A%2F%2Fspecs.openid.net%2Fauth%2F2.0%2Fidentifier_select"
        return "https://www.amazon.$d/ap/signin?openid.pape.max_auth_age=0" +
            "&openid.return_to=https%3A%2F%2Fwww.amazon.$d%2F&openid.identity=$id&openid.assoc_handle=$handle" +
            "&openid.mode=checkid_setup&openid.claimed_id=$id&openid.ns=http%3A%2F%2Fspecs.openid.net%2Fauth%2F2.0"
    }

    private fun parseInto(header: String) = header.split(";").map { it.trim() }.filter { "=" in it }.forEach {
        val i = it.indexOf('='); jar[it.substring(0, i)] = it.substring(i + 1)
    }

    private fun cookieHeader() = jar.entries.joinToString("; ") { "${it.key}=${it.value}" }

    /** From the login page: the session cookies Amazon set (at-acb…, ubid-acb…, session-id…). */
    fun signIn(cookieHeader: String, d: String) {
        jar.clear(); parseInto(cookieHeader)
        sp.edit().putString("cookies", cookieHeader()).putString("domain", d).apply()
        ui.value = HomeUi(true)
    }

    fun signOut() {
        jar.clear(); sp.edit().clear().apply()
        ui.value = HomeUi(false)
    }

    private fun http(method: String, path: String, body: String? = null): Pair<Int, String> {
        val c = URL(base + path).openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.requestMethod = method
            c.setRequestProperty("Cookie", cookieHeader())
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept", "application/json; charset=utf-8")
            c.setRequestProperty("Referer", "$base/spa/index.html")
            c.setRequestProperty("Origin", base)
            jar["csrf"]?.let { c.setRequestProperty("csrf", it) }
            if (body != null) {
                c.doOutput = true; c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = c.responseCode
            // Keep whatever Amazon refreshes (csrf, session).
            c.headerFields["Set-Cookie"]?.forEach { sc -> sc.substringBefore(";").let { kv -> if ("=" in kv) jar[kv.substringBefore("=")] = kv.substringAfter("=") } }
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return code to text
        } finally { c.disconnect() }
    }

    private fun ensureCsrf() {
        if (jar["csrf"] != null) return
        http("GET", "/api/language")
        if (jar["csrf"] == null) http("GET", "/templates/oobe/d-device-pick.handlebars")
        sp.edit().putString("cookies", cookieHeader()).apply()
    }

    private fun checked(r: Pair<Int, String>, what: String): String {
        if (r.first == 401 || r.first == 302 || r.first == 403) error(tr("Sessione Amazon scaduta: ricollega Alexa", "Amazon session expired: reconnect Alexa"))
        if (r.first !in 200..299) error("Alexa $what: HTTP ${r.first}")
        return r.second
    }

    private val QUERY_BASIC = """query { endpoints { items { endpointId friendlyName legacyAppliance { applianceId applianceTypes friendlyName actions } } } }"""
    private val QUERY = """query { endpoints { items { endpointId friendlyName legacyAppliance { applianceId entityId applianceTypes friendlyName actions capabilities } } } }"""

    suspend fun refresh() = withContext(Dispatchers.IO) {
        if (jar.isEmpty()) { status.value = tr("Non collegata", "Not connected"); return@withContext }
        lock.withLock {
            status.value = tr("Verifica in corso…", "Checking…")
            try {
                ensureCsrf()
                fun query(q: String) = JSONObject(checked(http("POST", "/nexus/v1/graphql", JSONObject().put("query", q).toString()), "devices"))
                    .optJSONObject("data")?.optJSONObject("endpoints")?.optJSONArray("items")
                // If Amazon rejects the extra fields (entityId, capabilities), the basic query still lists the devices.
                val list = query(QUERY) ?: query(QUERY_BASIC) ?: JSONArray()
                val devices = (0 until list.length()).mapNotNull { i ->
                    val e = list.getJSONObject(i)
                    val a = e.optJSONObject("legacyAppliance") ?: return@mapNotNull null
                    val types = a.optJSONArray("applianceTypes")?.let { t -> (0 until t.length()).map { t.getString(it) } }.orEmpty()
                    val actions = a.optJSONArray("actions")?.let { t -> (0 until t.length()).map { t.getString(it) } }.orEmpty()
                    // Echo speakers and groups aren't switches: keep lights, plugs, switches, thermostats.
                    if (types.none { it in setOf("LIGHT", "SMARTPLUG", "SWITCH", "THERMOSTAT", "FAN", "SMARTLOCK") } && "turnOn" !in actions) return@mapNotNull null
                    HomeDevice(
                        id = a.getString("applianceId"), name = e.optString("friendlyName").ifBlank { a.optString("friendlyName") }, room = null,
                        type = when { "LIGHT" in types -> "LIGHT"; "SMARTPLUG" in types -> "OUTLET"; else -> types.firstOrNull() ?: "SWITCH" },
                        // agentId holds the entityId: control goes by entity (like alexa_media_player), state by appliance.
                        // "actions" is often empty nowadays: on/off whenever it has a PowerController or is a light/plug/switch.
                        agentId = a.optString("entityId"), partnerId = "",
                        canOnOff = "turnOn" in actions || "PowerController" in a.optJSONArray("capabilities")?.toString().orEmpty() ||
                            types.any { it in setOf("LIGHT", "SMARTPLUG", "SWITCH", "FAN") },
                        isThermostat = "THERMOSTAT" in types,
                    )
                }.sortedBy { it.name.lowercase() }
                val states = states(devices.map { it.id })
                ui.value = HomeUi(true, devices.map { it.copy(state = states[it.id]) })
                sp.edit().putString("cookies", cookieHeader()).apply()
                status.value = tr("Accesso ok · ${devices.size} dispositivi", "Signed in · ${devices.size} devices")
                android.util.Log.i("SidecarAlexa", "ok, ${devices.size} devices, ${list.length()} endpoints")
            } catch (e: Exception) {
                val msg = e.message ?: e.javaClass.simpleName
                ui.value = ui.value.copy(signedIn = true, error = msg)
                status.value = tr("Errore: $msg", "Error: $msg")
                android.util.Log.w("SidecarAlexa", "refresh failed: $msg")
            }
        }
    }

    /** Power, brightness, thermostat and reachability, from the capability states. */
    private fun states(ids: List<String>): Map<String, DevState> {
        if (ids.isEmpty()) return emptyMap()
        val req = JSONObject().put("stateRequests", JSONArray(ids.map { JSONObject().put("entityId", it).put("entityType", "APPLIANCE") }))
        val res = JSONObject(checked(http("POST", "/api/phoenix/state", req.toString()), "state"))
        val out = HashMap<String, DevState>()
        val arr = res.optJSONArray("deviceStates") ?: return out
        for (i in 0 until arr.length()) {
            val d = arr.getJSONObject(i)
            val id = d.optJSONObject("entity")?.optString("entityId") ?: continue
            var on: Boolean? = null; var bright: Int? = null; var online = true; var mode: String? = null; var set: Double? = null; var amb: Double? = null
            val caps = d.optJSONArray("capabilityStates") ?: JSONArray()
            for (k in 0 until caps.length()) {
                val c = runCatching { JSONObject(caps.getString(k)) }.getOrNull() ?: continue
                when ("${c.optString("namespace")}.${c.optString("name")}") {
                    "Alexa.PowerController.powerState" -> on = c.optString("value") == "ON"
                    "Alexa.BrightnessController.brightness" -> bright = c.optInt("value")
                    "Alexa.EndpointHealth.connectivity" -> online = c.optJSONObject("value")?.optString("value") != "UNREACHABLE"
                    "Alexa.ThermostatController.thermostatMode" -> mode = c.optString("value").lowercase()
                    "Alexa.ThermostatController.targetSetpoint" -> set = c.optJSONObject("value")?.optDouble("value")
                    "Alexa.TemperatureSensor.temperature" -> amb = c.optJSONObject("value")?.optDouble("value")
                }
            }
            out[id] = DevState(online, on, bright, mode, set, amb)
        }
        return out
    }

    suspend fun toggle(d: HomeDevice) = withContext(Dispatchers.IO) {
        val target = d.state?.on != true
        ui.value = ui.value.copy(devices = ui.value.devices.map {
            if (it.id == d.id) it.copy(state = (it.state ?: DevState(true, null, null, null, null, null)).copy(on = target)) else it
        })
        try {
            ensureCsrf()
            val action = if (target) "turnOn" else "turnOff"
            // By entity first (what the Alexa web app does today), then by appliance id; the reply lists errors per device.
            val tries = listOfNotNull(d.agentId.takeIf { it.isNotBlank() }?.let { it to "ENTITY" }, d.id to "APPLIANCE")
            var err: String? = null
            for ((id, kind) in tries) {
                val body = JSONObject().put("controlRequests", JSONArray().put(JSONObject().put("entityId", id).put("entityType", kind)
                    .put("parameters", JSONObject().put("action", action))))
                val res = runCatching { JSONObject(checked(http("PUT", "/api/phoenix/state", body.toString()), "control")) }
                val r = res.getOrElse { err = it.message; continue }
                val errors = r.optJSONArray("errors")
                val ok = (r.optJSONArray("controlResponses")?.length() ?: 0) > 0 && (errors == null || errors.length() == 0)
                android.util.Log.i("SidecarAlexa", "control $kind $action: ${r.toString().take(300)}")
                if (ok) { err = null; break }
                err = errors?.optJSONObject(0)?.let { e -> e.optString("message").ifBlank { e.optString("code") } } ?: tr("nessuna risposta", "no reply")
            }
            err?.let { ui.value = ui.value.copy(error = "Alexa: $it") }
        } catch (e: Exception) {
            ui.value = ui.value.copy(error = e.message)
        }
        kotlinx.coroutines.delay(1500)
        refresh()
    }
}

/** Amazon sign-in in a WebView; once Amazon's session cookies are there they're handed to [Alexa]. */
class AlexaLoginActivity : ComponentActivity() {
    private var done = false
    private lateinit var domain: String

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        domain = intent.getStringExtra("domain") ?: "it"
        val cookies = CookieManager.getInstance()
        cookies.removeAllCookies(null)
        cookies.setAcceptCookie(true)
        val web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.userAgentString = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36"
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) = check(url)
        }
        setContentView(web)
        web.loadUrl(Alexa.loginUrl(domain))
    }

    private fun check(url: String) {
        // Still on Amazon's sign-in, password, 2FA or captcha pages (the new flow lives under /ax/).
        if (done || "/ap/" in url || "/ax/" in url || "signin" in url) return
        val jar = CookieManager.getInstance().getCookie("https://www.amazon.$domain") ?: return
        // Only a real sign-in sets the "at-…" auth cookies; session-id/session-token exist for every visitor
        // (that's why it used to close right after the e-mail step).
        val names = jar.split(";").map { it.trim().substringBefore("=") }
        if (names.none { it.startsWith("at-") || it.startsWith("sess-at-") }) return
        done = true
        Alexa.signIn(jar, domain)
        Toast.makeText(this, tr("Alexa collegata", "Alexa connected"), Toast.LENGTH_LONG).show()
        CookieManager.getInstance().removeAllCookies(null)
        finish()
    }
}
