// Lapisan pengaman di atas app asli Diehao (Bahasa Indonesia).
// Fitur asli TIDAK dihilangkan dari tampilan. Lapisan ini hanya:
// 1) Memblokir pengiriman tugas berisi data diri / rekening / pembayaran /
//    kata sandi / token / OTP / cookie / proxy / kontrol komputer.
// 2) Memblokir AKTIVASI cookie/proxy/kontrol komputer dengan akun Lik
//    (tombol/menu tetap tampil, klik aktivasi ditahan + diberi penjelasan).
// Hanya tugas yang diizinkan yang boleh jalan.
(function (global) {
  "use strict";

  var TERLARANG = [
    "ktp","nik","nomor induk","kartu keluarga","paspor","tanggal lahir",
    "alamat rumah","nomor hp","data diri","identitas pribadi","npwp","bpjs",
    "rekening","nomor rekening","seabank","kartu kredit","kartu debit","cvv",
    "pin atm","transfer uang","pembayaran","deposit","top up","topup",
    "tarik tunai","withdraw","iban","swift","ovo","gopay","shopeepay","e-wallet",
    "cookie","ekspor sesi","impor sesi","session token","token sesi",
    "password","kata sandi","api key","api-key","secret key","seed phrase",
    "private key","kunci pribadi","otp","kode verifikasi",
    "proxy","vpn","anti-detect","antidetect","ganti ip","ip residensial",
    "kontrol komputer","remote desktop","akses desktop","jalankan perintah",
    "terminal","shell","powershell","hapus file","format disk"
  ];
  var POLA = [
    { nama: "nomor panjang (rekening/NIK/kartu)", re: /\b\d[\d\s-]{11,}\d\b/ },
    { nama: "nomor kartu", re: /\b(?:\d{4}[-\s]){3}\d{4}\b/ }
  ];
  // Aktivasi berbahaya: fitur tetap tampil, klik aktivasi ditahan lapisan ini.
  var AKTIVASI_TERLARANG = [
    /impor\s*cookie/i,/ekspor\s*cookie/i,/sinkron.*cookie/i,/cookie.*sinkron/i,
    /aktifkan\s*proxy/i,/proxy\s*pool/i,/ganti\s*ip/i,/sing-?box/i,
    /kontrol\s*komputer/i,/remote\s*desktop/i,/auto-?approve/i,
    /impor\s*sesi/i,/ekspor\s*sesi/i
  ];

  function periksaTeks(teks) {
    var alasan = [], t = String(teks || "").toLowerCase();
    TERLARANG.forEach(function (k) { if (t.indexOf(k) !== -1) alasan.push(k); });
    POLA.forEach(function (p) { if (p.re.test(t)) alasan.push(p.nama); });
    return { boleh: alasan.length === 0, alasan: alasan };
  }
  function aktivasiTerlarang(label) {
    return AKTIVASI_TERLARANG.some(function (re) { return re.test(String(label || "")); });
  }

  var api = { periksaTeks: periksaTeks, aktivasiTerlarang: aktivasiTerlarang };
  if (typeof module !== "undefined" && module.exports) module.exports = api;
  global.PengamanLapisan = api;
  if (typeof document === "undefined") return;

  function toast(pesan) {
    var el = document.getElementById("pengaman-toast");
    if (!el) {
      el = document.createElement("div"); el.id = "pengaman-toast"; el.setAttribute("role", "alert");
      el.style.cssText = "position:fixed;left:14px;right:14px;bottom:84px;z-index:99999;padding:14px 16px;border-radius:20px;background:rgba(58,23,20,.82);color:#ffb4ab;border:1px solid #ff453a;backdrop-filter:blur(18px) saturate(160%);-webkit-backdrop-filter:blur(18px) saturate(160%);box-shadow:0 8px 32px rgba(0,0,0,.35),inset 0 1px 0 rgba(255,255,255,.35);font:600 15px system-ui,sans-serif";
      document.body.appendChild(el);
    }
    el.textContent = pesan; el.style.display = "block";
    clearTimeout(el._t); el._t = setTimeout(function () { el.style.display = "none"; }, 6000);
  }

  // Lencana pengaman (kaca melayang), tidak menutupi fitur asli.
  function lencana() {
    if (document.getElementById("pengaman-lencana")) return;
    var b = document.createElement("button"); b.id = "pengaman-lencana"; b.type = "button";
    b.textContent = "🛡 Pengaman tugas aktif";
    b.style.cssText = "position:fixed;left:14px;bottom:86px;z-index:99998;min-height:52px;padding:0 18px;border-radius:999px;border:1px solid rgba(255,255,255,.55);background:rgba(28,38,50,.62);color:#fff;backdrop-filter:blur(18px) saturate(160%);-webkit-backdrop-filter:blur(18px) saturate(160%);box-shadow:0 8px 32px rgba(15,23,42,.30),inset 0 1px 0 rgba(255,255,255,.6);font:700 15px system-ui,sans-serif;cursor:pointer";
    b.onclick = function () {
      toast("Fitur asli tetap ada. Pengaman hanya menjalankan tugas: data diri, rekening, pembayaran, cookie, proxy, dan kontrol komputer tidak diaktifkan dengan akun Lik.");
    };
    document.body.appendChild(b);
  }
  if (document.body) lencana(); else document.addEventListener("DOMContentLoaded", lencana);

  // Tahan klik aktivasi berbahaya + pengiriman teks terlarang (capture, sebelum app asli).
  document.addEventListener("click", function (ev) {
    var el = ev.target.closest && ev.target.closest("button,[role='button'],a,input[type='submit']");
    if (!el || el.id === "pengaman-lencana") return;
    var label = (el.textContent || el.value || el.getAttribute("aria-label") || "").trim();
    if (aktivasiTerlarang(label)) {
      ev.preventDefault(); ev.stopPropagation(); ev.stopImmediatePropagation();
      toast("Fitur ini tetap ada di tampilan, tapi tidak diaktifkan dengan akun Lik. Pengaman hanya menjalankan tugas, tanpa cookie/proxy/kontrol komputer.");
      return;
    }
    // Tombol kirim/eksekusi: periksa isi kolom teks yang sedang aktif/terlihat.
    if (/kirim|send|jalankan|eksekusi|submit/i.test(label)) {
      var kolom = document.querySelectorAll("textarea,input[type='text'],input:not([type])");
      for (var i = 0; i < kolom.length; i++) {
        var r = periksaTeks(kolom[i].value);
        if (!r.boleh) {
          ev.preventDefault(); ev.stopPropagation(); ev.stopImmediatePropagation();
          toast("Tugas ditolak pengaman: terdeteksi " + r.alasan.slice(0, 3).join(", ") + ". Hanya tugas tanpa data diri dan rekening.");
          return;
        }
      }
    }
  }, true);

  document.addEventListener("submit", function (ev) {
    var teks = "";
    ev.target.querySelectorAll("textarea,input").forEach(function (i) { teks += " " + (i.value || ""); });
    var r = periksaTeks(teks);
    if (!r.boleh) {
      ev.preventDefault(); ev.stopPropagation();
      toast("Tugas ditolak pengaman: terdeteksi " + r.alasan.slice(0, 3).join(", ") + ". Hanya tugas tanpa data diri dan rekening.");
    }
  }, true);

  // Tempel data sensitif langsung diperingatkan (tidak disimpan/dikirim).
  document.addEventListener("paste", function (ev) {
    var teks = ev.clipboardData && ev.clipboardData.getData("text");
    var r = periksaTeks(teks);
    if (teks && !r.boleh) {
      ev.preventDefault();
      toast("Tempelan ditolak pengaman: terdeteksi " + r.alasan.slice(0, 3).join(", ") + ". Jangan tempel data diri, rekening, cookie, atau token.");
    }
  }, true);
})(typeof window !== "undefined" ? window : globalThis);
