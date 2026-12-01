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
            SELECT CONCAT(c.cell_id, ':', u.user_id) AS planned_key, s.org_id, u.user_id,
                   u.external_employee_no, u.nick_name, u.username, o.org_name,
                   c.duty_date AS attendance_date, sh.shift_name,
                   TIMESTAMP(c.duty_date, sh.start_time) AS scheduled_start,
                   TIMESTAMP(DATE_ADD(c.duty_date, INTERVAL sh.cross_day DAY), sh.end_time) AS scheduled_end,
                   'NOT_SYNCED' AS attendance_status
            FROM emg_duty_schedule s
            JOIN emg_duty_schedule_cell c ON c.schedule_id = s.schedule_id
            JOIN emg_duty_shift sh ON sh.shift_id = c.shift_id
            JOIN emg_duty_group_member gm ON gm.group_id = c.group_id
            JOIN sys_user u ON u.user_id = gm.user_id AND u.org_id = s.org_id AND u.deleted = 0 AND u.status = 1
            JOIN sys_org o ON o.org_id = s.org_id
            WHERE s.status = 'PUBLISHED' AND s.deleted = 0
              AND c.duty_date BETWEEN #{start} AND #{end}
              AND s.org_id IN <foreach collection="orgIds" item="org" open="(" separator="," close=")">#{org}</foreach>
              <if test="userId != null">AND u.user_id = #{userId}</if>
            ORDER BY c.duty_date, sh.start_time, u.user_id
            </script>
            """)
    List<DutyAttendanceVO> selectPlanned(@Param("start") LocalDate start, @Param("end") LocalDate end,
                                         @Param("orgIds") Set<Long> orgIds, @Param("userId") Long userId);
}
