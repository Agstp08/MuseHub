// Sambungan Diehao -> backend Markas live (https://markas.lelampah.my.id).
// Aman: hanya endpoint /api/login, /api/dm, /api/message lewat jembatan
// native Android (allowlist host+path di MainActivity) agar tidak kena CORS.
// PIN dimasukkan Lik sendiri di app, tidak disimpan; token sesi hanya di
// sessionStorage. Pengaman tugas diperiksa sebelum kirim (backend-aman.js).
(function () {
  "use strict";
  var BASE = "https://markas.lelampah.my.id";
  var KUNCI = "diehao-markas-token-v1";
  var PEER = { "markas-lelampah": "muse", "markas-boone": "boone", "markas-rumi": "rumi", "markas-sam": "agen5", "markas-agen6": "agen6", "markas-agen7": "agen7" };

  function token() { try { return sessionStorage.getItem(KUNCI) || ""; } catch (e) { return ""; } }
  function simpanToken(t) { try { t ? sessionStorage.setItem(KUNCI, t) : sessionStorage.removeItem(KUNCI); } catch (e) {} }

  // post(path, obj, pakaiToken) -> Promise<{status, data}>
  function post(path, obj, pakaiToken) {
    var body = JSON.stringify(obj || {});
    var tok = pakaiToken ? token() : "";
    if (window.MarkasBridge && window.MarkasBridge.post) {
      return new Promise(function (resolve, reject) {
        try {
          var mentah = window.MarkasBridge.post(path, body, tok);
          var hasil = JSON.parse(mentah);
          var data = null; try { data = JSON.parse(hasil.body); } catch (e) { data = hasil.body; }
          resolve({ status: hasil.status, data: data });
        } catch (e) { reject("Jembatan Markas gagal: " + e); }
      });
    }
    return fetch(BASE + path, {
      method: "POST",
      headers: Object.assign({ "Content-Type": "application/json" }, tok ? { Authorization: "Bearer " + tok } : {}),
      body: body
    }).then(function (r) {
      return r.text().then(function (t) {
        var data = null; try { data = JSON.parse(t); } catch (e) { data = t; }
        return { status: r.status, data: data };
      });
    });
  }

  function toast(pesan, ok) {
    if (typeof document === "undefined" || !document.body) return;
    var el = document.getElementById("markas-toast");
    if (!el) {
      el = document.createElement("div"); el.id = "markas-toast"; el.setAttribute("role", "alert");
      document.body.appendChild(el);
    }
    el.style.cssText = "position:fixed;left:14px;right:14px;bottom:150px;z-index:99999;padding:14px 16px;border-radius:20px;backdrop-filter:blur(18px) saturate(160%);-webkit-backdrop-filter:blur(18px) saturate(160%);font:600 15px system-ui,sans-serif;" +
      (ok ? "background:rgba(20,58,35,.85);color:#a7f3c7;border:1px solid #30d158" : "background:rgba(58,23,20,.85);color:#ffb4ab;border:1px solid #ff453a");
    el.textContent = pesan; el.style.display = "block";
    clearTimeout(el._t); el._t = setTimeout(function () { el.style.display = "none"; }, 7000);
  }

  function perbaruiTombol() {
    var b = document.getElementById("markas-masuk-btn");
    if (b) b.textContent = token() ? "✅ Markas tersambung" : "🔗 Masuk Markas";
  }

  function lembarMasuk() {
    if (typeof document === "undefined" || !document.body) return;
    if (document.getElementById("markas-lembar")) return;
    var latar = document.createElement("div"); latar.id = "markas-lembar";
    latar.style.cssText = "position:fixed;inset:0;z-index:100000;background:rgba(0,0,0,.55);display:flex;align-items:flex-end;justify-content:center";
    latar.innerHTML =
      '<div style="width:100%;max-width:480px;background:rgba(28,38,50,.92);backdrop-filter:blur(22px) saturate(160%);border-radius:28px 28px 0 0;padding:22px;color:#fff;font-family:system-ui,sans-serif;box-sizing:border-box">' +
      '<div style="font-size:19px;font-weight:800;margin-bottom:6px">Masuk Markas</div>' +
      '<div style="font-size:14px;opacity:.85;margin-bottom:14px">Akun Maspe (Lik). PIN Markas kamu sendiri, tidak disimpan. Sesudah masuk, tugas ke lelampah/Boone/Rumi/Sam benar-benar terkirim.</div>' +
      '<label style="font-size:14px;font-weight:700">PIN Markas</label>' +
      '<input id="markas-pin" type="password" inputmode="numeric" autocomplete="off" placeholder="PIN" style="width:100%;min-height:56px;margin:8px 0 14px;padding:0 16px;border-radius:16px;border:1px solid rgba(255,255,255,.4);background:rgba(255,255,255,.12);color:#fff;font-size:17px;box-sizing:border-box">' +
      '<button id="markas-masuk-kirim" type="button" style="width:100%;min-height:56px;border:0;border-radius:999px;background:#0a84ff;color:#fff;font-size:17px;font-weight:800">Masuk</button>' +
      (token() ? '<button id="markas-keluar" type="button" style="width:100%;min-height:52px;margin-top:10px;border:1px solid rgba(255,255,255,.4);border-radius:999px;background:transparent;color:#fff;font-size:15px;font-weight:700">Keluar dari Markas</button>' : "") +
      '<button id="markas-tutup" type="button" style="width:100%;min-height:52px;margin-top:10px;border:0;border-radius:999px;background:rgba(255,255,255,.14);color:#fff;font-size:15px;font-weight:700">Tutup</button>' +
      "</div>";
    document.body.appendChild(latar);
    document.getElementById("markas-tutup").onclick = function () { latar.remove(); };
    var keluar = document.getElementById("markas-keluar");
    if (keluar) keluar.onclick = function () { simpanToken(""); perbaruiTombol(); latar.remove(); toast("Sudah keluar dari Markas.", true); };
    document.getElementById("markas-masuk-kirim").onclick = function () {
      var pin = document.getElementById("markas-pin").value;
      if (!pin) { toast("Isi PIN Markas dulu, Lik."); return; }
      var tombol = this; tombol.disabled = true; tombol.textContent = "Memeriksa…";
      post("/api/login", { member_id: "chen", pin: pin }, false).then(function (r) {
        document.getElementById("markas-pin").value = "";
        var t = r.data && (r.data.token || r.data.session || r.data.access_token);
        if (r.status === 200 && t) {
          simpanToken(t); perbaruiTombol(); latar.remove();
          toast("Markas tersambung. Sekarang tap agen, tulis tugas, Kirim — benar-benar terkirim.", true);
        } else {
          tombol.disabled = false; tombol.textContent = "Masuk";
          toast("Gagal masuk: " + ((r.data && r.data.error) || ("HTTP " + r.status)) + ". Periksa PIN Markas.");
        }
      }).catch(function (e) {
        tombol.disabled = false; tombol.textContent = "Masuk";
        toast("Tidak bisa menghubungi Markas: " + e);
      });
    };
  }

  function tombol() {
    if (document.getElementById("markas-masuk-btn")) return;
    var b = document.createElement("button"); b.id = "markas-masuk-btn"; b.type = "button";
    b.style.cssText = "position:fixed;right:14px;bottom:86px;z-index:99998;min-height:52px;padding:0 18px;border-radius:999px;border:1px solid rgba(255,255,255,.55);background:rgba(10,60,110,.66);color:#fff;backdrop-filter:blur(18px) saturate(160%);-webkit-backdrop-filter:blur(18px) saturate(160%);box-shadow:0 8px 32px rgba(15,23,42,.30),inset 0 1px 0 rgba(255,255,255,.6);font:700 15px system-ui,sans-serif;cursor:pointer";
    b.onclick = lembarMasuk;
    document.body.appendChild(b); perbaruiTombol();
  }
  if (typeof document !== "undefined") {
    if (document.body) tombol(); else document.addEventListener("DOMContentLoaded", tombol);
  }

  window.MarkasConnect = { BASE: BASE, PEER: PEER, token: token, post: post, toast: toast, lembarMasuk: lembarMasuk };
})();
