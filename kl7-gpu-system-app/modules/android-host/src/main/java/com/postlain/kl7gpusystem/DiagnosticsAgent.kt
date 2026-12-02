package com.postlain.kl7gpusystem

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.ArrayDeque
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Consent-gated diagnostics with a fixed allowlist of app-local actions. */
class DiagnosticsAgent(private val host: ConsoleHost) {
    private val ui = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)
    private val events = ArrayDeque<JSONObject>()
    private val poller = Runnable { poll() }
    @Volatile private var running = false
    @Volatile private var connectionState = "NOT CHECKED"
    @Volatile private var lastFailure = ""
    @Volatile private var gatewayStatus = ""
    @Volatile private var lastSuccessfulCheck = "NEVER"
    @Volatile private var pairingIssue = 0
    private var deviceId = ""
    private var deviceSecret = ""
    private var focusListener: ViewTreeObserver.OnGlobalFocusChangeListener? = null
    private var previousCrashHandler: Thread.UncaughtExceptionHandler? = null
    private var installedCrashHandler: Thread.UncaughtExceptionHandler? = null

    private fun prefs(): SharedPreferences = host.getSharedPreferences("postlain_diag", 0)
    fun enabled(): Boolean = prefs().getBoolean("enabled", false)
    fun deviceId(): String = deviceId.ifEmpty { "Not initialized" }
    fun status(): String {
        if (!enabled()) return "Off"
        return when (connectionState) {
            "NOT CHECKED", "DISABLED" -> "Connecting…"
            "APPROVED" -> "Connected"
            "PENDING" -> "Awaiting approval"
            else -> connectionState
        }
    }
    fun detailStatus(): String {
        if (!enabled()) return "Remote diagnostics off; local logs stay active. " + PostlainLogger.location()
        return buildString {
            append("Logs: ").append(PostlainLogger.location()).append('\n')
            if (pairingIssue > 0) append("GitHub pairing #").append(pairingIssue).append('\n')
            append("Last successful check: ").append(lastSuccessfulCheck)
            if (connectionState == "PENDING") append("\nThe project owner must approve pairing.")
            if (lastFailure.isNotEmpty()) append('\n').append(lastFailure)
            if (gatewayStatus.isNotEmpty()) append('\n').append(gatewayStatus)
        }
    }

    fun install() {
        pairingIssue = prefs().getInt("pairing_issue", 0)
        lastFailure = prefs().getString("last_failure", "") ?: ""
        lastSuccessfulCheck = prefs().getString("last_success", "NEVER") ?: "NEVER"
        deviceId = prefs().getString("device_id", "") ?: ""
        deviceSecret = prefs().getString("device_secret", "") ?: ""
        if (deviceId.isBlank() || !deviceSecret.matches(Regex("[a-f0-9]{64}"))) {
            deviceId = UUID.randomUUID().toString()
            val bytes = ByteArray(32)
            SecureRandom().nextBytes(bytes)
            deviceSecret = bytes.joinToString("") {
                String.format(Locale.ROOT, "%02x", it.toInt() and 255)
            }
            prefs().edit().putString("device_id", deviceId)
                .putString("device_secret", deviceSecret).apply()
        }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        previousCrashHandler = previous
        val handler = Thread.UncaughtExceptionHandler { thread, error ->
            if (enabled()) {
                try {
                    val stack = JSONArray()
                    error.stackTrace.take(12).forEach {
                        stack.put(it.className + "." + it.methodName + ":" + it.lineNumber)
                    }
                    val crash = JSONObject().put("kind", "crash")
                        .put("summary", error.javaClass.simpleName)
                        .put("detail", JSONObject().put("stack", stack))
                    prefs().edit().putString("pending_crash", crash.toString()).commit()
                } catch (_: Exception) { }
            }
            if (previous != null) previous.uncaughtException(thread, error)
            else android.os.Process.killProcess(android.os.Process.myPid())
        }
        installedCrashHandler = handler
        Thread.setDefaultUncaughtExceptionHandler(handler)
    }

    fun resume() {
        if (!enabled()) return
        running = true
        if (focusListener == null) {
            val listener = ViewTreeObserver.OnGlobalFocusChangeListener { _, focused ->
                event("focus", className(focused))
            }
            try {
                host.window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener(listener)
                focusListener = listener
            } catch (_: Exception) { }
        }
        ui.removeCallbacks(poller)
        ui.postDelayed(poller, 3500L)
    }
    fun pause() {
        running = false
        ui.removeCallbacks(poller)
    }
    fun shutdown() {
        pause()
        focusListener?.let {
            try {
                host.window.decorView.viewTreeObserver.removeOnGlobalFocusChangeListener(it)
            } catch (_: Exception) { }
        }
        focusListener = null
        if (installedCrashHandler != null &&
            Thread.getDefaultUncaughtExceptionHandler() === installedCrashHandler) {
            Thread.setDefaultUncaughtExceptionHandler(previousCrashHandler)
        }
        io.shutdownNow()
    }
    fun setEnabled(value: Boolean) {
        prefs().edit().putBoolean("enabled", value).apply()
        if (value) { resume(); checkNow() }
        else { pause(); connectionState = "DISABLED" }
    }

    private fun event(kind: String, value: String) {
        if (!enabled()) return
        synchronized(events) {
            if (events.size >= 60) events.removeFirst()
            events.addLast(JSONObject().put("t", SystemClock.uptimeMillis())
                .put("type", kind).put("value", value.take(100)))
        }
    }
    fun tab(name: String) { event("tab", name) }
    fun key(e: KeyEvent) {
        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0)
            event("key", e.keyCode.toString())
    }
    fun touch(e: MotionEvent) {
        if (e.actionMasked != MotionEvent.ACTION_UP) return
        val screen = host.resources.displayMetrics
        val x = (100 * e.x / screen.widthPixels.coerceAtLeast(1)).toInt().coerceIn(0, 100)
        val y = (100 * e.y / screen.heightPixels.coerceAtLeast(1)).toInt().coerceIn(0, 100)
        event("touch", "$x,$y")
    }
    private fun className(view: View?): String = view?.javaClass?.simpleName?.take(55) ?: "none"
    fun checkNow() {
        if (!enabled() || !running) return
        ui.removeCallbacks(poller)
        ui.post(poller)
    }
    private fun success() {
        lastFailure = ""
        gatewayStatus = "Gateway reachable"
        lastSuccessfulCheck = java.text.DateFormat.getDateTimeInstance().format(java.util.Date())
        prefs().edit().putInt("pairing_issue", pairingIssue)
            .putString("last_success", lastSuccessfulCheck).remove("last_failure").apply()
    }

    private fun poll() {
        if (!running || !enabled()) return
        if (!busy.compareAndSet(false, true)) {
            ui.postDelayed(poller, 30_000L)
            return
        }
        io.execute {
            try {
                if (!enabled() || !running) return@execute
                if (!prefs().getBoolean("enrolled", false)) {
                    val request = JSONObject().put("id", deviceId).put("secret", deviceSecret)
                        .put("build", host.features().updaterVersion() + " / " + host.features().updaterCode())
                        .put("platform", "android")
                    val reply = call("POST", "/v1/enroll", request, false)
                    pairingIssue = reply.optInt("issue", 0)
                    prefs().edit().putBoolean("enrolled", true).apply()
                    connectionState = reply.optString("status", "PENDING").uppercase(Locale.ROOT)
                    success()
                } else {
                    val answer = call("GET", "/v1/commands", null, true)
                    connectionState = answer.optString("status", "UNKNOWN").uppercase(Locale.ROOT)
                    pairingIssue = answer.optInt("issue", pairingIssue)
                    success()
                    if (connectionState != "APPROVED" || !enabled() || !running) return@execute
                    uploadQueuedLogs()
                    var completedIssue = 0
                    val waiting = prefs().getString("pending_result", "") ?: ""
                    if (waiting.isNotEmpty()) {
                        val result = JSONObject(waiting)
                        completedIssue = result.optInt("issue")
                        call("POST", "/v1/result", result, true)
                        prefs().edit().remove("pending_result").apply()
                    }
                    val crash = prefs().getString("pending_crash", "") ?: ""
                    if (crash.isNotEmpty()) {
                        call("POST", "/v1/report", JSONObject(crash), true)
                        prefs().edit().remove("pending_crash").apply()
                    }
                    val commands = answer.optJSONArray("commands")
                    if (commands != null && commands.length() > 0) {
                        val command = commands.getJSONObject(0)
                        val issue = command.optInt("issue")
                        if (issue > 0 && issue != completedIssue &&
                            issue != prefs().getInt("executing_issue", 0)) {
                            prefs().edit().putInt("executing_issue", issue).apply()
                            ui.post {
                                if (enabled() && running) execute(command)
                                else prefs().edit().remove("executing_issue").apply()
                            }
                        }
                    }
                }
            } catch (ex: Exception) {
                val reason = ex.message ?: ex.javaClass.simpleName
                if (reason.startsWith("HTTP_401_"))
                    prefs().edit().putBoolean("enrolled", false).apply()
                connectionState = when {
                    reason.startsWith("HTTP_401_") -> "Pairing required"
                    reason.startsWith("HTTP_503_github_http_") -> "GitHub API rejected request"
                    reason.startsWith("HTTP_503_github_credentials_missing") -> "GitHub credentials missing"
                    reason.startsWith("HTTP_409_") -> "Device slot occupied"
                    reason.startsWith("HTTP_403_") -> "Approval required"
                    ex is java.net.UnknownHostException -> "DNS lookup failed"
                    ex is javax.net.ssl.SSLException -> "Secure connection failed"
                    ex is java.net.SocketTimeoutException -> "Connection timed out"
                    reason.startsWith("HTTP_") -> "Gateway rejected request"
                    else -> "Connection failed"
                }
                lastFailure = if (reason.matches(Regex("HTTP_[0-9]{3}_[a-zA-Z0-9_-]{1,64}")))
                    reason.replace('_', ' ') else ex.javaClass.simpleName
                prefs().edit().putString("last_failure", lastFailure).apply()
                gatewayStatus = ""
                try {
                    val health = call("GET", "/health", null, false)
                    gatewayStatus = if (health.optBoolean("githubConfigured") &&
                        health.optBoolean("storageConfigured"))
                        "Gateway reachable · pairing/API failed"
                    else "Gateway configuration incomplete"
                } catch (_: Exception) { gatewayStatus = "Gateway health check failed" }
                if (!reason.startsWith("HTTP_403_pending_approval"))
                    PostlainLogger.warn("diagnostics", "GATEWAY_CHECK_FAILED", lastFailure)
            } finally {
                busy.set(false)
                if (running) {
                    ui.removeCallbacks(poller)
                    ui.postDelayed(poller, 30_000L)
                }
            }
        }
    }
    private fun uploadQueuedLogs() {
        val batch = PostlainLogger.pendingBatch(16)
        if (batch.length() == 0) return
        try {
            val detail = JSONObject().put("source", "POSTLAIN local persistent journal")
                .put("app_version", host.features().updaterVersion())
                .put("app_build", host.features().updaterCode()).put("events", batch)
            val report = JSONObject().put("kind", "warning")
                .put("summary", "Automatic POSTLAIN runtime/launcher error batch: " +
                    batch.length() + " event(s)").put("detail", detail)
            val response = call("POST", "/v1/report", report, true)
            if (response.optString("status") == "stored") PostlainLogger.acknowledge(batch)
        } catch (_: Exception) { }
    }
    private fun call(method: String, path: String, payload: JSONObject?, authorized: Boolean): JSONObject {
        require(path in setOf("/health", "/v1/enroll", "/v1/commands", "/v1/result", "/v1/report"))
        val connection = URL(ENDPOINT + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", "POSTLAIN-Android/Diagnostics-v1")
            connection.setRequestProperty("Accept", "application/json")
            if (authorized) {
                connection.setRequestProperty("X-Postlain-Device", deviceId)
                connection.setRequestProperty("Authorization", "Bearer " + deviceSecret)
            }
            if (payload != null) {
                val data = payload.toString().toByteArray(StandardCharsets.UTF_8)
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setFixedLengthStreamingMode(data.size)
                connection.outputStream.use { it.write(data) }
            }
            val responseCode = connection.responseCode
            val input = if (responseCode >= 400) connection.errorStream else connection.inputStream
            val buffer = ByteArrayOutputStream()
            input?.use { stream ->
                val block = ByteArray(4096)
                while (true) {
                    val n = stream.read(block)
                    if (n < 0) break
                    if (buffer.size() + n > 65536) error("response_too_big")
                    buffer.write(block, 0, n)
                }
            }
            val text = buffer.toString(StandardCharsets.UTF_8.name())
            if (responseCode !in 200..299) {
                val code = try {
                    JSONObject(text).optString("error", "unavailable")
                        .takeIf { it.matches(Regex("[a-zA-Z0-9_-]{1,64}")) } ?: "unavailable"
                } catch (_: Exception) { "unavailable" }
                throw IllegalStateException("HTTP_" + responseCode + "_" + code)
            }
            return JSONObject(text)
        } finally { connection.disconnect() }
    }
    private fun timeline(): JSONArray {
        val result = JSONArray()
        synchronized(events) { events.forEach { result.put(it) } }
        return result
    }
    private fun performance(): JSONObject {
        val count = host.frameCount.coerceIn(0, host.frames.size)
        val frames = host.frames.copyOf(count).sorted()
        val p95 = if (count == 0) -1.0 else {
            val index = (kotlin.math.ceil(count * .95).toInt() - 1).coerceIn(0, count - 1)
            kotlin.math.round(frames[index] / 100_000.0) / 10.0
        }
        val runtime = Runtime.getRuntime()
        return JSONObject().put("frames", count).put("p95_ms", p95)
            .put("late_frames", host.lateFrames)
            .put("java_heap_mb", (runtime.totalMemory() - runtime.freeMemory()) / 1_048_576L)
            .put("uptime_ms", SystemClock.uptimeMillis())
    }
    private fun snapshot(): JSONObject {
        val result = JSONObject().put("tab", host.tab)
            .put("ota", host.features().updaterState())
            .put("firmware_generation", host.firmware.generation())
            .put("firmware_status", host.firmware.state())
            .put("focus", className(host.currentFocus))
        val elements = JSONArray()
        val count = IntArray(3)
        host.stage?.let { root ->
            val origin = IntArray(2)
            root.getLocationOnScreen(origin)
            visit(root, elements, count, 0, root.width, root.height, origin)
        }
        return result.put("nodes", count[0]).put("offscreen", count[1])
            .put("zero_size", count[2]).put("elements", elements)
            .put("performance", performance()).put("events", timeline())
    }
    private fun visit(view: View, out: JSONArray, counts: IntArray, depth: Int,
                      width: Int, height: Int, origin: IntArray) {
        if (depth > 10 || counts[0] >= 350 || view.visibility != View.VISIBLE) return
        counts[0]++
        val point = IntArray(2)
        view.getLocationOnScreen(point)
        val x = point[0] - origin[0]
        val y = point[1] - origin[1]
        val w = view.width
        val h = view.height
        if (w <= 0 || h <= 0) counts[2]++
        if (x + w < 0 || y + h < 0 || x > width || y > height) counts[1]++
        if (out.length() < 110) {
            val entry = JSONObject().put("class", className(view))
                .put("x", x).put("y", y).put("w", w).put("h", h)
                .put("focused", view.isFocused)
            if (view.id != View.NO_ID) try {
                entry.put("id", host.resources.getResourceEntryName(view.id))
            } catch (_: Exception) { }
            out.put(entry)
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount)
                visit(view.getChildAt(i), out, counts, depth + 1, width, height, origin)
        }
    }
    private fun execute(command: JSONObject) {
        val issue = command.optInt("issue")
        val action = command.optString("action", "")
        val args = command.optJSONObject("args") ?: JSONObject()
        try {
            event("remote", action)
            var summary = "Executed " + action
            when (action) {
                "PING", "SNAPSHOT", "PERFORMANCE" -> Unit
                "FOCUS" -> {
                    val focused = host.currentFocus ?: error("no_focus")
                    summary = "Focused view: " + className(focused)
                }
                "NAVIGATE" -> {
                    val tab = args.optString("tab", "")
                    require(validTab(tab)) { "tab_not_allowed" }
                    check(host.stage != null) { "stage_not_ready" }
                    host.showTab(tab)
                    summary = "Navigated to " + tab
                }
                "KEY" -> {
                    val key = args.optString("key", "")
                    val code = keyCode(key)
                    require(code >= 0) { "key_not_allowed" }
                    host.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
                    host.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
                    summary = "Dispatched " + key
                }
                "SCENARIO" -> {
                    val name = args.optString("name", "")
                    val tab = scenarioTab(name) ?: error("scenario_not_allowed")
                    check(host.stage != null) { "stage_not_ready" }
                    host.showTab(tab)
                    summary = "Scenario " + name + " opened " + tab
                }
                else -> error("action_not_allowed")
            }
            val message = summary
            ui.postDelayed({ finish(issue, action, "passed", message) },
                if (action == "NAVIGATE" || action == "SCENARIO") 450L else 40L)
        } catch (ex: Exception) {
            finish(issue, action, "failed", ex.javaClass.simpleName + ": " + (ex.message ?: ""))
        }
    }
    private fun finish(issue: Int, action: String, status: String, summary: String) {
        try {
            val response = JSONObject().put("issue", issue).put("action", action)
                .put("status", status).put("summary", summary).put("detail", snapshot())
            prefs().edit().putString("pending_result", response.toString())
                .putInt("executing_issue", 0).apply()
            if (running) { ui.removeCallbacks(poller); ui.post(poller) }
        } catch (_: Exception) { prefs().edit().putInt("executing_issue", 0).apply() }
    }
    enum class ReportResult { SENT, PAIRING_REQUIRED, THROTTLED, FAILED }
    fun manualReport(completed: java.util.function.Consumer<ReportResult>) {
        if (!enabled() || !prefs().getBoolean("enrolled", false)) {
            completed.accept(ReportResult.PAIRING_REQUIRED)
            return
        }
        val report = try {
            val details = snapshot().put("recent_errors", PostlainLogger.pendingBatch(12))
            JSONObject().put("kind", "manual")
                .put("summary", "Manual POSTLAIN diagnostics snapshot and journal")
                .put("detail", details)
        } catch (_: Exception) {
            completed.accept(ReportResult.FAILED)
            return
        }
        io.execute {
            val outcome = try {
                if (!enabled()) ReportResult.PAIRING_REQUIRED
                else when (call("POST", "/v1/report", report, true).optString("status")) {
                    "stored" -> ReportResult.SENT
                    "throttled" -> ReportResult.THROTTLED
                    else -> ReportResult.FAILED
                }
            } catch (ex: Exception) {
                if (ex.message == "HTTP_403_pending_approval") ReportResult.PAIRING_REQUIRED
                else ReportResult.FAILED
            }
            ui.post { completed.accept(outcome) }
        }
    }
    private companion object {
        const val ENDPOINT = "https://postlain-diagnostics.postlain-music.workers.dev"
        fun validTab(tab: String): Boolean = tab in setOf("HOME", "LIBRARY", "SYSTEM")
        fun scenarioTab(name: String): String? = when (name) {
            "HOME_NAV" -> "HOME"
            "LIBRARY_GRID" -> "LIBRARY"
            "SYSTEM_OVERVIEW" -> "SYSTEM"
            else -> null
        }
        fun keyCode(key: String): Int = when (key) {
            "UP" -> KeyEvent.KEYCODE_DPAD_UP
            "DOWN" -> KeyEvent.KEYCODE_DPAD_DOWN
            "LEFT" -> KeyEvent.KEYCODE_DPAD_LEFT
            "RIGHT" -> KeyEvent.KEYCODE_DPAD_RIGHT
            "SELECT" -> KeyEvent.KEYCODE_DPAD_CENTER
            else -> -1
        }
    }
}
