package com.thanhle.lichamduong.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.widget.RemoteViews
import com.thanhle.lichamduong.Lunar
import com.thanhle.lichamduong.MainActivity
import com.thanhle.lichamduong.Quotes
import com.thanhle.lichamduong.R
import com.thanhle.lichamduong.WeatherRepo
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

object WidgetUpdater {
    const val ACTION_MIDNIGHT = "com.thanhle.lichamduong.MIDNIGHT"
    const val ACTION_PREV = "com.thanhle.lichamduong.MONTH_PREV"
    const val ACTION_NEXT = "com.thanhle.lichamduong.MONTH_NEXT"
    const val ACTION_TODAY = "com.thanhle.lichamduong.MONTH_TODAY"

    private val WHITE = 0xFFFFFFFF.toInt()
    private val TEXT = 0xFFF2F4F8.toInt()
    private val TEXT2 = 0xFF9AA3B2.toInt()
    private val DIM = 0x66F2F4F8
    private val RED = 0xFFFF6B6B.toInt()
    private val GOLD = 0xFFF2B84B.toInt()

    // ---------- Độ trong suốt nền widget ----------
    /** % trong suốt: 0 = nền đặc, 100 = trong suốt hoàn toàn */
    fun transparency(c: Context) = c.getSharedPreferences("widget", Context.MODE_PRIVATE).getInt("transparency", 8)

    fun setTransparency(c: Context, pct: Int) =
        c.getSharedPreferences("widget", Context.MODE_PRIVATE).edit().putInt("transparency", pct.coerceIn(0, 100)).apply()

    fun bgAlpha(c: Context) = ((100 - transparency(c)) * 255 / 100).coerceIn(0, 255)

    fun updateAll(c: Context) {
        val m = AppWidgetManager.getInstance(c) ?: return
        val clock = m.getAppWidgetIds(ComponentName(c, ClockWidget::class.java))
        val weather = m.getAppWidgetIds(ComponentName(c, WeatherWidget::class.java))
        val month = m.getAppWidgetIds(ComponentName(c, MonthWidget::class.java))
        if (clock.isNotEmpty()) m.updateAppWidget(clock, clockViews(c))
        if (weather.isNotEmpty()) m.updateAppWidget(weather, weatherViews(c))
        if (month.isNotEmpty()) m.updateAppWidget(month, monthViews(c))
        if (clock.isNotEmpty() || weather.isNotEmpty() || month.isNotEmpty()) scheduleMidnight(c)
    }

    /** Tải thời tiết nền nếu dữ liệu đã cũ, rồi vẽ lại widget */
    fun refreshWeatherIfStale(r: BroadcastReceiver, c: Context) {
        if (!WeatherRepo.isStale(c)) return
        val app = c.applicationContext
        val pending = r.goAsync()
        Thread {
            try {
                WeatherRepo.refresh(app)
                updateAll(app)
            } catch (e: Exception) {
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun openApp(c: Context): PendingIntent =
        PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun broadcast(c: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            c, code, Intent(c, MonthWidget::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    // ---------- ① Đồng hồ 2×1 ----------
    private fun clockViews(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_clock)
        val t = LocalDate.now()
        val l = Lunar.toLunar(t)
        v.setTextViewText(R.id.k_solar, "${Lunar.weekday(t)}, %02d/%02d/%d".format(t.dayOfMonth, t.monthValue, t.year))
        v.setTextViewText(R.id.k_lunar, "🌙 ${l.day}/${l.month}${if (l.leap) "N" else ""} · ${Lunar.canChiYear(l.year)}")
        v.setInt(R.id.k_bg, "setImageAlpha", bgAlpha(c))
        v.setOnClickPendingIntent(R.id.k_root, openApp(c))
        return v
    }

    // ---------- ② Thời tiết 2×1 + châm ngôn ----------
    private fun weatherViews(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_weather)
        val w = WeatherRepo.cached(c)
        if (w != null) {
            v.setImageViewResource(R.id.t_icon, w.iconRes)
            v.setTextViewText(R.id.t_temp, w.tempText)
            v.setTextViewText(R.id.t_desc, w.desc)
            val d0 = w.daily.firstOrNull()
            v.setTextViewText(R.id.t_range, if (d0 != null) "↑${d0.max.roundToInt()}° ↓${d0.min.roundToInt()}°" else "")
            v.setTextViewText(R.id.t_place, "📍 ${w.place}")
        } else {
            v.setImageViewResource(R.id.t_icon, R.drawable.wx_partly)
            v.setTextViewText(R.id.t_temp, "--°")
            v.setTextViewText(R.id.t_desc, "Mở app để tải")
            v.setTextViewText(R.id.t_range, "")
            v.setTextViewText(R.id.t_place, "")
        }
        v.setTextViewText(R.id.t_quote, "“${Quotes.today()}”")
        v.setInt(R.id.t_bg, "setImageAlpha", bgAlpha(c))
        v.setOnClickPendingIntent(R.id.t_root, openApp(c))
        return v
    }

    // ---------- ③ Lịch tháng 2×2 ----------
    fun monthOffset(c: Context) = c.getSharedPreferences("widget", Context.MODE_PRIVATE).getInt("offset", 0)

    fun setMonthOffset(c: Context, v: Int) =
        c.getSharedPreferences("widget", Context.MODE_PRIVATE).edit().putInt("offset", v).apply()

    private fun monthViews(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_month)
        val today = LocalDate.now()
        val ym = YearMonth.now().plusMonths(monthOffset(c).toLong())
        val first = ym.atDay(1)
        // Tháng âm hiện tại (tháng đang xem khác → lấy theo ngày 15)
        val ref = if (YearMonth.from(today) == ym) today else ym.atDay(15)
        val lr = Lunar.toLunar(ref)
        v.setTextViewText(R.id.m_month, "Tháng ${ym.monthValue}, ${ym.year}")
        v.setTextViewText(
            R.id.m_lunar,
            "Tháng ${lr.month}${if (lr.leap) " nhuận" else ""} âm lịch · ${Lunar.canChiYear(lr.year)}"
        )
        val start = first.minusDays((first.dayOfWeek.value - 1).toLong())
        for (i in 0 until 42) {
            val d = start.plusDays(i.toLong())
            val l = Lunar.toLunar(d)
            val inMonth = d.monthValue == ym.monthValue
            val isToday = d == today
            val holiday = Lunar.holiday(d, l) != null
            val ds = d.dayOfMonth.toString()
            val ls = Lunar.cellLabel(l)
            val s = SpannableString("$ds\n$ls")
            val a = ds.length
            val dayColor = when {
                isToday -> WHITE
                !inMonth -> DIM
                i % 7 == 6 || holiday -> RED
                else -> TEXT
            }
            val lunColor = when {
                isToday -> WHITE
                !inMonth -> DIM
                holiday -> RED
                l.day == 1 || l.day == 15 -> GOLD
                else -> TEXT2
            }
            s.setSpan(StyleSpan(Typeface.BOLD), 0, a, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(ForegroundColorSpan(dayColor), 0, a, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(RelativeSizeSpan(0.66f), a + 1, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(ForegroundColorSpan(lunColor), a + 1, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            val id = CELL_IDS[i]
            v.setTextViewText(id, s)
            v.setInt(id, "setBackgroundResource", if (isToday) R.drawable.cell_today else 0)
        }
        v.setInt(R.id.m_bg, "setImageAlpha", bgAlpha(c))
        v.setOnClickPendingIntent(R.id.m_prev, broadcast(c, ACTION_PREV, 1))
        v.setOnClickPendingIntent(R.id.m_next, broadcast(c, ACTION_NEXT, 2))
        v.setOnClickPendingIntent(R.id.m_title, broadcast(c, ACTION_TODAY, 3))
        v.setOnClickPendingIntent(R.id.m_grid, openApp(c))
        return v
    }

    /** Hẹn giờ cập nhật lúc nửa đêm: đổi ngày âm/dương và câu châm ngôn */
    fun scheduleMidnight(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            c, 100, Intent(c, RefreshReceiver::class.java).setAction(ACTION_MIDNIGHT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val at = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 5_000
        am.setWindow(AlarmManager.RTC, at, 10 * 60 * 1000L, pi)
    }
}

/** Lớp chung cho các widget */
abstract class BaseWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.updateAll(c)
        WidgetUpdater.refreshWeatherIfStale(this, c)
    }

    override fun onEnabled(c: Context) {
        WidgetUpdater.scheduleMidnight(c)
    }
}

class ClockWidget : BaseWidget()

class WeatherWidget : BaseWidget()

class MonthWidget : BaseWidget() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            WidgetUpdater.ACTION_PREV -> {
                WidgetUpdater.setMonthOffset(c, WidgetUpdater.monthOffset(c) - 1); WidgetUpdater.updateAll(c)
            }
            WidgetUpdater.ACTION_NEXT -> {
                WidgetUpdater.setMonthOffset(c, WidgetUpdater.monthOffset(c) + 1); WidgetUpdater.updateAll(c)
            }
            WidgetUpdater.ACTION_TODAY -> {
                WidgetUpdater.setMonthOffset(c, 0); WidgetUpdater.updateAll(c)
            }
            else -> super.onReceive(c, i)
        }
    }
}

/** Nửa đêm / đổi giờ / đổi múi giờ → vẽ lại widget */
class RefreshReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == WidgetUpdater.ACTION_MIDNIGHT) WidgetUpdater.setMonthOffset(c, 0)
        WidgetUpdater.updateAll(c)
        WidgetUpdater.refreshWeatherIfStale(this, c)
    }
}
