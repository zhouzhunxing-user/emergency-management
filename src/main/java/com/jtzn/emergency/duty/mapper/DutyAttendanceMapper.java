package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.duty.entity.DutyAttendance;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.DutyAttendanceVO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * 员工考勤 Mapper。
 */
@Mapper
public interface DutyAttendanceMapper extends BaseMapper<DutyAttendance> {

    /** 并发重复生成时不覆盖已存在的演示打卡或其异常处理记录。 */
    @Insert("""
            INSERT IGNORE INTO emg_duty_attendance (org_id,user_id,external_employee_no,external_record_id,data_source,
                attendance_date,shift_name,scheduled_start,scheduled_end,check_in_time,check_out_time,
                attendance_status,late_minutes,early_minutes,work_minutes,sync_time,exception_handled)
            VALUES (#{orgId},#{userId},#{externalEmployeeNo},#{externalRecordId},#{dataSource},
                #{attendanceDate},#{shiftName},#{scheduledStart},#{scheduledEnd},#{checkInTime},#{checkOutTime},
                #{attendanceStatus},#{lateMinutes},#{earlyMinutes},#{workMinutes},#{syncTime},#{exceptionHandled})
            """)
    int insertDemoIfAbsent(DutyAttendance row);

    @Select("""
            <script>
            SELECT CONCAT(c.cell_id, ':', m.user_id) AS planned_key, s.org_id, m.user_id,
                   u.external_employee_no, COALESCE(u.nick_name, m.nick_name) AS nick_name,
                   u.username, o.org_name,
                   c.duty_date AS attendance_date, sh.shift_name,
                   TIMESTAMP(c.duty_date, sh.start_time) AS scheduled_start,
                   TIMESTAMP(DATE_ADD(c.duty_date, INTERVAL sh.cross_day DAY), sh.end_time) AS scheduled_end,
                   'NOT_SYNCED' AS attendance_status
            FROM emg_duty_schedule s
            JOIN emg_duty_schedule_cell c ON c.schedule_id = s.schedule_id
            JOIN emg_duty_shift sh ON sh.shift_id = c.shift_id
            JOIN (
                -- 已发布排班优先使用发布时人员快照，历史考勤基准不随班组调人变化
                SELECT ms.schedule_id, ms.group_id, ms.user_id, ms.nick_name, ms.is_leader
                FROM emg_duty_schedule_member_snapshot ms
                WHERE EXISTS (
                    SELECT 1 FROM emg_duty_schedule_member_snapshot ms0
                    WHERE ms0.schedule_id = ms.schedule_id
                )
                UNION
                -- 无快照的旧排班平滑回退到当前班组，兼容升级前数据
                SELECT s2.schedule_id, c2.group_id, gm.user_id, u2.nick_name,
                       CASE WHEN g2.leader_id = gm.user_id THEN 1 ELSE 0 END
                FROM emg_duty_schedule s2
                JOIN emg_duty_schedule_cell c2 ON c2.schedule_id = s2.schedule_id
                JOIN emg_duty_group g2 ON g2.group_id = c2.group_id
                JOIN emg_duty_group_member gm ON gm.group_id = c2.group_id
                JOIN sys_user u2 ON u2.user_id = gm.user_id
                WHERE NOT EXISTS (
                    SELECT 1 FROM emg_duty_schedule_member_snapshot ms0
                    WHERE ms0.schedule_id = s2.schedule_id
                )
                UNION
                -- 组长可能不在成员表，单独补一行
                SELECT s3.schedule_id, c3.group_id, g3.leader_id, u3.nick_name, 1
                FROM emg_duty_schedule s3
                JOIN emg_duty_schedule_cell c3 ON c3.schedule_id = s3.schedule_id
                JOIN emg_duty_group g3 ON g3.group_id = c3.group_id AND g3.leader_id IS NOT NULL
                JOIN sys_user u3 ON u3.user_id = g3.leader_id
                WHERE NOT EXISTS (
                    SELECT 1 FROM emg_duty_schedule_member_snapshot ms0
                    WHERE ms0.schedule_id = s3.schedule_id
                )
            ) m ON m.schedule_id = s.schedule_id AND m.group_id = c.group_id
            LEFT JOIN sys_user u ON u.user_id = m.user_id
            JOIN sys_org o ON o.org_id = s.org_id
            WHERE s.status = 'PUBLISHED' AND s.deleted = 0
              AND c.duty_date BETWEEN #{start} AND #{end}
              AND s.org_id IN <foreach collection="orgIds" item="org" open="(" separator="," close=")">#{org}</foreach>
              <if test="userId != null">AND m.user_id = #{userId}</if>
            ORDER BY c.duty_date, sh.start_time, m.user_id
            </script>
            """)
    List<DutyAttendanceVO> selectPlanned(@Param("start") LocalDate start, @Param("end") LocalDate end,
                                         @Param("orgIds") Set<Long> orgIds, @Param("userId") Long userId);
}
