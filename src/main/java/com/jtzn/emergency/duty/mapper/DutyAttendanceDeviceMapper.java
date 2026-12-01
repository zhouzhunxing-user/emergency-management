package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jtzn.emergency.duty.entity.DutyAttendanceDevice;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendanceRegistryVO.Device;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Set;

@Mapper
public interface DutyAttendanceDeviceMapper extends BaseMapper<DutyAttendanceDevice> {
    @Select("""
            <script>
            SELECT e.device_id, e.org_id, o.org_name, e.device_no, e.data_source, e.device_type, e.location_type, e.location,
                   e.dept_id, d.dept_name, e.job_type, e.enabled_on, e.owner_id, e.enabled,
                   COALESCE(NULLIF(u.nick_name, ''), u.username) AS owner_name
            FROM emg_duty_attendance_device e JOIN sys_org o ON o.org_id = e.org_id AND o.deleted = 0
            LEFT JOIN sys_dept d ON d.dept_id = e.dept_id AND d.org_id = e.org_id AND d.deleted = 0
            LEFT JOIN sys_user u ON u.user_id = e.owner_id AND u.org_id = e.org_id AND u.deleted = 0
            WHERE e.deleted = 0 AND e.org_id IN
            <foreach collection="orgIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            <if test="keyword != null">
                AND (LOCATE(#{keyword}, e.device_no) > 0 OR LOCATE(#{keyword}, e.location) > 0)
            </if>
            <if test="type != null">AND e.device_type = #{type}</if>
            ORDER BY e.org_id, e.device_id DESC
            </script>
            """)
    IPage<Device> find(Page<Device> page, @Param("orgIds") Set<Long> orgIds,
                       @Param("keyword") String keyword, @Param("type") String type);
}
