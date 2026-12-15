package com.universe300k.socialmediacontrol

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.*
import androidx.work.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {

    private lateinit var statusText: TextView
    private lateinit var queueCountText: TextView
    private lateinit var tokenInput: EditText
    private lateinit var igIdInput: EditText
    private lateinit var supaUrlInput: EditText
    private lateinit var supaKeyInput: EditText
    private lateinit var bucketInput: EditText
    private lateinit var captionInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("smc_prefs", Context.MODE_PRIVATE)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#111315"))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 64, 44, 80)
        }
        scroll.addView(root)

        fun addLabel(text: String) {
            root.addView(TextView(this).apply {
                this.text = text
                setTextColor(Color.parseColor("#A0AAB4"))
                textSize = 13f
                setPadding(0, 24, 0, 8)
            })
        }

        fun createInput(hint: String, defaultVal: String, secret: Boolean = false): EditText {
            return EditText(this).apply {
                this.hint = hint
                setText(defaultVal)
                setTextColor(Color.WHITE)
                setHintTextColor(Color.GRAY)
                setBackgroundColor(Color.parseColor("#1E2226"))
                setPadding(28, 24, 28, 24)
                if (secret) {
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                }
                root.addView(this)
            }
        }

        fun createButton(label: String, bgHex: String, onClick: () -> Unit): Button {
            return Button(this).apply {
                text = label
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor(bgHex))
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 24 }
                layoutParams = lp
                setOnClickListener { onClick() }
                root.addView(this)
            }
        }

        root.addView(TextView(this).apply {
            text = "Social Media Control"
            setTextColor(Color.WHITE)
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
        })

        queueCountText = TextView(this).apply {
            setTextColor(Color.parseColor("#4ADE80"))
            textSize = 15f
            setPadding(0, 12, 0, 16)
        }
        root.addView(queueCountText)

        createButton("+ Bilder / Videos zur Warteschlange hinzufügen", "#2563EB") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            startActivityForResult(intent, 1001)
        }

        createButton("Warteschlange leeren", "#374151") {
            prefs.edit().putString("queue", "[]").apply()
            refreshStatus()
        }

        addLabel("Standard-Beschreibung & Hashtags")
        captionInput = createInput(
            "Text für deine Beiträge...",
            prefs.getString("caption", "Universe300k ✨ #universe300k") ?: ""
        )

        addLabel("Instagram User ID")
        igIdInput = createInput(
            "17841427702477647",
            prefs.getString("ig_id", "17841427702477647") ?: "17841427702477647"
        )

        addLabel("Meta / Instagram Access Token")
        tokenInput = createInput(
            "EAAB...",
            prefs.getString("ig_token", "") ?: "",
            secret = true
        )

        addLabel("Supabase Project URL")
        supaUrlInput = createInput(
            "https://zacwixpekrlnpbtarrpo.supabase.co",
            prefs.getString("supa_url", "https://zacwixpekrlnpbtarrpo.supabase.co")
                ?: "https://zacwixpekrlnpbtarrpo.supabase.co"
        )

        addLabel("Supabase Bucket Name")
        bucketInput = createInput(
            "universe300k-media",
            prefs.getString("bucket", "universe300k-media") ?: "universe300k-media"
        )

        addLabel("Supabase Secret Key (service_role)")
        supaKeyInput = createInput(
            "sb_secret_... oder eyJ...",
            prefs.getString("supa_key", "") ?: "",
            secret = true
        )

        createButton("1. Zugangsdaten speichern", "#059669") {
            saveInputs(prefs)
            Toast.makeText(this, "Zugangsdaten gespeichert", Toast.LENGTH_SHORT).show()
        }

        createButton("2. Jetzt sofort 1 Beitrag testen & posten", "#D97706") {
            saveInputs(prefs)
            val req = OneTimeWorkRequestBuilder<PostWorker>().build()
            WorkManager.getInstance(this).enqueue(req)
            Toast.makeText(this, "Test-Upload gestartet...", Toast.LENGTH_SHORT).show()
        }

        createButton("3. 30-Minuten-Automatik STARTEN (48/Tag)", "#16A34A") {
            saveInputs(prefs)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val periodic = PeriodicWorkRequestBuilder<PostWorker>(30, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "universe300k_auto_post",
                ExistingPeriodicWorkPolicy.UPDATE,
                periodic
            )
            prefs.edit().putBoolean("auto_active", true).apply()
            refreshStatus()
        }

        createButton("Automatik STOPPEN", "#DC2626") {
            WorkManager.getInstance(this).cancelUniqueWork("universe300k_auto_post")
            prefs.edit().putBoolean("auto_active", false).apply()
            refreshStatus()
        }

        addLabel("Letztes Protokoll")
        statusText = TextView(this).apply {
            setTextColor(Color.parseColor("#E5E7EB"))
            setBackgroundColor(Color.parseColor("#1E2226"))
            setPadding(28, 24, 28, 24)
            textSize = 13f
        }
        root.addView(statusText)

        setContentView(scroll)
        refreshStatus()
    }

    private fun saveInputs(prefs: android.content.SharedPreferences) {
        prefs.edit()
            .putString("caption", captionInput.text.toString().trim())
            .putString("ig_id", igIdInput.text.toString().trim())
            .putString("ig_token", tokenInput.text.toString().trim())
            .putString("supa_url", supaUrlInput.text.toString().trim().removeSuffix("/"))
            .putString("bucket", bucketInput.text.toString().trim())
            .putString("supa_key", supaKeyInput.text.toString().trim())
            .apply()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun refreshStatus() {
        val prefs = getSharedPreferences("smc_prefs", Context.MODE_PRIVATE)
        val arr = JSONArray(prefs.getString("queue", "[]"))
        val active = prefs.getBoolean("auto_active", false)
        queueCountText.text = "Warteschlange: ${arr.length()} Dateien | Automatik: ${if (active) "AKTIV (alle 30 Min.)" else "AUS"}"
        statusText.text = prefs.getString("last_log", "Bereit. Füge Medien hinzu und speichere deine Keys.")
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1001 && resultCode == RESULT_OK && data != null) {
            val prefs = getSharedPreferences("smc_prefs", Context.MODE_PRIVATE)
            val arr = JSONArray(prefs.getString("queue", "[]"))
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION

            val clip = data.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) {
                    val uri = clip.getItemAt(i).uri
                    try { contentResolver.takePersistableUriPermission(uri, flags) } catch (_: Exception) {}
                    arr.put(uri.toString())
                }
            } else if (data.data != null) {
                val uri = data.data!!
                try { contentResolver.takePersistableUriPermission(uri, flags) } catch (_: Exception) {}
                arr.put(uri.toString())
            }
            prefs.edit().putString("queue", arr.toString()).apply()
            refreshStatus()
        }
    }
}

class PostWorker(appContext: Context, params: WorkerParameters) : Worker(appContext, params) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    override fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("smc_prefs", Context.MODE_PRIVATE)
        val queue = JSONArray(prefs.getString("queue", "[]"))
        if (queue.length() == 0) {
            log(prefs, "Warteschlange ist leer – nichts zu posten.")
            return Result.success()
        }

        val igId = prefs.getString("ig_id", "") ?: ""
        val igToken = prefs.getString("ig_token", "") ?: ""
        val supaUrl = prefs.getString("supa_url", "") ?: ""
        val bucket = prefs.getString("bucket", "universe300k-media") ?: "universe300k-media"
        val supaKey = prefs.getString("supa_key", "") ?: ""
        val caption = prefs.getString("caption", "") ?: ""

        if (igId.isEmpty() || igToken.isEmpty() || supaUrl.isEmpty() || supaKey.isEmpty()) {
            log(prefs, "Fehler: Bitte erst alle Zugangsdaten eintragen & speichern.")
            return Result.failure()
        }

        val uriStr = queue.getString(0)
        val uri = Uri.parse(uriStr)
        val mimeType = applicationContext.contentResolver.getType(uri) ?: "image/jpeg"
        val isVideo = mimeType.startsWith("video/")
        val ext = if (isVideo) "mp4" else "jpg"
        val fileName = "post_${System.currentTimeMillis()}.$ext"

        try {
            val bytes = applicationContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw Exception("Datei konnte nicht gelesen werden")

            // 1. Temporärer Upload nach Supabase Storage
            val uploadUrl = "$supaUrl/storage/v1/object/$bucket/$fileName"
            val uploadReq = Request.Builder()
                .url(uploadUrl)
                .addHeader("Authorization", "Bearer $supaKey")
                .addHeader("apikey", supaKey)
                .addHeader("Content-Type", mimeType)
                .post(bytes.toRequestBody(mimeType.toMediaType()))
                .build()

            client.newCall(uploadReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw Exception("Supabase Upload Fehler (${resp.code}): ${resp.body?.string()}")
                }
            }

            val publicMediaUrl = "$supaUrl/storage/v1/object/public/$bucket/$fileName"

            try {
                // 2. Instagram Media Container erstellen
                val encUrl = URLEncoder.encode(publicMediaUrl, "UTF-8")
                val encCaption = URLEncoder.encode(caption, "UTF-8")
                val mediaParam = if (isVideo) "media_type=REELS&video_url=$encUrl" else "image_url=$encUrl"
                val createEndpoint = "https://graph.facebook.com/v21.0/$igId/media?$mediaParam&caption=$encCaption&access_token=$igToken"

                val createReq = Request.Builder()
                    .url(createEndpoint)
                    .post("".toRequestBody(null))
                    .build()

                val creationId = client.newCall(createReq).execute().use { resp ->
                    val body = resp.body?.string() ?: ""
                    if (!resp.isSuccessful) throw Exception("IG Container Fehler (${resp.code}): $body")
                    JSONObject(body).getString("id")
                }

                // Kurz warten, bis Instagram die Datei verarbeitet hat
                for (attempt in 1..12) {
                    Thread.sleep(5000)
                    val statusReq = Request.Builder()
                        .url("https://graph.facebook.com/v21.0/$creationId?fields=status_code&access_token=$igToken")
                        .get()
                        .build()
                    val statusCode = client.newCall(statusReq).execute().use { resp ->
                        JSONObject(resp.body?.string() ?: "{}").optString("status_code", "FINISHED")
                    }
                    if (statusCode == "FINISHED") break
                    if (statusCode == "ERROR") throw Exception("Instagram konnte die Mediendatei nicht verarbeiten.")
                }

                // 3. Beitrag auf Instagram veröffentlichen
                val publishReq = Request.Builder()
                    .url("https://graph.facebook.com/v21.0/$igId/media_publish?creation_id=$creationId&access_token=$igToken")
                    .post("".toRequestBody(null))
                    .build()

                client.newCall(publishReq).execute().use { resp ->
                    val body = resp.body?.string() ?: ""
                    if (!resp.isSuccessful) throw Exception("IG Publish Fehler (${resp.code}): $body")
                }

                // Erfolgreich gepostet -> Element aus Warteschlange entfernen
                val updated = JSONArray()
                for (i in 1 until queue.length()) updated.put(queue.getString(i))
                prefs.edit().putString("queue", updated.toString()).apply()
                log(prefs, "Erfolgreich auf @universe300k gepostet & aus Speicher gelöscht!")

            } finally {
                // 4. Datei sofort wieder aus Supabase löschen (bleibt bei 0,00 EUR)
                val deleteReq = Request.Builder()
                    .url(uploadUrl)
                    .addHeader("Authorization", "Bearer $supaKey")
                    .addHeader("apikey", supaKey)
                    .delete()
                    .build()
                try { client.newCall(deleteReq).execute().close() } catch (_: Exception) {}
            }

            return Result.success()
        } catch (e: Exception) {
            log(prefs, "Fehler: ${e.message}")
            return Result.retry()
        }
    }

    private fun log(prefs: android.content.SharedPreferences, msg: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.GERMANY).format(Date())
        prefs.edit().putString("last_log", "[$time] $msg").apply()
    }
}
