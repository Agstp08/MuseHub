// Shim backend aman untuk PWA browser: membuka tampilan/fitur asli Diehao
// tanpa backend native Tauri dan tanpa akun Lik.
// - Perintah baca/state/pengaturan tampilan dijawab data kosong lokal.
// - Perintah cookie/proxy/kontrol komputer/sinkron/login akun DITOLAK
//   pengaman (fitur tetap tampil di UI, tidak diaktifkan).
// - Kirim pesan tugas diperiksa pengaman: data diri/rekening ditolak.
(function () {
  "use strict";
  if (window.__TAURI_INTERNALS__) return; // di app native asli, jangan ganggu

  var TERLARANG_CMD = /cookie|proxy|desktop|computer|mcp|sync|account_auth|login|logout|oauth|browser_bridge|relay|lan_|wechat|xiaodou|cue|hark|dot_|gemini|clipboard|download|update|telemetry|diagnostic|lottery|email|im_channel|site_adapter|external_url|muse_network|attachment|media|protocol|hot_update|pro\||gateway/i;


  // Agen Markas bawaan: lelampah, Boone, Rumi, Sam (Agen 5), plus 2 slot agen baru aman: Agen 6 dan Agen 7 (siap tersambung begitu didaftarkan di Markas).
  // Hanya nama + alamat Markas, tanpa API key/cookie/data diri/rekening.
  var AGEN_MARKAS = [
    { id: "markas-lelampah", kind: "openai_api", name: "lelampah", baseUrl: "https://markas.lelampah.my.id", apiKey: "", model: "markas/dm/muse", command: "", args: [], workdir: null, providerPreset: "markas", supportsVision: false, enableComputerUse: false },
    { id: "markas-boone", kind: "openai_api", name: "Boone", baseUrl: "https://markas.lelampah.my.id", apiKey: "", model: "markas/dm/boone", command: "", args: [], workdir: null, providerPreset: "markas", supportsVision: false, enableComputerUse: false },
    { id: "markas-rumi", kind: "openai_api", name: "Rumi", baseUrl: "https://markas.lelampah.my.id", apiKey: "", model: "markas/dm/rumi", command: "", args: [], workdir: null, providerPreset: "markas", supportsVision: false, enableComputerUse: false },
    { id: "markas-sam", kind: "openai_api", name: "Sam", baseUrl: "https://markas.lelampah.my.id", apiKey: "", model: "markas/dm/agen5", command: "", args: [], workdir: null, providerPreset: "markas", supportsVision: false, enableComputerUse: false },
    { id: "markas-agen6", kind: "openai_api", name: "Agen 6", baseUrl: "https://markas.lelampah.my.id", apiKey: "", model: "markas/dm/agen6", command: "", args: [], workdir: null, providerPreset: "markas", supportsVision: false, enableComputerUse: false },
    { id: "markas-agen7", kind: "openai_api", name: "Agen 7", baseUrl: "https://markas.lelampah.my.id", apiKey: "", model: "markas/dm/agen7", command: "", args: [], workdir: null, providerPreset: "markas", supportsVision: false, enableComputerUse: false }
  ];
  var KUNCI_SIMPAN = "diehao-agen-baru-aman-v1";
  function agenBaru() {
    try {
      var mentah = window.localStorage && window.localStorage.getItem(KUNCI_SIMPAN);
      var daftar = mentah ? JSON.parse(mentah) : [];
      return Array.isArray(daftar) ? daftar.filter(function (a) { return a && a.id && a.name; }) : [];
    } catch (e) { return []; }
  }
  function simpanAgenBaru(daftar) {
    try { if (window.localStorage) window.localStorage.setItem(KUNCI_SIMPAN, JSON.stringify(daftar)); } catch (e) {}
  }
  function semuaAgen() { return AGEN_MARKAS.concat(agenBaru()); }
  var KUNCI_LOG = "diehao-markas-log-v1";
  function logPesan() {
    try { var d = JSON.parse(window.localStorage.getItem(KUNCI_LOG) || "{}"); return d && typeof d === "object" ? d : {}; }
    catch (e) { return {}; }
  }
  function catatPesan(agentId, content, role) {
    var log = logPesan(); log[agentId] = log[agentId] || [];
    log[agentId].push({ id: "mk-" + Date.now().toString(36) + "-" + log[agentId].length,
      role: role || "user", content: content, createdAtMs: Date.now(), status: "sent" });
    try { window.localStorage.setItem(KUNCI_LOG, JSON.stringify(log)); } catch (e) {}
  }
  function obrolanMarkas() {
    var log = logPesan();
    return Object.keys(log).map(function (id) {
      return { providerId: "api", accountUuid: id, activeTopicId: "", messages: log[id] };
    });
  }
  function validasiAgenBaru(args) {
    var nama = String(args.name || "").trim();
    if (!nama || nama.length > 40) return "Nama agen wajib diisi, maksimal 40 huruf.";
    if (window.PengamanLapisan && !window.PengamanLapisan.periksaTeks(nama).boleh)
      return "Nama agen ditolak pengaman: hanya nama tugas, tanpa data diri dan rekening.";
    if (args.kind && args.kind !== "openai_api")
      return "Agen baru aman hanya jenis OpenAI API. CLI lokal/kontrol komputer tidak diaktifkan.";
    if (String(args.apiKey || "").trim())
      return "API key tidak boleh dimasukkan di app ini. Pengaman hanya tugas, tanpa kunci/token.";
    if (String(args.command || "").trim() || (args.args && args.args.length) || args.workdir)
      return "Perintah CLI tidak diaktifkan. Pengaman hanya menjalankan tugas.";
    if (args.enableComputerUse)
      return "Kontrol komputer tidak diaktifkan. Pengaman hanya menjalankan tugas.";
    var url = String(args.baseUrl || "").trim();
    if (url && !/^https:\/\/[a-z0-9.-]+(?::\d+)?(?:\/[^\s]*)?$/i.test(url))
      return "Alamat agen harus https yang bersih, tanpa kata sandi/token di dalamnya.";
    if (/@/.test(url)) return "Alamat agen tidak boleh berisi akun/kata sandi.";
    return null;
  }

  function state() {
    return {
      platform: "android",
      version: "0.9.13",
      accounts: [],
      providers: [
        { id: "muse", shortName: "Muse", name: "Muse", label: "Muse", enabled: true, isCustom: false },
        { id: "hark", shortName: "Hark", name: "Hark", label: "Hark", enabled: true, isCustom: false },
        { id: "cue", shortName: "Cue", name: "Cue", label: "Cue", enabled: true, isCustom: false },
        { id: "xiaodou", shortName: "Doubao", name: "Doubao", label: "Doubao", enabled: true, isCustom: false },
        { id: "dot", shortName: "Dot", name: "Dot", label: "Dot", enabled: true, isCustom: false },
        { id: "gemini", shortName: "Gemini", name: "Gemini", label: "Gemini", enabled: true, isCustom: false }
      ],
      customProviders: [],
      externalAgents: semuaAgen(),
      groupChats: [],
      notes: [],
      promptTemplates: [],
      selectedProviderId: "muse",
      activeAccount: null,
      warmAccounts: [],
      cloudAccount: { loggedIn: false, username: "", serverUrl: "", maxDevices: 0 },
      officialServerUrl: "",
      officialRelayUrl: "",
      notices: [], accountErrors: {}, proxies: [], categories: [],
      conversations: [], directMessages: [], messages: [], tasks: [], cueDirectChats: obrolanMarkas(),
      skills: [], sharedSkills: [], workflows: [], templates: [],
      devices: [], nodes: [], items: [], results: [], members: [],
      activeGroupId: null, switchingAccount: null, notice: null,
      remoteHosts: [], globalShortcutError: "", conflicts: [],
      sponsors: [],
      specialThanks: [],
      settings: {
        language: "id", theme: "system", uiZoomPercent: 100,
        webdav: { provider: "", url: "", authToken: "", autoSyncEnabled: false, autoIncludeProxy: false, autoIncludeFullConfig: false },
        computerUse: { enabled: false, approvalMode: "auto_gui_ask_shell", maxSteps: 0, appBlocklist: [], appAllowlist: [], allowRemoteControl: false },
        localMcp: { enabled: false, port: 19732 },
        localGateway: { enabled: false, port: 19735, allowLan: false, mediaEnabled: false, minAccountIntervalSecs: 0, errorCooldownSecs: 60, apiKey: "", pools: [] },
        browserBridge: { enabled: false },
        relayProxy: { enabled: false },
        mcpServers: [], imChannels: [],
        autoApprove: false, aiNoteAccessEnabled: false,
        enableProtocolTransport: false, globalShortcut: "",
        idleReclaimMins: 0, isolateSameProxyKeepAlive: false,
        maxWarmDesktopViews: 0, minimizeToTray: false, preventSleep: false,
        notifyOnlyWhenBackground: false, replyNotificationEnabled: false,
        replySoundEnabled: false, replySoundPreset: "", replySoundVolume: 0,
        replySoundCustomName: "", replySoundCustomDataUrl: "",
        silentSyncIntervalMins: 0, telemetryEnabled: false,
        translationEngine: "", translationTargetLang: "id",
        translationSecondaryLang: "", translationMuseUuids: [],
        downloadDirectory: ""
      }
    };
  }

  var callbacks = {}, nextId = 1;
  window.__TAURI_INTERNALS__ = {
    transformCallback: function (cb, once) {
      var id = nextId++; callbacks[id] = { cb: cb, once: !!once }; return id;
    },
    unregisterCallback: function (id) { delete callbacks[id]; },
    convertFileSrc: function (p) { return p; },
    metadata: { currentWindow: { label: "main" }, currentWebview: { label: "main" } },
    invoke: function (cmd, args) {
      args = args || {};
      // Event plugin: dengarkan saja, tidak ada event backend.
      if (/^plugin:event\|/.test(cmd)) return Promise.resolve(nextId++);
      if (/^plugin:(window|webview|app|path|os|dialog|fs|shell|notification|clipboard-manager)\|/.test(cmd)) {
        if (/is_|exists|permission/.test(cmd)) return Promise.resolve(false);
        return Promise.resolve(null);
      }
      if (cmd === "get_manager_state") return Promise.resolve(state());
      if (cmd === "get_sponsors" || cmd === "get_special_thanks" ||
          cmd === "get_site_adapters" || cmd === "get_im_channel_statuses" ||
          cmd === "load_chat_history") return Promise.resolve([]);
      if (cmd === "get_current_lottery" || cmd === "get_my_wins") return Promise.resolve(null);
      if (cmd === "get_local_mcp_status" || cmd === "get_desktop_queue_status" ||
          cmd === "get_browser_bridge_status") return Promise.resolve({ enabled: false, running: false });
      if (cmd === "check_desktop_control_permissions") return Promise.resolve({ granted: false });
      if (cmd === "get_server_turnstile_config") return Promise.resolve({ enabled: false, siteKey: "" });
      if (/^(set_app_language|set_app_theme|set_ui_zoom|set_modal_active|mark_manager_ui_painted|dismiss_notice|window_control|focus_manager_webview|set_desktop_drawer_open|set_desktop_left_pane_width|record_client_diagnostic_log|record_telemetry_feature)$/.test(cmd)) {
        return Promise.resolve(null);
      }

      if (cmd === "upsert_external_agent") {
        var salah = validasiAgenBaru(args);
        if (salah) return Promise.reject(salah);
        var daftar = agenBaru();
        var idBaru = args.id && !/^markas-/.test(String(args.id)) ? String(args.id)
          : "agen-baru-" + Date.now().toString(36);
        var entri = {
          id: idBaru, kind: "openai_api", name: String(args.name).trim(),
          baseUrl: String(args.baseUrl || "https://markas.lelampah.my.id").trim(),
          apiKey: "", model: String(args.model || "markas/dm").trim(),
          command: "", args: [], workdir: null, providerPreset: "markas",
          supportsVision: false, enableComputerUse: false
        };
        var ada = daftar.findIndex(function (a) { return a.id === idBaru; });
        if (ada >= 0) daftar[ada] = entri; else daftar.push(entri);
        simpanAgenBaru(daftar);
        return Promise.resolve(state());
      }
      if (cmd === "delete_external_agent") {
        if (/^markas-/.test(String(args.id || "")))
          return Promise.reject("Agen Markas bawaan (lelampah/Boone/Rumi/Sam/Agen 6/Agen 7) tidak bisa dihapus.");
        simpanAgenBaru(agenBaru().filter(function (a) { return a.id !== args.id; }));
        return Promise.resolve(state());
      }
      if (cmd === "fetch_openai_models") {
        return Promise.reject("Ambil model butuh API key, tidak diaktifkan. Isi nama model manual atau kosongkan.");
      }
      if (cmd === "send_direct_message" || cmd === "send_group_message") {
        var isi = String(args.content || "");
        if (window.PengamanLapisan && !window.PengamanLapisan.periksaTeks(isi).boleh) {
          return Promise.reject("Tugas ditolak pengaman: hanya tugas tanpa data diri dan rekening.");
        }
        var peer = window.MarkasConnect && window.MarkasConnect.PEER[String(args.uuid || "")];
        if (!peer) {
          return Promise.reject("Agen ini belum tersambung ke Markas. Pakai lelampah/Boone/Rumi/Sam/Agen 6/Agen 7 di Kontak bagian API / CLI.");
        }
        if (!window.MarkasConnect.token()) {
          window.MarkasConnect.lembarMasuk();
          return Promise.reject("Masuk Markas dulu: tap tombol Masuk Markas, isi PIN Markas kamu, lalu Kirim lagi.");
        }
        return window.MarkasConnect.post("/api/message", { body: isi, dm_to: peer }, true).then(function (r) {
          if (r.status === 401) {
            window.MarkasConnect.lembarMasuk();
            throw "Sesi Markas habis. Masuk lagi pakai PIN, lalu Kirim lagi.";
          }
          if (r.status < 200 || r.status >= 300) {
            throw "Markas menolak kiriman (HTTP " + r.status + "): " + ((r.data && r.data.error) || "coba lagi");
          }
          catatPesan(String(args.uuid), isi, "user");
          window.MarkasConnect.toast("Tugas terkirim ke agen lewat Markas ✓", true);
          return state();
        });
      }
      if (TERLARANG_CMD.test(cmd)) {
        return Promise.reject("Fitur tetap ada di tampilan, tapi tidak diaktifkan dengan akun Lik. Pengaman hanya menjalankan tugas, tanpa cookie/proxy/kontrol komputer/data diri/rekening.");
      }
      // Perintah lain yang mengubah data lokal: jawab state kosong agar UI tetap jalan.
      if (/^(create|update|delete|upsert|append|switch|select|clear|reset|save|rename|reorder|set_|add_|resolve|retry|cancel|stop)_/.test(cmd)) {
        return Promise.resolve(state());
      }
      return Promise.resolve(null);
    }
  };
  window.__TAURI_EVENT_PLUGIN_INTERNALS__ = { unregisterListener: function () {} };
})();
