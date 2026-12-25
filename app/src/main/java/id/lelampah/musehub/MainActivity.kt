package id.lelampah.musehub

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaRecorder
import android.content.pm.PackageManager
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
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

    // Latar hitam ala WA dark: hitam kehijauan, teks terang, aksen hijau WA.
    private val bg = Color.parseColor("#0B141A")
    private val surface = Color.parseColor("#1F2C34")
    private val accent = Color.parseColor("#00A884")
    private val bubbleOwn = Color.parseColor("#005C4B")
    private val bubbleOther = Color.parseColor("#1F2C34")
    private val textMain = Color.parseColor("#E9EDEF")
    private val textDim = Color.parseColor("#8696A0")
    private val separator = Color.parseColor("#2A3942")

    private fun rounded(color: Int, radius: Float = 36f, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(color)
            if (stroke != null) setStroke(2, stroke)
        }
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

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
    private lateinit var sourceSpinner: Spinner
    private lateinit var pinInput: EditText
    private lateinit var markasStatus: TextView
    private var runningMarkas: Markas? = null
    @Volatile private var lastMarkasId: Long = 0
    private lateinit var providerSpinner: Spinner
    private lateinit var baseUrlInput: EditText
    private lateinit var modelInput: EditText
    private lateinit var apiKeyInput: EditText
    private lateinit var modeSpinner: Spinner
    private lateinit var roundsSpinner: Spinner
    private lateinit var targetSpinner: Spinner
    private lateinit var promptInput: EditText
    private lateinit var statusText: TextView
    private lateinit var chatBox: LinearLayout
    private lateinit var quoteBar: TextView
    private lateinit var planText: TextView
    private val agentStatusViews = mutableMapOf<String, TextView>()
    private val typingViews = mutableMapOf<String, View>()
    private var msgSeq = 0
    private var pendingQuote: ChatMsg? = null
    private var lastAgentMsg: ChatMsg? = null
    private var userMetaView: TextView? = null
    private val agentChecks = mutableMapOf<String, CheckBox>()
    private lateinit var agentPanelBox: LinearLayout
    private lateinit var agentCheckBox: LinearLayout
    private lateinit var personaBox: LinearLayout
    private lateinit var groupListBox: LinearLayout
    private lateinit var attachLabel: TextView
    private var activeGroupName: String = "Grup Utama"
    private var pendingPhotoGroup: String? = null
    private var pendingAttachKind: String? = null
    private var pendingAttachName: String = ""
    private var pendingAttachUri: Uri? = null
    private var pendingAttachFile: File? = null
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private lateinit var groupNameText: TextView
    @Volatile private var turnCounter = 0
    @Volatile private var turnLimit = 0

    private data class ChatMsg(
        val id: Int, val sender: String, val text: String,
        val quoteSender: String?, val quoteText: String?,
        val own: Boolean, val time: String,
        val reactions: MutableSet<String> = mutableSetOf()
    )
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
    private val navButtons = mutableListOf<Pair<Button, View>>()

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
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#111B21"))
            setPadding(dp(20), dp(14), dp(20), dp(10))
            addView(TextView(this@MainActivity).apply {
                text = "MuseHub"; textSize = 30f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(textMain)
            })
            addView(TextView(this@MainActivity).apply {
                text = "Multi-akun Muse  •  Grup aman"
                textSize = 13f; setTextColor(textDim)
            })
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
            setBackgroundColor(Color.parseColor("#111B21"))
            setPadding(dp(8), dp(4), dp(8), dp(8))
        }
        fun navButton(label: String, page: View): Button = Button(this).apply {
            text = label; textSize = 13f; isAllCaps = false
            setTextColor(textDim); background = rounded(Color.TRANSPARENT, 28f)
            layoutParams = LinearLayout.LayoutParams(0, dp(52), 1f)
            setOnClickListener { showPage(page) }
            navButtons += this to page
        }
        nav.addView(navButton("💬  Akun", pageAccounts))
        nav.addView(navButton("👥  Grup", pageGroup))
        nav.addView(navButton("🕘  Riwayat", pageHistory))
        root.addView(nav)

        setContentView(root)
        refreshAccountBar()
        showPage(pageAccounts)
        db.accounts().firstOrNull()?.let { switchAccount(it) }
    }

    private fun showPage(page: View) {
        navButtons.forEach { (btn, p) ->
            btn.setTextColor(if (p === page) accent else textDim)
            btn.typeface = if (p === page) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        pageAccounts.visibility = if (page === pageAccounts) View.VISIBLE else View.GONE
        pageGroup.visibility = if (page === pageGroup) View.VISIBLE else View.GONE
        pageHistory.visibility = if (page === pageHistory) View.VISIBLE else View.GONE
        if (page === pageHistory) refreshHistory()
        if (page === pageGroup) refreshTargetSpinner()
    }

    private fun label(text: String): TextView = TextView(this).apply {
        this.text = text.uppercase(Locale("id", "ID"))
        setTextColor(textDim); textSize = 12f; typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(4), dp(18), 0, dp(6))
    }

    private fun input(hint: String, value: String = "", password: Boolean = false): EditText =
        EditText(this).apply {
            this.hint = hint
            setText(value)
            setTextColor(textMain)
            setHintTextColor(textDim)
            background = rounded(surface, 28f, separator)
            setPadding(dp(16), dp(13), dp(16), dp(13))
            textSize = 16f
            if (password) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }

    private fun actionButton(text: String, onClick: () -> Unit): Button = Button(this).apply {
        this.text = text; isAllCaps = false; textSize = 16f
        setTextColor(Color.WHITE); background = rounded(accent, 999f)
        minHeight = dp(52)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) }
        setOnClickListener { onClick() }
    }

    private fun secondaryButton(text: String, onClick: () -> Unit): Button = Button(this).apply {
        this.text = text; isAllCaps = false; textSize = 15f
        setTextColor(accent); background = rounded(surface, 999f, separator)
        minHeight = dp(48)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) }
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
        accountBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(10), dp(8), dp(10), dp(8)) }
        page.addView(HorizontalScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#111B21"))
            addView(accountBar)
        })

        warnText = TextView(this).apply {
            setTextColor(Color.parseColor("#B25000"))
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
            setBackgroundColor(Color.parseColor("#111B21"))
            setPadding(dp(8), dp(2), dp(8), dp(6))
        }
        fun tool(label: String, fn: (WebView) -> Unit) = Button(this).apply {
            text = label; isAllCaps = false; textSize = 15f
            setTextColor(accent); background = rounded(Color.TRANSPARENT, 28f)
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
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
                text = "●  " + account.name; isAllCaps = false; textSize = 15f
                typeface = if (account.id == currentAccountId) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (account.id == currentAccountId) Color.WHITE else textMain)
                background = rounded(if (account.id == currentAccountId) accent else bubbleOther, 999f)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)
                ).apply { rightMargin = dp(8) }
                setOnClickListener { switchAccount(account) }
                setOnLongClickListener { accountMenu(account); true }
            })
        }
        accountBar.addView(Button(this).apply {
            text = "+ Akun"; isAllCaps = false; textSize = 15f
            setTextColor(accent); background = rounded(surface, 999f, separator)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)
            )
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
            REQ_GROUP_PHOTO -> if (resultCode == RESULT_OK) data?.data?.let { uri ->
                val groupName = pendingPhotoGroup
                pendingPhotoGroup = null
                if (groupName != null) {
                    try {
                        val dest = File(
                            filesDir,
                            "group-photo-" + groupName.replace(Regex("[^A-Za-z0-9]"), "_") + ".jpg"
                        )
                        contentResolver.openInputStream(uri)?.use { input ->
                            dest.outputStream().use { input.copyTo(it) }
                        }
                        val groups = loadWaGroups()
                        groups.firstOrNull { it.name == groupName }?.photo = dest.absolutePath
                        saveWaGroups(groups); refreshGroupList()
                        toast("Foto grup $groupName diganti")
                    } catch (e: Exception) {
                        toast("Ganti foto gagal: ${e.message}")
                    }
                }
            }
            REQ_ATTACH_IMAGE -> if (resultCode == RESULT_OK) data?.data?.let {
                setAttachment("image", "gambar.jpg", it, null)
            }
            REQ_ATTACH_DOC -> if (resultCode == RESULT_OK) data?.data?.let {
                setAttachment("doc", it.lastPathSegment ?: "dokumen", it, null)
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
            setPadding(dp(16), dp(12), dp(16), dp(32))
        }

        // Panel status agen + commander (pola aman dari repo multi-agent:
        // review berurutan, relay berbatas giliran, pemilik + tenggat jelas).
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(surface, 44f, separator)
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        panel.addView(TextView(this).apply {
            text = "Grup Otomatis"; textSize = 21f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(textMain)
        })
        panel.addView(TextView(this).apply {
            text = "Relay berurutan • review • commander membagi tugas. " +
                "Tanpa cookie, tanpa proxy, tanpa akun tambahan."
            textSize = 13f; setTextColor(textDim); setPadding(0, dp(4), 0, dp(10))
        })
        panel.addView(TextView(this).apply {
            text = "DAFTAR GRUP"; textSize = 11f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(textDim); setPadding(0, dp(4), 0, dp(4))
        })
        groupListBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(groupListBox)
        panel.addView(actionButton("+ Buat Grup") { createGroupDialog() })
        panel.addView(TextView(this).apply {
            text = "Ketuk grup untuk membuka, tekan lama untuk kelola. Anda admin grup."
            textSize = 12f; setTextColor(textDim); setPadding(0, dp(6), 0, dp(8))
        })
        agentPanelBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(agentPanelBox)
        planText = TextView(this).apply {
            text = "Rencana commander: 1) Rumi riset → 2) Boone produksi → " +
                "3) Muse review final. Batas 1–3 putaran, Stop kapan saja."
            textSize = 13f; setTextColor(textDim)
            background = rounded(bg, 28f)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        panel.addView(planText)
        panel.addView(TextView(this).apply {
            text = "AGEN AKTIF DI GRUP INI"; textSize = 11f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(textDim)
            setPadding(0, dp(14), 0, dp(2))
        })
        agentCheckBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(agentCheckBox)
        val memberRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        memberRow.addView(actionButton("+ Tambah Anggota") { memberDialog(null) }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(52), 1f).apply { rightMargin = dp(6) }
        })
        memberRow.addView(secondaryButton("Kelola Anggota") { manageMembersDialog() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(52), 1f).apply { leftMargin = dp(6) }
        })
        panel.addView(memberRow)
        panel.addView(TextView(this).apply {
            text = "Default 3 anggota: Rumi, Boone, Muse. Anggota tambahan adalah " +
                "persona lokal untuk Grup API sendiri; room Markas tetap Rumi, Boone, Muse."
            textSize = 12f; setTextColor(textDim); setPadding(0, dp(6), 0, 0)
        })
        groupNameText = TextView(this).apply {
            text = "Grup: Grup Utama"
            textSize = 13f; setTextColor(textDim)
        }
        panel.addView(groupNameText)
        val groupRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        groupRow.addView(secondaryButton("Simpan Grup") { saveGroupDialog() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(6) }
        })
        groupRow.addView(secondaryButton("Muat Grup") { loadGroupDialog() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { leftMargin = dp(6) }
        })
        panel.addView(groupRow)
        col.addView(panel)

        // Area chat gelembung ala iMessage
        chatBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(14), 0, dp(4))
        }
        col.addView(chatBox)
        col.addView(TextView(this).apply {
            text = "Ketuk gelembung untuk reaksi ❤️ 👍 😂 • balas kutip • salin"
            textSize = 12f; setTextColor(textDim); gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(6))
        })

        col.addView(label("Sumber grup"))
        sourceSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf(
                    "Grup Markas — tanpa API key (Rumi, Boone, Muse)",
                    "Grup API sendiri — opsional, pakai API key"
                )
            )
            background = rounded(surface, 28f, separator)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        col.addView(sourceSpinner)
        col.addView(label("PIN Markas (sekali, tidak disimpan)"))
        pinInput = input(
            if (prefs.getString("markasToken", "").isNullOrBlank())
                "Isi PIN Markas kamu" else "Sudah terhubung — PIN hanya bila sesi habis",
            "", password = true
        ).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or
                InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        col.addView(pinInput)
        markasStatus = TextView(this).apply {
            text = if (prefs.getString("markasToken", "").isNullOrBlank())
                "Belum terhubung ke Markas. Isi PIN lalu Kirim ke Grup."
            else "Terhubung ke Markas ✓ Balasan Rumi, Boone, Muse tampil di sini."
            textSize = 13f; setTextColor(textDim); setPadding(dp(4), dp(6), dp(4), 0)
        }
        col.addView(markasStatus)
        col.addView(secondaryButton("Muat Balasan Room Markas") { loadMarkasRecent() })

        col.addView(label("Mode diskusi (Grup API sendiri)"))
        modeSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf(
                    "Estafet relay (Rumi → Boone → Muse)",
                    "Review berurutan (draf → kritik → revisi)",
                    "Broadcast (satu topik ke semua agen aktif)",
                    "Commander (bagi tugas → relay → review final)"
                )
            )
            background = rounded(surface, 28f, separator)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        col.addView(modeSpinner)
        col.addView(label("Batas putaran (keamanan biaya)"))
        roundsSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("1 putaran", "2 putaran", "3 putaran")
            )
            background = rounded(surface, 28f, separator)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        col.addView(roundsSpinner)

        quoteBar = TextView(this).apply {
            visibility = View.GONE
            textSize = 13f; setTextColor(accent)
            background = rounded(surface, 28f, separator)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
            setOnClickListener {
                pendingQuote = null; visibility = View.GONE
            }
        }
        col.addView(quoteBar)

        val attachRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        attachRow.addView(secondaryButton("📷 Gambar") { pickAttachment("image") }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(4) }
        })
        attachRow.addView(secondaryButton("🎤 Suara") { toggleVoiceRecord() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                leftMargin = dp(4); rightMargin = dp(4)
            }
        })
        attachRow.addView(secondaryButton("📄 Dokumen") { pickAttachment("doc") }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { leftMargin = dp(4) }
        })
        col.addView(attachRow)
        attachLabel = TextView(this).apply {
            text = "Tanpa lampiran"; textSize = 12f; setTextColor(textDim)
            setPadding(dp(4), dp(4), dp(4), 0)
            setOnClickListener { clearAttachment() }
        }
        col.addView(attachLabel)
        col.addView(label("Pertanyaan / topik untuk grup"))
        promptInput = input("Topik untuk grup…").apply {
            minLines = 2; gravity = Gravity.TOP
            background = rounded(surface, 44f, separator)
        }
        col.addView(promptInput)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        runButton = actionButton("↑  Kirim ke Grup") { runGroup() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(52), 2f).apply { rightMargin = dp(8) }
        }
        stopButton = Button(this).apply {
            text = "■ Stop"; isAllCaps = false; textSize = 15f
            setTextColor(Color.WHITE); background = rounded(Color.parseColor("#FF3B30"), 999f)
            isEnabled = false; alpha = 0.4f
            layoutParams = LinearLayout.LayoutParams(0, dp(52), 1f)
            setOnClickListener {
                stopRequested = true
                runningApi?.cancel()
                runningMarkas?.cancel()
                setStatus("Menghentikan…")
            }
        }
        row.addView(runButton)
        row.addView(stopButton)
        col.addView(row)

        statusText = TextView(this).apply {
            setTextColor(textDim); textSize = 13f; gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(4))
        }
        col.addView(statusText)

        col.addView(label("Kirim hasil final ke tab akun Muse"))
        targetSpinner = Spinner(this).apply {
            background = rounded(surface, 28f, separator)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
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

        col.addView(label("Penyedia API — opsional (key milik sendiri)"))
        providerSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("OpenAI-compatible", "Gemini REST")
            )
            setSelection(if (prefs.getString("provider", "openai") == "gemini") 1 else 0)
            background = rounded(surface, 28f, separator)
            setPadding(dp(14), dp(10), dp(14), dp(10))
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
        col.addView(secondaryButton("Simpan Pengaturan API") {
            saveApiSettings(); toast("Pengaturan tersimpan terenkripsi")
        })

        col.addView(label("Persona anggota (ketuk untuk edit system prompt)"))
        personaBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(personaBox)
        refreshGroupMembers()

        return ScrollView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(bg)
            addView(col)
        }
    }


    // ================= Grup ala WA =================
    // Daftar grup lokal: nama, foto (emoji/file galeri), anggota, admin Anda.
    // Pesan gelembung, balas kutip, reaksi, centang sudah ada di area chat.

    private data class WaGroup(
        val name: String, var photo: String, val members: MutableList<String>
    )

    private fun loadWaGroups(): MutableList<WaGroup> {
        val raw = groupPrefs().getString("wa_groups", null)
        if (raw.isNullOrBlank()) {
            return mutableListOf(WaGroup("Grup Utama", "👥", mutableListOf("Rumi", "Boone", "Muse")))
        }
        val arr = JSONArray(raw)
        val out = mutableListOf<WaGroup>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val members = mutableListOf<String>()
            val ma = o.optJSONArray("members") ?: JSONArray()
            for (j in 0 until ma.length()) members += ma.getString(j)
            out += WaGroup(o.optString("name"), o.optString("photo", "👥"), members)
        }
        return out.ifEmpty {
            mutableListOf(WaGroup("Grup Utama", "👥", mutableListOf("Rumi", "Boone", "Muse")))
        }
    }

    private fun saveWaGroups(groups: List<WaGroup>) {
        val arr = JSONArray()
        groups.forEach { g ->
            arr.put(JSONObject().apply {
                put("name", g.name); put("photo", g.photo)
                put("members", JSONArray(g.members)); put("admin", "Anda")
            })
        }
        groupPrefs().edit().putString("wa_groups", arr.toString()).apply()
    }

    private fun refreshGroupList() {
        if (!::groupListBox.isInitialized) return
        groupListBox.removeAllViews()
        loadWaGroups().forEach { g ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = rounded(
                    if (g.name == activeGroupName) Color.parseColor("#0A3328") else surface,
                    36f, separator
                )
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener { openWaGroup(g) }
                setOnLongClickListener { manageWaGroup(g); true }
            }
            val photoFile = File(g.photo)
            if (g.photo.startsWith("/") && photoFile.exists()) {
                row.addView(ImageView(this).apply {
                    setImageBitmap(BitmapFactory.decodeFile(g.photo))
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
                })
            } else {
                row.addView(TextView(this).apply {
                    text = g.photo.ifBlank { "👥" }; textSize = 24f; gravity = Gravity.CENTER
                    background = rounded(Color.parseColor("#005C4B"), 999f)
                    layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
                })
            }
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                ).apply { leftMargin = dp(12) }
            }
            texts.addView(TextView(this).apply {
                text = g.name; textSize = 17f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(textMain)
            })
            texts.addView(TextView(this).apply {
                text = "Anda (admin), " + g.members.joinToString(", ")
                textSize = 13f; setTextColor(textDim)
            })
            row.addView(texts)
            groupListBox.addView(row)
        }
    }

    private fun openWaGroup(g: WaGroup) {
        activeGroupName = g.name
        agentChecks.forEach { (name, cb) -> cb.isChecked = name in g.members }
        if (::groupNameText.isInitialized) {
            groupNameText.text = "Grup aktif: ${g.name} • Admin: Anda • " +
                g.members.joinToString(", ")
        }
        refreshGroupList()
        toast("Grup ${g.name} dibuka")
    }

    private fun createGroupDialog() {
        val personas = db.personas().keys.toList()
        val nameField = input("Nama grup, mis. Grup Sejarah")
        val photoField = input("Foto grup: emoji, mis. 🌙", "👥")
        val checks = personas.map { name ->
            CheckBox(this).apply {
                text = name; isChecked = name in listOf("Rumi", "Boone", "Muse")
                textSize = 15f; setTextColor(textMain)
            }
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(nameField); addView(photoField)
            addView(TextView(this@MainActivity).apply {
                text = "Pilih anggota (Anda otomatis admin):"
                textSize = 13f; setTextColor(textDim); setPadding(0, dp(10), 0, dp(2))
            })
            checks.forEach { addView(it) }
        }
        AlertDialog.Builder(this).setTitle("Buat grup").setView(box)
            .setPositiveButton("Buat") { _, _ ->
                val name = nameField.text.toString().trim()
                val members = personas.filterIndexed { i, _ -> checks[i].isChecked }
                if (name.isEmpty() || members.isEmpty()) {
                    toast("Nama grup dan minimal 1 anggota wajib"); return@setPositiveButton
                }
                val groups = loadWaGroups()
                if (groups.any { it.name == name }) {
                    toast("Grup $name sudah ada"); return@setPositiveButton
                }
                val g = WaGroup(
                    name, photoField.text.toString().trim().ifBlank { "👥" },
                    members.toMutableList()
                )
                groups += g
                saveWaGroups(groups)
                openWaGroup(g)
                toast("Grup $name dibuat, Anda admin")
            }
            .setNegativeButton("Batal", null).show()
    }

    private fun manageWaGroup(g: WaGroup) {
        AlertDialog.Builder(this).setTitle("${g.name} • Admin: Anda")
            .setItems(
                arrayOf(
                    "Buka grup", "Ubah nama & foto emoji", "Ganti foto dari galeri",
                    "Tambah anggota", "Keluarkan anggota", "Hapus grup"
                )
            ) { _, which ->
                when (which) {
                    0 -> openWaGroup(g)
                    1 -> {
                        val nameField = input("Nama grup", g.name)
                        val photoField = input(
                            "Foto emoji", if (g.photo.startsWith("/")) "👥" else g.photo
                        )
                        val box = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(20), dp(8), dp(20), 0)
                            addView(nameField); addView(photoField)
                        }
                        AlertDialog.Builder(this).setTitle("Ubah grup").setView(box)
                            .setPositiveButton("Simpan") { _, _ ->
                                val groups = loadWaGroups()
                                val target = groups.firstOrNull { it.name == g.name }
                                val newName = nameField.text.toString().trim()
                                if (target != null && newName.isNotEmpty()) {
                                    val old = target.name
                                    val renamed = WaGroup(
                                        newName,
                                        photoField.text.toString().trim().ifBlank { "👥" },
                                        target.members
                                    )
                                    groups[groups.indexOf(target)] = renamed
                                    if (activeGroupName == old) activeGroupName = newName
                                    saveWaGroups(groups); refreshGroupList()
                                    toast("Grup diubah jadi $newName")
                                }
                            }.setNegativeButton("Batal", null).show()
                    }
                    2 -> {
                        pendingPhotoGroup = g.name
                        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE); type = "image/*"
                        }
                        @Suppress("DEPRECATION")
                        startActivityForResult(
                            Intent.createChooser(intent, "Pilih foto grup"), REQ_GROUP_PHOTO
                        )
                    }
                    3 -> {
                        val candidates = db.personas().keys.filter { it !in g.members }
                        if (candidates.isEmpty()) {
                            toast("Semua anggota sudah di grup ini. Tambah persona dulu.")
                        } else {
                            AlertDialog.Builder(this).setTitle("Tambah anggota")
                                .setItems(candidates.toTypedArray()) { _, i ->
                                    val groups = loadWaGroups()
                                    groups.firstOrNull { it.name == g.name }
                                        ?.members?.add(candidates[i])
                                    saveWaGroups(groups); refreshGroupList()
                                    toast("${candidates[i]} ditambahkan ke ${g.name}")
                                }.show()
                        }
                    }
                    4 -> {
                        if (g.members.size <= 1) {
                            toast("Grup wajib punya minimal 1 anggota")
                        } else {
                            AlertDialog.Builder(this).setTitle("Keluarkan anggota")
                                .setItems(g.members.toTypedArray()) { _, i ->
                                    val groups = loadWaGroups()
                                    groups.firstOrNull { it.name == g.name }
                                        ?.members?.remove(g.members[i])
                                    saveWaGroups(groups); refreshGroupList()
                                    toast("${g.members[i]} dikeluarkan dari ${g.name}")
                                }.show()
                        }
                    }
                    else -> {
                        val groups = loadWaGroups()
                        if (groups.size <= 1) {
                            toast("Minimal 1 grup harus ada")
                        } else {
                            AlertDialog.Builder(this).setTitle("Hapus grup ${g.name}?")
                                .setPositiveButton("Hapus") { _, _ ->
                                    groups.removeAll { it.name == g.name }
                                    saveWaGroups(groups)
                                    if (activeGroupName == g.name) {
                                        activeGroupName = groups.first().name
                                    }
                                    refreshGroupList()
                                    toast("Grup ${g.name} dihapus")
                                }.setNegativeButton("Batal", null).show()
                        }
                    }
                }
            }
            .setNegativeButton("Tutup", null).show()
    }

    // Lampiran chat: gambar & suara dikirim ke Markas, dokumen dicatat namanya
    // (server Markas hanya menerima gambar/suara, maks ±400KB).
    private fun pickAttachment(kind: String) {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = if (kind == "image") "image/*" else "*/*"
        }
        @Suppress("DEPRECATION")
        startActivityForResult(
            Intent.createChooser(intent, "Pilih lampiran"),
            if (kind == "image") REQ_ATTACH_IMAGE else REQ_ATTACH_DOC
        )
    }

    private fun setAttachment(kind: String, name: String, uri: Uri?, file: File?) {
        pendingAttachKind = kind; pendingAttachName = name
        pendingAttachUri = uri; pendingAttachFile = file
        if (::attachLabel.isInitialized) {
            attachLabel.text = "📎 $name (ketuk untuk batal)"
        }
    }

    private fun clearAttachment() {
        pendingAttachKind = null; pendingAttachName = ""
        pendingAttachUri = null; pendingAttachFile = null
        if (::attachLabel.isInitialized) attachLabel.text = "Tanpa lampiran"
    }

    private fun toggleVoiceRecord() {
        if (recorder != null) {
            try { recorder?.stop() } catch (_: Exception) {}
            recorder?.release(); recorder = null
            recordingFile?.let { setAttachment("audio", it.name, null, it) }
            toast("Pesan suara siap dikirim")
            return
        }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(android.Manifest.permission.RECORD_AUDIO), REQ_MIC
            )
            toast("Izinkan mikrofon, lalu ketuk Suara lagi")
            return
        }
        val file = File(cacheDir, "suara-${System.currentTimeMillis()}.m4a")
        try {
            @Suppress("DEPRECATION")
            recorder = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(64000)
                setAudioSamplingRate(44100)
                setOutputFile(file.absolutePath)
                prepare(); start()
            }
            recordingFile = file
            if (::attachLabel.isInitialized) {
                attachLabel.text = "🎤 Merekam… ketuk Suara lagi untuk berhenti"
            }
        } catch (e: Exception) {
            recorder = null
            toast("Rekam gagal: ${e.message}")
        }
    }

    /** Base64 lampiran siap kirim Markas, atau null bila dokumen/terlalu besar. */
    private fun attachmentBase64(): Triple<String, String, String>? {
        val kind = pendingAttachKind ?: return null
        if (kind == "doc") return null
        val bytes: ByteArray = when (kind) {
            "image" -> {
                val uri = pendingAttachUri ?: return null
                val bmp = contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it)
                } ?: return null
                val scale = minOf(1f, 1024f / maxOf(bmp.width, bmp.height))
                val scaled = if (scale < 1f) Bitmap.createScaledBitmap(
                    bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true
                ) else bmp
                var quality = 80
                var out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                while (out.size() > 380_000 && quality > 30) {
                    quality -= 15; out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                }
                if (out.size() > 400_000) return null
                out.toByteArray()
            }
            else -> {
                val file = pendingAttachFile ?: return null
                if (!file.exists() || file.length() > 400_000) return null
                file.readBytes()
            }
        }
        val mime = if (kind == "image") "image/jpeg" else "audio/mp4"
        return Triple(kind, mime, Base64.encodeToString(bytes, Base64.NO_WRAP))
    }

    // Preset grup lokal (nama, agen aktif, mode, putaran) — tanpa cookie/API key.
    private fun groupPrefs() = getSharedPreferences("musehub_groups", Context.MODE_PRIVATE)

    private fun selectedAgents(): List<String> =
        db.personas().keys.filter { agentChecks[it]?.isChecked == true }

    /** Bangun ulang panel, centang, dan tombol persona dari daftar anggota lokal. */
    private fun refreshGroupMembers() {
        if (!::agentPanelBox.isInitialized) return
        val personas = db.personas()
        val wasChecked = agentChecks.filterValues { it.isChecked }.keys.toSet()
        agentPanelBox.removeAllViews()
        agentCheckBox.removeAllViews()
        agentChecks.clear()
        agentStatusViews.clear()
        val roles = mapOf(
            "Rumi" to "Riset & hook", "Boone" to "Naskah & visual",
            "Muse" to "Commander & QC"
        )
        personas.keys.forEach { name ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(5), 0, dp(5))
            }
            row.addView(TextView(this).apply {
                text = "●"; textSize = 13f; setTextColor(Color.parseColor("#34C759"))
            })
            row.addView(TextView(this).apply {
                text = "  $name"; textSize = 16f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(agentColor(name))
                layoutParams = LinearLayout.LayoutParams(dp(110), ViewGroup.LayoutParams.WRAP_CONTENT)
            })
            row.addView(TextView(this).apply {
                text = roles[name] ?: "Anggota persona"; textSize = 13f; setTextColor(textDim)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val st = TextView(this).apply {
                text = "Siap"; textSize = 13f; setTextColor(textDim)
            }
            agentStatusViews[name] = st
            row.addView(st)
            agentPanelBox.addView(row)

            val cb = CheckBox(this).apply {
                text = name; textSize = 15f; setTextColor(textMain)
                isChecked = wasChecked.isEmpty() || name in wasChecked
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(48)
                )
            }
            agentChecks[name] = cb
            agentCheckBox.addView(cb)
        }
        if (::personaBox.isInitialized) {
            personaBox.removeAllViews()
            personas.keys.forEach { name ->
                personaBox.addView(secondaryButton("Edit prompt $name") { personaDialog(name) })
            }
        }
        if (::groupNameText.isInitialized) {
            groupNameText.text = "Grup aktif: $activeGroupName • Admin: Anda • " +
                personas.keys.joinToString(", ")
        }
        refreshGroupList()
    }

    /** Tambah anggota baru (existing=null) atau ubah nama + prompt anggota. */
    private fun memberDialog(existing: String?) {
        val nameField = input("Nama anggota, mis. Sari", existing ?: "")
        val promptField = input(
            "Peran / system prompt anggota",
            if (existing != null) db.personas()[existing] ?: ""
            else "Kamu anggota grup. Bantu diskusi sesuai peranmu. Bahasa Indonesia."
        ).apply { minLines = 4; gravity = Gravity.TOP }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(nameField)
            addView(promptField)
        }
        AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Tambah anggota grup" else "Ubah anggota $existing")
            .setView(box)
            .setPositiveButton("Simpan") { _, _ ->
                val name = nameField.text.toString().trim()
                val prompt = promptField.text.toString().trim()
                if (name.isEmpty() || prompt.isEmpty()) {
                    toast("Nama dan peran anggota wajib diisi"); return@setPositiveButton
                }
                if (name != existing && db.personas().containsKey(name)) {
                    toast("Anggota $name sudah ada"); return@setPositiveButton
                }
                if (existing == null) db.savePersona(name, prompt)
                else db.renamePersona(existing, name, prompt)
                refreshGroupMembers()
                toast("Anggota $name tersimpan")
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun manageMembersDialog() {
        val names = db.personas().keys.toList()
        if (names.isEmpty()) { toast("Belum ada anggota"); return }
        AlertDialog.Builder(this).setTitle("Kelola anggota grup")
            .setItems(names.toTypedArray()) { _, which ->
                val name = names[which]
                AlertDialog.Builder(this).setTitle(name)
                    .setItems(arrayOf("Ubah nama & peran", "Hapus anggota")) { _, action ->
                        if (action == 0) memberDialog(name) else {
                            if (db.personas().size <= 1) {
                                toast("Grup wajib punya minimal 1 anggota")
                            } else {
                                AlertDialog.Builder(this)
                                    .setTitle("Hapus anggota $name?")
                                    .setMessage("Persona $name dihapus dari HP ini.")
                                    .setPositiveButton("Hapus") { _, _ ->
                                        db.deletePersona(name)
                                        refreshGroupMembers()
                                        toast("Anggota $name dihapus")
                                    }
                                    .setNegativeButton("Batal", null).show()
                            }
                        }
                    }.show()
            }
            .setNegativeButton("Tutup", null).show()
    }

    private fun saveGroupDialog() {
        if (selectedAgents().isEmpty()) { toast("Pilih minimal 1 agen aktif"); return }
        val field = input("Nama grup, mis. Grup Sejarah")
        AlertDialog.Builder(this).setTitle("Simpan grup").setView(field)
            .setPositiveButton("Simpan") { _, _ ->
                val name = field.text.toString().trim()
                if (name.isEmpty()) return@setPositiveButton
                val all = JSONObject(groupPrefs().getString("groups", "{}") ?: "{}")
                all.put(name, JSONObject().apply {
                    put("agents", JSONArray(selectedAgents()))
                    put("mode", modeSpinner.selectedItemPosition)
                    put("rounds", roundsSpinner.selectedItemPosition)
                })
                groupPrefs().edit().putString("groups", all.toString()).apply()
                groupNameText.text = "Grup: $name (${selectedAgents().joinToString(", ")})"
                toast("Grup $name tersimpan di HP ini")
            }.setNegativeButton("Batal", null).show()
    }

    private fun loadGroupDialog() {
        val all = JSONObject(groupPrefs().getString("groups", "{}") ?: "{}")
        val names = all.keys().asSequence().toList()
        if (names.isEmpty()) { toast("Belum ada grup tersimpan"); return }
        AlertDialog.Builder(this).setTitle("Muat grup")
            .setItems(names.toTypedArray()) { _, which ->
                val name = names[which]
                val g = all.getJSONObject(name)
                val agents = g.optJSONArray("agents")
                val active = mutableSetOf<String>()
                if (agents != null) for (i in 0 until agents.length()) active += agents.getString(i)
                agentChecks.forEach { (n, cb) -> cb.isChecked = n in active }
                modeSpinner.setSelection(g.optInt("mode", 0).coerceIn(0, 3))
                roundsSpinner.setSelection(g.optInt("rounds", 0).coerceIn(0, 2))
                groupNameText.text = "Grup: $name (${active.joinToString(", ")})"
                toast("Grup $name dimuat")
            }
            .setNeutralButton("Hapus grup…") { _, _ ->
                AlertDialog.Builder(this).setTitle("Hapus grup")
                    .setItems(names.toTypedArray()) { _, which ->
                        all.remove(names[which])
                        groupPrefs().edit().putString("groups", all.toString()).apply()
                        toast("Grup ${names[which]} dihapus")
                    }.show()
            }
            .setNegativeButton("Batal", null).show()
    }

    private fun agentColor(name: String): Int = when (name) {
        "Rumi" -> Color.parseColor("#53BDEB")
        "Boone" -> Color.parseColor("#FFB86B")
        "Muse" -> Color.parseColor("#D8A7FF")
        else -> listOf("#007AFF", "#34C759", "#FF9500", "#AF52DE", "#FF2D55", "#5AC8FA")[
            kotlin.math.abs(name.hashCode()) % 6
        ].let { Color.parseColor(it) }
    }

    private fun nowTime(): String =
        SimpleDateFormat("HH:mm", Locale("id", "ID")).format(Date())

    private fun setAgentStatus(name: String, status: String) = handler.post {
        agentStatusViews[name]?.apply {
            text = status
            setTextColor(
                when {
                    status.contains("mengetik") -> accent
                    status.contains("Selesai") -> Color.parseColor("#248A3D")
                    status.contains("Gagal") -> Color.parseColor("#FF3B30")
                    else -> textDim
                }
            )
        }
    }

    private fun scrollChat() {
        handler.postDelayed({
            pageGroup.smoothScrollTo(0, maxOf(0, chatBox.bottom - dp(240)))
        }, 90)
    }

    private fun showTyping(name: String) = handler.post {
        hideTypingNow(name)
        val label = TextView(this).apply {
            text = "$name sedang mengetik ●○○"; textSize = 14f; setTextColor(textDim)
            background = rounded(bubbleOther, 44f)
            setPadding(dp(16), dp(11), dp(16), dp(11))
        }
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.START
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8); rightMargin = dp(90) }
            addView(label)
        }
        typingViews[name] = outer
        chatBox.addView(outer)
        scrollChat()
        var step = 0
        val frames = listOf("●○○", "●●○", "●●●", "○●●")
        lateinit var tick: Runnable
        tick = Runnable {
            if (typingViews[name] === outer) {
                step = (step + 1) % frames.size
                label.text = "$name sedang mengetik ${frames[step]}"
                handler.postDelayed(tick, 450)
            }
        }
        handler.postDelayed(tick, 450)
    }

    private fun hideTypingNow(name: String) {
        typingViews.remove(name)?.let { chatBox.removeView(it) }
    }
    private fun hideTyping(name: String) = handler.post { hideTypingNow(name) }

    /** Gelembung iMessage: sendiri kanan biru, agen kiri abu; kutip + reaksi + centang. */
    private fun addBubble(
        sender: String, text: String, own: Boolean,
        quote: ChatMsg? = null
    ): ChatMsg {
        val msg = ChatMsg(
            ++msgSeq, sender, text, quote?.sender, quote?.text, own, nowTime()
        )
        handler.post {
            val bubble = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(if (own) bubbleOwn else bubbleOther, 48f)
                setPadding(dp(16), dp(11), dp(16), dp(11))
            }
            if (!own) bubble.addView(TextView(this).apply {
                this.text = sender; textSize = 12f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(agentColor(sender)); setPadding(0, 0, 0, dp(3))
            })
            if (quote != null) bubble.addView(TextView(this).apply {
                this.text = "↩ ${quote.sender}: ${quote.text.take(140)}"
                textSize = 13f
                setTextColor(if (own) Color.argb(220, 255, 255, 255) else textDim)
                background = rounded(
                    if (own) Color.argb(70, 255, 255, 255) else surface, 24f
                )
                setPadding(dp(10), dp(7), dp(10), dp(7))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(7) }
            })
            bubble.addView(TextView(this).apply {
                this.text = text; textSize = 16f
                setTextColor(if (own) Color.WHITE else textMain)
                setTextIsSelectable(true)
            })
            val reactionChip = TextView(this).apply {
                visibility = View.GONE; textSize = 14f
                background = rounded(surface, 999f, separator)
                setPadding(dp(9), dp(3), dp(9), dp(3))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            }
            val meta = TextView(this).apply {
                this.text = if (own) "✓ Terkirim • ${msg.time}" else msg.time
                textSize = 11f; setTextColor(textDim)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(3) }
            }
            if (own) userMetaView = meta
            val outer = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = if (own) Gravity.END else Gravity.START
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(8)
                    if (own) leftMargin = dp(64) else rightMargin = dp(64)
                }
                addView(bubble); addView(reactionChip); addView(meta)
            }
            val menu = { bubbleMenu(msg, reactionChip) }
            bubble.setOnClickListener { menu() }
            bubble.setOnLongClickListener { menu(); true }
            chatBox.addView(outer)
            scrollChat()
        }
        return msg
    }

    private fun bubbleMenu(msg: ChatMsg, reactionChip: TextView) {
        val reactions = listOf("❤️", "👍", "😂", "😮", "😢", "🙏")
        val items = (reactions + listOf("↩ Balas kutip", "📋 Salin")).toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("${msg.sender} • ${msg.time}")
            .setItems(items) { _, which ->
                when {
                    which < reactions.size -> {
                        val r = reactions[which]
                        if (!msg.reactions.add(r)) msg.reactions.remove(r)
                        reactionChip.text = msg.reactions.joinToString(" ")
                        reactionChip.visibility =
                            if (msg.reactions.isEmpty()) View.GONE else View.VISIBLE
                    }
                    which == reactions.size -> {
                        pendingQuote = msg
                        quoteBar.text = "↩ Membalas ${msg.sender}: ${msg.text.take(90)}" +
                            "   (ketuk untuk batal)"
                        quoteBar.visibility = View.VISIBLE
                        promptInput.requestFocus()
                        toast("Kutipan dipasang — kirim topik berikutnya")
                    }
                    else -> {
                        val clipboard =
                            getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("MuseHub", msg.text))
                        toast("Pesan tersalin")
                    }
                }
            }
            .show()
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

private fun runGroup() {
        if (sourceSpinner.selectedItemPosition == 0) {
            runMarkasGroup()
            return
        }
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
        if (selectedAgents().isEmpty()) {
            toast("Pilih minimal 1 agen aktif di panel grup"); return
        }
        runningApi = api
        stopRequested = false
        finalResult = ""
        runButton.isEnabled = false
        stopButton.isEnabled = true
        stopButton.alpha = 1f
        val mode = modeSpinner.selectedItemPosition
        val rounds = roundsSpinner.selectedItemPosition + 1
        val personas = db.personas()
        val active = selectedAgents().filter { personas.containsKey(it) }
        if (active.isEmpty()) { toast("Pilih minimal 1 agen aktif di panel grup"); return }
        val quote = pendingQuote
        pendingQuote = null
        quoteBar.visibility = View.GONE
        val effective = question + (quote?.let {
            "\n\nKutipan yang dibalas (${it.sender}): \"${it.text.take(600)}\""
        } ?: "")
        addBubble("Anda", question, own = true, quote = quote)
        personas.keys.forEach {
            setAgentStatus(it, if (it in active) "Menunggu giliran" else "Nonaktif")
        }
        turnCounter = 0
        turnLimit = when (mode) {
            0 -> active.size * rounds
            1 -> maxOf(1, active.size - 1) + rounds + maxOf(0, rounds - 1)
            2 -> active.size + if (rounds > 1) 1 else 0
            else -> 1 + maxOf(1, active.size - 1) + rounds + maxOf(0, rounds - 1)
        }
        planText.text = when (mode) {
            0 -> "Rencana relay: Rumi → Boone → Muse, tiap agen membaca dan " +
                "mengutip balasan sebelumnya. $rounds putaran."
            1 -> "Rencana review berurutan: Rumi bahan → Boone draf → Muse " +
                "kritik & perbaiki. $rounds putaran revisi."
            2 -> "Rencana broadcast: satu topik dikirim ke ${active.size} agen aktif " +
                "bersamaan untuk dibandingkan, ringkasan bila putaran > 1."
            else -> "Rencana commander: Muse membagi tugas (pemilik + urutan) → " +
                "Rumi → Boone relay → Muse review final. $rounds putaran."
        }
        planText.text = planText.text.toString() +
            " Batas giliran run ini: $turnLimit panggilan API."

        Executors.newSingleThreadExecutor().execute {
            try {
                val transcript = StringBuilder()
                var last = ""
                fun ask(name: String, userPrompt: String, quoteFrom: ChatMsg? = null): String {
                    if (stopRequested) throw InterruptedException("Dibatalkan pengguna")
                    if (++turnCounter > turnLimit) {
                        throw InterruptedException("Batas giliran $turnLimit tercapai")
                    }
                    setStatus("✍️ $name sedang mengetik… (giliran $turnCounter/$turnLimit)")
                    setAgentStatus(name, "✍️ mengetik…")
                    handler.post { userMetaView?.text = "✓✓ Dibaca • ${nowTime()}" }
                    showTyping(name)
                    try {
                        val reply = api.chat(personas[name] ?: "", userPrompt)
                        lastAgentMsg = addBubble(name, reply, own = false, quote = quoteFrom)
                        transcript.append("\n\n[$name]\n").append(reply)
                        setAgentStatus(name, "✓ Selesai")
                        return reply
                    } finally {
                        hideTyping(name)
                    }
                }
                when (mode) {
                    0 -> { // Estafet relay berurutan
                        var context = "Topik: $effective"
                        var prev: ChatMsg? = null
                        repeat(rounds) {
                            for (name in active) {
                                last = ask(
                                    name,
                                    "$context\n\nLanjutkan sesuai peranmu, baca balasan sebelumnya.",
                                    prev
                                )
                                prev = lastAgentMsg
                                context = "Topik: $effective\n\nDiskusi sejauh ini:$transcript"
                            }
                        }
                    }
                    1 -> { // Review berurutan (agen aktif: penyusun -> reviewer terakhir)
                        val reviewer = active.last()
                        val drafters = if (active.size > 1) active.dropLast(1) else active
                        var draft = ""
                        var prev: ChatMsg? = null
                        for (drafter in drafters) {
                            draft = ask(
                                drafter,
                                "Topik: $effective\n\n" +
                                    (if (draft.isEmpty()) "Buat bahan/draf awal sesuai peranmu."
                                     else "Bahan sebelumnya:\n$draft\n\nLanjutkan jadi draf siap produksi."),
                                prev
                            )
                            prev = lastAgentMsg
                        }
                        repeat(rounds) {
                            last = ask(
                                reviewer,
                                "Topik: $effective\n\nDraf:\n$draft\n\nKritik dan perbaiki, keluarkan paket final.",
                                prev
                            )
                            prev = lastAgentMsg
                            if (it < rounds - 1) {
                                draft = ask(
                                    drafters.last(),
                                    "Topik: $effective\n\nKritik $reviewer:\n$last\n\nRevisi drafmu sesuai kritik.",
                                    prev
                                )
                                prev = lastAgentMsg
                            }
                        }
                    }
                    2 -> { // Broadcast ke semua agen aktif
                        turnCounter += active.size
                        val pool = Executors.newFixedThreadPool(active.size)
                        val futures = active.map { name ->
                            pool.submit<String> {
                                setStatus("✍️ Semua agen sedang mengetik…")
                                setAgentStatus(name, "✍️ mengetik…")
                                handler.post { userMetaView?.text = "✓✓ Dibaca • ${nowTime()}" }
                                showTyping(name)
                                try {
                                    val reply = api.chat(
                                        personas[name] ?: "",
                                        "Topik: $effective\n\nJawab sesuai peranmu."
                                    )
                                    addBubble(name, reply, own = false)
                                    setAgentStatus(name, "✓ Selesai")
                                    "[$name]\n$reply"
                                } finally {
                                    hideTyping(name)
                                }
                            }
                        }
                        last = futures.joinToString("\n\n") { it.get() }
                        pool.shutdown()
                        transcript.append("\n\n").append(last)
                        if (rounds > 1) {
                            val summarizer = if ("Muse" in active) "Muse" else active.last()
                            last = ask(
                                summarizer,
                                "Topik: $effective\n\nJawaban broadcast:\n$last\n\nBandingkan dan ringkas jadi paket final."
                            )
                        }
                    }
                    else -> { // Commander: bagi tugas -> relay pekerja -> review final
                        val commander = if ("Muse" in active) "Muse" else active.last()
                        val workers = active.filter { it != commander }
                            .ifEmpty { listOf(commander) }
                        val plan = ask(
                            commander,
                            "Topik: $effective\n\nKamu commander. Bagi tugas singkat: " +
                                "pemilik (${active.joinToString("/")}), urutan relay, tenggat giliran, " +
                                "dan ukuran hasil. Jangan kerjakan isinya."
                        )
                        var prev = lastAgentMsg
                        var draft = ""
                        for (worker in workers) {
                            draft = ask(
                                worker,
                                "Topik: $effective\n\nRencana commander:\n$plan\n\n" +
                                    (if (draft.isEmpty()) "Kerjakan bagianmu sesuai peranmu."
                                     else "Hasil sebelumnya:\n$draft\n\nLanjutkan bagianmu jadi draf siap produksi."),
                                prev
                            )
                            prev = lastAgentMsg
                        }
                        repeat(rounds) {
                            last = ask(
                                commander,
                                "Topik: $effective\n\nDraf:\n$draft\n\nReview final commander: perbaiki, keluarkan paket final.",
                                prev
                            )
                            prev = lastAgentMsg
                            if (it < rounds - 1) {
                                draft = ask(
                                    workers.last(),
                                    "Topik: $effective\n\nReview $commander:\n$last\n\nRevisi sesuai review.",
                                    prev
                                )
                                prev = lastAgentMsg
                            }
                        }
                    }
                }
                finalResult = last
                db.addHistory(
                    listOf("Estafet relay", "Review berurutan", "Broadcast", "Commander")[mode],
                    question, transcript.toString().trim()
                )
                setStatus("Selesai ✓✓ Hasil final siap disalin ke tab Muse.")
            } catch (e: InterruptedException) {
                setStatus("Dibatalkan.")
                personas.keys.forEach { setAgentStatus(it, "Siap") }
            } catch (e: Exception) {
                if (stopRequested) {
                    setStatus("Dibatalkan.")
                } else {
                    setStatus("Gagal: ${e.message}")
                    personas.keys.forEach { setAgentStatus(it, "Gagal") }
                }
            } finally {
                handler.post {
                    runButton.isEnabled = true
                    stopButton.isEnabled = false
                    stopButton.alpha = 0.4f
                }
                runningApi = null
            }
        }
    }


    // ================= Grup Markas (tanpa API key) =================
    // Anggota grup hanya 3: Rumi, Boone, Muse.

    private fun markasToken(): String = prefs.getString("markasToken", "") ?: ""

    private fun ensureMarkasToken(markas: Markas): String {
        val saved = markasToken()
        if (saved.isNotBlank()) return saved
        val pin = handlerPin()
        if (pin.isBlank()) throw RuntimeException("Isi PIN Markas dulu, lalu Kirim ke Grup")
        val token = markas.login(pin)
        // Hanya token sesi yang disimpan terenkripsi; PIN tidak disimpan.
        prefs.edit().putString("markasToken", token).apply()
        handler.post {
            pinInput.setText("")
            markasStatus.text = "Terhubung ke Markas ✓ Balasan Rumi, Boone, Muse tampil di sini."
        }
        return token
    }

    @Volatile private var pinSnapshot: String = ""
    private fun handlerPin(): String = pinSnapshot

    private fun showMarkasMsg(msg: Markas.Msg) {
        if (msg.memberId !in listOf("chen", "rumi", "boone", "muse")) return
        addBubble(
            Markas.displayName(msg.memberId), msg.body,
            own = msg.memberId == "chen"
        )
    }

    private fun loadMarkasRecent() {
        pinSnapshot = pinInput.text.toString().trim()
        val markas = Markas()
        runningMarkas = markas
        setStatus("Memuat balasan room Markas…")
        Executors.newSingleThreadExecutor().execute {
            try {
                val token = ensureMarkasToken(markas)
                val recent = markas.recentMessages(token)
                recent.forEach { msg ->
                    if (msg.id > lastMarkasId) lastMarkasId = msg.id
                    showMarkasMsg(msg)
                }
                setStatus("Balasan room Markas dimuat ✓")
            } catch (e: Exception) {
                if (e.message?.contains("Masuk dulu") == true ||
                    e.message?.contains("401") == true) {
                    prefs.edit().remove("markasToken").apply()
                    handler.post {
                        markasStatus.text = "Sesi Markas habis. Isi PIN lagi lalu coba kembali."
                    }
                }
                setStatus("Gagal memuat Markas: ${e.message}")
            } finally {
                runningMarkas = null
            }
        }
    }

    private fun runMarkasGroup() {
        val question = promptInput.text.toString().trim()
        if (question.isEmpty()) {
            toast("Isi pertanyaan/topik dulu")
            return
        }
        pinSnapshot = pinInput.text.toString().trim()
        val quote = pendingQuote
        pendingQuote = null
        quoteBar.visibility = View.GONE
        val effective = question + (quote?.let {
            "\n\nKutipan yang dibalas (${it.sender}): \"${it.text.take(600)}\""
        } ?: "")
        stopRequested = false
        finalResult = ""
        runButton.isEnabled = false
        stopButton.isEnabled = true
        stopButton.alpha = 1f
        addBubble("Anda", question, own = true, quote = quote)
        listOf("Rumi", "Boone", "Muse").forEach { setAgentStatus(it, "Menunggu balasan") }
        planText.text = "Grup Markas (tanpa API key): topik dikirim ke room Markas, " +
            "Rumi, Boone, dan Muse membalas di sana, balasannya tampil di sini. " +
            "Tekan Stop untuk berhenti menunggu."
        val markas = Markas()
        runningMarkas = markas
        Executors.newSingleThreadExecutor().execute {
            val replies = StringBuilder()
            try {
                setStatus("Menghubungi Markas…")
                val token = ensureMarkasToken(markas)
                val attach = attachmentBase64()
                val topicWithAttach = effective +
                    (if (pendingAttachKind == "doc")
                        "\n📄 Dokumen dilampirkan di HP: $pendingAttachName " +
                            "(server Markas hanya menerima gambar/suara)"
                     else if (pendingAttachKind != null && attach == null)
                        "\n📎 Lampiran $pendingAttachName terlalu besar, tidak ikut terkirim"
                     else "") +
                    "\n(Grup: $activeGroupName)"
                val sentId = markas.sendTopic(
                    token, topicWithAttach,
                    attach?.first, attach?.second,
                    pendingAttachName, attach?.third
                )
                handler.post { clearAttachment() }
                lastMarkasId = maxOf(lastMarkasId, sentId)
                handler.post { userMetaView?.text = "✓✓ Terkirim ke Markas • ${nowTime()}" }
                setStatus("Terkirim ke Markas ✓ Menunggu balasan Rumi, Boone, Muse…")
                val deadline = System.currentTimeMillis() + 10 * 60 * 1000
                while (!stopRequested && System.currentTimeMillis() < deadline) {
                    Thread.sleep(15000)
                    if (stopRequested) break
                    val fresh = try {
                        markas.poll(token, lastMarkasId)
                    } catch (e: Exception) {
                        if (stopRequested) break
                        continue
                    }
                    for (msg in fresh) {
                        if (msg.id > lastMarkasId) lastMarkasId = msg.id
                        if (msg.memberId == "chen") continue
                        if (msg.memberId !in listOf("rumi", "boone", "muse")) continue
                        showMarkasMsg(msg)
                        setAgentStatus(Markas.displayName(msg.memberId), "✓ Membalas")
                        replies.append("\n\n[${Markas.displayName(msg.memberId)}]\n")
                            .append(msg.body)
                        finalResult = replies.toString().trim()
                    }
                    if (replies.isNotEmpty()) {
                        setStatus("Balasan masuk ✓ Masih menunggu yang lain… Stop bila cukup.")
                    }
                }
                if (replies.isNotEmpty()) {
                    db.addHistory("Grup Markas", question, replies.toString().trim())
                    setStatus("Selesai ✓✓ Balasan Markas siap disalin ke tab Muse.")
                } else if (stopRequested) {
                    setStatus("Berhenti menunggu. Balasan tetap bisa dimuat lewat tombol Muat Balasan.")
                } else {
                    setStatus("Belum ada balasan 10 menit. Coba Muat Balasan Room Markas nanti.")
                }
            } catch (e: Exception) {
                if (e.message?.contains("Masuk dulu") == true) {
                    prefs.edit().remove("markasToken").apply()
                    handler.post {
                        markasStatus.text = "Sesi Markas habis. Isi PIN lagi lalu Kirim ke Grup."
                    }
                }
                setStatus(if (stopRequested) "Dibatalkan." else "Gagal: ${e.message}")
            } finally {
                handler.post {
                    runButton.isEnabled = true
                    stopButton.isEnabled = false
                    stopButton.alpha = 0.4f
                }
                runningMarkas = null
            }
        }
    }

    // ================= Riwayat & Backup =================

    private fun buildHistoryPage(): ScrollView {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(32))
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
            setBackgroundColor(bg)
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
                setTextColor(textMain); textSize = 15f
                background = rounded(surface, 36f, separator)
                setPadding(dp(16), dp(14), dp(16), dp(14))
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
            refreshGroupMembers()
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
        private const val REQ_GROUP_PHOTO = 1004
        private const val REQ_ATTACH_IMAGE = 1005
        private const val REQ_ATTACH_DOC = 1006
        private const val REQ_MIC = 1007
    }
}
