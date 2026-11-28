package com.thanhle.lichamduong

import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/** Ngày âm lịch */
data class LunarDate(val day: Int, val month: Int, val year: Int, val leap: Boolean)

/**
 * Âm lịch Việt Nam (múi giờ UTC+7) – thuật toán thiên văn của Hồ Ngọc Đức.
 */
object Lunar {
    private const val TZ = 7.0

    val CAN = arrayOf("Giáp", "Ất", "Bính", "Đinh", "Mậu", "Kỷ", "Canh", "Tân", "Nhâm", "Quý")
    val CHI = arrayOf("Tý", "Sửu", "Dần", "Mão", "Thìn", "Tỵ", "Ngọ", "Mùi", "Thân", "Dậu", "Tuất", "Hợi")
    private val TIETKHI = arrayOf(
        "Xuân phân", "Thanh minh", "Cốc vũ", "Lập hạ", "Tiểu mãn", "Mang chủng",
        "Hạ chí", "Tiểu thử", "Đại thử", "Lập thu", "Xử thử", "Bạch lộ",
        "Thu phân", "Hàn lộ", "Sương giáng", "Lập đông", "Tiểu tuyết", "Đại tuyết",
        "Đông chí", "Tiểu hàn", "Đại hàn", "Lập xuân", "Vũ thủy", "Kinh trập"
    )
    private val GIO_HD = arrayOf(
        "110100101100", "001101001011", "110011010010",
        "101100110100", "001011001101", "010010110011"
    )
    private val THANG = arrayOf(
        "Giêng", "Hai", "Ba", "Tư", "Năm", "Sáu",
        "Bảy", "Tám", "Chín", "Mười", "Mười Một", "Chạp"
    )
    val THU = arrayOf("Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy", "Chủ Nhật")
    val THU_NGAN = arrayOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")

    private val SOLAR_HOLIDAYS = mapOf(
        101 to "Tết Dương lịch", 214 to "Lễ Tình nhân", 308 to "Quốc tế Phụ nữ",
        430 to "Giải phóng miền Nam", 501 to "Quốc tế Lao động", 601 to "Quốc tế Thiếu nhi",
        902 to "Quốc khánh", 1020 to "Phụ nữ Việt Nam", 1120 to "Nhà giáo Việt Nam",
        1224 to "Đêm Giáng sinh", 1225 to "Lễ Giáng sinh"
    )
    private val LUNAR_HOLIDAYS = mapOf(
        101 to "Tết Nguyên Đán", 102 to "Mùng 2 Tết", 103 to "Mùng 3 Tết",
        115 to "Rằm tháng Giêng", 310 to "Giỗ Tổ Hùng Vương", 415 to "Lễ Phật Đản",
        505 to "Tết Đoan Ngọ", 715 to "Lễ Vu Lan", 815 to "Tết Trung Thu",
        1015 to "Tết Hạ Nguyên", 1223 to "Ông Công Ông Táo"
    )

    private val cache = HashMap<Int, LunarDate>()

    fun jd(dd: Int, mm: Int, yy: Int): Int {
        val a = (14 - mm) / 12
        val y = yy + 4800 - a
        val m = mm + 12 * a - 3
        var j = dd + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045
        if (j < 2299161) j = dd + (153 * m + 2) / 5 + 365 * y + y / 4 - 32083
        return j
    }

    fun jd(d: LocalDate) = jd(d.dayOfMonth, d.monthValue, d.year)

    private fun newMoon(k: Int): Double {
        val t = k / 1236.85
        val t2 = t * t
        val t3 = t2 * t
        val dr = PI / 180
        var jd1 = 2415020.75933 + 29.53058868 * k + 0.0001178 * t2 - 0.000000155 * t3
        jd1 += 0.00033 * sin((166.56 + 132.87 * t - 0.009173 * t2) * dr)
        val m = 359.2242 + 29.10535608 * k - 0.0000333 * t2 - 0.00000347 * t3
        val mpr = 306.0253 + 385.81691806 * k + 0.0107306 * t2 + 0.00001236 * t3
        val f = 21.2964 + 390.67050646 * k - 0.0016528 * t2 - 0.00000239 * t3
        var c1 = (0.1734 - 0.000393 * t) * sin(m * dr) + 0.0021 * sin(2 * dr * m)
        c1 = c1 - 0.4068 * sin(mpr * dr) + 0.0161 * sin(dr * 2 * mpr)
        c1 -= 0.0004 * sin(dr * 3 * mpr)
        c1 = c1 + 0.0104 * sin(dr * 2 * f) - 0.0051 * sin(dr * (m + mpr))
        c1 = c1 - 0.0074 * sin(dr * (m - mpr)) + 0.0004 * sin(dr * (2 * f + m))
        c1 = c1 - 0.0004 * sin(dr * (2 * f - m)) - 0.0006 * sin(dr * (2 * f + mpr))
        c1 = c1 + 0.0010 * sin(dr * (2 * f - mpr)) + 0.0005 * sin(dr * (2 * mpr + m))
        val deltat = if (t < -11) {
            0.001 + 0.000839 * t + 0.0002261 * t2 - 0.00000845 * t3 - 0.000000081 * t * t3
        } else {
            -0.000278 + 0.000265 * t + 0.000262 * t2
        }
        return jd1 + c1 - deltat
    }

    private fun newMoonDay(k: Int): Int = floor(newMoon(k) + 0.5 + TZ / 24).toInt()

    private fun sunLongitude(jdn: Double): Double {
        val t = (jdn - 2451545.0) / 36525
        val t2 = t * t
        val dr = PI / 180
        val m = 357.52910 + 35999.05030 * t - 0.0001559 * t2 - 0.00000048 * t * t2
        val l0 = 280.46645 + 36000.76983 * t + 0.0003032 * t2
        var dl = (1.914600 - 0.004817 * t - 0.000014 * t2) * sin(dr * m)
        dl += (0.019993 - 0.000101 * t) * sin(dr * 2 * m) + 0.000290 * sin(dr * 3 * m)
        var l = (l0 + dl) * dr
        l -= PI * 2 * floor(l / (PI * 2))
        return l
    }

    private fun sunSector(dayNumber: Int): Int =
        floor(sunLongitude(dayNumber - 0.5 - TZ / 24) / PI * 6).toInt()

    private fun lunarMonth11(yy: Int): Int {
        val off = jd(31, 12, yy) - 2415021
        val k = floor(off / 29.530588853).toInt()
        var nm = newMoonDay(k)
        if (sunSector(nm) >= 9) nm = newMoonDay(k - 1)
        return nm
    }

    private fun leapMonthOffset(a11: Int): Int {
        val k = floor((a11 - 2415021.076998695) / 29.530588853 + 0.5).toInt()
        var i = 1
        var arc = sunSector(newMoonDay(k + i))
        var last: Int
        do {
            last = arc
            i++
            arc = sunSector(newMoonDay(k + i))
        } while (arc != last && i < 14)
        return i - 1
    }

    fun toLunar(d: LocalDate) = toLunar(d.dayOfMonth, d.monthValue, d.year)

    fun toLunar(dd: Int, mm: Int, yy: Int): LunarDate {
        val dayNumber = jd(dd, mm, yy)
        synchronized(cache) { cache[dayNumber]?.let { return it } }
        val k = floor((dayNumber - 2415021.076998695) / 29.530588853).toInt()
        var monthStart = newMoonDay(k + 1)
        if (monthStart > dayNumber) monthStart = newMoonDay(k)
        var a11 = lunarMonth11(yy)
        var b11 = a11
        var lunarYear: Int
        if (a11 >= monthStart) {
            lunarYear = yy
            a11 = lunarMonth11(yy - 1)
        } else {
            lunarYear = yy + 1
            b11 = lunarMonth11(yy + 1)
        }
        val lunarDay = dayNumber - monthStart + 1
        val diff = (monthStart - a11) / 29
        var leap = false
        var lunarMonth = diff + 11
        if (b11 - a11 > 365) {
            val leapDiff = leapMonthOffset(a11)
            if (diff >= leapDiff) {
                lunarMonth = diff + 10
                if (diff == leapDiff) leap = true
            }
        }
        if (lunarMonth > 12) lunarMonth -= 12
        if (lunarMonth >= 11 && diff < 4) lunarYear -= 1
        val r = LunarDate(lunarDay, lunarMonth, lunarYear, leap)
        synchronized(cache) { cache[dayNumber] = r }
        return r
    }

    // ---- Can chi & thông tin ngày ----
    fun canChiYear(y: Int) = "${CAN[(y + 6) % 10]} ${CHI[(y + 8) % 12]}"

    fun canChiMonth(l: LunarDate) =
        "${CAN[(l.year * 12 + l.month + 3) % 10]} ${CHI[(l.month + 1) % 12]}" + if (l.leap) " (nhuận)" else ""

    fun canChiDay(jdn: Int) = "${CAN[(jdn + 9) % 10]} ${CHI[(jdn + 1) % 12]}"

    fun monthName(l: LunarDate) = THANG[l.month - 1] + if (l.leap) " nhuận" else ""

    fun solarTerm(jdn: Int): String {
        val idx = floor(sunLongitude(jdn + 1 - 0.5 - TZ / 24) / PI * 12).toInt()
        return TIETKHI[idx.coerceIn(0, 23)]
    }

    /** Giờ hoàng đạo trong ngày, ví dụ "Tý (23-1)" */
    fun luckyHours(jdn: Int): List<String> {
        val pattern = GIO_HD[((jdn + 1) % 12) % 6]
        val out = ArrayList<String>()
        for (i in 0 until 12) {
            if (pattern[i] == '1') {
                val from = (i * 2 + 23) % 24
                val to = (i * 2 + 1) % 24
                out.add("${CHI[i]} ($from-$to)")
            }
        }
        return out
    }

    fun holiday(d: LocalDate, l: LunarDate): String? {
        val names = ArrayList<String>()
        SOLAR_HOLIDAYS[d.monthValue * 100 + d.dayOfMonth]?.let { names.add(it) }
        if (!l.leap) LUNAR_HOLIDAYS[l.month * 100 + l.day]?.let { names.add(it) }
        // Giao thừa: ngày cuối tháng Chạp
        if (!l.leap && l.month == 12) {
            val next = toLunar(d.plusDays(1))
            if (next.day == 1) names.add("Giao thừa")
        }
        return if (names.isEmpty()) null else names.joinToString(" · ")
    }

    fun weekday(d: LocalDate) = THU[d.dayOfWeek.value - 1]

    /** Nhãn âm lịch ngắn cho ô lịch: "1/10" ở mùng 1, còn lại chỉ số ngày */
    fun cellLabel(l: LunarDate): String =
        if (l.day == 1) "${l.day}/${l.month}${if (l.leap) "N" else ""}" else l.day.toString()
}
