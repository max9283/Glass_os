package com.glassos.launcher

import android.app.Activity
import android.app.ActivityManager
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.widget.BaseAdapter
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var root: FrameLayout
    private lateinit var wallView: ImageView
    private lateinit var homeLayer: LinearLayout
    private lateinit var homeScroll: ScrollView
    private lateinit var homeCol: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private lateinit var drawerLayer: FrameLayout
    private lateinit var quickLayer: FrameLayout
    private lateinit var settingsLayer: FrameLayout
    private lateinit var menuLayer: FrameLayout
    private lateinit var grid: GridView
    private lateinit var searchBox: EditText
    private lateinit var webRow: TextView
    private val adapter = AppAdapter()

    private var settingsScroll: ScrollView? = null
    private var timeText: TextView? = null
    private var dateText: TextView? = null
    private var greetText: TextView? = null
    private var batRing: RingView? = null
    private var ramRing: RingView? = null
    private var stoRing: RingView? = null
    private var torchLabel: TextView? = null
    private var torchOn = false
    private var hiddenOpen = false

    private var apps: List<AppInfo> = emptyList()
    private var sharp: Bitmap? = null
    private var screenW = 1080
    private var screenH = 2400
    private var insetTop = 0
    private var insetBottom = 0
    private var imeBottom = 0
    private val thumbCache = HashMap<String, Bitmap>()

    private var downX = 0f
    private var downY = 0f
    private var downT = 0L
    private var gridTopAtDown = true
    private var homeTopAtDown = true
    private var homeBottomAtDown = true

    private val accents = intArrayOf(
        0xFF6FD3FF.toInt(), 0xFF7C8CFF.toInt(), 0xFFC38BFF.toInt(), 0xFFFF7EB6.toInt(),
        0xFFFF8A5B.toInt(), 0xFFFFD166.toInt(), 0xFF5EEAA0.toInt(), 0xFFFFFFFF.toInt()
    )

    private val tickReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateLive()
        }
    }
    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            loadApps()
        }
    }

    // ------------------------------------------------------------------ lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false

        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(dm)
        screenW = dm.widthPixels
        screenH = dm.heightPixels

        root = FrameLayout(this)
        wallView = ImageView(this)
        wallView.scaleType = ImageView.ScaleType.CENTER_CROP
        root.addView(wallView, MATCH, MATCH)

        homeLayer = LinearLayout(this)
        homeLayer.orientation = LinearLayout.VERTICAL
        homeScroll = ScrollView(this)
        homeScroll.isVerticalScrollBarEnabled = false
        homeScroll.overScrollMode = View.OVER_SCROLL_NEVER
        homeScroll.isFillViewport = true
        homeCol = LinearLayout(this)
        homeCol.orientation = LinearLayout.VERTICAL
        homeCol.setPadding(dp(16), 0, dp(16), 0)
        homeScroll.addView(homeCol, MATCH, WRAP)
        homeLayer.addView(homeScroll, lp(MATCH, 0, 1f))
        bottomBar = LinearLayout(this)
        bottomBar.orientation = LinearLayout.VERTICAL
        homeLayer.addView(bottomBar, lp(MATCH, WRAP))
        root.addView(homeLayer, MATCH, MATCH)

        drawerLayer = overlay()
        quickLayer = overlay()
        settingsLayer = overlay()
        menuLayer = overlay()
        root.addView(drawerLayer, MATCH, MATCH)
        root.addView(quickLayer, MATCH, MATCH)
        root.addView(settingsLayer, MATCH, MATCH)
        root.addView(menuLayer, MATCH, MATCH)

        buildDrawer()
        buildQuick()

        setContentView(root)
        WindowCompat.getInsetsController(window, root).isAppearanceLightStatusBars = false

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, ins ->
            val bars = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = ins.getInsets(WindowInsetsCompat.Type.ime())
            insetTop = bars.top
            insetBottom = bars.bottom
            imeBottom = ime.bottom
            applyInsets()
            WindowInsetsCompat.CONSUMED
        }

        Backdrop.configure(prefs)
        renderWallpaper()
        applyInsets()
        rebuildAll()
        loadApps()
    }

    override fun onStart() {
        super.onStart()
        val tick = IntentFilter()
        tick.addAction(Intent.ACTION_TIME_TICK)
        tick.addAction(Intent.ACTION_TIME_CHANGED)
        tick.addAction(Intent.ACTION_TIMEZONE_CHANGED)
        tick.addAction(Intent.ACTION_BATTERY_CHANGED)
        ContextCompat.registerReceiver(this, tickReceiver, tick, ContextCompat.RECEIVER_NOT_EXPORTED)
        val pk = IntentFilter()
        pk.addAction(Intent.ACTION_PACKAGE_ADDED)
        pk.addAction(Intent.ACTION_PACKAGE_REMOVED)
        pk.addAction(Intent.ACTION_PACKAGE_CHANGED)
        pk.addDataScheme("package")
        ContextCompat.registerReceiver(this, pkgReceiver, pk, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStop() {
        super.onStop()
        try {
            unregisterReceiver(tickReceiver)
            unregisterReceiver(pkgReceiver)
        } catch (e: Exception) {
        }
    }

    override fun onResume() {
        super.onResume()
        updateLive()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent?.action == Intent.ACTION_MAIN) {
            closeAll()
            homeScroll.smoothScrollTo(0, 0)
        }
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        when {
            vis(menuLayer) -> hideLayer(menuLayer)
            vis(settingsLayer) -> hideLayer(settingsLayer)
            vis(quickLayer) -> hideLayer(quickLayer)
            vis(drawerLayer) -> closeDrawer()
            else -> homeScroll.smoothScrollTo(0, 0)
        }
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 77 && resultCode == RESULT_OK) {
            val u = data?.data
            if (u != null) saveCustomWallpaper(u)
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX
                downY = ev.rawY
                downT = ev.eventTime
                gridTopAtDown = !grid.canScrollVertically(-1)
                homeTopAtDown = !homeScroll.canScrollVertically(-1)
                homeBottomAtDown = !homeScroll.canScrollVertically(1)
            }
            MotionEvent.ACTION_UP -> {
                val dx = ev.rawX - downX
                val dy = ev.rawY - downY
                val dt = ev.eventTime - downT
                if (dt < 800 && abs(dy) > dp(110) && abs(dy) > abs(dx) * 1.5f) handleSwipe(dy < 0)
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun handleSwipe(up: Boolean) {
        when {
            vis(menuLayer) || vis(settingsLayer) -> {}
            vis(drawerLayer) -> if (!up && gridTopAtDown) closeDrawer()
            vis(quickLayer) -> if (up) hideLayer(quickLayer)
            else -> if (up) {
                if (homeBottomAtDown) openDrawer(false)
            } else {
                if (homeTopAtDown) showLayer(quickLayer)
            }
        }
    }

    // ------------------------------------------------------------------ layout helpers

    private fun overlay(): FrameLayout {
        val f = FrameLayout(this)
        f.visibility = View.GONE
        f.isClickable = true
        return f
    }

    private fun vis(v: View): Boolean = v.visibility == View.VISIBLE

    private fun applyInsets() {
        val bottom = max(insetBottom, imeBottom)
        homeLayer.setPadding(0, insetTop, 0, bottom)
        for (l in listOf(drawerLayer, quickLayer, settingsLayer, menuLayer)) {
            l.setPadding(dp(10), insetTop + dp(6), dp(10), bottom + dp(6))
        }
    }

    private fun showLayer(v: View) {
        v.alpha = 0f
        v.translationY = dp(36).toFloat()
        v.visibility = View.VISIBLE
        v.animate().alpha(1f).translationY(0f).setDuration(220).start()
    }

    private fun hideLayer(v: View) {
        if (!vis(v)) return
        hideKeyboard()
        v.animate().alpha(0f).translationY(dp(36).toFloat()).setDuration(160).withEndAction {
            v.visibility = View.GONE
            v.translationY = 0f
            v.alpha = 1f
        }.start()
    }

    private fun closeAll() {
        for (l in listOf(menuLayer, settingsLayer, quickLayer, drawerLayer)) {
            l.animate().cancel()
            l.visibility = View.GONE
            l.alpha = 1f
            l.translationY = 0f
        }
        hideKeyboard()
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(root.windowToken, 0)
    }

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    }

    private fun haptic(v: View) {
        if (prefs.haptics) v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    private fun scrim(onClick: () -> Unit, a: Int = 90): View {
        val v = View(this)
        v.setBackgroundColor(argb(a, 0))
        v.setOnClickListener { onClick() }
        return v
    }

    // ------------------------------------------------------------------ wallpaper / apps

    private fun renderWallpaper() {
        val id = prefs.wallpaper
        var b: Bitmap? = null
        if (id == "custom") b = Wallpapers.loadCustom(this, screenW, screenH)
        if (b == null) b = Wallpapers.render(Wallpapers.byId(if (id == "custom") "aurora" else id), screenW, screenH)
        if (prefs.dim > 0) Canvas(b).drawColor(argb(prefs.dim * 255 / 100, 0))
        sharp = b
        wallView.setImageBitmap(b)
        Backdrop.rebuild(b, prefs.blur)
    }

    private fun applyLook(newWallpaper: Boolean) {
        Backdrop.configure(prefs)
        val s = sharp
        if (newWallpaper || s == null) renderWallpaper() else Backdrop.rebuild(s, prefs.blur)
        invalidateTree(root)
    }

    private fun loadApps() {
        Thread {
            val pm = packageManager
            val i = Intent(Intent.ACTION_MAIN)
            i.addCategory(Intent.CATEGORY_LAUNCHER)
            val list = pm.queryIntentActivities(i, 0)
                .filter { it.activityInfo.packageName != packageName }
                .distinctBy { it.activityInfo.packageName }
                .map { AppInfo(it.activityInfo.packageName, it.loadLabel(pm).toString(), it.loadIcon(pm)) }
                .sortedBy { it.label.lowercase() }
            runOnUiThread {
                apps = list
                IconStyler.clear()
                initDefaults()
                rebuildAll()
            }
        }.start()
    }

    private fun initDefaults() {
        if (prefs.dockInit || apps.isEmpty()) return
        val pm = packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        )
        val dock = mutableListOf<String>()
        for (candidate in intents) {
            val pkg = pm.resolveActivity(candidate, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            if (pkg != null && apps.any { a -> a.pkg == pkg } && !dock.contains(pkg)) dock.add(pkg)
        }
        prefs.dock = dock
        prefs.dockInit = true
    }

    private fun appByPkg(pkg: String): AppInfo? = apps.firstOrNull { it.pkg == pkg }

    private fun visibleApps(): List<AppInfo> {
        val h = prefs.hidden
        return apps.filter { !h.contains(it.pkg) }
    }

    private fun launch(app: AppInfo) {
        val i = packageManager.getLaunchIntentForPackage(app.pkg)
        if (i == null) {
            toast(t("Can't open this app", "Не удалось открыть приложение"))
            return
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(i)
        } catch (e: Exception) {
            toast(t("Can't open this app", "Не удалось открыть приложение"))
        }
        if (vis(drawerLayer)) {
            drawerLayer.visibility = View.GONE
            hideKeyboard()
        }
    }

    private fun rebuildAll() {
        buildHome()
        buildBottom()
        refreshDrawer()
        updateLive()
    }

    // ------------------------------------------------------------------ home screen

    private fun appCell(app: AppInfo, withLabel: Boolean, baseDp: Int = 56): View {
        val px = dp((baseDp * prefs.iconScale / 100f).toInt())
        val cell = LinearLayout(this)
        cell.orientation = LinearLayout.VERTICAL
        cell.gravity = Gravity.CENTER_HORIZONTAL
        cell.setPadding(dp(2), dp(6), dp(2), dp(6))
        val iv = ImageView(this)
        iv.setImageDrawable(IconStyler.get(this, app, prefs.iconPack, px, prefs.accent))
        cell.addView(iv, lp(px, px))
        if (withLabel && prefs.labels) {
            val tv = label(app.label, 11f, 0.95f)
            tv.maxLines = 1
            tv.ellipsize = TextUtils.TruncateAt.END
            tv.gravity = Gravity.CENTER
            tv.setPadding(0, dp(4), 0, 0)
            cell.addView(tv, lp(MATCH, WRAP))
        }
        cell.setOnClickListener { launch(app) }
        cell.setOnLongClickListener {
            haptic(it)
            showAppMenu(app)
            true
        }
        return cell
    }

    private fun buildHome() {
        homeCol.removeAllViews()
        timeText = null
        dateText = null
        greetText = null
        batRing = null
        ramRing = null
        stoRing = null
        if (prefs.showClock) homeCol.addView(buildClock(), lp(MATCH, WRAP))
        if (prefs.showStats) homeCol.addView(buildStats(), lp(MATCH, WRAP).apply { topMargin = dp(14) })
        if (prefs.showNotes) homeCol.addView(buildNotes(), lp(MATCH, WRAP).apply { topMargin = dp(12) })
        if (prefs.showPinned) homeCol.addView(buildPinned(), lp(MATCH, WRAP).apply { topMargin = dp(12) })
        val sp = View(this)
        sp.setOnLongClickListener {
            haptic(it)
            openSettings()
            true
        }
        homeCol.addView(sp, lp(MATCH, dp(140), 1f))
    }

    private fun buildClock(): View {
        val style = prefs.clockStyle
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = if (style == 1) Gravity.START else Gravity.CENTER_HORIZONTAL
        col.setPadding(dp(10), dp(if (style == 2) 14 else 26), dp(10), dp(if (style == 2) 14 else 6))

        if (prefs.showGreeting) {
            val g = label("", 15f, 0.9f)
            greetText = g
            col.addView(g, lp(WRAP, WRAP))
        }
        val tt = label("", if (style == 2) 60f else 84f)
        tt.typeface = Typeface.create(if (style == 2) "sans-serif-medium" else "sans-serif-thin", Typeface.NORMAL)
        tt.includeFontPadding = false
        timeText = tt
        col.addView(tt, lp(WRAP, WRAP))
        val dd = label("", 16f, 0.92f)
        dateText = dd
        col.addView(dd, lp(WRAP, WRAP))

        if (style == 2) {
            val panel = GlassPanel(this, 30f)
            col.gravity = Gravity.CENTER_HORIZONTAL
            panel.addView(col, FrameLayout.LayoutParams(MATCH, WRAP))
            return panel
        }
        return col
    }

    private fun buildStats(): View {
        val panel = GlassPanel(this, 28f)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(dp(8), dp(10), dp(8), dp(8))
        val b = RingView(this, t("Battery", "Батарея"))
        val r = RingView(this, t("Memory", "Память"))
        val s = RingView(this, t("Storage", "Хранилище"))
        batRing = b
        ramRing = r
        stoRing = s
        row.addView(b, lp(0, dp(116), 1f))
        row.addView(r, lp(0, dp(116), 1f))
        row.addView(s, lp(0, dp(116), 1f))
        panel.addView(row, FrameLayout.LayoutParams(MATCH, WRAP))
        return panel
    }

    private fun buildNotes(): View {
        val panel = GlassPanel(this, 26f)
        val et = EditText(this)
        et.setText(prefs.notes)
        et.hint = t("Quick notes…", "Быстрые заметки…")
        et.setTextColor(Color.WHITE)
        et.setHintTextColor(argb(140, 0xFFFFFF))
        et.textSize = 15f
        et.background = null
        et.setPadding(dp(18), dp(14), dp(18), dp(14))
        et.minLines = 3
        et.gravity = Gravity.TOP
        et.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        et.addTextChangedListener(watcher { prefs.notes = it })
        panel.addView(et, FrameLayout.LayoutParams(MATCH, WRAP))
        return panel
    }

    private fun buildPinned(): View {
        val panel = GlassPanel(this, 28f)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(8), dp(8), dp(8), dp(8))
        val list = prefs.pinned.mapNotNull { appByPkg(it) }
        val cols = prefs.columns
        if (list.isEmpty()) {
            val tv = label(
                t("Long-press an app in the drawer to pin it here", "Удерживайте приложение в списке, чтобы закрепить его здесь"),
                14f, 0.8f
            )
            tv.setPadding(dp(12), dp(14), dp(12), dp(14))
            col.addView(tv)
        } else {
            for (chunk in list.chunked(cols)) {
                val r = LinearLayout(this)
                r.orientation = LinearLayout.HORIZONTAL
                for (a in chunk) r.addView(appCell(a, true), lp(0, WRAP, 1f))
                for (k in 0 until cols - chunk.size) r.addView(View(this), lp(0, 1, 1f))
                col.addView(r, lp(MATCH, WRAP))
            }
        }
        panel.addView(col, FrameLayout.LayoutParams(MATCH, WRAP))
        return panel
    }

    private fun buildBottom() {
        bottomBar.removeAllViews()
        bottomBar.setPadding(dp(16), dp(6), dp(16), dp(10))
        if (prefs.showSearch) {
            val pill = GlassPanel(this, 26f)
            val tv = label("🔍  " + t("Search apps", "Поиск приложений"), 15f, 0.9f)
            tv.setPadding(dp(20), dp(14), dp(20), dp(14))
            pill.addView(tv, FrameLayout.LayoutParams(MATCH, WRAP))
            pill.setOnClickListener { openDrawer(true) }
            bottomBar.addView(pill, lp(MATCH, WRAP).apply { bottomMargin = dp(10) })
        }
        val dock = GlassPanel(this, 34f)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(10), dp(10), dp(10), dp(10))
        for (pkg in prefs.dock.take(4)) {
            val a = appByPkg(pkg)
            if (a != null) row.addView(appCell(a, false), lp(0, WRAP, 1f))
        }
        val holder = FrameLayout(this)
        val di = DrawerIconView(this)
        holder.addView(di, FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER))
        holder.setOnClickListener { openDrawer(false) }
        row.addView(holder, lp(0, dp(56), 1f))
        dock.addView(row, FrameLayout.LayoutParams(MATCH, WRAP))
        bottomBar.addView(dock, lp(MATCH, WRAP))
    }

    private fun updateLive() {
        val now = Date()
        timeText?.text = SimpleDateFormat(if (prefs.clock24) "HH:mm" else "h:mm", Locale.getDefault()).format(now)
        dateText?.text = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now)
        val h = SimpleDateFormat("H", Locale.getDefault()).format(now).toIntOrNull() ?: 12
        greetText?.text = when {
            h < 5 -> t("Good night", "Доброй ночи")
            h < 12 -> t("Good morning", "Доброе утро")
            h < 18 -> t("Good afternoon", "Добрый день")
            else -> t("Good evening", "Добрый вечер")
        }

        val bi = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (bi != null) {
            val lvl = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
            val sc = max(1, bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100))
            val st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
            batRing?.set(lvl / sc.toFloat(), if (charging) "⚡ " + t("charging", "зарядка") else "")
        }
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val usedRam = (mi.totalMem - mi.availMem).toFloat()
        ramRing?.set(usedRam / max(1L, mi.totalMem).toFloat(), gb(mi.totalMem - mi.availMem) + " / " + gb(mi.totalMem))
        try {
            val sf = StatFs(Environment.getDataDirectory().path)
            val total = sf.blockCountLong * sf.blockSizeLong
            val free = sf.availableBlocksLong * sf.blockSizeLong
            stoRing?.set((total - free).toFloat() / max(1L, total).toFloat(), gb(total - free) + " / " + gb(total))
        } catch (e: Exception) {
        }
    }

    private fun gb(bytes: Long): String {
        val g = bytes / 1073741824.0
        return String.format(Locale.US, "%.1f", g) + t(" GB", " ГБ")
    }

    // ------------------------------------------------------------------ drawer

    private inner class AppAdapter : BaseAdapter() {
        var items: List<AppInfo> = emptyList()
        override fun getCount(): Int = items.size
        override fun getItem(position: Int): Any = items[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View =
            appCell(items[position], true)
    }

    private fun buildDrawer() {
        drawerLayer.addView(scrim({ closeDrawer() }), MATCH, MATCH)
        val panel = GlassPanel(this, 32f)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(14), dp(2), dp(14), dp(8))

        val handleBox = FrameLayout(this)
        val bar = View(this)
        bar.background = rounded(argb(150, 0xFFFFFF), dp(3).toFloat())
        handleBox.addView(bar, FrameLayout.LayoutParams(dp(44), dp(5), Gravity.CENTER))
        handleBox.setOnClickListener { closeDrawer() }
        col.addView(handleBox, lp(MATCH, dp(26)))

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        searchBox = EditText(this)
        searchBox.hint = "🔍  " + t("Search apps", "Поиск приложений")
        searchBox.setHintTextColor(argb(160, 0xFFFFFF))
        searchBox.setTextColor(Color.WHITE)
        searchBox.textSize = 16f
        searchBox.background = rounded(argb(45, 0xFFFFFF), dp(24).toFloat(), argb(70, 0xFFFFFF), 1)
        searchBox.setPadding(dp(18), dp(12), dp(18), dp(12))
        searchBox.isSingleLine = true
        searchBox.imeOptions = EditorInfo.IME_ACTION_GO
        searchBox.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        searchBox.addTextChangedListener(watcher { filterApps(it) })
        searchBox.setOnEditorActionListener { _, _, _ ->
            val first = adapter.items.firstOrNull()
            if (first != null) launch(first) else if (searchBox.text.isNotEmpty()) webSearch(searchBox.text.toString())
            true
        }
        row.addView(searchBox, lp(0, WRAP, 1f))
        val gear = label("⚙", 24f)
        gear.setPadding(dp(14), dp(6), dp(6), dp(6))
        gear.setOnClickListener { openSettings() }
        row.addView(gear, lp(WRAP, WRAP))
        col.addView(row, lp(MATCH, WRAP).apply { bottomMargin = dp(10) })

        webRow = label("", 16f, 0.9f)
        webRow.visibility = View.GONE
        webRow.setPadding(dp(8), dp(14), dp(8), dp(14))
        webRow.setOnClickListener { webSearch(searchBox.text.toString()) }
        col.addView(webRow, lp(MATCH, WRAP))

        grid = GridView(this)
        grid.numColumns = prefs.columns
        grid.verticalSpacing = dp(8)
        grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.selector = ColorDrawable(Color.TRANSPARENT)
        grid.isVerticalScrollBarEnabled = false
        grid.adapter = adapter
        col.addView(grid, lp(MATCH, 0, 1f))

        panel.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
        drawerLayer.addView(panel, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun refreshDrawer() {
        grid.numColumns = prefs.columns
        filterApps(searchBox.text.toString())
    }

    private fun filterApps(q: String) {
        val all = visibleApps()
        val query = q.trim().lowercase()
        val res = if (query.isEmpty()) all else all.filter { it.label.lowercase().contains(query) }
        adapter.items = res
        adapter.notifyDataSetChanged()
        if (query.isNotEmpty() && res.isEmpty()) {
            webRow.text = "🌐  " + t("Search the web for “", "Искать в интернете «") + q.trim() + "”"
            webRow.visibility = View.VISIBLE
        } else {
            webRow.visibility = View.GONE
        }
    }

    private fun webSearch(q: String) {
        try {
            val i = Intent(Intent.ACTION_WEB_SEARCH)
            i.putExtra("query", q)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(i)
        } catch (e: Exception) {
            try {
                val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q)))
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
            } catch (e2: Exception) {
                toast(t("No browser found", "Браузер не найден"))
            }
        }
    }

    private fun openDrawer(focusSearch: Boolean) {
        searchBox.setText("")
        refreshDrawer()
        showLayer(drawerLayer)
        grid.setSelection(0)
        if (focusSearch) {
            searchBox.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            searchBox.postDelayed({ imm.showSoftInput(searchBox, InputMethodManager.SHOW_IMPLICIT) }, 250)
        }
    }

    private fun closeDrawer() {
        hideLayer(drawerLayer)
    }

    // ------------------------------------------------------------------ control center

    private fun buildQuick() {
        quickLayer.addView(scrim({ hideLayer(quickLayer) }, 70), MATCH, MATCH)
        val panel = GlassPanel(this, 30f)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(14), dp(14), dp(14), dp(16))

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(6), 0, dp(6), dp(10))
        head.addView(label(t("Control Center", "Пункт управления"), 19f, 1f, true), lp(0, WRAP, 1f))
        val gear = label("⚙", 24f)
        gear.setOnClickListener {
            hideLayer(quickLayer)
            openSettings()
        }
        head.addView(gear, lp(WRAP, WRAP))
        col.addView(head, lp(MATCH, WRAP))

        val r1 = LinearLayout(this)
        r1.orientation = LinearLayout.HORIZONTAL
        val r2 = LinearLayout(this)
        r2.orientation = LinearLayout.HORIZONTAL
        r1.addView(tile("📶", t("Wi-Fi", "Wi-Fi")) { openSys(Settings.ACTION_WIFI_SETTINGS) }, lp(0, dp(84), 1f))
        r1.addView(tile("🔵", "Bluetooth") { openSys(Settings.ACTION_BLUETOOTH_SETTINGS) }, lp(0, dp(84), 1f))
        r1.addView(tile("🔦", t("Torch", "Фонарик")) { toggleTorch() }, lp(0, dp(84), 1f))
        r1.addView(tile("✈️", t("Airplane", "Авиарежим")) { openSys(Settings.ACTION_AIRPLANE_MODE_SETTINGS) }, lp(0, dp(84), 1f))
        r2.addView(tile("📍", t("Location", "Геопозиция")) { openSys(Settings.ACTION_LOCATION_SOURCE_SETTINGS) }, lp(0, dp(84), 1f))
        r2.addView(tile("🔆", t("Display", "Экран")) { openSys(Settings.ACTION_DISPLAY_SETTINGS) }, lp(0, dp(84), 1f))
        r2.addView(tile("🔋", t("Saver", "Экономия")) { openSys(Settings.ACTION_BATTERY_SAVER_SETTINGS) }, lp(0, dp(84), 1f))
        r2.addView(tile("🔔", t("Sound", "Звук")) { openSys(Settings.ACTION_SOUND_SETTINGS) }, lp(0, dp(84), 1f))
        col.addView(r1, lp(MATCH, WRAP))
        col.addView(r2, lp(MATCH, WRAP))

        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val vrow = LinearLayout(this)
        vrow.orientation = LinearLayout.HORIZONTAL
        vrow.gravity = Gravity.CENTER_VERTICAL
        vrow.setPadding(dp(8), dp(14), dp(8), 0)
        vrow.addView(label("🔊", 20f), lp(WRAP, WRAP))
        val sb = SeekBar(this)
        sb.max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        sb.progress = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        sb.progressTintList = ColorStateList.valueOf(Color.WHITE)
        sb.thumbTintList = ColorStateList.valueOf(Color.WHITE)
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) am.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0)
            }

            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        vrow.addView(sb, lp(0, WRAP, 1f))
        col.addView(vrow, lp(MATCH, WRAP))

        panel.addView(col, FrameLayout.LayoutParams(MATCH, WRAP))
        quickLayer.addView(panel, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP))
    }

    private fun tile(icon: String, name: String, onClick: () -> Unit): View {
        val p = GlassPanel(this, 22f)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER
        col.addView(label(icon, 24f), lp(WRAP, WRAP))
        val l = label(name, 11f, 0.95f)
        l.maxLines = 1
        l.ellipsize = TextUtils.TruncateAt.END
        l.setPadding(dp(2), dp(4), dp(2), 0)
        col.addView(l, lp(WRAP, WRAP))
        if (icon == "🔦") torchLabel = l
        p.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
        p.setOnClickListener { onClick() }
        val w = FrameLayout(this)
        w.setPadding(dp(4), dp(4), dp(4), dp(4))
        w.addView(p, FrameLayout.LayoutParams(MATCH, MATCH))
        return w
    }

    private fun openSys(action: String) {
        try {
            val i = Intent(action)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(i)
            hideLayer(quickLayer)
        } catch (e: Exception) {
            toast(t("Not available on this device", "Недоступно на этом устройстве"))
        }
    }

    private fun toggleTorch() {
        try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            var id: String? = null
            for (cid in cm.cameraIdList) {
                if (cm.getCameraCharacteristics(cid).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true) {
                    id = cid
                    break
                }
            }
            if (id == null) {
                toast(t("No flashlight found", "Фонарик не найден"))
                return
            }
            torchOn = !torchOn
            cm.setTorchMode(id, torchOn)
            torchLabel?.text = if (torchOn) t("Torch on", "Включён") else t("Torch", "Фонарик")
        } catch (e: Exception) {
            torchOn = false
            toast(t("Flashlight unavailable", "Фонарик недоступен"))
        }
    }

    // ------------------------------------------------------------------ app menu

    private fun showAppMenu(app: AppInfo) {
        menuLayer.removeAllViews()
        menuLayer.addView(scrim({ hideLayer(menuLayer) }, 110), MATCH, MATCH)
        val panel = GlassPanel(this, 28f)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(8), dp(14), dp(8), dp(10))

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(12), 0, dp(12), dp(8))
        val iv = ImageView(this)
        iv.setImageDrawable(IconStyler.get(this, app, prefs.iconPack, dp(44), prefs.accent))
        head.addView(iv, lp(dp(44), dp(44)))
        val nm = label(app.label, 17f, 1f, true)
        nm.maxLines = 1
        nm.ellipsize = TextUtils.TruncateAt.END
        nm.setPadding(dp(12), 0, 0, 0)
        head.addView(nm, lp(0, WRAP, 1f))
        col.addView(head, lp(MATCH, WRAP))

        val pinned = prefs.pinned.contains(app.pkg)
        col.addView(menuRow("📌", if (pinned) t("Unpin from home", "Открепить с экрана") else t("Pin to home", "Закрепить на экране")) {
            val l = prefs.pinned
            if (pinned) l.remove(app.pkg) else l.add(app.pkg)
            prefs.pinned = l
            rebuildAll()
        })
        val inDock = prefs.dock.contains(app.pkg)
        col.addView(menuRow("⚓", if (inDock) t("Remove from dock", "Убрать из дока") else t("Add to dock", "Добавить в док")) {
            val l = prefs.dock
            if (inDock) {
                l.remove(app.pkg)
            } else if (l.size >= 4) {
                toast(t("Dock is full (4 apps)", "Док заполнен (4 приложения)"))
            } else {
                l.add(app.pkg)
            }
            prefs.dock = l
            rebuildAll()
        })
        col.addView(menuRow("🙈", t("Hide app", "Скрыть приложение")) {
            val l = prefs.hidden
            if (!l.contains(app.pkg)) l.add(app.pkg)
            prefs.hidden = l
            rebuildAll()
        })
        col.addView(menuRow("ℹ️", t("App info", "О приложении")) {
            try {
                val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.pkg))
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
            } catch (e: Exception) {
            }
        })
        col.addView(menuRow("🗑", t("Uninstall", "Удалить")) {
            try {
                val i = Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.pkg))
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
            } catch (e: Exception) {
            }
        })

        panel.addView(col, FrameLayout.LayoutParams(MATCH, WRAP))
        menuLayer.addView(panel, FrameLayout.LayoutParams(dp(290), WRAP, Gravity.CENTER))
        showLayer(menuLayer)
    }

    private fun menuRow(icon: String, text: String, action: () -> Unit): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(14), dp(13), dp(14), dp(13))
        row.addView(label(icon, 18f), lp(dp(34), WRAP))
        row.addView(label(text, 16f), lp(0, WRAP, 1f))
        row.setOnClickListener {
            hideLayer(menuLayer)
            action()
        }
        return row
    }

    // ------------------------------------------------------------------ settings

    private fun openSettings() {
        buildSettings()
        hideLayer(quickLayer)
        if (vis(drawerLayer)) {
            drawerLayer.visibility = View.GONE
            hideKeyboard()
        }
        showLayer(settingsLayer)
    }

    private fun chip(text: String, selected: Boolean, onClick: () -> Unit): View {
        val tv = label(text, 14f, 1f, selected)
        tv.setPadding(dp(16), dp(9), dp(16), dp(9))
        val bg = if (selected) argb(130, prefs.accent) else argb(40, 0xFFFFFF)
        tv.background = rounded(bg, dp(20).toFloat(), if (selected) argb(220, 0xFFFFFF) else argb(70, 0xFFFFFF), dp(1))
        tv.setOnClickListener { onClick() }
        return tv
    }

    private fun chipRow(vararg chips: View): View {
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        for (c in chips) row.addView(c, lp(WRAP, WRAP).apply { rightMargin = dp(8) })
        hs.addView(row)
        return hs
    }

    private fun switchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(6), 0, dp(6))
        row.addView(label(title, 16f), lp(0, WRAP, 1f))
        val sw = Switch(this)
        sw.isChecked = checked
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        sw.thumbTintList = ColorStateList(states, intArrayOf(prefs.accent, argb(220, 0xFFFFFF)))
        sw.trackTintList = ColorStateList(states, intArrayOf(argb(140, prefs.accent), argb(80, 0xFFFFFF)))
        sw.setOnCheckedChangeListener { _, v -> onChange(v) }
        row.addView(sw, lp(WRAP, WRAP))
        return row
    }

    private fun seekRow(parent: LinearLayout, title: String, lo: Int, hi: Int, value: Int, live: Boolean, onChange: (Int) -> Unit) {
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        val vv = label(value.toString(), 14f, 0.7f)
        head.addView(label(title, 16f), lp(0, WRAP, 1f))
        head.addView(vv, lp(WRAP, WRAP))
        val sb = SeekBar(this)
        sb.max = hi - lo
        sb.progress = value - lo
        sb.progressTintList = ColorStateList.valueOf(prefs.accent)
        sb.thumbTintList = ColorStateList.valueOf(prefs.accent)
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                vv.text = (p + lo).toString()
                if (live && fromUser) onChange(p + lo)
            }

            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {
                if (!live) onChange((s?.progress ?: 0) + lo)
            }
        })
        parent.addView(head, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        parent.addView(sb, lp(MATCH, WRAP))
    }

    private fun wallThumb(id: String): Bitmap? {
        val cached = thumbCache[id]
        if (cached != null) return cached
        val b: Bitmap? = if (id == "custom") {
            val f = Wallpapers.customFile(this)
            if (f.exists()) {
                val o = BitmapFactory.Options()
                o.inSampleSize = 8
                BitmapFactory.decodeFile(f.path, o)
            } else null
        } else {
            Wallpapers.render(Wallpapers.byId(id), 135, 292)
        }
        if (b != null) thumbCache[id] = b
        return b
    }

    private fun tileFrame(selected: Boolean): LinearLayout {
        val f = LinearLayout(this)
        f.orientation = LinearLayout.VERTICAL
        f.gravity = Gravity.CENTER_HORIZONTAL
        f.setPadding(dp(3), dp(3), dp(3), dp(3))
        f.background = rounded(0, dp(18).toFloat(), if (selected) Color.WHITE else 0, if (selected) dp(2) else 0)
        return f
    }

    private fun wallTile(id: String, name: String): View {
        val selected = prefs.wallpaper == id
        val f = tileFrame(selected)
        val iv = ImageView(this)
        iv.scaleType = ImageView.ScaleType.CENTER_CROP
        val b = wallThumb(id)
        if (b != null) {
            iv.setImageBitmap(b)
        } else {
            iv.setBackgroundColor(argb(50, 0xFFFFFF))
        }
        iv.clipToOutline = true
        iv.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(15).toFloat())
            }
        }
        f.addView(iv, lp(dp(72), dp(128)))
        if (b == null) {
            // empty "gallery" tile: draw a plus sign on top
            f.removeAllViews()
            val plus = label("＋", 30f)
            plus.gravity = Gravity.CENTER
            plus.background = rounded(argb(50, 0xFFFFFF), dp(15).toFloat(), argb(90, 0xFFFFFF), dp(1))
            f.addView(plus, lp(dp(72), dp(128)))
        }
        val l = label(name, 11f, 0.9f)
        l.setPadding(0, dp(4), 0, 0)
        f.addView(l, lp(WRAP, WRAP))
        f.setOnClickListener {
            if (id == "custom" && b == null) {
                pickImage()
            } else {
                prefs.wallpaper = id
                applyLook(true)
                buildSettings()
            }
        }
        return f
    }

    private fun pickImage() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "image/*"
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(i, 77)
        } catch (e: Exception) {
            toast(t("No gallery app found", "Галерея не найдена"))
        }
    }

    private fun saveCustomWallpaper(uri: Uri) {
        Thread {
            try {
                val source = ImageDecoder.createSource(contentResolver, uri)
                val bmp = ImageDecoder.decodeBitmap(source) { dec, info, _ ->
                    dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val k = max(1, min(info.size.width / screenW, info.size.height / screenH))
                    dec.setTargetSampleSize(k)
                }
                Wallpapers.customFile(this).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                runOnUiThread {
                    thumbCache.remove("custom")
                    prefs.wallpaper = "custom"
                    applyLook(true)
                    buildSettings()
                }
            } catch (e: Exception) {
                runOnUiThread { toast(t("Couldn't load the image", "Не удалось загрузить изображение")) }
            }
        }.start()
    }

    private fun setSystemWallpaper() {
        val s = sharp
        if (s == null) return
        Thread {
            try {
                WallpaperManager.getInstance(this).setBitmap(s)
                runOnUiThread { toast(t("System wallpaper updated", "Обои системы обновлены")) }
            } catch (e: Exception) {
                runOnUiThread { toast(t("Couldn't set system wallpaper", "Не удалось установить обои")) }
            }
        }.start()
    }

    private fun buildSettings() {
        val keep = settingsScroll?.scrollY ?: 0
        settingsLayer.removeAllViews()
        settingsLayer.addView(scrim({ hideLayer(settingsLayer) }, 120), MATCH, MATCH)

        val panel = GlassPanel(this, 32f)
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL

        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.setPadding(dp(22), dp(18), dp(16), dp(6))
        header.addView(label(t("Settings", "Настройки"), 26f, 1f, true), lp(0, WRAP, 1f))
        val close = label("✕", 22f)
        close.setPadding(dp(14), dp(6), dp(8), dp(6))
        close.setOnClickListener { hideLayer(settingsLayer) }
        header.addView(close, lp(WRAP, WRAP))
        outer.addView(header, lp(MATCH, WRAP))

        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.setPadding(dp(20), 0, dp(20), dp(28))

        fun sec(title: String) {
            c.addView(label(title.uppercase(), 12f, 0.65f, true), lp(MATCH, WRAP).apply {
                topMargin = dp(24)
                bottomMargin = dp(8)
            })
        }

        // ---- wallpaper
        sec(t("Wallpaper", "Обои"))
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val wr = LinearLayout(this)
        wr.orientation = LinearLayout.HORIZONTAL
        wr.addView(wallTile("custom", t("My photo", "Моё фото")), lp(WRAP, WRAP).apply { rightMargin = dp(8) })
        for (w in Wallpapers.all) wr.addView(wallTile(w.id, w.name), lp(WRAP, WRAP).apply { rightMargin = dp(8) })
        hs.addView(wr)
        c.addView(hs, lp(MATCH, WRAP))
        c.addView(
            chipRow(
                chip(t("Pick from gallery", "Выбрать из галереи"), false) { pickImage() },
                chip(t("Set as system wallpaper", "Поставить как обои системы"), false) { setSystemWallpaper() }
            ), lp(MATCH, WRAP).apply { topMargin = dp(12) }
        )
        seekRow(c, t("Wallpaper dimming", "Затемнение обоев"), 0, 60, prefs.dim, false) {
            prefs.dim = it
            applyLook(true)
        }

        // ---- icons
        sec(t("Icons", "Иконки"))
        val ih = HorizontalScrollView(this)
        ih.isHorizontalScrollBarEnabled = false
        val ir = LinearLayout(this)
        ir.orientation = LinearLayout.HORIZONTAL
        val sample: android.graphics.drawable.Drawable = apps.firstOrNull()?.icon ?: packageManager.defaultActivityIcon
        for (pk in IconStyler.packs) {
            val sel = prefs.iconPack == pk
            val f = tileFrame(sel)
            val iv = ImageView(this)
            iv.setImageBitmap(IconStyler.render(sample, pk, dp(56), prefs.accent))
            f.addView(iv, lp(dp(56), dp(56)))
            val l = label(IconStyler.packName(pk), 11f, 0.9f)
            l.setPadding(0, dp(4), 0, 0)
            f.addView(l, lp(WRAP, WRAP))
            f.setPadding(dp(8), dp(8), dp(8), dp(6))
            f.setOnClickListener {
                prefs.iconPack = pk
                IconStyler.clear()
                rebuildAll()
                buildSettings()
            }
            ir.addView(f, lp(WRAP, WRAP).apply { rightMargin = dp(6) })
        }
        ih.addView(ir)
        c.addView(ih, lp(MATCH, WRAP))
        seekRow(c, t("Icon size", "Размер иконок"), 70, 130, prefs.iconScale, false) {
            prefs.iconScale = it
            IconStyler.clear()
            rebuildAll()
        }
        seekRow(c, t("Columns", "Столбцов"), 3, 6, prefs.columns, false) {
            prefs.columns = it
            rebuildAll()
        }
        c.addView(switchRow(t("Show app names", "Показывать названия"), prefs.labels) {
            prefs.labels = it
            rebuildAll()
        })

        // ---- liquid glass
        sec(t("Liquid Glass", "Жидкое стекло"))
        c.addView(
            chipRow(
                chip(t("Frosted", "Матовое"), prefs.glassMode == 0) { prefs.glassMode = 0; applyLook(false); buildSettings() },
                chip(t("Dark", "Тёмное"), prefs.glassMode == 1) { prefs.glassMode = 1; applyLook(false); buildSettings() },
                chip(t("Tinted", "Цветное"), prefs.glassMode == 2) { prefs.glassMode = 2; applyLook(false); buildSettings() }
            ), lp(MATCH, WRAP)
        )
        seekRow(c, t("Blur", "Размытие"), 0, 100, prefs.blur, true) {
            prefs.blur = it
            applyLook(false)
        }
        seekRow(c, t("Glass opacity", "Плотность стекла"), 0, 100, prefs.tint, true) {
            prefs.tint = it
            applyLook(false)
        }
        seekRow(c, t("Roundness", "Скругление"), 40, 140, prefs.corner, true) {
            prefs.corner = it
            applyLook(false)
        }
        c.addView(label(t("Accent colour", "Акцентный цвет"), 16f), lp(MATCH, WRAP).apply { topMargin = dp(12); bottomMargin = dp(8) })
        val ar = LinearLayout(this)
        ar.orientation = LinearLayout.HORIZONTAL
        for (col in accents) {
            val sw = View(this)
            val sel = prefs.accent == col
            sw.background = rounded(col, dp(18).toFloat(), if (sel) Color.WHITE else argb(90, 0xFFFFFF), if (sel) dp(3) else dp(1))
            sw.setOnClickListener {
                prefs.accent = col
                applyLook(false)
                IconStyler.clear()
                rebuildAll()
                buildSettings()
            }
            ar.addView(sw, lp(dp(36), dp(36)).apply { rightMargin = dp(8) })
        }
        val ahs = HorizontalScrollView(this)
        ahs.isHorizontalScrollBarEnabled = false
        ahs.addView(ar)
        c.addView(ahs, lp(MATCH, WRAP))

        // ---- home
        sec(t("Home screen", "Рабочий стол"))
        c.addView(
            chipRow(
                chip(t("Centered", "По центру"), prefs.clockStyle == 0) { prefs.clockStyle = 0; rebuildAll(); buildSettings() },
                chip(t("Left", "Слева"), prefs.clockStyle == 1) { prefs.clockStyle = 1; rebuildAll(); buildSettings() },
                chip(t("Glass card", "Стеклянная карточка"), prefs.clockStyle == 2) { prefs.clockStyle = 2; rebuildAll(); buildSettings() }
            ), lp(MATCH, WRAP).apply { bottomMargin = dp(6) }
        )
        c.addView(switchRow(t("Clock", "Часы"), prefs.showClock) { prefs.showClock = it; rebuildAll() })
        c.addView(switchRow(t("Greeting", "Приветствие"), prefs.showGreeting) { prefs.showGreeting = it; rebuildAll() })
        c.addView(switchRow(t("24-hour clock", "24-часовой формат"), prefs.clock24) { prefs.clock24 = it; updateLive() })
        c.addView(switchRow(t("System stats", "Состояние системы"), prefs.showStats) { prefs.showStats = it; rebuildAll() })
        c.addView(switchRow(t("Quick notes", "Заметки"), prefs.showNotes) { prefs.showNotes = it; rebuildAll() })
        c.addView(switchRow(t("Pinned apps", "Закреплённые приложения"), prefs.showPinned) { prefs.showPinned = it; rebuildAll() })
        c.addView(switchRow(t("Search bar", "Строка поиска"), prefs.showSearch) { prefs.showSearch = it; rebuildAll() })
        c.addView(switchRow(t("Haptic feedback", "Виброотклик"), prefs.haptics) { prefs.haptics = it })
        c.addView(
            chipRow(
                chip(t("Clear dock", "Очистить док"), false) { prefs.dock = mutableListOf(); rebuildAll() },
                chip(t("Clear pinned", "Открепить всё"), false) { prefs.pinned = mutableListOf(); rebuildAll() }
            ), lp(MATCH, WRAP).apply { topMargin = dp(10) }
        )

        // ---- hidden apps
        sec(t("Apps", "Приложения"))
        val hiddenCount = prefs.hidden.size
        c.addView(
            chipRow(
                chip(
                    t("Hidden apps", "Скрытые приложения") + " (" + hiddenCount + ")  " + (if (hiddenOpen) "▲" else "▼"),
                    hiddenOpen
                ) {
                    hiddenOpen = !hiddenOpen
                    buildSettings()
                }
            ), lp(MATCH, WRAP)
        )
        if (hiddenOpen) {
            val hid = prefs.hidden
            for (a in apps) {
                c.addView(switchRow(a.label, hid.contains(a.pkg)) { on ->
                    val l = prefs.hidden
                    if (on) {
                        if (!l.contains(a.pkg)) l.add(a.pkg)
                    } else {
                        l.remove(a.pkg)
                    }
                    prefs.hidden = l
                    rebuildAll()
                })
            }
        }

        // ---- system
        sec(t("System", "Система"))
        c.addView(
            chipRow(
                chip(t("Make default launcher", "Сделать лаунчером по умолчанию"), false) {
                    try {
                        startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                    } catch (e: Exception) {
                        startActivity(Intent(Settings.ACTION_SETTINGS))
                    }
                },
                chip(t("Reset everything", "Сбросить всё"), false) {
                    prefs.clear()
                    Wallpapers.customFile(this).delete()
                    thumbCache.clear()
                    IconStyler.clear()
                    Backdrop.configure(prefs)
                    initDefaults()
                    applyLook(true)
                    rebuildAll()
                    buildSettings()
                }
            ), lp(MATCH, WRAP)
        )
        val about = label(
            t(
                "GlassOS Launcher 1.0 · swipe up for apps, swipe down for Control Center, long-press the empty area for settings.",
                "GlassOS Launcher 1.0 · свайп вверх — приложения, свайп вниз — пункт управления, долгое нажатие на пустом месте — настройки."
            ), 12f, 0.6f
        )
        about.setPadding(0, dp(20), 0, 0)
        c.addView(about, lp(MATCH, WRAP))

        scroll.addView(c, MATCH, WRAP)
        outer.addView(scroll, lp(MATCH, 0, 1f))
        panel.addView(outer, FrameLayout.LayoutParams(MATCH, MATCH))
        settingsLayer.addView(panel, FrameLayout.LayoutParams(MATCH, MATCH))
        settingsScroll = scroll
        scroll.post { scroll.scrollTo(0, keep) }
    }
}
