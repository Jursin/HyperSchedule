package top.jursin.hyperschedule.data.repository

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.model.HolidayEntry
import top.jursin.hyperschedule.data.remote.httpGet
import top.jursin.hyperschedule.schedule.parseDateOrNull
import top.jursin.hyperschedule.ui.util.L10n
import java.time.LocalDate
import java.util.Locale

private const val HolidayKeyPrefix = "entries_"

/** 节假日与调休，按年份缓存在本机 */
class HolidayRepository private constructor(context: Context) {
    private val preferences = context.getSharedPreferences("holiday_settings", Context.MODE_PRIVATE)

    /** 数据版本，写入后自增，[observe] 据此重新读取 */
    private val revisionFlow = MutableStateFlow(0)

    /** 某年的条目，写入/拉取后自动更新 */
    fun observe(year: Int): Flow<List<HolidayEntry>> =
        revisionFlow.map { readEntries(year) }.flowOn(Dispatchers.IO)

    /** 有数据的年份，写入/拉取后自动更新 */
    fun observeDataYears(): Flow<List<Int>> =
        revisionFlow.map { dataYears() }.flowOn(Dispatchers.IO)

    private fun dataYears(): List<Int> =
        preferences.all.keys
            .filter { it.startsWith(HolidayKeyPrefix) }
            .mapNotNull { it.removePrefix(HolidayKeyPrefix).toIntOrNull() }
            .filter { readEntries(it).isNotEmpty() }
            .sorted()

    /** 某段日期内的条目，学期跨年时把两年合并 */
    suspend fun entriesIn(startDate: LocalDate, endDate: LocalDate): List<HolidayEntry> =
        withContext(Dispatchers.IO) {
            (startDate.year..endDate.year).flatMap { readEntries(it) }
        }

    /** 新增或覆盖，[old] 非空表示编辑原条目（可跨年移动） */
    suspend fun upsert(entry: HolidayEntry, old: HolidayEntry? = null) =
        withContext(Dispatchers.IO) {
            val targetYear = yearOf(entry.date) ?: return@withContext
            val oldYear = old?.let { yearOf(it.date) }
            if (oldYear != null && oldYear != targetYear) {
                writeEntries(oldYear, readEntries(oldYear).filterNot { it == old })
            }
            val base =
                readEntries(targetYear)
                    .filterNot { it == old }
                    // 同一天只保留一条调休
                    .filterNot { entry.type == HolidayEntry.TYPE_WORKSWAP && it.type == entry.type && it.date == entry.date }
            writeEntries(targetYear, (base + entry).sortedBy { it.date })
        }

    suspend fun delete(entry: HolidayEntry) =
        withContext(Dispatchers.IO) {
            val year = yearOf(entry.date) ?: return@withContext
            writeEntries(year, readEntries(year).filterNot { it == entry })
        }

    /** 拉取该年的远端数据并合并，返回远端条目数 */
    suspend fun fetchRemote(year: Int, languageTag: String): Int =
        withContext(Dispatchers.IO) {
            val urls =
                listOf(
                    "https://unpkg.com/holiday-calendar/data/CN/$year.json",
                    "https://gcore.jsdelivr.net/gh/cg-zhou/holiday-calendar@main/data/CN/$year.json",
                )
            var remote: List<HolidayEntry> = emptyList()
            for (url in urls) {
                remote = runCatching { parseRemote(httpGet(url), languageTag) }.getOrNull().orEmpty()
                if (remote.isNotEmpty()) break
            }
            if (remote.isEmpty()) error(L10n.get(R.string.no_holiday_data_arg, year))
            mergeRemote(year, remote)
            remote.size
        }

    /** 远端覆盖同日期同类型的旧数据，手工编辑过的条目优先保留 */
    private fun mergeRemote(year: Int, remote: List<HolidayEntry>) {
        val existing = readEntries(year)
        val customKeys = existing.filter { it.custom }.flatMap { it.dateKeys() }.toSet()
        val remoteKeys = remote.flatMap { it.dateKeys() }.toSet()
        val kept = existing.flatMap { entry -> if (entry.custom) listOf(entry) else entry.trimming(remoteKeys) }
        val added = remote.flatMap { it.trimming(customKeys) }
        writeEntries(year, (kept + added).sortedBy { it.date })
    }

    /** 去掉被手工条目占用的日期，区间被切开时按连续段拆成多条 */
    private fun HolidayEntry.trimming(takenKeys: Set<String>): List<HolidayEntry> {
        if (takenKeys.isEmpty()) return listOf(this)
        val start = parseDateOrNull(date) ?: return listOf(this)
        val end = (parseDateOrNull(endDate) ?: start).coerceAtLeast(start)
        val result = mutableListOf<HolidayEntry>()
        var runStart: LocalDate? = null
        var lastFree: LocalDate? = null
        var day = start
        var guard = 0
        while (day <= end && guard++ < 366) {
            if ("$day|$type" in takenKeys) {
                runStart?.let { from -> result += slice(from, lastFree ?: from) }
                runStart = null
                lastFree = null
            } else {
                if (runStart == null) runStart = day
                lastFree = day
            }
            day = day.plusDays(1)
        }
        runStart?.let { from -> result += slice(from, lastFree ?: from) }
        return result
    }

    private fun HolidayEntry.slice(from: LocalDate, to: LocalDate): HolidayEntry =
        copy(date = from.toString(), endDate = if (from == to) "" else to.toString())

    private fun readEntries(year: Int): List<HolidayEntry> {
        val raw = preferences.getString(key(year), null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until array.length())
            .mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val date = item.optString("date")
                if (yearOf(date) == null) return@mapNotNull null
                HolidayEntry(
                    date = date,
                    name = item.optString("name").ifBlank { L10n.get(R.string.holidays) },
                    type = item.optInt("type", HolidayEntry.TYPE_HOLIDAY),
                    endDate = item.optString("endDate"),
                    followDate = item.optString("followDate"),
                    custom = item.optBoolean("custom", false),
                )
            }
            .sortedBy { it.date }
    }

    private fun writeEntries(year: Int, entries: List<HolidayEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("date", entry.date)
                    .put("name", entry.name)
                    .put("type", entry.type)
                    .put("endDate", entry.endDate)
                    .put("followDate", entry.followDate)
                    .put("custom", entry.custom),
            )
        }
        preferences.edit { putString(key(year), array.toString()) }
        revisionFlow.update { it + 1 }
    }

    private fun key(year: Int) = "$HolidayKeyPrefix$year"

    /** 从磁盘重读，恢复备份后调用 */
    fun reload() {
        revisionFlow.update { it + 1 }
    }

    companion object {
        @Volatile private var instance: HolidayRepository? = null

        /** 进程级单例，恢复备份后各处看到同一份 */
        fun get(context: Context): HolidayRepository =
            instance ?: synchronized(this) {
                instance ?: HolidayRepository(context.applicationContext).also { instance = it }
            }
    }
}

private fun yearOf(date: String): Int? = runCatching { LocalDate.parse(date).year }.getOrNull()

/** 条目覆盖的「日期|类型」键，区间假期按天展开，最多 366 天防脏数据 */
private fun HolidayEntry.dateKeys(): List<String> {
    val start = parseDateOrNull(date) ?: return emptyList()
    val end = (parseDateOrNull(endDate) ?: start).coerceAtLeast(start)
    return generateSequence(start) { it.plusDays(1) }
        .take(366)
        .takeWhile { it <= end }
        .map { "$it|$type" }
        .toList()
}

/** 远端响应体 */
private fun parseRemote(text: String, languageTag: String): List<HolidayEntry> {
    val dates = runCatching { JSONObject(text).optJSONArray("dates") }.getOrNull() ?: return emptyList()
    val parsed =
        (0 until dates.length()).mapNotNull { index ->
            val item = dates.optJSONObject(index) ?: return@mapNotNull null
            val type =
                when (item.optString("type")) {
                    "public_holiday" -> HolidayEntry.TYPE_HOLIDAY
                    "transfer_workday" -> HolidayEntry.TYPE_WORKSWAP
                    else -> return@mapNotNull null
                }
            val date = item.optString("date")
            if (yearOf(date) == null) return@mapNotNull null
            val nameCn = item.optString("name_cn").ifBlank { item.optString("name").ifBlank { date } }
            val name = localizeHolidayName(nameCn, item.optString("name_en"), languageTag)
            HolidayEntry(date = date, name = name, type = type)
        }
    return mergeConsecutive(parsed)
}

/** 按当前语言本地化节假日名称 */
private fun localizeHolidayName(nameCn: String, nameEn: String, languageTag: String): String {
    val locale = Locale.forLanguageTag(languageTag)
    if (locale.language == "zh") {
        val traditional =
            locale.script == "Hant" || (locale.script.isEmpty() && locale.country in setOf("TW", "HK", "MO"))
        return if (traditional) toTraditionalName(nameCn) else nameCn
    }
    return nameEn.ifBlank { nameCn }
}

private val TraditionalHolidayTerms =
    listOf(
        "春节" to "春節",
        "清明节" to "清明節",
        "劳动节" to "勞動節",
        "端午节" to "端午節",
        "中秋节" to "中秋節",
        "国庆节" to "國慶節",
        "补班" to "補班",
    )

private fun toTraditionalName(name: String): String =
    TraditionalHolidayTerms.fold(name) { text, [from, to] -> text.replace(from, to) }

/** 连续的同名假期合并成一个区间 */
private fun mergeConsecutive(entries: List<HolidayEntry>): List<HolidayEntry> {
    val sorted = entries.sortedBy { it.date }
    val merged = mutableListOf<HolidayEntry>()
    var cursor = 0
    while (cursor < sorted.size) {
        val head = sorted[cursor]
        var tail = head
        var end = parseDateOrNull(head.endDate.ifBlank { head.date })
        var next = cursor + 1
        while (end != null && next < sorted.size) {
            val item = sorted[next]
            val start = parseDateOrNull(item.date)
            val joins = head.type == HolidayEntry.TYPE_HOLIDAY && item.type == HolidayEntry.TYPE_HOLIDAY &&
                head.name == item.name && start != null && start == end.plusDays(1)
            if (!joins) break
            tail = item
            end = start
            next++
        }
        merged += if (tail === head) head else head.copy(endDate = tail.date)
        cursor = next
    }
    return merged
}
