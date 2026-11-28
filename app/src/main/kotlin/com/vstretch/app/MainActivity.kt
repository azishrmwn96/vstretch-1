package com.vstretch.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import rikka.shizuku.Shizuku
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT

private fun wh(w: Int, h: Int) = "${max(w, h)}×${min(w, h)}"

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private var dev: Dev? = null
    private var bigTv: TextView? = null
    private var infoTv: TextView? = null
    private var seek: SeekBar? = null
    private var sv: ScrollView? = null
    private var host: LinearLayout? = null
    private val ui = Handler(Looper.getMainLooper())
    private val buildRun = Runnable { doBuild() }
    private val iconCache = HashMap<String, Drawable?>()   // nạp biểu tượng game rất chậm -> chỉ nạp 1 lần

    private val binderL = Shizuku.OnBinderReceivedListener { runOnUiThread { Shizu.ensureBound(); reload() } }
    private val deadL = Shizuku.OnBinderDeadListener { runOnUiThread { reload() } }
    private val permL = Shizuku.OnRequestPermissionResultListener { _, _ -> runOnUiThread { Shizu.ensureBound(); reload() } }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        prefs = Prefs(this)
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG
        Shizuku.addBinderReceivedListenerSticky(binderL)
        Shizuku.addBinderDeadListener(deadL)
        Shizuku.addRequestPermissionResultListener(permL)
        // Khung cuộn dựng 1 lần; mỗi lần cập nhật chỉ thay nội dung bên trong (không đổi cả cửa sổ -> mượt hơn, giữ vị trí cuộn)
        val h = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        host = h
        val s = ScrollView(this).apply { background = Ui.carbon(this@MainActivity); addView(h) }
        sv = s
        setContentView(s)
        doBuild()
    }

    override fun onResume() {
        super.onResume()
        // Cửa sổ nổi bật/tắt -> cập nhật giao diện đúng 1 lần (thay cho hẹn giờ)
        FloatingService.onState = { runOnUiThread { buildUi() } }
        Shizu.ensureBound(); reload()
    }

    override fun onPause() { FloatingService.onState = null; super.onPause() }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(binderL)
        Shizuku.removeBinderDeadListener(deadL)
        Shizuku.removeRequestPermissionResultListener(permL)
        super.onDestroy()
    }

    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); buildUi() }

    private fun reload() = Engine.refresh(this) { dev = it; buildUi() }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    private fun dp(v: Int) = Ui.dp(this, v)
    private fun dlg() = AlertDialog.Builder(this, R.style.Cyber_Dialog)

    // ---------------------------------------------------------------- UI

    /** Gộp nhiều yêu cầu dựng lại trong cùng một nhịp thành 1 lần. */
    private fun buildUi() { ui.removeCallbacks(buildRun); ui.post(buildRun) }

    private fun doBuild() {
        val h = host ?: return
        val s = sv ?: return
        val keep = s.scrollY
        val d = dev
        val status = statusCard(d)
        val quick = quickCard()
        val feat = featureCard()
        val stretch = stretchCard(d)
        val resetC = resetCard(d)
        val games = gameCard()
        val tiles = tileCard()
        val fl = floatCard()
        val devC = deviceCard(d)
        val pad = dp(10)
        val body = LinearLayout(this).apply {
            setPadding(pad, pad, pad, pad)
            if (resources.configuration.screenWidthDp >= 720) {   // tablet: 2 cột
                orientation = LinearLayout.HORIZONTAL
                fun col(vararg v: View) = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; v.forEach { addView(it) } }
                addView(col(status, quick, feat, games, resetC), LinearLayout.LayoutParams(0, WRAP, 1f))
                addView(col(stretch, tiles, fl, devC), LinearLayout.LayoutParams(0, WRAP, 1.25f))
            } else {
                orientation = LinearLayout.VERTICAL
                listOf(status, quick, feat, games, stretch, resetC, tiles, fl, devC).forEach { addView(it) }
            }
        }
        h.removeAllViews()
        h.addView(Ui.header(this, "TRUE STRETCH · SHIZUKU · REDMAGIC EDITION · v${BuildConfig.VERSION_NAME}"))
        h.addView(body)
        if (keep > 0) s.post { s.scrollTo(0, keep) }
    }

    private fun card(title: String, vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = Ui.panel(context)
        setPadding(dp(18), dp(16), dp(18), dp(16))
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(5), dp(5), dp(5), dp(5)) }
        addView(Ui.title(context, title))
        views.forEach { addView(it) }
    }

    private fun kv(k: String, v: String) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(3), 0, dp(3))
        addView(Ui.tv(context, k, 13f, Ui.MUTED), LinearLayout.LayoutParams(0, WRAP, 0.42f))
        addView(Ui.tv(context, v, 13f), LinearLayout.LayoutParams(0, WRAP, 0.58f))
    }

    private fun row(vararg v: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0)
        v.forEach { addView(it, LinearLayout.LayoutParams(0, WRAP, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }) }
    }

    private fun note(s: String) = Ui.tv(this, s, 12f, Ui.MUTED).apply { setPadding(0, dp(8), 0, 0) }

    // ---- Trạng thái + Shizuku + độ phân giải hiện tại
    private fun statusCard(d: Dev?): View {
        val run = Shizu.running(); val ok = Shizu.granted()
        val msg = when {
            !run -> "Shizuku belum berjalan. Buka Shizuku lalu ketuk Start (lewat Debugging Nirkabel atau root)."
            !ok -> "Shizuku sedang berjalan tapi belum memberi izin untuk StretchX."
            else -> "Shizuku sudah terhubung ✔ (izin shell)"
        }
        val c = card("Status", Ui.tv(this, msg, 13f, if (ok) Ui.OK else Ui.TEXT))
        if (run && !ok) c.addView(row(Ui.btn(this, "Beri Izin") { Shizu.requestPermission(100) }))
        if (!run) c.addView(row(Ui.btn(this, "Buka Shizuku") { openShizuku() }))
        if (d != null) {
            c.addView(Ui.tv(this, "RESOLUSI SAAT INI", 10f, Ui.DIM, true).apply { letterSpacing = 0.14f; setPadding(0, dp(12), 0, 0) })
            c.addView(Ui.tv(this, wh(d.curW, d.curH).replace("×", " × "), 26f, if (d.overridden) Ui.RED else Ui.TEXT, true))
            val ap = Profiles.all(this).firstOrNull { Profiles.isActive(this, it) }
            val st = when {
                !prefs.active -> "sedang default"
                ap != null -> "profil “${ap.name}” sedang aktif"
                else -> "manual ${fmtK(prefs.k)}"
            }
            c.addView(Ui.tv(this, "${d.curDpi} dpi · $st", 12f, Ui.MUTED))
        }
        return c
    }

    private fun openShizuku() {
        val i = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
            ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))
        startActivity(i)
    }

    // ---- Hồ sơ nhanh (Quick presets)
    private fun quickCard(): View {
        val list = Profiles.all(this)
        val c = card("Profil Cepat")
        c.addView(Ui.tv(this, "Ketuk = aktifkan profil tersimpan (tanpa geser manual); ketuk lagi = pulihkan. Tahan lama untuk mengubah / menetapkan pintasan.", 12f, Ui.MUTED))
        if (list.isEmpty()) c.addView(note("Belum ada profil. Ketuk “Simpan pengaturan saat ini” untuk membuat."))
        list.chunked(4).forEach { chunk ->
            val views = chunk.map { chip(it) }.toMutableList<View>()
            while (views.size < 4) views.add(View(this))
            c.addView(row(*views.toTypedArray()))
        }
        c.addView(row(
            Ui.btn(this, "+ Simpan saat ini", Ui.GRAY) { saveCurrent() },
            Ui.btn(this, "Sesuaikan ✎", Ui.GRAY) { manageDialog() },
            Ui.btn(this, "Pulihkan", Ui.GRAY) { Actions.restore(this, "app") { m -> toast(m); reload() } }
        ))
        return c
    }

    private fun chip(p: Profile): Button {
        val on = Profiles.isActive(this, p)
        val b = Ui.btn(this, p.name, if (on) Ui.RED else Ui.GRAY) { toggleProfile(p) }
        b.maxLines = 1
        b.ellipsize = TextUtils.TruncateAt.END
        b.setOnLongClickListener { profileMenu(p); true }
        return b
    }

    private fun toggleProfile(p: Profile) = Actions.toggleProfile(this, p, "app") { m -> toast(m); reload() }

    private fun saveCurrent() =
        editProfile(Profile(Profiles.newId(), fmtK(prefs.k), prefs.k, prefs.wide, prefs.res, prefs.fill, prefs.touch))

    private fun manageDialog() {
        val list = Profiles.all(this)
        if (list.isEmpty()) { toast("Belum ada profil"); return }
        dlg().setTitle("Profil tersimpan")
            .setItems(list.map { "${it.name} — ${it.summary()}" }.toTypedArray()) { _, i -> profileMenu(list[i]) }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun profileMenu(p: Profile) {
        fun mark(s: Int) = if (Profiles.forSlot(this, s)?.id == p.id) " ✔" else ""
        val items = arrayOf(
            "Aktifkan sekarang", "Ubah profil",
            "Tetapkan ke pintasan tile 1${mark(0)}", "Tetapkan ke pintasan tile 2${mark(1)}", "Tetapkan ke pintasan tile 3${mark(2)}",
            "Hapus profil"
        )
        dlg().setTitle("${p.name} — ${p.summary()}")
            .setItems(items) { _, i ->
                when (i) {
                    0 -> toggleProfile(p)
                    1 -> editProfile(p)
                    2, 3, 4 -> { prefs.setTile(i - 2, p.id); toast("Tile pintasan ${i - 1} → ${p.name}"); buildUi() }
                    5 -> confirmDelete(p)
                }
            }
            .show()
    }

    private fun confirmDelete(p: Profile) {
        dlg().setTitle("Hapus profil “${p.name}”?")
            .setPositiveButton("Hapus") { _, _ -> Profiles.delete(this, p.id); buildUi() }
            .setNegativeButton("Batal", null)
            .show()
    }

    /** Hộp thoại tạo / sửa hồ sơ (id chưa có trong danh sách = tạo mới). */
    private fun editProfile(init: Profile) {
        var k = init.k; var wide = init.wide; var res = init.res; var fill = init.fill; var touch = init.touch
        val isNew = Profiles.get(this, init.id) == null

        val name = EditText(this).apply {
            setText(init.name); setTextColor(Ui.TEXT); setHintTextColor(Ui.DIM); hint = "Nama profil"
            setSingleLine(); textSize = 16f; setSelectAllOnFocus(true)
        }
        val kTv = Ui.tv(this, fmtK(k), 30f, Ui.RED, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0) }
        val infoT = Ui.tv(this, "", 12f, Ui.MUTED)
        fun upd() {
            kTv.text = fmtK(k)
            val p = Engine.planFor(this@MainActivity, k, wide, res)
            infoT.text = if (p == null) "" else "Layar virtual ${p.vl}×${p.vs} (${DeviceInfo.aspectLabel(p.vl, p.vs)}) · maks ${fmtK(p.maxK)}"
        }
        val sk = SeekBar(this).apply {
            Ui.seek(this)
            max = 50; progress = ((k - 1f) * 100).roundToInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) { k = 1f + p / 100f; upd() }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }
        fun dirT() = if (wide) "Arah: Lebar" else "Arah: Sempit"
        fun resT() = "Resolusi: $res%"
        fun fillT() = "Stretch Asli: " + if (fill) "AKTIF" else "MATI"
        fun touchT() = "Perbaiki Sentuhan: " + if (touch) "AKTIF" else "MATI"
        val dirB = Ui.btn(this, dirT(), Ui.GRAY) {}
        val resB = Ui.btn(this, resT(), Ui.GRAY) {}
        val fillB = Ui.btn(this, fillT(), Ui.GRAY) {}
        val touchB = Ui.btn(this, touchT(), Ui.GRAY) {}
        dirB.setOnClickListener { wide = !wide; dirB.text = dirT(); upd() }
        resB.setOnClickListener {
            val opts = listOf(100, 90, 80, 70, 60)
            res = opts[(opts.indexOf(res) + 1).mod(opts.size)]
            resB.text = resT(); upd()
        }
        fillB.setOnClickListener { fill = !fill; fillB.text = fillT() }
        touchB.setOnClickListener { touch = !touch; touchB.text = touchT() }
        upd()

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(4))
            addView(name); addView(kTv); addView(sk); addView(infoT)
            addView(row(dirB, resB)); addView(row(fillB, touchB))
        }
        dlg().setTitle(if (isNew) "Simpan profil baru" else "Ubah profil")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Simpan") { _, _ ->
                val nm = name.text.toString().trim().ifEmpty { fmtK(k) }
                Profiles.save(this, Profile(init.id, nm, k, wide, res, fill, touch))
                toast("Profil “$nm” sudah disimpan")
                buildUi()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ---- Tính năng chính
    private fun featureCard(): View {
        val c = card("Fitur Utama")
        c.addView(row(
            Ui.feature(this, "JENDELA MENGAMBANG", "Atur saat bermain", FloatingService.running) { toggleFloat() },
            Ui.feature(this, "STRETCH ASLI", "Penuh, tanpa bezel hitam", prefs.fill) { prefs.fill = !prefs.fill; buildUi() },
            Ui.feature(this, "TERAPKAN / PULIHKAN", "Kembali dengan 1 ketukan", prefs.active) { quickToggle() }
        ))
        return c
    }

    /** Đang kéo giãn -> khôi phục; chưa -> bật lại hồ sơ dùng gần nhất (hoặc cài đặt chỉnh tay). */
    private fun quickToggle() {
        if (prefs.active) { Actions.restore(this, "app") { m -> toast(m); reload() }; return }
        val p = Profiles.get(this, prefs.lastProfile)
        when {
            p != null -> Actions.applyProfile(this, p, "app") { m -> toast(m); reload() }
            prefs.k > 1f -> Actions.applyManual(this, prefs.k, prefs.wide, prefs.res, "app") { m -> toast(m); reload() }
            else -> toast("Pilih profil cepat atau geser faktornya dulu")
        }
    }

    private fun toggleFloat() {
        if (FloatingService.running) stopService(Intent(this, FloatingService::class.java)) else startFloat()
        // giao diện tự cập nhật khi dịch vụ báo đã bật/tắt (FloatingService.onState)
    }

    // ---- Thông tin máy
    private fun deviceCard(d: Dev?): View {
        val c = card("Info Perangkat")
        if (d == null) { c.addView(Ui.tv(this, "Membaca info…", 13f, Ui.MUTED)); return c }
        c.addView(kv("Perangkat", d.model))
        c.addView(kv("Sistem Operasi", d.android))
        c.addView(kv("Chip", d.soc))
        c.addView(kv("ABI", d.abi))
        c.addView(kv("RAM", String.format(Locale.US, "%.1f GB", d.ramGb)))
        c.addView(kv("Resolusi Asli", "${wh(d.physW, d.physH)} px"))
        c.addView(kv("Sedang Dipakai", "${wh(d.curW, d.curH)} px" + if (d.overridden) "  (sudah diubah)" else ""))
        c.addView(kv("Rasio Layar", d.aspect))
        c.addView(kv("Ukuran", String.format(Locale.US, "≈ %.2f inch", d.inches)))
        c.addView(kv("Kerapatan (DPI)", if (d.curDpi == d.physDpi) "${d.physDpi}" else "${d.curDpi} (asli ${d.physDpi})"))
        c.addView(kv("Refresh Rate", String.format(Locale.US, "%.0f Hz — didukung: %s", d.hz, d.modes)))
        if (d.redmagic) c.addView(note("Perangkat RedMagic/Nubia terdeteksi ✔"))
        if (!d.viaShizuku) c.addView(note("Belum ada Shizuku: data diambil dari API Android, mungkin ada info bagian yang diubah yang tidak tampil."))
        return c
    }

    // ---- Kéo dãn (chỉnh tay)
    private fun stretchCard(d: Dev?): View {
        bigTv = Ui.tv(this, fmtK(prefs.k), 44f, Ui.RED, true).apply {
            gravity = Gravity.CENTER; letterSpacing = 0.04f; Ui.glowText(this, Ui.RED, 14f)
        }
        infoTv = Ui.tv(this, "", 13f, Ui.TEXT).apply { setPadding(0, dp(8), 0, 0) }
        seek = SeekBar(this).apply {
            Ui.seek(this)
            max = 50; progress = ((prefs.k - 1f) * 100).roundToInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    if (fromUser) { prefs.k = 1f + p / 100f; updatePreview() }
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }

        val c = card("Regangkan Layar (manual)", bigTv!!, seek!!)

        // Preset thông minh theo tỉ lệ máy
        val presets = ArrayList<View>()
        presets.add(Ui.btn(this, "Asli 1.00x", Ui.GRAY) { prefs.k = 1f; buildUi() })
        if (d != null) {
            val a = max(d.physW, d.physH).toFloat() / min(d.physW, d.physH)
            listOf("16:9" to 16f / 9, "2:1" to 2f, "21:9" to 21f / 9).forEach { (name, t) ->
                val k = (t / a * 100).roundToInt() / 100f
                if (k in 1.01f..Stretch.MAX) presets.add(Ui.btn(this, "$name · ${fmtK(k)}", Ui.GRAY) { prefs.wide = true; prefs.k = k; buildUi() })
            }
        }
        c.addView(row(*presets.toTypedArray()))

        c.addView(row(
            Ui.btn(this, "Lebar (bezel atas/bawah)", if (prefs.wide) Ui.RED else Ui.GRAY) { prefs.wide = true; buildUi() },
            Ui.btn(this, "Sempit (bezel kiri/kanan)", if (!prefs.wide) Ui.RED else Ui.GRAY) { prefs.wide = false; buildUi() }
        ))
        c.addView(Ui.switchRow(this, "Stretch Asli", "Isi bezel hitam dengan SurfaceFlinger", prefs.fill) { prefs.fill = !prefs.fill; buildUi() })
        c.addView(Ui.switchRow(this, "Perbaiki Sentuhan", "Mode Pro · eksperimental", prefs.touch) { toggleTouch() })
        c.addView(row(Ui.btn(this, "Diagnostik", Ui.GRAY) { showDiag() }))
        c.addView(row(*listOf(100, 90, 80, 70, 60).map { r ->
            Ui.btn(this, "$r%", if (prefs.res == r) Ui.RED else Ui.GRAY) { prefs.res = r; buildUi() }
        }.toTypedArray()))
        c.addView(infoTv!!)
        c.addView(row(
            Ui.btn(this, "Terapkan") { Actions.applyManual(this, prefs.k, prefs.wide, prefs.res, "app") { m -> toast(m); reload() } },
            Ui.btn(this, "Reset Default", Ui.GRAY) { Actions.restore(this, "app") { m -> toast(m); reload() } }
        ))
        c.addView(row(Ui.btn(this, "+ Simpan jadi profil cepat", Ui.GRAY) { saveCurrent() }))
        c.addView(note("Baris 100%–60% adalah rasio resolusi (turunkan agar perangkat lebih ringan). DPI menyesuaikan sendiri agar ukuran antarmuka tidak berubah."))
        c.addView(note("“Stretch Asli” memaksa SurfaceFlinger meregangkan gambar ke SELURUH panel (bezel hitam hilang). Game tetap melihat layar 16:9 sehingga rasio tidak terkunci. " +
            "Sentuhan: sistem tetap memetakan sesuai area asli sehingga 2 sisi mati/miring. Aktifkan “Perbaiki Sentuhan” (eksperimental, seperti Mode Pro dari Cat) agar aplikasi memutar ulang sentuhan ke posisi yang benar. " +
            "Sentuhan macet: tekan Volume+ 3 kali berturut-turut untuk pemulihan darurat."))
        updatePreview()
        return c
    }

    private fun updatePreview() {
        val d = dev
        val p = Engine.planFor(this, prefs.k, prefs.wide, prefs.res)
        if (p != null && abs1(p.k - prefs.k)) {            // bị kẹp theo giới hạn độ phân giải của máy
            prefs.k = p.k; seek?.progress = ((p.k - 1f) * 100).roundToInt()
        }
        bigTv?.text = fmtK(prefs.k)
        infoTv?.text = if (p == null || d == null) "Info perangkat belum terbaca" else
            "Layar virtual: ${p.vl}×${p.vs} (${DeviceInfo.aspectLabel(p.vl, p.vs)})\n" +
            "DPI: ${if (prefs.active && prefs.baseDpi > 0) prefs.baseDpi else d.curDpi} → ${p.density}\n" +
            (if (prefs.fill && !p.isDefault)
                "Bezel hitam: 0% — terisi penuh dengan stretch ${if (prefs.wide) "vertikal" else "horizontal"} ${fmtK(p.k)}\n"
            else
                String.format(Locale.US, "Bezel hitam: ≈ %.1f%% %s\n", p.barPct, if (prefs.wide) "(atas/bawah)" else "(kiri/kanan)")) +
            "Tingkat stretch maksimal yang aman untuk perangkat ini: ${fmtK(p.maxK)}"
    }

    private fun abs1(x: Float) = kotlin.math.abs(x) > 0.004f

    private fun toggleTouch() {
        if (prefs.touch) {
            prefs.touch = false; buildUi()
            Shizu.call({ it.setTouch(false, 0, 0, 0, 0, 0, 0, 0, false, false) }) { toast("Perbaiki sentuhan sudah dimatikan") }
            return
        }
        dlg()
            .setTitle("Aktifkan perbaiki sentuhan (eksperimental)")
            .setMessage("Aplikasi akan menahan perangkat sentuh dan memutar ulang setiap sentuhan ke posisi yang benar pada gambar yang sudah diregangkan, sehingga 2 sisi tetap bisa ditekan/diusap.\n\n" +
                "• Sentuhan macet: tekan Volume+ 3 kali berturut-turut untuk pemulihan darurat (atau tahan tombol daya untuk restart).\n" +
                "• Sentuhan diputar ulang lewat mekanisme penyisipan event; game/anti-cheat bisa menganggapnya sebagai input yang tidak biasa — pertimbangkan sendiri risikonya.\n\n" +
                "Setelah diaktifkan, ketuk “Terapkan” untuk mengaktifkannya.")
            .setPositiveButton("Aktifkan") { _, _ -> prefs.touch = true; buildUi() }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showDiag() = Engine.diag { text ->
        dlg().setTitle("Diagnostik Stretch").setMessage(text).setPositiveButton("Tutup", null).show()
    }

    // ---- DPI khi khôi phục (Reset)
    /** dp theo chiều dài màn hình: px / (dpi / 160). */
    private fun dpOf(d: Dev, dpi: Int) = (max(d.physW, d.physH) * 160f / dpi).roundToInt()
    private fun dpiOf(d: Dev, dp: Int) = (max(d.physW, d.physH) * 160f / dp).roundToInt()

    private fun resetCard(d: Dev?): View {
        val c = card("DPI saat Pemulihan")
        if (d == null) { c.addView(Ui.tv(this, "Membaca info…", 13f, Ui.MUTED)); return c }
        val dpi = Engine.restoreDensity(prefs, d).first
        val custom = prefs.resetDpi > 0
        c.addView(Ui.tv(this, "Saat menekan Reset / Pulihkan (atau mematikan profil), perangkat akan kembali ke:", 12f, Ui.MUTED))
        c.addView(Ui.tv(this, "$dpi dpi · ${dpOf(d, dpi)} dp", 24f, if (custom) Ui.RED else Ui.TEXT, true).apply { setPadding(0, dp(6), 0, 0) })
        c.addView(Ui.tv(this, if (custom) "Kamu yang mengatur" else "Otomatis: memakai DPI sebelum aplikasi mengubah", 11f, Ui.DIM))
        c.addView(row(
            Ui.btn(this, "Atur DPI…") { editResetDpi(d) },
            Ui.btn(this, "Pakai DPI saat ini", Ui.GRAY) {
                val cur = if (prefs.active && prefs.baseDpi > 0) prefs.baseDpi else d.curDpi
                prefs.resetDpi = cur
                toast("Saat reset akan kembali ke $cur dpi (${dpOf(d, cur)} dp)")
                buildUi()
            },
            Ui.btn(this, "Otomatis", Ui.GRAY) { prefs.resetDpi = 0; buildUi() }
        ))
        c.addView(note("dp = panjang layar ÷ (DPI ÷ 160). Makin rendah DPI, makin besar dp (antarmuka lebih kecil, ruang lebih banyak). " +
            "Jika setelah stretch dimatikan perangkat tidak kembali ke dp yang diinginkan, atur DPI di sini — aplikasi akan memaksanya lagi jika ROM mengubahnya sendiri."))
        return c
    }

    private fun editResetDpi(d: Dev) {
        val start = Engine.restoreDensity(prefs, d).first
        val et = EditText(this).apply {
            setText(start.toString()); setTextColor(Ui.TEXT); setHintTextColor(Ui.DIM); hint = "DPI (contoh 320)"
            inputType = InputType.TYPE_CLASS_NUMBER; setSingleLine(); textSize = 22f; setSelectAllOnFocus(true)
        }
        val dpTv = Ui.tv(this, "", 14f, Ui.RED, true).apply { setPadding(0, dp(6), 0, 0) }
        fun upd() {
            val v = et.text.toString().toIntOrNull()
            dpTv.text = if (v == null || v <= 0) "—" else "= ${dpOf(d, v)} dp (panjang ${max(d.physW, d.physH)} px)"
        }
        et.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(e: Editable?) { upd() }
            override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        upd()
        val presets = listOf(1200, 1000, 900, 800, 720).map { w ->
            Ui.btn(this, "${w}dp", Ui.GRAY) { et.setText(dpiOf(d, w).toString()); et.setSelection(et.text.length) }
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(4))
            addView(Ui.tv(context, "Masukkan DPI, atau pilih cepat berdasarkan lebar dp:", 12f, Ui.MUTED))
            addView(et); addView(dpTv)
            addView(row(*presets.take(3).toTypedArray()))
            addView(row(*presets.drop(3).toTypedArray()))
        }
        fun parse(): Int? {
            val v = et.text.toString().toIntOrNull()
            if (v == null || v < 120 || v > 800) { toast("DPI valid: 120–800"); return null }
            return v
        }
        val b = dlg().setTitle("DPI saat Pemulihan")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Simpan") { _, _ ->
                val v = parse()
                if (v != null) { prefs.resetDpi = v; toast("Saat reset akan kembali ke $v dpi (${dpOf(d, v)} dp)"); buildUi() }
            }
            .setNegativeButton("Batal", null)
        if (!prefs.active && Shizu.granted()) {
            // Đang ở trạng thái bình thường: cho đặt luôn DPI này ngay bây giờ
            b.setNeutralButton("Simpan & atur sekarang") { _, _ ->
                val v = parse()
                if (v != null) {
                    prefs.resetDpi = v
                    Shizu.exec(if (v == d.physDpi) "wm density reset" else "wm density $v") { toast("DPI $v sudah diatur"); reload() }
                }
            }
        }
        b.show()
    }

    // ---- Game + phiên bảo vệ
    private fun gameCard(): View {
        val games = Games.all(this)
        val c = card("Game · Sesi Terlindungi")
        c.addView(Ui.tv(this, "Ketuk ▶ Main: terapkan profil lalu buka game. Saat kamu keluar dari game, layar OTOMATIS kembali normal; kembali ke game, layar otomatis diregangkan lagi.", 12f, Ui.MUTED))
        val ses = SessionService.running
        if (ses != null) {
            c.addView(Ui.tv(this, "● Ada sesi aktif: $ses", 13f, Ui.RED, true).apply { setPadding(0, dp(8), 0, 0) })
            c.addView(row(Ui.btn(this, "Akhiri & Pulihkan") {
                SessionService.stop(this)
                ui.postDelayed({ reload() }, 1500)
            }))
        }
        if (games.isEmpty()) c.addView(note("Belum ada game. Ketuk “+ Tambah game”."))
        games.forEach { c.addView(gameRow(it)) }
        c.addView(row(Ui.btn(this, "+ Tambah Game", Ui.GRAY) { pickGame() }))
        c.addView(note("Sebaiknya terapkan SEBELUM masuk game. Mengubah resolusi di tengah pertandingan bisa membuat game memuat ulang atau keluar."))
        return c
    }

    private fun gameRow(g: GameEntry): View {
        val pm = packageManager
        val label = try { pm.getApplicationInfo(g.pkg, 0).loadLabel(pm).toString() } catch (_: Exception) { null }
        val icon = iconCache.getOrPut(g.pkg) { try { pm.getApplicationIcon(g.pkg) } catch (_: Exception) { null } }
        val prof = Profiles.get(this, g.profile)
        val on = SessionService.running == g.pkg
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(2))
            addView(ImageView(context).apply {
                if (icon != null) setImageDrawable(icon.constantState?.newDrawable() ?: icon) else setImageResource(R.drawable.ic_logo)
            }, LinearLayout.LayoutParams(dp(40), dp(40)))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, dp(6), 0)
                addView(Ui.tv(context, label ?: g.pkg, 14f, if (label != null) Ui.TEXT else Ui.MUTED, true))
                addView(Ui.tv(context, (if (label == null) "belum terpasang · " else "") + "Profil: " + (prof?.name ?: "pengaturan saat ini"), 11f, Ui.DIM))
            }, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(Ui.btn(context, if (on) "Sedang Bermain" else "▶ Main", if (on) Ui.GRAY else Ui.RED) { startSession(g) })
            addView(Ui.btn(context, "⋯", Ui.GRAY) { gameMenu(g) }, LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = dp(6) })
        }
    }

    private fun startSession(g: GameEntry) {
        if (packageManager.getLaunchIntentForPackage(g.pkg) == null) { toast("Game belum terpasang: ${g.pkg}"); return }
        if (!Shizu.granted()) { toast("Perlu aktifkan Shizuku dan beri izin untuk StretchX"); return }
        val prof = Profiles.get(this, g.profile)
            ?: Profile("", "Saat Ini", prefs.k, prefs.wide, prefs.res, prefs.fill, prefs.touch)
        askNotifPermission()
        Actions.applyProfile(this, prof, "game") { m ->
            if (Actions.failed(m)) { toast(m); reload() }
            else {
                toast(m)
                SessionService.start(this, g.pkg, prof)
                ui.postDelayed({ launchPkg(g.pkg); reload() }, 700)
            }
        }
    }

    private fun launchPkg(pkg: String) {
        val i = packageManager.getLaunchIntentForPackage(pkg)
        if (i == null) toast("Tidak bisa membuka $pkg") else startActivity(i)
    }

    private fun gameMenu(g: GameEntry) {
        dlg().setTitle(g.pkg)
            .setItems(arrayOf("Pilih profil untuk game ini", "Hapus dari daftar")) { _, i ->
                when (i) {
                    0 -> chooseGameProfile(g)
                    1 -> { Games.remove(this, g.pkg); buildUi() }
                }
            }
            .show()
    }

    private fun chooseGameProfile(g: GameEntry) {
        val list = Profiles.all(this)
        val names = (listOf("Pengaturan saat ini (manual)") + list.map { "${it.name} — ${it.summary()}" }).toTypedArray()
        dlg().setTitle("Profil untuk game")
            .setItems(names) { _, i -> Games.setProfile(this, g.pkg, if (i == 0) "" else list[i - 1].id); buildUi() }
            .show()
    }

    @Suppress("DEPRECATION")
    private fun pickGame() {
        val pm = packageManager
        val list = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }.sortedBy { it.second.lowercase() }
        dlg().setTitle("Tambah game")
            .setItems(list.map { "${it.second}\n${it.first}" }.toTypedArray()) { _, i -> Games.add(this, list[i].first); buildUi() }
            .show()
    }

    private fun askNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
    }

    // ---- Phím tắt nhanh (Quick Settings)
    private fun tileCard(): View {
        val c = card("Pintasan Cepat")
        c.addView(Ui.tv(this, "Aktifkan/matikan stretch langsung dari panel pintasan perangkat (geser dari atas ke bawah) — tanpa membuka aplikasi, tanpa geser manual. Setiap tile terhubung ke 1 profil tersimpan.", 12f, Ui.MUTED))
        for (slot in 0..2) {
            val p = Profiles.forSlot(this, slot)
            c.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, 0)
                addView(Ui.tv(context, "Tile ${slot + 1}: ${p?.name ?: "—"}", 14f, Ui.TEXT, true), LinearLayout.LayoutParams(0, WRAP, 1f))
                addView(Ui.btn(context, "Ganti profil", Ui.GRAY) { pickTileProfile(slot) })
                addView(Ui.btn(context, "+ Tambah tile", Ui.GRAY) { addTile(slot) }, LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = dp(6) })
            })
        }
        c.addView(note("Jika tombol “+ Tambah tile” tidak memunculkan kotak konfirmasi: geser ke bawah panel pintasan → ikon pensil (Edit) → " +
            "bagian “Tile aplikasi pihak ke-3” → tahan dan seret “StretchX 1/2/3” ke area pintasan. Ketuk tile = aktif, ketuk lagi = pulihkan. " +
            "Tahan lama tile untuk membuka aplikasi."))
        return c
    }

    private fun pickTileProfile(slot: Int) {
        val list = Profiles.all(this)
        if (list.isEmpty()) { toast("Buat profil dulu"); return }
        dlg().setTitle("Profil untuk tile ${slot + 1}")
            .setItems(list.map { "${it.name} — ${it.summary()}" }.toTypedArray()) { _, i -> prefs.setTile(slot, list[i].id); buildUi() }
            .show()
    }

    private fun addTile(slot: Int) {
        val cls = listOf(StretchTile1::class.java, StretchTile2::class.java, StretchTile3::class.java)[slot]
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                val sbm = getSystemService(android.app.StatusBarManager::class.java)
                val p = Profiles.forSlot(this, slot)
                sbm.requestAddTileService(
                    ComponentName(this, cls), p?.name ?: "StretchX ${slot + 1}",
                    Icon.createWithResource(this, R.drawable.ic_tile), mainExecutor
                ) { r ->
                    toast(when (r) {
                        2 -> "Tile sudah ditambahkan ke pintasan ✔"
                        1 -> "Tile ini sudah ada di pintasan"
                        else -> "Belum ditambahkan — seret secara manual (lihat panduan di bawah)"
                    })
                }
                return
            } catch (_: Throwable) {}
        }
        toast("Geser ke bawah panel pintasan → ikon pensil → seret “StretchX ${slot + 1}” dari bagian “Tile aplikasi pihak ke-3” ke atas")
    }

    // ---- Cửa sổ nổi
    private fun floatCard(): View {
        val can = Settings.canDrawOverlays(this)
        val c = card("Jendela Mengambang (pop-up)", Ui.tv(this, if (can) "Izin tampil di atas aplikasi lain: sudah diberikan ✔" else "Perlu memberikan izin tampil di atas aplikasi lain.", 13f, if (can) Ui.OK else Ui.TEXT))
        if (!can) c.addView(row(Ui.btn(this, "Beri Izin") { grantOverlay() }))
        c.addView(row(
            Ui.btn(this, "Aktifkan jendela mengambang") { startFloat() },
            Ui.btn(this, "Matikan", Ui.GRAY) { stopService(Intent(this, FloatingService::class.java)) }
        ))
        c.addView(Ui.switchRow(this, "Sembunyikan/tampilkan dengan Volume −", "Tekan Volume − dua kali saat bermain (butuh Shizuku)", prefs.volHide) {
            prefs.volHide = !prefs.volHide
            if (FloatingService.running)
                startService(Intent(this, FloatingService::class.java).setAction(FloatingService.ACTION_KEYS))
            buildUi()
        })
        c.addView(note("Gelembung mengambang bisa diseret: ketuk untuk membuka bilah pengatur 1.00x–1.50x, baris profil cepat, dan tombol Reset. Notifikasi memiliki tombol “Reset layar”, “Sembunyikan/Tampilkan”, dan “Matikan”."))
        return c
    }

    private fun grantOverlay() {
        if (Shizu.granted()) Shizu.exec("appops set $packageName SYSTEM_ALERT_WINDOW allow") { reload() }
        else startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    private fun startFloat() {
        if (!Settings.canDrawOverlays(this)) { grantOverlay(); toast("Berikan izin dulu lalu ketuk lagi"); return }
        askNotifPermission()
        startForegroundService(Intent(this, FloatingService::class.java))
        toast("Gelembung mengambang sudah diaktifkan")
    }
}
