package com.thanhle.lichamduong

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.graphics.Typeface
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.thanhle.lichamduong.widget.WidgetUpdater
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : Activity() {

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private var shownMonth: YearMonth = YearMonth.now()
    private var selected: LocalDate = LocalDate.now()
    private var renderedToday: LocalDate = LocalDate.now()

    private lateinit var tvSolar: TextView
    private lateinit var tvLunar: TextView
    private lateinit var tvCanChi: TextView
    private lateinit var tvTodayHoliday: TextView
    private lateinit var ivWIcon: ImageView
    private lateinit var tvWTemp: TextView
    private lateinit var tvWDesc: TextView
    private lateinit var tvWDetail: TextView
    private lateinit var tvWUpdated: TextView
    private lateinit var btnPlace: TextView
    private lateinit var forecast: LinearLayout
    private lateinit var tvMonth: TextView
    private lateinit var tvMonthLunar: TextView
    private lateinit var grid: LinearLayout
    private lateinit var calCard: LinearLayout
    private lateinit var tvSelDate: TextView
    private lateinit var tvSelDiff: TextView
    private lateinit var tvSelLunarDay: TextView
    private lateinit var tvSelLunarText: TextView
    private lateinit var tvSelHoliday: TextView
    private lateinit var tvSelInfo: TextView
    private lateinit var gesture: GestureDetector

    private val tick = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (LocalDate.now() != renderedToday) {
                renderToday(); renderCalendar(); renderDetail()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        tvSolar = findViewById(R.id.tvSolar)
        tvLunar = findViewById(R.id.tvLunar)
        tvCanChi = findViewById(R.id.tvCanChi)
        tvTodayHoliday = findViewById(R.id.tvTodayHoliday)
        ivWIcon = findViewById(R.id.ivWIcon)
        tvWTemp = findViewById(R.id.tvWTemp)
        tvWDesc = findViewById(R.id.tvWDesc)
        tvWDetail = findViewById(R.id.tvWDetail)
        tvWUpdated = findViewById(R.id.tvWUpdated)
        btnPlace = findViewById(R.id.btnPlace)
        forecast = findViewById(R.id.forecast)
        tvMonth = findViewById(R.id.tvMonth)
        tvMonthLunar = findViewById(R.id.tvMonthLunar)
        grid = findViewById(R.id.grid)
        calCard = findViewById(R.id.calCard)
        tvSelDate = findViewById(R.id.tvSelDate)
        tvSelDiff = findViewById(R.id.tvSelDiff)
        tvSelLunarDay = findViewById(R.id.tvSelLunarDay)
        tvSelLunarText = findViewById(R.id.tvSelLunarText)
        tvSelHoliday = findViewById(R.id.tvSelHoliday)
        tvSelInfo = findViewById(R.id.tvSelInfo)

        buildWeekHeader()
        findViewById<TextView>(R.id.btnPrev).setOnClickListener { changeMonth(-1) }
        findViewById<TextView>(R.id.btnNext).setOnClickListener { changeMonth(1) }
        findViewById<LinearLayout>(R.id.monthTitle).setOnClickListener {
            selected = LocalDate.now(); shownMonth = YearMonth.now(); renderCalendar(); renderDetail()
        }
        btnPlace.setOnClickListener { showPlaceDialog() }
        setupTransparency()

        gesture = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null) return false
                val r = Rect()
                calCard.getGlobalVisibleRect(r)
                if (!r.contains(e1.rawX.toInt(), e1.rawY.toInt())) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (abs(dx) > dp(70) && abs(dx) > abs(dy) * 1.5f) {
                    changeMonth(if (dx < 0) 1 else -1)
                    return true
                }
                return false
            }
        })

        renderToday()
        renderCalendar()
        renderDetail()
        showWeather(WeatherRepo.cached(this))

        if (WeatherRepo.isAuto(this) && !WeatherRepo.hasLocationPermission(this)) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOC)
        } else {
            locateThenRefresh(force = false)
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (::gesture.isInitialized && gesture.onTouchEvent(ev)) {
            // Đã vuốt đổi tháng → huỷ chạm cho view con
            val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onResume() {
        super.onResume()
        registerReceiver(tick, IntentFilter(Intent.ACTION_TIME_TICK))
        if (LocalDate.now() != renderedToday) {
            renderToday(); renderCalendar(); renderDetail()
        }
        if (WeatherRepo.isStale(this)) locateThenRefresh(force = false)
    }

    override fun onPause() {
        super.onPause()
        try { unregisterReceiver(tick) } catch (e: Exception) { }
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdown()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (code == REQ_LOC) locateThenRefresh(force = true)
    }

    // ================= ĐỒNG HỒ / HÔM NAY =================
    private fun renderToday() {
        val t = LocalDate.now()
        renderedToday = t
        val l = Lunar.toLunar(t)
        val j = Lunar.jd(t)
        tvSolar.text = "${Lunar.weekday(t)}, ${t.dayOfMonth} tháng ${t.monthValue} năm ${t.year}"
        tvLunar.text = "🌙 ${l.day} tháng ${Lunar.monthName(l)} năm ${Lunar.canChiYear(l.year)}"
        tvCanChi.text = "Ngày ${Lunar.canChiDay(j)} · Tháng ${Lunar.canChiMonth(l)} · Tiết ${Lunar.solarTerm(j)}"
        val h = Lunar.holiday(t, l)
        tvTodayHoliday.visibility = if (h == null) View.GONE else View.VISIBLE
        tvTodayHoliday.text = "🎉 $h"
    }

    // ================= LỊCH THÁNG =================
    private fun buildWeekHeader() {
        val header = findViewById<LinearLayout>(R.id.weekHeader)
        Lunar.THU_NGAN.forEachIndexed { i, s ->
            val tv = TextView(this)
            tv.text = s
            tv.gravity = Gravity.CENTER
            tv.textSize = 12f
            tv.setTypeface(tv.typeface, Typeface.BOLD)
            tv.setTextColor(getColor(if (i == 6) R.color.red else R.color.text2))
            header.addView(tv, LinearLayout.LayoutParams(0, dp(26), 1f))
        }
    }

    private fun changeMonth(delta: Int) {
        shownMonth = shownMonth.plusMonths(delta.toLong())
        renderCalendar()
    }

    private fun renderCalendar() {
        val first = shownMonth.atDay(1)
        tvMonth.text = "Tháng ${shownMonth.monthValue}, ${shownMonth.year}"
        val ref = if (YearMonth.from(LocalDate.now()) == shownMonth) LocalDate.now() else shownMonth.atDay(15)
        val lr = Lunar.toLunar(ref)
        tvMonthLunar.text = "Tháng ${lr.month}${if (lr.leap) " nhuận" else ""} âm lịch · ${Lunar.canChiYear(lr.year)}"

        grid.removeAllViews()
        val today = LocalDate.now()
        val start = first.minusDays((first.dayOfWeek.value - 1).toLong())
        val cText = getColor(R.color.text)
        val cDim = getColor(R.color.dim)
        val cRed = getColor(R.color.red)
        val cGold = getColor(R.color.gold)
        val cText2 = getColor(R.color.text2)
        val white = 0xFFFFFFFF.toInt()

        for (r in 0 until 6) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (c in 0 until 7) {
                val d = start.plusDays((r * 7 + c).toLong())
                val l = Lunar.toLunar(d)
                val inMonth = d.monthValue == shownMonth.monthValue
                val isToday = d == today
                val holiday = Lunar.holiday(d, l) != null

                val dayStr = d.dayOfMonth.toString()
                val lunStr = Lunar.cellLabel(l)
                val s = SpannableString("$dayStr\n$lunStr")
                val a = dayStr.length
                val dayColor = when {
                    isToday -> white
                    !inMonth -> cDim
                    c == 6 || holiday -> cRed
                    else -> cText
                }
                val lunColor = when {
                    isToday -> white
                    !inMonth -> cDim
                    holiday -> cRed
                    l.day == 1 || l.day == 15 -> cGold
                    else -> cText2
                }
                s.setSpan(AbsoluteSizeSpan(17, true), 0, a, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                s.setSpan(StyleSpan(Typeface.BOLD), 0, a, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                s.setSpan(ForegroundColorSpan(dayColor), 0, a, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                s.setSpan(AbsoluteSizeSpan(11, true), a + 1, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                s.setSpan(ForegroundColorSpan(lunColor), a + 1, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (l.day == 1 && !isToday) {
                    s.setSpan(StyleSpan(Typeface.BOLD), a + 1, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }

                val tv = TextView(this)
                tv.text = s
                tv.gravity = Gravity.CENTER
                tv.setLineSpacing(0f, 0.95f)
                tv.setBackgroundResource(
                    when {
                        isToday -> R.drawable.cell_today_app
                        d == selected -> R.drawable.cell_selected
                        else -> R.drawable.cell_normal
                    }
                )
                tv.setOnClickListener {
                    selected = d
                    if (!inMonth) shownMonth = YearMonth.from(d)
                    renderCalendar()
                    renderDetail()
                }
                val lp = LinearLayout.LayoutParams(0, dp(54), 1f)
                lp.setMargins(dp(2), dp(2), dp(2), dp(2))
                row.addView(tv, lp)
            }
            grid.addView(row)
        }
    }

    // ================= CHI TIẾT NGÀY =================
    private fun renderDetail() {
        val d = selected
        val l = Lunar.toLunar(d)
        val j = Lunar.jd(d)
        tvSelDate.text = "${Lunar.weekday(d)}, ${d.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}"
        val diff = ChronoUnit.DAYS.between(LocalDate.now(), d)
        tvSelDiff.text = when {
            diff == 0L -> "Hôm nay"
            diff == 1L -> "Ngày mai"
            diff == -1L -> "Hôm qua"
            diff > 0 -> "Còn $diff ngày nữa"
            else -> "${-diff} ngày trước"
        }
        tvSelLunarDay.text = l.day.toString()
        tvSelLunarText.text = "tháng ${Lunar.monthName(l)} (âm lịch)\nnăm ${Lunar.canChiYear(l.year)}"
        val h = Lunar.holiday(d, l)
        tvSelHoliday.visibility = if (h == null) View.GONE else View.VISIBLE
        tvSelHoliday.text = "🎉 $h"
        tvSelInfo.text = buildString {
            append("Ngày: ").append(Lunar.canChiDay(j)).append('\n')
            append("Tháng: ").append(Lunar.canChiMonth(l)).append('\n')
            append("Năm: ").append(Lunar.canChiYear(l.year)).append('\n')
            append("Tiết khí: ").append(Lunar.solarTerm(j)).append('\n')
            append("Giờ hoàng đạo: ").append(Lunar.luckyHours(j).joinToString(", "))
        }
    }

    // ================= THỜI TIẾT =================
    private fun showWeather(w: Weather?) {
        if (w == null) {
            tvWTemp.text = "--°"
            tvWDesc.text = "Đang tải thời tiết…"
            return
        }
        ivWIcon.setImageResource(w.iconRes)
        tvWTemp.text = w.tempText
        tvWDesc.text = w.desc
        btnPlace.text = "📍 ${w.place}"
        tvWDetail.text = "Cảm giác ${w.feels.roundToInt()}° · Độ ẩm ${w.humidity}% · Gió ${w.wind.roundToInt()} km/h"
        val hhmm = java.text.SimpleDateFormat("HH:mm dd/MM", java.util.Locale.US).format(java.util.Date(w.updated))
        tvWUpdated.text = "Cập nhật $hhmm · Open-Meteo"

        forecast.removeAllViews()
        val today = LocalDate.now()
        for (f in w.daily.take(7)) {
            val date = try { LocalDate.parse(f.date) } catch (e: Exception) { continue }
            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.gravity = Gravity.CENTER_HORIZONTAL
            col.addView(small(if (date == today) "Nay" else Lunar.THU_NGAN[date.dayOfWeek.value - 1], R.color.text2, 12f))
            val iv = ImageView(this)
            iv.setImageResource(WeatherRepo.iconRes(f.code))
            col.addView(iv, LinearLayout.LayoutParams(dp(34), dp(34)))
            col.addView(small("${f.max.roundToInt()}°", R.color.text, 13f, bold = true))
            col.addView(small("${f.min.roundToInt()}°", R.color.text2, 12f))
            col.addView(small(if (f.rain > 0) "💧${f.rain}%" else " ", R.color.blue, 10f))
            forecast.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun small(t: String, color: Int, size: Float, bold: Boolean = false): TextView {
        val tv = TextView(this)
        tv.text = t
        tv.textSize = size
        tv.gravity = Gravity.CENTER
        tv.setTextColor(getColor(color))
        if (bold) tv.setTypeface(tv.typeface, Typeface.BOLD)
        tv.setPadding(0, dp(1), 0, dp(1))
        return tv
    }

    /** Lấy vị trí mới (nếu được phép) rồi tải thời tiết */
    @SuppressLint("MissingPermission")
    private fun locateThenRefresh(force: Boolean) {
        if (WeatherRepo.isAuto(this) && WeatherRepo.hasLocationPermission(this) && Build.VERSION.SDK_INT >= 30) {
            val lm = getSystemService(LocationManager::class.java)
            val provider = when {
                lm == null -> null
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                else -> null
            }
            if (lm != null && provider != null) {
                try {
                    lm.getCurrentLocation(provider, null, mainExecutor) { loc ->
                        if (loc != null) WeatherRepo.saveFix(this, loc.latitude, loc.longitude)
                        refreshWeather(true)
                    }
                    if (!force) refreshWeather(false) // hiện dữ liệu nhanh trước
                    return
                } catch (e: Exception) {
                }
            }
        }
        refreshWeather(force)
    }

    private fun refreshWeather(force: Boolean) {
        if (!force && !WeatherRepo.isStale(this)) return
        tvWUpdated.text = "Đang cập nhật…"
        val app = applicationContext
        io.execute {
            val w = try { WeatherRepo.refresh(app) } catch (e: Exception) { null }
            main.post {
                if (isFinishing || isDestroyed) return@post
                if (w != null) showWeather(w) else tvWUpdated.text = "Không tải được thời tiết – kiểm tra kết nối mạng"
                WidgetUpdater.updateAll(app)
            }
        }
    }

    // ================= CHỌN VỊ TRÍ =================
    private fun showPlaceDialog() {
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Vị trí thời tiết")
            .setItems(arrayOf("📍 Dùng vị trí hiện tại", "🔎 Tìm tỉnh / thành phố…")) { _, which ->
                if (which == 0) {
                    WeatherRepo.setAuto(this)
                    if (!WeatherRepo.hasLocationPermission(this)) {
                        requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOC)
                    } else locateThenRefresh(force = true)
                } else showSearchDialog()
            }
            .show()
    }

    private fun showSearchDialog() {
        val input = EditText(this)
        input.hint = "Ví dụ: Lai Châu, Hà Nội, Đà Lạt"
        input.setSingleLine()
        val box = LinearLayout(this)
        box.setPadding(dp(20), dp(8), dp(20), 0)
        box.addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Tìm vị trí")
            .setView(box)
            .setPositiveButton("Tìm") { _, _ ->
                val q = input.text.toString().trim()
                if (q.isEmpty()) return@setPositiveButton
                io.execute {
                    val res = try { WeatherRepo.searchCity(q) } catch (e: Exception) { null }
                    main.post {
                        if (isFinishing) return@post
                        when {
                            res == null -> Toast.makeText(this, "Không kết nối được mạng", Toast.LENGTH_SHORT).show()
                            res.isEmpty() -> Toast.makeText(this, "Không tìm thấy \"$q\"", Toast.LENGTH_SHORT).show()
                            else -> showResults(res)
                        }
                    }
                }
            }
            .setNegativeButton("Huỷ", null)
            .show()
    }

    private fun showResults(list: List<Place>) {
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Chọn vị trí")
            .setItems(list.map { it.name }.toTypedArray()) { _, i ->
                val p = list[i]
                WeatherRepo.setManual(this, p.copy(name = p.name.substringBefore(",")))
                refreshWeather(true)
            }
            .show()
    }

    // ================= ĐỘ TRONG SUỐT WIDGET =================
    private fun setupTransparency() {
        val seek = findViewById<SeekBar>(R.id.seekAlpha)
        val tv = findViewById<TextView>(R.id.tvAlpha)
        val preview = findViewById<ImageView>(R.id.ivPreviewBg)
        fun show(p: Int) {
            tv.text = "$p%"
            preview.imageAlpha = ((100 - p) * 255 / 100).coerceIn(0, 255)
        }
        fun apply(p: Int) {
            WidgetUpdater.setTransparency(this, p)
            WidgetUpdater.updateAll(applicationContext)
        }
        val cur = WidgetUpdater.transparency(this)
        seek.progress = cur
        show(cur)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                show(p)
                if (fromUser) apply(p)
            }
            override fun onStartTrackingTouch(sb: SeekBar) {}
            override fun onStopTrackingTouch(sb: SeekBar) {}
        })
        // Nút chọn nhanh
        val row = findViewById<LinearLayout>(R.id.presetRow)
        listOf(0 to "Đặc", 30 to "30%", 60 to "60%", 100 to "Trong").forEach { (p, label) ->
            val b = TextView(this)
            b.text = label
            b.gravity = Gravity.CENTER
            b.textSize = 13f
            b.setTextColor(getColor(R.color.text))
            b.setBackgroundResource(R.drawable.pill_bg)
            b.setPadding(0, dp(7), 0, dp(7))
            b.setOnClickListener { seek.progress = p; show(p); apply(p) }
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            lp.setMargins(dp(3), 0, dp(3), 0)
            row.addView(b, lp)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val REQ_LOC = 7
    }
}
