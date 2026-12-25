package ir.yarmadar.app

import android.content.Context
import android.icu.util.Calendar
import android.icu.util.ULocale
import android.view.View
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.app.AlertDialog
import java.util.Locale

private fun persianCalendar() = Calendar.getInstance(ULocale("fa_IR@calendar=persian"))

private val persianMonths = arrayOf("فروردین","اردیبهشت","خرداد","تیر","مرداد","شهریور","مهر","آبان","آذر","دی","بهمن","اسفند")
private val persianWeekdays = arrayOf("یکشنبه","دوشنبه","سه‌شنبه","چهارشنبه","پنجشنبه","جمعه","شنبه")

fun persianDigits(value: String): String = value.map { ch ->
    if (ch in '0'..'9') ('۰'.code + ch.code - '0'.code).toChar() else ch
}.joinToString("")

fun persianTime(time: Long): String {
    val c = persianCalendar().apply { timeInMillis = time }
    return persianDigits(String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)))
}

fun persianDateText(time: Long, withWeekday: Boolean, withTime: Boolean): String {
    val c = persianCalendar().apply { timeInMillis = time }
    val date = "${c.get(Calendar.DAY_OF_MONTH)} ${persianMonths[c.get(Calendar.MONTH)]}"
    val prefix = if (withWeekday) "${persianWeekdays[c.get(Calendar.DAY_OF_WEEK) - 1]}، " else ""
    val clock = if (withTime) "، ${persianTime(time)}" else ""
    return persianDigits(prefix + date + clock)
}

fun showPersianDatePicker(context: Context, initialTime: Long, onSelected: (Long) -> Unit) {
    val initial = persianCalendar().apply { timeInMillis = initialTime }
    val currentYear = initial.get(Calendar.YEAR)
    val year = NumberPicker(context).apply {
        minValue = (currentYear - 2).coerceAtLeast(1300)
        maxValue = currentYear + 10
        value = currentYear
        wrapSelectorWheel = false
        setFormatter { persianDigits(it.toString()) }
    }
    val month = NumberPicker(context).apply {
        minValue = 0
        maxValue = 11
        displayedValues = persianMonths
        value = initial.get(Calendar.MONTH)
        wrapSelectorWheel = false
    }
    val day = NumberPicker(context).apply {
        minValue = 1
        maxValue = initial.getActualMaximum(Calendar.DAY_OF_MONTH)
        value = initial.get(Calendar.DAY_OF_MONTH)
        wrapSelectorWheel = false
        setFormatter { persianDigits(it.toString()) }
    }
    fun updateDays() {
        val c = persianCalendar()
        c.clear()
        c.set(Calendar.YEAR, year.value)
        c.set(Calendar.MONTH, month.value)
        c.set(Calendar.DAY_OF_MONTH, 1)
        val max = c.getActualMaximum(Calendar.DAY_OF_MONTH)
        day.maxValue = max
        if (day.value > max) day.value = max
    }
    year.setOnValueChangedListener { _, _, _ -> updateDays() }
    month.setOnValueChangedListener { _, _, _ -> updateDays() }

    val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setPadding(12, 8, 12, 0)
        gravity = android.view.Gravity.CENTER
        addView(day, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(month, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f))
        addView(year, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f))
    }
    AlertDialog.Builder(context)
        .setTitle("انتخاب تاریخ شمسی")
        .setView(row)
        .setPositiveButton("تأیید") { _, _ ->
            val selected = persianCalendar().apply {
                timeInMillis = initialTime
                set(Calendar.YEAR, year.value)
                set(Calendar.MONTH, month.value)
                set(Calendar.DAY_OF_MONTH, day.value)
            }.timeInMillis
            onSelected(selected)
        }
        .setNegativeButton("انصراف", null)
        .show()
}

fun jalaliMonthTitle(time: Long): String {
    val c = persianCalendar().apply { timeInMillis = time }
    return persianDigits("${persianMonths[c.get(Calendar.MONTH)]} ${c.get(Calendar.YEAR)}")
}

fun jalaliMonthGrid(time: Long): List<Int?> {
    val c = persianCalendar().apply { timeInMillis = time; set(Calendar.DAY_OF_MONTH, 1) }
    val offset = c.get(Calendar.DAY_OF_WEEK) % 7
    val count = c.getActualMaximum(Calendar.DAY_OF_MONTH)
    val cells = MutableList<Int?>(offset) { null }
    for (day in 1..count) cells.add(day)
    while (cells.size % 7 != 0) cells.add(null)
    return cells
}

fun jalaliMonthShift(time: Long, amount: Int): Long {
    val c = persianCalendar().apply { timeInMillis = time; set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, amount) }
    return c.timeInMillis
}

fun jalaliDayTimestamp(monthTime: Long, day: Int): Long {
    val c = persianCalendar().apply { timeInMillis = monthTime; set(Calendar.DAY_OF_MONTH, day) }
    return c.timeInMillis
}
