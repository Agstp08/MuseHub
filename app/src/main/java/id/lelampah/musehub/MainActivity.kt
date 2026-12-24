package id.lelampah.musehub

import android.app.Activity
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
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * MuseHub — multi-akun Muse via WebView resmi muse.ai (profil terisolasi
 * AndroidX MULTI_PROFILE) + Grup Otomatis via API resmi pilihan pengguna.
 * Tanpa reverse-engineering, tanpa proxy, tanpa mengambil/mengirim cookie.
 */
class MainActivity : Activity() {

    private val bg = Color.parseColor("#121212")
    private val surface = Color.parseColor("#1E1E1E")
    private val accent = Color.parseColor("#2E7D5B")
    private val textMain = Color.parseColor("#EEEEEE")
    private val textDim = Color.parseColor("#AAAAAA")

    private lateinit var db: Db
    private val handler = Handler(Looper.getMainLooper())

    // --- Tab akun ---
    private lateinit var accountBar: LinearLayout
    private lateinit var webContainer: FrameLayout
    private lateinit var warnText: TextView
    private val webViews = mutableMapOf<Long, WebView>()
    private var currentAccountId: Long = -1
    private var fileCallback: ValueCallback<Array<Uri>>? = null

    // --- Grup otomatis ---
    private lateinit var providerSpinner: Spinner
    private lateinit var baseUrlInput: EditText
    private lateinit var modelInput: EditText
    private lateinit var apiKeyInput: EditText
    private lateinit var modeSpinner: Spinner
    private lateinit var roundsSpinner: Spinner
    private lateinit var targetSpinner: Spinner
    private lateinit var promptInput: EditText
    private lateinit var statusText: TextView
    private lateinit var outputText: TextView
    private lateinit var runButton: Button
    private lateinit var stopButton: Button
    private var runningApi: Api? = null
    @Volatile private var stopRequested = false
    private var finalResult: String = ""

    // --- Riwayat ---
    private lateinit var historyList: LinearLayout

    private lateinit var pageAccounts: LinearLayout
    private lateinit var pageGroup: ScrollView
    private lateinit var pageHistory: ScrollView

    private val prefs by lazy {
        val masterKey = MasterKey.Builder(this)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            this, "musehub_secure", masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        root.addView(TextView(this).apply {
            text = "MuseHub"
            textSize = 20f
            setTextColor(textMain)
            setPadding(32, 24, 32, 8)
        })

        pageAccounts = buildAccountsPage()
        pageGroup = buildGroupPage()
        pageHistory = buildHistoryPage()

        val pages = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        pages.addView(pageAccounts)
        pages.addView(pageGroup)
        pages.addView(pageHistory)
        root.addView(pages)

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(surface)
        }
        fun navButton(label: String, page: View): Button = Button(this).apply {
            text = label
            setTextColor(textMain)
            setBackgroundColor(surface)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { showPage(page) }
        }
        nav.addView(navButton("Akun Muse", pageAccounts))
        nav.addView(navButton("Grup Otomatis", pageGroup))
        nav.addView(navButton("Riwayat", pageHistory))
        root.addView(nav)

        setContentView(root)
        refreshAccountBar()
        showPage(pageAccounts)
        db.accounts().firstOrNull()?.let { switchAccount(it) }
    }

    private fun showPage(page: View) {
        pageAccounts.visibility = if (page === pageAccounts) View.VISIBLE else View.GONE
        pageGroup.visibility = if (page === pageGroup) View.VISIBLE else View.GONE
        pageHistory.visibility = if (page === pageHistory) View.VISIBLE else View.GONE
        if (page === pageHistory) refreshHistory()
        if (page === pageGroup) refreshTargetSpinner()
    }

    private fun label(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(textDim)
        textSize = 13f
        setPadding(0, 20, 0, 4)
    }

    private fun input(hint: String, value: String = "", password: Boolean = false): EditText =
        EditText(this).apply {
            this.hint = hint
            setText(value)
            setTextColor(textMain)
            setHintTextColor(textDim)
            setBackgroundColor(surface)
            setPadding(24, 20, 24, 20)
            if (password) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }

    private fun actionButton(text: String, onClick: () -> Unit): Button = Button(this).apply {
        this.text = text
        setTextColor(Color.WHITE)
        setBackgroundColor(accent)
        setOnClickListener { onClick() }
    }

    // ================= Tab Multi-Akun =================

    private fun buildAccountsPage(): LinearLayout {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        accountBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        page.addView(HorizontalScrollView(this).apply {
            setBackgroundColor(surface)
            addView(accountBar)
        })

        warnText = TextView(this).apply {
            setTextColor(Color.parseColor("#FFB74D"))
            textSize = 13f
            setPadding(24, 12, 24, 12)
            visibility = View.GONE
        }
        page.addView(warnText)
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            warnText.text = "Peringatan: WebView di HP ini belum mendukung MULTI_PROFILE. " +
                "Sesi antar akun bisa tercampur — perbarui Android System WebView, " +
                "atau gunakan satu akun saja di aplikasi ini."
            warnText.visibility = View.VISIBLE
        }

        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(surface)
        }
        fun tool(label: String, fn: (WebView) -> Unit) = Button(this).apply {
            text = label
            setTextColor(textMain)
            setBackgroundColor(surface)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { webViews[currentAccountId]?.let(fn) }
        }
        tools.addView(tool("◀ Back") { if (it.canGoBack()) it.goBack() })
        tools.addView(tool("Forward ▶") { if (it.canGoForward()) it.goForward() })
        tools.addView(tool("Reload") { it.reload() })
        page.addView(tools)

        webContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        page.addView(webContainer)
        return page
    }

    private fun refreshAccountBar() {
        accountBar.removeAllViews()
        db.accounts().forEach { account ->
            accountBar.addView(Button(this).apply {
                text = account.name
                setTextColor(if (account.id == currentAccountId) Color.WHITE else textMain)
                setBackgroundColor(if (account.id == currentAccountId) accent else surface)
                setOnClickListener { switchAccount(account) }
                setOnLongClickListener { accountMenu(account); true }
            })
        }
        accountBar.addView(Button(this).apply {
            text = "+ Akun"
            setTextColor(textMain)
            setBackgroundColor(surface)
            setOnClickListener { accountNameDialog(null) }
        })
    }

    private fun accountMenu(account: Account) {
        AlertDialog.Builder(this)
            .setTitle(account.name)
            .setItems(arrayOf("Ubah nama", "Hapus akun")) { _, which ->
                if (which == 0) accountNameDialog(account) else {
                    AlertDialog.Builder(this)
                        .setTitle("Hapus ${account.name}?")
                        .setMessage("Tab dan sesi login profil ini dihapus dari aplikasi.")
                        .setPositiveButton("Hapus") { _, _ ->
                            webViews.remove(account.id)?.destroy()
                            db.deleteAccount(account.id)
                            if (currentAccountId == account.id) {
                                currentAccountId = -1
                                webContainer.removeAllViews()
                                db.accounts().firstOrNull()?.let { switchAccount(it) }
                            }
                            refreshAccountBar()
                        }
                        .setNegativeButton("Batal", null)
                        .show()
                }
            }
            .show()
    }

    private fun accountNameDialog(existing: Account?) {
        val field = input("Nama akun", existing?.name ?: "")
        AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Tambah akun" else "Ubah nama akun")
            .setView(field)
            .setPositiveButton("Simpan") { _, _ ->
                val name = field.text.toString().trim()
                if (name.isEmpty()) return@setPositiveButton
                if (existing == null) {
                    val id = db.addAccount(name)
                    refreshAccountBar()
                    switchAccount(Account(id, name))
                } else {
                    db.renameAccount(existing.id, name)
                    refreshAccountBar()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun switchAccount(account: Account) {
        currentAccountId = account.id
        val webView = webViews.getOrPut(account.id) { createWebView(account) }
        webContainer.removeAllViews()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webContainer.addView(
            webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        refreshAccountBar()
    }

    private fun createWebView(account: Account): WebView {
        val webView = WebView(this)
        // Isolasi sesi per akun lewat profil resmi AndroidX WebKit.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            WebViewCompat.setProfile(webView, "musehub_account_${account.id}")
        }
        CookieManager.getInstance().setAcceptCookie(true)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = true
            allowContentAccess = true
            setSupportMultipleWindows(false)
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                // Tautan non-http (mis. intent aplikasi lain) dibuka di luar WebView.
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}
                    return true
                }
                return false
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
                    val accept = params.acceptTypes.filter { it.isNotBlank() }
                    if (accept.isNotEmpty()) putExtra(Intent.EXTRA_MIME_TYPES, accept.toTypedArray())
                }
                return try {
                    @Suppress("DEPRECATION")
                    startActivityForResult(Intent.createChooser(intent, "Pilih file"), REQ_FILE)
                    true
                } catch (_: Exception) {
                    fileCallback = null
                    false
                }
            }
        }
        // Download hasil ke folder Download HP. Cookie TIDAK dilampirkan/dikirim keluar.
        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            try {
                val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                val request = DownloadManager.Request(Uri.parse(url)).apply {
                    setMimeType(mimeType)
                    addRequestHeader("User-Agent", userAgent)
                    setTitle(fileName)
                    setDescription("Mengunduh dari MuseHub")
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                }
                (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                toast("Mengunduh $fileName ke folder Download")
            } catch (e: Exception) {
                toast("Download gagal: ${e.message}")
            }
        }
        webView.loadUrl("https://muse.ai/")
        return webView
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQ_FILE -> {
                val uris: Array<Uri>? = if (resultCode == RESULT_OK) {
                    val clip = data?.clipData
                    when {
                        clip != null -> Array(clip.itemCount) { clip.getItemAt(it).uri }
                        data?.data != null -> arrayOf(data.data!!)
                        else -> null
                    }
                } else null
                fileCallback?.onReceiveValue(uris)
                fileCallback = null
            }
            REQ_EXPORT -> if (resultCode == RESULT_OK) data?.data?.let { exportJson(it) }
            REQ_IMPORT -> if (resultCode == RESULT_OK) data?.data?.let { importJson(it) }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val webView = webViews[currentAccountId]
        if (pageAccounts.visibility == View.VISIBLE && webView != null && webView.canGoBack()) {
            webView.goBack()
        } else {
            @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    // ================= Tab Grup Otomatis =================

    private fun buildGroupPage(): ScrollView {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 8, 32, 32)
        }
        col.addView(label("Penyedia API (resmi, key milik sendiri)"))
        providerSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("OpenAI-compatible", "Gemini REST")
            )
            setSelection(if (prefs.getString("provider", "openai") == "gemini") 1 else 0)
        }
        col.addView(providerSpinner)
        col.addView(label("Base URL (kosongkan = bawaan penyedia)"))
        baseUrlInput = input("https://api.openai.com/v1", prefs.getString("baseUrl", "") ?: "")
        col.addView(baseUrlInput)
        col.addView(label("Model"))
        modelInput = input("gpt-4o-mini / gemini-2.0-flash", prefs.getString("model", "") ?: "")
        col.addView(modelInput)
        col.addView(label("API key (tersimpan terenkripsi di HP ini)"))
        apiKeyInput = input("Isi API key sendiri", prefs.getString("apiKey", "") ?: "", password = true)
        col.addView(apiKeyInput)
        col.addView(actionButton("Simpan Pengaturan API") { saveApiSettings(); toast("Pengaturan tersimpan terenkripsi") })

        col.addView(label("Persona agen (ketuk untuk edit system prompt)"))
        db.personas().keys.forEach { name ->
            col.addView(actionButton("Edit prompt $name") { personaDialog(name) })
        }

        col.addView(label("Mode diskusi"))
        modeSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Estafet (Rumi → Boone → Muse)", "Review Flow (draf → kritik → revisi)", "Paralel (semua bersamaan)")
            )
        }
        col.addView(modeSpinner)
        col.addView(label("Batas putaran (keamanan biaya)"))
        roundsSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("1 putaran", "2 putaran", "3 putaran")
            )
        }
        col.addView(roundsSpinner)

        col.addView(label("Pertanyaan / topik untuk grup"))
        promptInput = input("Contoh: topik sejarah Pinisi untuk Shorts").apply {
            minLines = 3
            gravity = Gravity.TOP
        }
        col.addView(promptInput)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        runButton = actionButton("▶ Jalankan Grup") { runGroup() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        stopButton = Button(this).apply {
            text = "■ Stop"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#8E2F2F"))
            isEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                stopRequested = true
                runningApi?.cancel()
                setStatus("Menghentikan…")
            }
        }
        row.addView(runButton)
        row.addView(stopButton)
        col.addView(row)

        statusText = TextView(this).apply {
            setTextColor(textDim)
            setPadding(0, 16, 0, 8)
        }
        col.addView(statusText)
        outputText = TextView(this).apply {
            setTextColor(textMain)
            setBackgroundColor(surface)
            setPadding(24, 24, 24, 24)
            text = "Hasil diskusi grup muncul di sini."
        }
        col.addView(outputText)

        col.addView(label("Kirim hasil final ke tab akun Muse"))
        targetSpinner = Spinner(this)
        col.addView(targetSpinner)
        col.addView(actionButton("📋 Salin Hasil & Pindah ke Tab Muse") {
            if (finalResult.isBlank()) {
                toast("Belum ada hasil final")
                return@actionButton
            }
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("MuseHub", finalResult))
            val accounts = db.accounts()
            val target = accounts.getOrNull(targetSpinner.selectedItemPosition) ?: accounts.firstOrNull()
            if (target != null) {
                switchAccount(target)
                showPage(pageAccounts)
                toast("Hasil tersalin — tempel di chat ${target.name}")
            }
        })

        return ScrollView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            addView(col)
        }
    }

    private fun refreshTargetSpinner() {
        targetSpinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            db.accounts().map { it.name }
        )
    }

    private fun saveApiSettings() {
        prefs.edit()
            .putString("provider", if (providerSpinner.selectedItemPosition == 1) "gemini" else "openai")
            .putString("baseUrl", baseUrlInput.text.toString().trim())
            .putString("model", modelInput.text.toString().trim())
            .putString("apiKey", apiKeyInput.text.toString().trim())
            .apply()
    }

    private fun personaDialog(name: String) {
        val field = input("System prompt $name", db.personas()[name] ?: "").apply {
            minLines = 6
            gravity = Gravity.TOP
        }
        AlertDialog.Builder(this)
            .setTitle("System prompt $name")
            .setView(field)
            .setPositiveButton("Simpan") { _, _ ->
                db.savePersona(name, field.text.toString())
                toast("Prompt $name tersimpan")
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun setStatus(text: String) = handler.post { statusText.text = text }
    private fun appendOutput(text: String) = handler.post {
        outputText.text = (outputText.text.toString() + "\n\n" + text).trim()
    }

    private fun runGroup() {
        saveApiSettings()
        val apiKey = apiKeyInput.text.toString().trim()
        val model = modelInput.text.toString().trim()
        val question = promptInput.text.toString().trim()
        if (apiKey.isEmpty() || model.isEmpty()) {
            toast("Isi API key dan model dulu")
            return
        }
        if (question.isEmpty()) {
            toast("Isi pertanyaan/topik dulu")
            return
        }
        val provider = if (providerSpinner.selectedItemPosition == 1) "gemini" else "openai"
        val api = Api(provider, baseUrlInput.text.toString(), model, apiKey)
        runningApi = api
        stopRequested = false
        finalResult = ""
        runButton.isEnabled = false
        stopButton.isEnabled = true
        outputText.text = "Topik: $question"
        val mode = modeSpinner.selectedItemPosition
        val rounds = roundsSpinner.selectedItemPosition + 1
        val personas = db.personas()

        Executors.newSingleThreadExecutor().execute {
            try {
                val transcript = StringBuilder()
                var last = ""
                fun ask(name: String, userPrompt: String): String {
                    if (stopRequested) throw InterruptedException("Dibatalkan pengguna")
                    setStatus("✍️ $name sedang mengetik…")
                    val reply = api.chat(personas[name] ?: "", userPrompt)
                    appendOutput("— $name —\n$reply")
                    transcript.append("\n\n[$name]\n").append(reply)
                    return reply
                }
                when (mode) {
                    0 -> { // Estafet
                        var context = "Topik: $question"
                        repeat(rounds) {
                            for (name in personas.keys) {
                                last = ask(name, "$context\n\nLanjutkan sesuai peranmu, baca balasan sebelumnya.")
                                context = "Topik: $question\n\nDiskusi sejauh ini:$transcript"
                            }
                        }
                    }
                    1 -> { // Review Flow
                        var draft = ask("Rumi", "Topik: $question\n\nBuat bahan awal sesuai peranmu.")
                        draft = ask("Boone", "Topik: $question\n\nBahan Rumi:\n$draft\n\nUbah jadi draf siap produksi.")
                        repeat(rounds) {
                            last = ask("Muse", "Topik: $question\n\nDraf:\n$draft\n\nKritik dan perbaiki, keluarkan paket final.")
                            if (it < rounds - 1) {
                                draft = ask("Boone", "Topik: $question\n\nKritik Muse:\n$last\n\nRevisi drafmu sesuai kritik.")
                            }
                        }
                    }
                    else -> { // Paralel
                        val pool = Executors.newFixedThreadPool(personas.size)
                        val futures = personas.keys.map { name ->
                            pool.submit<String> {
                                setStatus("✍️ Semua agen sedang mengetik…")
                                val reply = api.chat(personas[name] ?: "", "Topik: $question\n\nJawab sesuai peranmu.")
                                appendOutput("— $name —\n$reply")
                                "[$name]\n$reply"
                            }
                        }
                        last = futures.joinToString("\n\n") { it.get() }
                        pool.shutdown()
                        if (rounds > 1) {
                            last = ask("Muse", "Topik: $question\n\nJawaban paralel:\n$last\n\nRingkas jadi paket final.")
                        }
                    }
                }
                finalResult = last
                db.addHistory(
                    listOf("Estafet", "Review Flow", "Paralel")[mode], question, transcript.toString().trim()
                )
                setStatus("Selesai. Hasil final siap disalin ke tab Muse.")
            } catch (e: InterruptedException) {
                setStatus("Dibatalkan.")
            } catch (e: Exception) {
                if (stopRequested) setStatus("Dibatalkan.")
                else setStatus("Gagal: ${e.message}")
            } finally {
                handler.post {
                    runButton.isEnabled = true
                    stopButton.isEnabled = false
                }
                runningApi = null
            }
        }
    }

    // ================= Riwayat & Backup =================

    private fun buildHistoryPage(): ScrollView {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 8, 32, 32)
        }
        col.addView(label("Backup lokal (JSON: akun, prompt, riwayat — tanpa cookie, tanpa API key)"))
        col.addView(actionButton("Ekspor JSON") {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
                putExtra(Intent.EXTRA_TITLE, "musehub-backup.json")
            }
            @Suppress("DEPRECATION") startActivityForResult(intent, REQ_EXPORT)
        })
        col.addView(actionButton("Impor JSON") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
            }
            @Suppress("DEPRECATION") startActivityForResult(intent, REQ_IMPORT)
        })
        col.addView(label("Riwayat grup otomatis"))
        historyList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(historyList)
        return ScrollView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            addView(col)
        }
    }

    private fun refreshHistory() {
        historyList.removeAllViews()
        val items = db.history()
        if (items.isEmpty()) {
            historyList.addView(TextView(this).apply {
                text = "Belum ada riwayat."
                setTextColor(textDim)
            })
            return
        }
        val fmt = SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID"))
        items.forEach { item ->
            historyList.addView(TextView(this).apply {
                text = "${fmt.format(Date(item.createdAt))} · ${item.mode}\n${item.prompt}"
                setTextColor(textMain)
                setBackgroundColor(surface)
                setPadding(24, 20, 24, 20)
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("${item.mode} — ${item.prompt.take(60)}")
                        .setMessage(item.result)
                        .setPositiveButton("Salin") { _, _ ->
                            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("MuseHub", item.result))
                            toast("Riwayat tersalin")
                        }
                        .setNegativeButton("Tutup", null)
                        .show()
                }
            })
            historyList.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 16)
            })
        }
    }

    private fun exportJson(uri: Uri) {
        try {
            val root = JSONObject().apply {
                put("app", "MuseHub")
                put("version", 1)
                put("accounts", JSONArray(db.accounts().map { it.name }))
                put("personas", JSONObject(db.personas() as Map<*, *>))
                put("history", JSONArray().apply {
                    db.history().forEach { h ->
                        put(JSONObject().apply {
                            put("createdAt", h.createdAt); put("mode", h.mode)
                            put("prompt", h.prompt); put("result", h.result)
                        })
                    }
                })
            }
            contentResolver.openOutputStream(uri)?.use {
                it.write(root.toString(2).toByteArray(Charsets.UTF_8))
            }
            toast("Backup JSON tersimpan (tanpa cookie & API key)")
        } catch (e: Exception) {
            toast("Ekspor gagal: ${e.message}")
        }
    }

    private fun importJson(uri: Uri) {
        try {
            val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: throw RuntimeException("File kosong")
            val root = JSONObject(text)
            val accounts = mutableListOf<String>()
            root.optJSONArray("accounts")?.let { arr ->
                for (i in 0 until arr.length()) accounts += arr.getString(i)
            }
            val personas = LinkedHashMap<String, String>()
            root.optJSONObject("personas")?.let { obj ->
                obj.keys().forEach { k -> personas[k] = obj.getString(k) }
            }
            val history = mutableListOf<HistoryItem>()
            root.optJSONArray("history")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val h = arr.getJSONObject(i)
                    history += HistoryItem(
                        0, h.optLong("createdAt"), h.optString("mode"),
                        h.optString("prompt"), h.optString("result")
                    )
                }
            }
            if (accounts.isEmpty()) accounts += listOf("Rumi", "Boone", "Muse")
            if (personas.isEmpty()) personas.putAll(Db.DEFAULT_PERSONAS)
            db.replaceAll(accounts, personas, history)
            webViews.values.forEach { it.destroy() }
            webViews.clear()
            currentAccountId = -1
            refreshAccountBar()
            db.accounts().firstOrNull()?.let { switchAccount(it) }
            refreshHistory()
            toast("Impor selesai")
        } catch (e: Exception) {
            toast("Impor gagal: ${e.message}")
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    companion object {
        private const val REQ_FILE = 1001
        private const val REQ_EXPORT = 1002
        private const val REQ_IMPORT = 1003
    }
}
