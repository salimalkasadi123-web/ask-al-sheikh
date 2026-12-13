package com.askalsheikh

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.UUID

class WebServerService : Service() {

    companion object {
        const val PORT = 8080
        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var currentUrl: String = "http://192.168.43.1:$PORT"
            private set

        const val ACTION_STATE_CHANGED = "com.askalsheikh.STATE_CHANGED"
    }

    private var server: LocalWebServer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var questionStore: QuestionStore
    private lateinit var settingsStore: SettingsStore
    private lateinit var notificationHelper: NotificationHelper

    private val csrfToken: String = UUID.randomUUID().toString().replace("-", "")

    override fun onCreate() {
        super.onCreate()
        questionStore = QuestionStore(this)
        settingsStore = SettingsStore(this)
        notificationHelper = NotificationHelper(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!isRunning) {
            startServer()
        }
        return START_STICKY
    }

    private fun startServer() {
        val ip = HotspotHelper.getLocalIpAddress()
        currentUrl = "http://$ip:$PORT"

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AskAlSheikh::ServerWakeLock").apply {
            acquire()
        }

        val count = questionStore.count()
        startForeground(
            NotificationHelper.SERVICE_NOTIFICATION_ID,
            notificationHelper.buildServiceNotification(count, currentUrl)
        )

        server = LocalWebServer(PORT).apply {
            start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
        }
        isRunning = true
        sendBroadcast(Intent(ACTION_STATE_CHANGED))
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        try {
            server?.stop()
        } catch (_: Exception) {}
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {}
        sendBroadcast(Intent(ACTION_STATE_CHANGED))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun escapeHtml(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&#39;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private inner class LocalWebServer(port: Int) : NanoHTTPD(port) {

        override fun serve(session: IHTTPSession): Response {
            val uri = session.uri ?: "/"
            val method = session.method

            if (uri == "/generate_204" || uri == "/gen_204" ||
                uri == "/hotspot-detect.html" || uri == "/library/test/success.html" ||
                uri == "/ncsi.txt" || uri == "/connecttest.txt"
            ) {
                val res = newFixedLengthResponse(Response.Status.REDIRECT, MIME_PLAINTEXT, "")
                res.addHeader("Location", "$currentUrl/")
                return res
            }

            return when {
                uri == "/qr.png" && method == Method.GET -> {
                    val bytes = QrGenerator.generatePngBytes(currentUrl, 600)
                    newFixedLengthResponse(
                        Response.Status.OK,
                        "image/png",
                        ByteArrayInputStream(bytes),
                        bytes.size.toLong()
                    )
                }
                uri == "/api/info" && method == Method.GET -> handleGetInfo()
                uri == "/api/questions" && method == Method.GET -> handleGetQuestions()
                uri == "/api/ask" && method == Method.POST -> handlePostQuestion(session)
                uri == "/api/settings" && method == Method.POST -> handlePostSettings(session)
                uri == "/api/clear" && method == Method.POST -> handleClearQuestions(session)
                else -> serveAsset(uri)
            }
        }

        private fun handleGetInfo(): Response {
            val s = settingsStore.load()
            val json = JSONObject().apply {
                put("sheikhName", s.sheikhName)
                put("lectureTitle", s.lectureTitle)
                put("lectureStartTime", s.lectureStartTime)
                put("questionCount", questionStore.count())
                put("serverUrl", currentUrl)
                put("csrfToken", csrfToken)
            }
            return jsonResponse(Response.Status.OK, json.toString())
        }

        private fun handleGetQuestions(): Response {
            val s = settingsStore.load()
            val list = questionStore.getAllQuestions()
            val arr = JSONArray()
            for (q in list) {
                arr.put(JSONObject().apply {
                    put("id", q.id)
                    put("text", q.text)
                    put("timestamp", q.timestamp)
                })
            }
            val json = JSONObject().apply {
                put("sheikhName", s.sheikhName)
                put("lectureTitle", s.lectureTitle)
                put("lectureStartTime", s.lectureStartTime)
                put("csrfToken", csrfToken)
                put("questions", arr)
            }
            return jsonResponse(Response.Status.OK, json.toString())
        }

        private fun handlePostQuestion(session: IHTTPSession): Response {
            val bodyMap = HashMap<String, String>()
            try {
                session.parseBody(bodyMap)
            } catch (e: Exception) {
                return jsonResponse(Response.Status.BAD_REQUEST, """{"error":"طلب غير صالح"}""")
            }

            val params = session.parameters
            val token = params["csrf_token"]?.firstOrNull() ?: ""
            if (token != csrfToken) {
                return jsonResponse(Response.Status.FORBIDDEN, """{"error":"رمز الحماية غير صالح، حدّث الصفحة"}""")
            }

            val rawText = params["question"]?.firstOrNull()?.trim() ?: ""
            if (rawText.isEmpty()) {
                return jsonResponse(Response.Status.BAD_REQUEST, """{"error":"يرجى كتابة السؤال أولاً"}""")
            }
            if (rawText.length > 500) {
                return jsonResponse(Response.Status.BAD_REQUEST, """{"error":"الحد الأقصى للسؤال 500 حرف"}""")
            }

            val safeText = escapeHtml(rawText)
            questionStore.addQuestion(safeText)

            val newCount = questionStore.count()
            notificationHelper.updateServiceNotification(newCount, currentUrl)
            notificationHelper.notifyNewQuestion(newCount)

            return jsonResponse(Response.Status.OK, """{"ok":true,"count":$newCount}""")
        }

        private fun handlePostSettings(session: IHTTPSession): Response {
            val bodyMap = HashMap<String, String>()
            try {
                session.parseBody(bodyMap)
            } catch (e: Exception) {
                return jsonResponse(Response.Status.BAD_REQUEST, """{"error":"طلب غير صالح"}""")
            }

            val params = session.parameters
            val token = params["csrf_token"]?.firstOrNull() ?: ""
            if (token != csrfToken) {
                return jsonResponse(Response.Status.FORBIDDEN, """{"error":"رمز الحماية غير صالح"}""")
            }

            val sheikhName = escapeHtml(params["sheikhName"]?.firstOrNull()?.trim().orEmpty())
                .ifEmpty { "الشيخ" }
            val lectureTitle = escapeHtml(params["lectureTitle"]?.firstOrNull()?.trim().orEmpty())

            val current = settingsStore.load()
            settingsStore.save(current.copy(sheikhName = sheikhName, lectureTitle = lectureTitle))

            return jsonResponse(Response.Status.OK, """{"ok":true}""")
        }

        private fun handleClearQuestions(session: IHTTPSession): Response {
            val bodyMap = HashMap<String, String>()
            try {
                session.parseBody(bodyMap)
            } catch (e: Exception) {
                return jsonResponse(Response.Status.BAD_REQUEST, """{"error":"طلب غير صالح"}""")
            }

            val params = session.parameters
            val token = params["csrf_token"]?.firstOrNull() ?: ""
            if (token != csrfToken) {
                return jsonResponse(Response.Status.FORBIDDEN, """{"error":"رمز الحماية غير صالح"}""")
            }

            questionStore.clearAll()
            settingsStore.resetLectureStartTime()
            notificationHelper.updateServiceNotification(0, currentUrl)

            return jsonResponse(Response.Status.OK, """{"ok":true}""")
        }

        private fun serveAsset(uri: String): Response {
            val cleanPath = when {
                uri == "/" || uri.isEmpty() -> "index.html"
                else -> uri.trimStart('/')
            }

            if (cleanPath.contains("..")) {
                return newFixedLengthResponse(Response.Status.FORBIDDEN, MIME_PLAINTEXT, "Forbidden")
            }

            return try {
                val inputStream = assets.open("web/$cleanPath")
                val bytes = inputStream.readBytes()
                inputStream.close()
                newFixedLengthResponse(
                    Response.Status.OK,
                    guessMimeType(cleanPath),
                    ByteArrayInputStream(bytes),
                    bytes.size.toLong()
                )
            } catch (e: Exception) {
                newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "404 Not Found")
            }
        }

        private fun guessMimeType(path: String): String = when {
            path.endsWith(".html") -> "text/html; charset=utf-8"
            path.endsWith(".css") -> "text/css; charset=utf-8"
            path.endsWith(".js") -> "application/javascript; charset=utf-8"
            path.endsWith(".ttf") -> "font/ttf"
            path.endsWith(".woff2") -> "font/woff2"
            path.endsWith(".png") -> "image/png"
            path.endsWith(".svg") -> "image/svg+xml"
            else -> "application/octet-stream"
        }

        private fun jsonResponse(status: Response.IStatus, body: String): Response {
            val res = newFixedLengthResponse(status, "application/json; charset=utf-8", body)
            res.addHeader("Cache-Control", "no-store")
            return res
        }
    }
}
