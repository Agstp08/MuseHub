package id.lelampah.musehub

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.view.View
import android.webkit.*
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {
    private val db by lazy { MuseDb.get(this) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var groupJob: Job? = null

    private lateinit var root: LinearLayout
    private lateinit var content: FrameLayout
    private var accounts: MutableList<Account> = mutableListOf()
    private var currentAccount: Account? = null
    private val webViews = mutableMapOf<Long, WebView>()
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var lastResult: String = ""

    private val bg = Color.parseColor("#0B1220")
    private val card = Color.parseColor("#16233B")
    private val accent = Color.parseColor("#2F7CF6")
    private val fg = Color.WHITE
    private val muted = Color.parseColor("#A9B8D0")

    private val prefs by lazy {
        val masterKey = MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            this, "musehub_secrets", masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private val fileChooser = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uris = WebChromeClient.FileChooserParams.parseResult(res.resultCode, res.data)
        fileCallback?.onReceiveValue(uris)
        fileCallback = null
    }
    private var exportText: String = ""
    private val exporter = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) contentResolver.openOutputStream(uri)?.use { it.write(exportText.toByteArray()) }
        toast("Ekspor selesai (tanpa cookie & API key)")
    }
    private val importer = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
            runCatching { importJson(text) }.onSuccess { toast("Impor selesai"); showAccounts() }
                .onFailure { toast("Impor gagal: ${it.message}") }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        seed()
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg) }
        val title = TextView(this).apply {
            text = "MuseHub"; textSize = 22f; setTextColor(fg); setPadding(36, 28, 36, 8)
        }
        root.addView(title)
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(20, 4, 20, 12) }
        nav.addView(navButton("Akun Muse") { showAccounts() })
        nav.addView(navButton("Grup Otomatis") { showGroup() })
        nav.addView(navButton("Riwayat") { showHistory() })
        root.addView(nav)
        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        showAccounts()
    }

    private fun seed() {
        if (db.dao().accounts().isEmpty()) {
            listOf("Rumi", "Boone", "Muse").forEach { db.dao().insertAccount(Account(name = it)) }
        }
        if (db.dao().personas().isEmpty()) DEFAULT_PERSONAS.forEach { db.dao().upsertPersona(it) }
    }

    private fun navButton(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label; setTextColor(fg); setBackgroundColor(card)
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(6, 0, 6, 0) }
        setOnClickListener { onClick() }
    }

    private fun btn(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label; setTextColor(fg); setBackgroundColor(accent); setOnClickListener { onClick() }
    }
    private fun label(text: String, size: Float = 15f, color: Int = fg) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color); setPadding(8, 10, 8, 6)
    }
    private fun input(hint: String, value: String = "", password: Boolean = false, multi: Boolean = false) = EditText(this).apply {
        this.hint = hint; setText(value); setTextColor(fg); setHintTextColor(muted); setBackgroundColor(card)
        setPadding(24, 18, 24, 18)
        if (password) inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        if (multi) { minLines = 3; gravity = Gravity.TOP }
    }
    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    private fun scroll(child: View) = ScrollView(this).apply { addView(child) }
    private fun column() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(28, 16, 28, 40)
    }
    private fun setContentView2(v: View) { content.removeAllViews(); content.addView(v, FrameLayout.LayoutParams(-1, -1)) }

    // ---------- Tab Multi-Akun Muse ----------
    private fun showAccounts() {
        accounts = db.dao().accounts().toMutableList()
        if (currentAccount == null || accounts.none { it.id == currentAccount!!.id }) currentAccount = accounts.firstOrNull()
        val col = column()
        val supported = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        if (!supported) col.addView(label("⚠ WebView perangkat ini belum mendukung MULTI_PROFILE. Akun belum terisolasi penuh; perbarui Android System WebView.", 14f, Color.YELLOW))
        val tabs = HorizontalScrollView(this)
        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        accounts.forEach { acc ->
            val b = Button(this).apply {
                text = if (acc.id == currentAccount?.id) "● ${acc.name}" else acc.name
                setTextColor(fg); setBackgroundColor(if (acc.id == currentAccount?.id) accent else card)
                setOnClickListener { currentAccount = acc; showAccounts() }
                setOnLongClickListener { editAccount(acc); true }
            }
            tabRow.addView(b)
        }
        tabRow.addView(Button(this).apply {
            text = "+ Akun"; setTextColor(fg); setBackgroundColor(card)
            setOnClickListener { editAccount(null) }
        })
        tabs.addView(tabRow); col.addView(tabs)
        col.addView(label("Ketuk lama nama akun untuk ubah/hapus. Login langsung di muse.ai, sesi terisolasi per profil.", 13f, muted))

        val acc = currentAccount
        if (acc != null) {
            val web = webViewFor(acc)
            (web.parent as? android.view.ViewGroup)?.removeView(web)
            val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            controls.addView(navButton("← Back") { if (web.canGoBack()) web.goBack() })
            controls.addView(navButton("Forward →") { if (web.canGoForward()) web.goForward() })
            controls.addView(navButton("↻ Reload") { web.reload() })
            col.addView(controls)
            col.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        setContentView2(col)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun webViewFor(acc: Account): WebView {
        webViews[acc.id]?.let { return it }
        val web = WebView(this)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            // Profil terisolasi per akun via AndroidX ProfileStore; cookie tidak pernah diambil/dikirim keluar.
            ProfileStore.getInstance().getOrCreateProfile("musehub_${acc.id}")
            WebViewCompat.setProfile(web, "musehub_${acc.id}")
        }
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
        }
        web.webViewClient = WebViewClient()
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                w: WebView?, callback: ValueCallback<Array<Uri>>?,
                params: FileChooserParams?
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                val intent = params?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                    type = "*/*"; putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
                fileChooser.launch(intent)
                return true
            }
        }
        web.setDownloadListener { url, _, contentDisposition, mime, _ ->
            // DownloadManager resmi; tanpa meneruskan cookie ke luar.
            val name = URLUtil.guessFileName(url, contentDisposition, mime)
            val req = DownloadManager.Request(Uri.parse(url))
                .setMimeType(mime)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
            toast("Mengunduh $name ke Download")
        }
        web.loadUrl("https://muse.ai/")
        webViews[acc.id] = web
        return web
    }

    private fun editAccount(acc: Account?) {
        val field = input("Nama akun", acc?.name ?: "")
        val builder = AlertDialog.Builder(this)
            .setTitle(if (acc == null) "Tambah akun" else "Ubah akun")
            .setView(field)
            .setPositiveButton("Simpan") { _, _ ->
                val name = field.text.toString().trim()
                if (name.isEmpty()) return@setPositiveButton
                if (acc == null) currentAccount = Account(db.dao().insertAccount(Account(name = name)), name)
                else { db.dao().updateAccount(acc.copy(name = name)); currentAccount = acc.copy(name = name) }
                showAccounts()
            }
            .setNegativeButton("Batal", null)
        if (acc != null) builder.setNeutralButton("Hapus") { _, _ ->
            db.dao().deleteAccount(acc)
            webViews.remove(acc.id)?.destroy()
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                runCatching { ProfileStore.getInstance().deleteProfile("musehub_${acc.id}") }
            }
            currentAccount = null; showAccounts()
        }
        builder.show()
    }

    override fun onBackPressed() {
        val web = currentAccount?.let { webViews[it.id] }
        if (web != null && web.canGoBack() && content.getChildAt(0) != null) web.goBack() else super.onBackPressed()
    }

    // ---------- Tab Grup Otomatis ----------
    private fun showGroup() {
        val col = column()
        col.addView(label("Grup Otomatis — saling balas via API resmi", 19f))
        col.addView(label("API key diisi sendiri, disimpan terenkripsi di perangkat, tidak pernah di-hardcode/diekspor.", 13f, muted))

        val provider = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("OpenAI-compatible", "Gemini REST"))
            setSelection(if (prefs.getString("provider", "openai") == "gemini") 1 else 0)
            setBackgroundColor(card)
        }
        col.addView(label("Endpoint")); col.addView(provider)
        val baseUrl = input("Base URL (mis. https://api.openai.com/v1)", prefs.getString("baseUrl", "https://api.openai.com/v1") ?: "")
        val model = input("Model (mis. gpt-4o-mini / gemini-2.0-flash)", prefs.getString("model", "") ?: "")
        val apiKey = input("API key kamu", prefs.getString("apiKey", "") ?: "", password = true)
        col.addView(baseUrl); col.addView(model); col.addView(apiKey)

        col.addView(label("Persona agen (ketuk untuk edit system prompt)", 16f))
        val personas = DEFAULT_PERSONAS.map { it.name }.map { name ->
            db.dao().personas().firstOrNull { it.name == name } ?: DEFAULT_PERSONAS.first { it.name == name }
        }
        personas.forEach { p ->
            col.addView(btn("✎ ${p.name}") { editPersona(p) { showGroup() } })
        }

        val mode = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Estafet (Rumi → Boone → Muse)", "Review Flow (draf → kritik → revisi)", "Paralel (semua bersamaan)"))
            setBackgroundColor(card)
        }
        val rounds = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("1 putaran", "2 putaran", "3 putaran"))
            setBackgroundColor(card)
        }
        col.addView(label("Mode diskusi")); col.addView(mode)
        col.addView(label("Batas putaran (maks 3)")); col.addView(rounds)
        val topic = input("Topik / pertanyaan untuk grup", "", multi = true)
        col.addView(topic)
        val status = label("", 14f, Color.parseColor("#7FD08C"))
        val output = label(lastResult, 14f)
        val runBtn = btn("▶ Jalankan Grup Otomatis") {
            val prov = if (provider.selectedItemPosition == 1) "gemini" else "openai"
            prefs.edit().putString("provider", prov).putString("baseUrl", baseUrl.text.toString().trim())
                .putString("model", model.text.toString().trim()).putString("apiKey", apiKey.text.toString().trim()).apply()
            if (apiKey.text.isBlank() || model.text.isBlank()) { toast("Isi model dan API key dulu"); return@btn }
            runGroup(prov, baseUrl.text.toString().trim(), model.text.toString().trim(), apiKey.text.toString().trim(),
                mode.selectedItemPosition, rounds.selectedItemPosition + 1, topic.text.toString(), status, output)
        }
        col.addView(runBtn)
        col.addView(btn("■ Stop / Batal") { groupJob?.cancel(); status.text = "Dihentikan." })
        col.addView(status)
        col.addView(btn("📋 Kirim Hasil ke Tab Muse") { sendResultToMuse() })
        col.addView(label("Hasil", 16f)); col.addView(output)
        setContentView2(scroll(col))
    }

    private fun editPersona(p: Persona, done: () -> Unit) {
        val field = input("System prompt ${p.name}", p.prompt, multi = true)
        AlertDialog.Builder(this).setTitle("Persona ${p.name}").setView(field)
            .setPositiveButton("Simpan") { _, _ ->
                db.dao().upsertPersona(p.copy(prompt = field.text.toString())); done()
            }.setNegativeButton("Batal", null).show()
    }

    private fun runGroup(provider: String, baseUrl: String, model: String, apiKey: String,
                         mode: Int, rounds: Int, topic: String, status: TextView, output: TextView) {
        if (topic.isBlank()) { toast("Isi topik dulu"); return }
        groupJob?.cancel()
        val personas = listOf("Rumi", "Boone", "Muse").map { name ->
            db.dao().personas().firstOrNull { it.name == name } ?: DEFAULT_PERSONAS.first { it.name == name }
        }
        val transcript = StringBuilder()
        output.text = ""
        groupJob = scope.launch {
            try {
                suspend fun ask(p: Persona, prompt: String): String {
                    status.text = "✍ ${p.name} sedang mengetik…"
                    val reply = withContext(Dispatchers.IO) { Api.chat(provider, baseUrl, model, apiKey, p.prompt, prompt) }
                    transcript.append("\n\n【${p.name}】\n").append(reply)
                    output.text = transcript.toString().trim()
                    return reply
                }
                when (mode) {
                    0 -> { // Estafet
                        var ctx = "Topik: $topic"
                        repeat(rounds) {
                            for (p in personas) {
                                val r = ask(p, "$ctx\n\nLanjutkan sesuai peranmu, baca balasan sebelumnya.")
                                ctx += "\n\n${p.name}: $r"
                            }
                        }
                    }
                    1 -> { // Review Flow
                        var draft = ask(personas[0], "Topik: $topic\nBuat draf awal.")
                        draft = ask(personas[1], "Topik: $topic\nDraf Rumi:\n$draft\nUbah jadi draf siap produksi.")
                        repeat(rounds) {
                            val kritik = ask(personas[2], "Topik: $topic\nDraf:\n$draft\nKritik QC lalu tulis versi perbaikannya.")
                            draft = kritik
                            if (rounds > 1) draft = ask(personas[1], "Perbaiki draf berdasar kritik Muse:\n$kritik")
                        }
                    }
                    else -> { // Paralel
                        repeat(rounds) { r ->
                            val jobs = personas.map { p ->
                                async(Dispatchers.IO) {
                                    withContext(Dispatchers.Main) { status.text = "✍ Semua agen mengetik (putaran ${r + 1})…" }
                                    p to Api.chat(provider, baseUrl, model, apiKey, p.prompt, "Topik: $topic\nJawab sesuai peranmu.")
                                }
                            }
                            jobs.awaitAll().forEach { (p, reply) ->
                                transcript.append("\n\n【${p.name}】\n").append(reply)
                            }
                            output.text = transcript.toString().trim()
                        }
                    }
                }
                lastResult = transcript.toString().trim()
                db.dao().insertHistory(HistoryItem(title = topic.take(80), body = lastResult))
                status.text = "✅ Selesai. Tersimpan di Riwayat."
            } catch (e: CancellationException) {
                status.text = "Dibatalkan."
            } catch (e: Exception) {
                status.text = "Gagal: ${e.message}"
            }
        }
    }

    private fun sendResultToMuse() {
        if (lastResult.isBlank()) { toast("Belum ada hasil grup"); return }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("MuseHub hasil grup", lastResult))
        val names = accounts.ifEmpty { db.dao().accounts() }.map { it.name }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Hasil tersalin. Pindah ke akun Muse mana?")
            .setItems(names) { _, which ->
                currentAccount = db.dao().accounts()[which]
                showAccounts()
                toast("Hasil di clipboard — tempel (long-press → Tempel) di chat Muse")
            }.show()
    }

    // ---------- Riwayat & Backup Lokal ----------
    private fun showHistory() {
        val col = column()
        col.addView(label("Riwayat Grup Otomatis", 19f))
        col.addView(btn("⬆ Ekspor JSON (akun, prompt, riwayat — tanpa cookie/API key)") {
            exportText = exportJson(); exporter.launch("musehub-backup.json")
        })
        col.addView(btn("⬇ Impor JSON") { importer.launch(arrayOf("application/json")) })
        val items = db.dao().history()
        if (items.isEmpty()) col.addView(label("Belum ada riwayat.", 14f, muted))
        items.forEach { h ->
            col.addView(label("• ${h.title}", 15f, Color.parseColor("#7FD08C")))
            col.addView(label(h.body.take(600), 13f, muted))
            col.addView(btn("Salin hasil ini") {
                lastResult = h.body
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("MuseHub", h.body)); toast("Tersalin")
            })
        }
        setContentView2(scroll(col))
    }

    private fun exportJson(): String {
        val root = JSONObject()
        root.put("accounts", JSONArray().apply { db.dao().accounts().forEach { put(JSONObject().put("name", it.name)) } })
        root.put("personas", JSONArray().apply {
            db.dao().personas().forEach { put(JSONObject().put("name", it.name).put("prompt", it.prompt)) }
        })
        root.put("history", JSONArray().apply {
            db.dao().history().forEach { put(JSONObject().put("title", it.title).put("body", it.body).put("createdAt", it.createdAt)) }
        })
        return root.toString(2)
    }

    private fun importJson(text: String) {
        val root = JSONObject(text)
        val existing = db.dao().accounts().map { it.name }.toSet()
        root.optJSONArray("accounts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val name = arr.getJSONObject(i).optString("name")
                if (name.isNotBlank() && name !in existing) db.dao().insertAccount(Account(name = name))
            }
        }
        root.optJSONArray("personas")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                db.dao().upsertPersona(Persona(o.getString("name"), o.getString("prompt")))
            }
        }
        root.optJSONArray("history")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                db.dao().insertHistory(HistoryItem(title = o.optString("title"), body = o.optString("body"),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())))
            }
        }
    }

    override fun onDestroy() {
        groupJob?.cancel(); scope.cancel()
        webViews.values.forEach { it.destroy() }
        super.onDestroy()
    }
}
