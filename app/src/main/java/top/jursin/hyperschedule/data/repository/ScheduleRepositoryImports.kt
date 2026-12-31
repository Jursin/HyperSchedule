package top.jursin.hyperschedule.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.Course
import top.jursin.hyperschedule.data.db.entity.CourseTableConfig
import top.jursin.hyperschedule.data.db.entity.CourseTimeBinding
import top.jursin.hyperschedule.data.db.entity.CourseWeek
import top.jursin.hyperschedule.data.db.entity.SpecialTimeBlock
import top.jursin.hyperschedule.data.db.entity.SpecialTimeBlock.Companion.DAY_COUNT
import top.jursin.hyperschedule.data.db.entity.TimeSlot
import top.jursin.hyperschedule.data.db.entity.TimeTable
import top.jursin.hyperschedule.data.db.entity.TimeTableCombo
import top.jursin.hyperschedule.data.db.entity.TimeTableComboRule
import top.jursin.hyperschedule.data.importer.ComboScheduleJson
import top.jursin.hyperschedule.data.importer.CourseJson
import top.jursin.hyperschedule.data.importer.CourseTableConfigJson
import top.jursin.hyperschedule.data.importer.CourseTableJson
import top.jursin.hyperschedule.data.importer.CourseTableJsonParser
import top.jursin.hyperschedule.data.importer.CsesImport
import top.jursin.hyperschedule.data.importer.IcsImport
import top.jursin.hyperschedule.data.importer.SpecialJson
import top.jursin.hyperschedule.data.importer.TimeSlotJson
import top.jursin.hyperschedule.data.importer.normalizePosition
import top.jursin.hyperschedule.data.importer.requireValidForImport
import top.jursin.hyperschedule.schedule.DEFAULT_TOTAL_WEEKS
import top.jursin.hyperschedule.schedule.parseDateOrNull
import top.jursin.hyperschedule.theme.opaqueArgb
import top.jursin.hyperschedule.ui.util.L10n
import java.util.UUID


/** 导入单表 JSON 并覆盖指定课表，返回课程数，结构不合法则抛异常 */
suspend fun ScheduleRepository.importCourseTableJson(
    text: String,
    tableId: String,
): Int =
    withContext(Dispatchers.IO) {
        val data = CourseTableJsonParser.parse(text).also { it.requireValidForImport() }
        importParsed(data, tableId)
    }

/** 导入 ICS，能对上节次的还原成节次课程，否则留自定义时间 */
suspend fun ScheduleRepository.importIcs(
    text: String,
    tableId: String,
): Int =
    withContext(Dispatchers.IO) {
        val data = IcsImport.parse(text, timeTableDao.getSlotsOnce(tableId)).also { it.requireValidForImport() }
        importParsed(data, tableId)
    }

/** 导入 CSES V1.0，单双周按目标课表总周数展开，时间对得上节次的还原成节次课程 */
suspend fun ScheduleRepository.importCses(
    text: String,
    tableId: String,
): Int =
    withContext(Dispatchers.IO) {
        val totalWeeks = tableDao.getConfigOnce(tableId)?.semesterTotalWeeks ?: DEFAULT_TOTAL_WEEKS
        val data =
            CsesImport.parse(text, timeTableDao.getSlotsOnce(tableId), totalWeeks).also {
                it.requireValidForImport()
            }
        importParsed(data, tableId)
    }

/** 分享码/口令导入，解析结果按 JSON 文件那套流程落库 */
suspend fun ScheduleRepository.importShareCode(
    payload: CourseTableJson,
    tableId: String,
): Int =
    withContext(Dispatchers.IO) {
        payload.requireValidForImport()
        importParsed(payload, tableId)
    }

/** 教务脚本导入，颜色按课程名重分配，备注清空，覆盖目标课表 */
suspend fun ScheduleRepository.importEduCourses(
    tableId: String,
    courses: List<CourseJson>,
): Int =
    withContext(Dispatchers.IO) {
        require(courses.isNotEmpty()) { L10n.get(R.string.script_no_courses) }
        // 脚本带的自定义色和备注不采用，颜色统一按课程名分配
        val sanitized = courses.map { it.copy(color = null, colorArgb = null, remark = null) }
        CourseTableJson(courses = sanitized).requireValidForImport()
        db.withTransaction {
            ensureSideTables(tableId)
            importCourses(tableId, sanitized)
        }
        sanitized.size
    }

/** 教务脚本导入的节次时间，覆盖课表专属作息 */
suspend fun ScheduleRepository.importEduTimeSlots(
    tableId: String,
    slots: List<TimeSlotJson>,
) = withContext(Dispatchers.IO) {
    val payload = CourseTableJson(timeSlots = slots)
    payload.requireValidForImport()
    db.withTransaction {
        ensureSideTables(tableId)
        importSlots(tableId, payload)
    }
}

suspend fun ScheduleRepository.importEduConfig(
    tableId: String,
    config: CourseTableConfigJson,
) = withContext(Dispatchers.IO) {
    db.withTransaction {
        ensureSideTables(tableId)
        importConfig(tableId, config)
    }
}

suspend fun ScheduleRepository.importEduCombo(
    tableId: String,
    combo: ComboScheduleJson,
) = withContext(Dispatchers.IO) {
    CourseTableJson(comboSchedule = combo).requireValidForImport()
    db.withTransaction {
        ensureSideTables(tableId)
        importCombo(tableId, combo)
    }
}

/** 两种导入来源共用的落库流程，空文件不导入 */
private suspend fun ScheduleRepository.importParsed(
    data: CourseTableJson,
    tableId: String,
): Int {
    require(data.courses.isNotEmpty()) { L10n.get(R.string.no_courses_in_file) }
    db.withTransaction {
        ensureSideTables(tableId)
        importSlots(tableId, data)
        importSpecials(tableId, data.specials)
        // 文件里没有组合作息（或公共作息为空）就不动现有组合
        data.comboSchedule?.takeIf { it.publicSchedules.isNotEmpty() }?.let { importCombo(tableId, it) }
        importCourses(tableId, data.courses)
        data.config?.let { importConfig(tableId, it) }
    }
    return data.courses.size
}

/** 文件里的作息覆盖课表专属作息 */
private suspend fun ScheduleRepository.importSlots(tableId: String, data: CourseTableJson) {
    val slots = data.timeSlots?.takeIf { it.isNotEmpty() } ?: return
    // 导入组合时绑定由组合导入重设，这里只在没带组合时收回本表
    if (data.comboSchedule == null) {
        val binding = timeTableDao.getBindingOnce(tableId)
        if (binding?.targetType == CourseTimeBinding.TARGET_SINGLE && binding.targetId != tableId) {
            timeTableDao.upsertBinding(CourseTimeBinding(tableId, CourseTimeBinding.TARGET_SINGLE, tableId))
        }
    }
    timeTableDao.deleteSlotsByTimeTableId(tableId)
    timeTableDao.upsertSlots(slots.map { TimeSlot(tableId, it.number, it.startTime, it.endTime, it.alias) })
}

/** 文件里的特殊节次覆盖目标作息，不带这项（null）时保持原样 */
private suspend fun ScheduleRepository.importSpecials(
    tableId: String,
    specials: List<SpecialJson>?,
) {
    if (specials == null) return
    timeTableDao.deleteSpecialsByTimeTableId(tableId)
    if (specials.isNotEmpty()) timeTableDao.upsertSpecials(specials.map { it.toEntity(tableId) })
}

private fun SpecialJson.toEntity(timeTableId: String) =
    SpecialTimeBlock(
        id = UUID.randomUUID().toString(),
        timeTableId = timeTableId,
        name = name,
        startTime = startTime,
        endTime = endTime,
        // 归一成标准逗号串，全周写空串
        days =
            SpecialTimeBlock.encodeDays(
                days.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..DAY_COUNT }.toSet()
            ),
    )

/** 覆盖课程与周次，同名课程同色，不同课程依次取色，超出色板循环 */
private suspend fun ScheduleRepository.importCourses(tableId: String, courses: List<CourseJson>) {
    courseDao.deleteCoursesByTableId(tableId)
    val assigned = mutableMapOf<String, Int>()
    val entities =
        courses.map { json ->
            val index = assigned.getOrPut(json.name) { assigned.size } % Course.COLOR_COUNT
            json.toEntity(tableId, index)
        }
    courseDao.insertAll(entities)
    // 文件里同一周重复出现会撞主键，去重后再写
    val weeks =
        courses.flatMapIndexed { index, course ->
            course.weeks.distinct().map { CourseWeek(entities[index].id, it) }
        }
    if (weeks.isNotEmpty()) courseDao.insertWeeks(weeks)
}

/** 学期设置，文件里带单节时长时落到课表专属作息上，导出时会一起写回 config */
private suspend fun ScheduleRepository.importConfig(tableId: String, config: CourseTableConfigJson) {
    val current = tableDao.getConfigOnce(tableId)
    // 只认文件带的开学日期，没带就保持原样（可能是未设置），不拿今天推算
    val startDate =
        config.semesterStartDate?.takeIf { parseDateOrNull(it) != null } ?: current?.semesterStartDate
    tableDao.upsertConfig(
        (current ?: CourseTableConfig(courseTableId = tableId)).copy(
            semesterStartDate = startDate,
            // 文件里没有总周数时保留原值，不拿默认值覆盖
            semesterTotalWeeks = config.semesterTotalWeeks ?: current?.semesterTotalWeeks ?: DEFAULT_TOTAL_WEEKS,
        )
    )
    config.defaultClassDuration?.let { duration ->
        timeTableDao.getTimeTableOnce(tableId)?.let { timeTableDao.upsert(it.copy(defaultClassDuration = duration)) }
    }
}

/** 用文件里的组合覆盖目标课表的组合作息 */
private suspend fun ScheduleRepository.importCombo(tableId: String, json: ComboScheduleJson) {
    val binding = timeTableDao.getBindingOnce(tableId)
    val bound = binding?.takeIf { it.targetType == CourseTimeBinding.TARGET_COMBO }?.targetId
    val existing = bound?.let { comboDao.getComboOnce(it) }
    val comboId = existing?.id ?: UUID.randomUUID().toString()
    val oldRules = existing?.let { comboDao.getRulesOnce(it.id) }.orEmpty()

    comboDao.upsertCombo(
        TimeTableCombo(
            id = comboId,
            name = json.name?.takeIf { it.isNotBlank() } ?: existing?.name ?: L10n.get(R.string.combo_schedule),
            baseTimeTableId = null,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
        )
    )
    comboDao.deleteRulesByComboId(comboId)

    val rules =
        json.publicSchedules.mapIndexed { index, schedule ->
            // 同序号的旧公共作息直接复用
            val target = oldRules.getOrNull(index)?.targetTimeTableId?.let { timeTableDao.getTimeTableOnce(it) }
            val targetId = target?.id ?: UUID.randomUUID().toString()
            // 只覆盖文件带得动的字段，时段分隔等本地设置保持不动
            timeTableDao.upsert(
                (target ?: TimeTable(id = targetId, createdAt = System.currentTimeMillis()))
                    .copy(name = schedule.name, defaultClassDuration = schedule.defaultClassDuration)
            )
            timeTableDao.deleteSlotsByTimeTableId(targetId)
            timeTableDao.upsertSlots(
                schedule.timeSlots.map { TimeSlot(targetId, it.number, it.startTime, it.endTime, it.alias) }
            )
            // 每套公共作息带自己的特殊节次，源没带就保留目标原有的
            importSpecials(targetId, schedule.specials)
            TimeTableComboRule(
                id = UUID.randomUUID().toString(),
                comboId = comboId,
                targetTimeTableId = targetId,
                startDate = schedule.startDate,
                endDate = schedule.endDate,
            )
        }
    if (rules.isNotEmpty()) comboDao.insertRules(rules)
    timeTableDao.upsertBinding(CourseTimeBinding(tableId, CourseTimeBinding.TARGET_COMBO, comboId))
}

private fun CourseJson.toEntity(tableId: String, colorIndex: Int) =
    Course(
        id = UUID.randomUUID().toString(),
        courseTableId = tableId,
        name = name,
        teacher = teacher,
        position = position.normalizePosition(),
        day = day,
        startSection = startSection,
        endSection = endSection,
        isCustomTime = isCustomTime,
        customStartTime = customStartTime,
        customEndTime = customEndTime,
        // 色板索引越界时退回按序分配
        colorInt = color?.takeIf { it in 0 until Course.COLOR_COUNT } ?: colorIndex,
        colorArgb = colorArgb?.let(::opaqueArgb),
        remark = remark?.take(300),
        credit = credit,
        isExam = isExam,
    )
