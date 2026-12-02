package com.auraos.customizer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

data class BellSlot(
    val index: Int, // 1..7
    val startMin: Int,
    val endMin: Int
) {
    fun formatRange(): String = "${formatTime(startMin)} – ${formatTime(endMin)}"
}

data class LessonItem(
    val index: Int, // 1..7
    val subject: String,
    val emoji: String,
    val startMin: Int,
    val endMin: Int
) {
    val timeRange: String
        get() = "${formatTime(startMin)} – ${formatTime(endMin)}"
}

enum class SchedulePhase {
    LIVE,
    BREAK,
    BEFORE_SCHOOL,
    NEXT_DAY
}

data class ScheduleLiveState(
    val phase: SchedulePhase,
    val eyebrow: String,
    val subLine: String,
    val activeLesson: LessonItem,
    val upcoming: List<LessonItem>,
    val isLastToday: Boolean,
    val progressDotIndex: Int, // 0..6 highlighted dot (-1 if before/next day)
    val activeDayOfWeek: Int,  // Calendar.MONDAY..Calendar.FRIDAY
    val activeDayName: String,
    val totalLessons: Int
)

data class ScheduleData(
    val bells: List<BellSlot>,
    val days: Map<Int, List<String>>, // Calendar.MONDAY..Calendar.FRIDAY -> 7 subjects
    val widgetTheme: String = "amber_glass"
) {
    fun toJson(): String = JSONObject().apply {
        put("widgetTheme", widgetTheme)
        val bArr = JSONArray()
        for (b in bells) {
            bArr.put(JSONObject().apply {
                put("index", b.index)
                put("startMin", b.startMin)
                put("endMin", b.endMin)
            })
        }
        put("bells", bArr)
        val dObj = JSONObject()
        for ((dayKey, list) in days) {
            dObj.put(dayKey.toString(), JSONArray(list))
        }
        put("days", dObj)
    }.toString()

    companion object {
        fun defaults(): ScheduleData {
            val bells = listOf(
                BellSlot(1, 8 * 60 + 0, 8 * 60 + 40),
                BellSlot(2, 8 * 60 + 50, 9 * 60 + 30),
                BellSlot(3, 9 * 60 + 50, 10 * 60 + 30),
                BellSlot(4, 10 * 60 + 50, 11 * 60 + 30),
                BellSlot(5, 11 * 60 + 40, 12 * 60 + 20),
                BellSlot(6, 12 * 60 + 30, 13 * 60 + 10),
                BellSlot(7, 13 * 60 + 20, 14 * 60)
            )
            val days = mapOf(
                Calendar.MONDAY to listOf(
                    "Разговоры о важном",
                    "Алгебра",
                    "География",
                    "Английский",
                    "Физкультура",
                    "Геометрия",
                    "Труд-технология"
                ),
                Calendar.TUESDAY to listOf(
                    "Химия",
                    "Биология",
                    "Русский",
                    "География",
                    "Физика",
                    "История",
                    "Алгебра"
                ),
                Calendar.WEDNESDAY to listOf(
                    "Информатика-английский",
                    "Информатика-английский",
                    "История",
                    "Химия",
                    "Литература",
                    "Биология",
                    "Музыка"
                ),
                Calendar.THURSDAY to listOf(
                    "Мои горизонты",
                    "Английский",
                    "Русский",
                    "Геометрия",
                    "Физика",
                    "Физкультура",
                    "Вероятность и статистика"
                ),
                Calendar.FRIDAY to listOf(
                    "История",
                    "Химия",
                    "Алгебра",
                    "Биология",
                    "Русский",
                    "Литература",
                    "ОБЗР"
                )
            )
            return ScheduleData(bells = bells, days = days, widgetTheme = "amber_glass")
        }

        fun fromJson(raw: String?): ScheduleData {
            val def = defaults()
            if (raw.isNullOrBlank()) return def
            return try {
                val j = JSONObject(raw)
                val theme = j.optString("widgetTheme", def.widgetTheme).ifBlank { def.widgetTheme }
                val bArr = j.optJSONArray("bells")
                val bells = mutableListOf<BellSlot>()
                if (bArr != null && bArr.length() == 7) {
                    for (i in 0 until 7) {
                        val o = bArr.getJSONObject(i)
                        val s = o.optInt("startMin", def.bells[i].startMin)
                        val e = o.optInt("endMin", def.bells[i].endMin)
                        bells.add(BellSlot(i + 1, s, maxOf(s + 5, e)))
                    }
                } else {
                    bells.addAll(def.bells)
                }

                val dObj = j.optJSONObject("days")
                val days = mutableMapOf<Int, List<String>>()
                for (dayConst in SchoolScheduleHelper.SCHOOL_DAYS) {
                    val arr = dObj?.optJSONArray(dayConst.toString())
                    val fallback = def.days[dayConst].orEmpty()
                    val subjects = mutableListOf<String>()
                    for (i in 0 until 7) {
                        val s = arr?.optString(i, "")?.trim().orEmpty()
                        subjects.add(if (s.isNotEmpty()) s else fallback[i])
                    }
                    days[dayConst] = subjects
                }
                ScheduleData(bells = bells, days = days, widgetTheme = theme)
            } catch (_: Exception) {
                def
            }
        }
    }
}

fun formatTime(totalMinutes: Int): String {
    val clamped = totalMinutes.coerceIn(0, 23 * 60 + 59)
    val h = clamped / 60
    val m = clamped % 60
    return String.format(Locale.US, "%d:%02d", h, m)
}

object SchoolScheduleHelper {
    private const val PREF_NAME = "auraos_prefs"
    private const val KEY_SCHEDULE = "school_schedule_json"
    private const val KEY_BELL7_1400_MIGRATED = "bell7_1400_migrated"

    val SCHOOL_DAYS = listOf(
        Calendar.MONDAY,
        Calendar.TUESDAY,
        Calendar.WEDNESDAY,
        Calendar.THURSDAY,
        Calendar.FRIDAY
    )

    fun dayFullName(dayOfWeek: Int): String = when (dayOfWeek) {
        Calendar.MONDAY -> "Понедельник"
        Calendar.TUESDAY -> "Вторник"
        Calendar.WEDNESDAY -> "Среда"
        Calendar.THURSDAY -> "Четверг"
        Calendar.FRIDAY -> "Пятница"
        Calendar.SATURDAY -> "Суббота"
        else -> "Воскресенье"
    }

    fun dayShortName(dayOfWeek: Int): String = when (dayOfWeek) {
        Calendar.MONDAY -> "Пн"
        Calendar.TUESDAY -> "Вт"
        Calendar.WEDNESDAY -> "Ср"
        Calendar.THURSDAY -> "Чт"
        Calendar.FRIDAY -> "Пт"
        Calendar.SATURDAY -> "Сб"
        else -> "Вс"
    }

    fun load(context: Context): ScheduleData {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY_SCHEDULE, null)
        var data = ScheduleData.fromJson(raw)
        if (!sp.getBoolean(KEY_BELL7_1400_MIGRATED, false)) {
            if (!raw.isNullOrBlank() && data.bells.size >= 7) {
                val b7 = data.bells[6]
                if (b7.startMin == 13 * 60 + 20 && b7.endMin == 14 * 60 + 30) {
                    val fixedBells = data.bells.toMutableList().apply {
                        set(6, b7.copy(endMin = 14 * 60))
                    }
                    data = data.copy(bells = fixedBells)
                    sp.edit().putString(KEY_SCHEDULE, data.toJson()).putBoolean(KEY_BELL7_1400_MIGRATED, true).apply()
                    return data
                }
            }
            sp.edit().putBoolean(KEY_BELL7_1400_MIGRATED, true).apply()
        }
        return data
    }

    fun save(context: Context, data: ScheduleData): ScheduleData {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SCHEDULE, data.toJson())
            .apply()
        return data
    }

    fun reset(context: Context): ScheduleData {
        val def = ScheduleData.defaults()
        save(context, def)
        return def
    }

    fun subjectEmoji(subject: String): String {
        val s = subject.lowercase(Locale("ru"))
        return when {
            s.contains("информат") -> "💻"
            s.contains("разговор") -> "💬"
            s.contains("горизонт") -> "🧭"
            s.contains("алгебр") -> "📐"
            s.contains("геометр") -> "📏"
            s.contains("вероятн") || s.contains("статист") -> "📊"
            s.contains("английск") -> "🇬🇧"
            s.contains("хим") -> "🧪"
            s.contains("биолог") -> "🧬"
            s.contains("физик") -> "⚡"
            s.contains("истор") -> "🏛"
            s.contains("географ") -> "🌍"
            s.contains("русск") -> "✍"
            s.contains("литератур") -> "📖"
            s.contains("физкульт") -> "🏃"
            s.contains("труд") || s.contains("технолог") -> "🛠"
            s.contains("музык") -> "🎵"
            s.contains("обзр") || s.contains("обж") -> "🛡"
            else -> "📚"
        }
    }

    fun lessonsForDay(data: ScheduleData, dayOfWeek: Int): List<LessonItem> {
        val dayKey = if (dayOfWeek in SCHOOL_DAYS) dayOfWeek else Calendar.MONDAY
        val names = data.days[dayKey] ?: ScheduleData.defaults().days[dayKey].orEmpty()
        return data.bells.mapIndexed { idx, bell ->
            val name = names.getOrElse(idx) { "Урок ${idx + 1}" }
            LessonItem(
                index = bell.index,
                subject = name,
                emoji = subjectEmoji(name),
                startMin = bell.startMin,
                endMin = bell.endMin
            )
        }
    }

    fun nextSchoolDay(dayOfWeek: Int): Pair<Int, String> = when (dayOfWeek) {
        Calendar.MONDAY -> Calendar.TUESDAY to "Завтра • Вторник"
        Calendar.TUESDAY -> Calendar.WEDNESDAY to "Завтра • Среда"
        Calendar.WEDNESDAY -> Calendar.THURSDAY to "Завтра • Четверг"
        Calendar.THURSDAY -> Calendar.FRIDAY to "Завтра • Пятница"
        Calendar.FRIDAY -> Calendar.MONDAY to "В понедельник"
        Calendar.SATURDAY -> Calendar.MONDAY to "В понедельник"
        else -> Calendar.MONDAY to "Завтра • Понедельник"
    }

    fun formatDuration(mins: Int): String {
        val m = mins.coerceAtLeast(0)
        val h = m / 60
        val rem = m % 60
        return when {
            h > 0 && rem > 0 -> "$h ч $rem мин"
            h > 0 -> "$h ч"
            else -> "$rem мин"
        }
    }

    fun computeState(now: Calendar = Calendar.getInstance(), data: ScheduleData): ScheduleLiveState {
        val dow = now.get(Calendar.DAY_OF_WEEK)
        val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val isSchoolDay = dow in SCHOOL_DAYS
        val todayLessons = if (isSchoolDay) lessonsForDay(data, dow) else emptyList()

        if (isSchoolDay && todayLessons.isNotEmpty()) {
            val first = todayLessons.first()
            val last = todayLessons.last()

            // 1) Before first lesson
            if (nowMin < first.startMin) {
                val left = first.startMin - nowMin
                return ScheduleLiveState(
                    phase = SchedulePhase.BEFORE_SCHOOL,
                    eyebrow = "СКОРО • ЧЕРЕЗ ${formatDuration(left).uppercase(Locale("ru"))}",
                    subLine = "Сегодня • ${dayFullName(dow)} • 1/${todayLessons.size}",
                    activeLesson = first,
                    upcoming = todayLessons.drop(1).take(3),
                    isLastToday = false,
                    progressDotIndex = 0,
                    activeDayOfWeek = dow,
                    activeDayName = dayFullName(dow),
                    totalLessons = todayLessons.size
                )
            }

            // 2) Live lesson or break between lessons
            for (i in todayLessons.indices) {
                val cur = todayLessons[i]
                if (nowMin in cur.startMin until cur.endMin) {
                    val left = cur.endMin - nowMin
                    val remaining = todayLessons.drop(i + 1)
                    return ScheduleLiveState(
                        phase = SchedulePhase.LIVE,
                        eyebrow = "СЕЙЧАС • ЕЩЁ $left МИН",
                        subLine = "Урок ${cur.index} из ${todayLessons.size} • ${dayShortName(dow)}",
                        activeLesson = cur,
                        upcoming = remaining.take(3),
                        isLastToday = remaining.isEmpty(),
                        progressDotIndex = i,
                        activeDayOfWeek = dow,
                        activeDayName = dayFullName(dow),
                        totalLessons = todayLessons.size
                    )
                }
                if (i + 1 < todayLessons.size) {
                    val next = todayLessons[i + 1]
                    if (nowMin in cur.endMin until next.startMin) {
                        val untilNext = next.startMin - nowMin
                        val remainingAfter = todayLessons.drop(i + 2)
                        return ScheduleLiveState(
                            phase = SchedulePhase.BREAK,
                            eyebrow = "ПЕРЕМЕНА • ЧЕРЕЗ $untilNext МИН",
                            subLine = "След. урок ${next.index}/${todayLessons.size} • ${dayShortName(dow)}",
                            activeLesson = next,
                            upcoming = remainingAfter.take(3),
                            isLastToday = remainingAfter.isEmpty(),
                            progressDotIndex = i + 1,
                            activeDayOfWeek = dow,
                            activeDayName = dayFullName(dow),
                            totalLessons = todayLessons.size
                        )
                    }
                }
            }

            // 3) After last lesson -> roll over to next school day
            if (nowMin >= last.endMin) {
                val (nextDow, nextLabel) = nextSchoolDay(dow)
                val nextLessons = lessonsForDay(data, nextDow)
                return ScheduleLiveState(
                    phase = SchedulePhase.NEXT_DAY,
                    eyebrow = "СЛЕДУЮЩИЙ УРОК",
                    subLine = nextLabel,
                    activeLesson = nextLessons.first(),
                    upcoming = nextLessons.drop(1).take(3),
                    isLastToday = false,
                    progressDotIndex = 0,
                    activeDayOfWeek = nextDow,
                    activeDayName = dayFullName(nextDow),
                    totalLessons = nextLessons.size
                )
            }
        }

        // Weekend -> show Monday
        val (nextDow, nextLabel) = nextSchoolDay(dow)
        val nextLessons = lessonsForDay(data, nextDow)
        return ScheduleLiveState(
            phase = SchedulePhase.NEXT_DAY,
            eyebrow = "СЛЕДУЮЩИЙ УРОК",
            subLine = nextLabel,
            activeLesson = nextLessons.first(),
            upcoming = nextLessons.drop(1).take(3),
            isLastToday = false,
            progressDotIndex = 0,
            activeDayOfWeek = nextDow,
            activeDayName = dayFullName(nextDow),
            totalLessons = nextLessons.size
        )
    }
}
