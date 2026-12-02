package top.jursin.hyperschedule.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomWarnings
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import top.jursin.hyperschedule.data.db.entity.Course
import top.jursin.hyperschedule.data.db.entity.CourseTableCourseCount
import top.jursin.hyperschedule.data.db.entity.CourseWeek
import top.jursin.hyperschedule.data.db.entity.CourseWithWeeks

/** 课程与周次访问，按星期 → 节次 → 自定义时间 → 最早周次排序 */
@Dao
interface CourseDao {

    @Transaction
    @Query(
        """
        SELECT * FROM courses
        WHERE courseTableId = :courseTableId
        ORDER BY
            day ASC,
            CASE WHEN isCustomTime = 0 THEN startSection ELSE 99 END ASC,
            CASE WHEN isCustomTime = 1 THEN customStartTime ELSE '99:99' END ASC,
            (SELECT MIN(cw.weekNumber) FROM course_weeks AS cw WHERE cw.courseId = courses.id) ASC
        """
    )
    @Suppress(RoomWarnings.QUERY_MISMATCH)
    fun getCoursesWithWeeksByTableId(courseTableId: String): Flow<List<CourseWithWeeks>>

    @Upsert
    suspend fun upsert(course: Course)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(courses: List<Course>)

    @Query("DELETE FROM courses WHERE id IN (:courseIds)")
    suspend fun deleteCoursesByIds(courseIds: List<String>)

    @Query("SELECT * FROM courses WHERE id = :courseId")
    suspend fun getCourseOnce(courseId: String): Course?

    /** 同名课程的全部时段，整门删除用 */
    @Query("SELECT id FROM courses WHERE courseTableId = :courseTableId AND name = :name")
    suspend fun getCourseIdsByName(courseTableId: String, name: String): List<String>

    @Query("DELETE FROM courses WHERE courseTableId = :courseTableId")
    suspend fun deleteCoursesByTableId(courseTableId: String)

    @Query("SELECT weekNumber FROM course_weeks WHERE courseId = :courseId")
    suspend fun getWeekNumbersOnce(courseId: String): List<Int>

    /** 每张课表的课程门数，课程管理按课名聚合，这里同样按名字去重 */
    @Query("SELECT courseTableId, COUNT(DISTINCT name) AS count FROM courses GROUP BY courseTableId")
    fun observeCourseCountsByTable(): Flow<List<CourseTableCourseCount>>

    @Transaction
    @Query(
        """
        SELECT * FROM courses AS c
        INNER JOIN course_weeks AS cw ON c.id = cw.courseId
        WHERE c.courseTableId = :courseTableId
          AND c.day = :day
          AND cw.weekNumber = :weekNumber
        ORDER BY
            CASE WHEN c.isCustomTime = 0 THEN c.startSection ELSE 99 END ASC,
            CASE WHEN c.isCustomTime = 1 THEN c.customStartTime ELSE '99:99' END ASC
        """
    )
    @Suppress(RoomWarnings.QUERY_MISMATCH)
    fun getCoursesWithWeeksByDayAndWeek(
        courseTableId: String,
        day: Int,
        weekNumber: Int,
    ): Flow<List<CourseWithWeeks>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWeeks(courseWeeks: List<CourseWeek>)

    /** 全量替换某门课的周次，先删旧关系再插新关系 */
    @Transaction
    suspend fun updateCourseWeeks(courseId: String, courseWeeks: List<CourseWeek>) {
        deleteWeeksByCourseId(courseId)
        insertWeeks(courseWeeks)
    }

    @Query("DELETE FROM course_weeks WHERE courseId = :courseId")
    suspend fun deleteWeeksByCourseId(courseId: String)
}
