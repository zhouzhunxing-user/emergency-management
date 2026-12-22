package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.duty.entity.DutyPatrolCamera;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 视频点位 Mapper。 */
public interface DutyPatrolCameraMapper extends BaseMapper<DutyPatrolCamera> {

    /**
     * 编号查重：唯一键不含 deleted，必须用原生 SQL 覆盖已逻辑删除行。
     *
     * @param orgId      机构ID
     * @param cameraCode 点位编号
     * @param excludeId  需排除的点位ID（编辑传自身，新增传 -1）
     * @return 命中数量
     */
    @Select("SELECT COUNT(*) FROM emg_duty_patrol_camera WHERE org_id=#{orgId} "
            + "AND camera_code=#{cameraCode} AND camera_id<>#{excludeId}")
    long countByCameraCodeIncludingDeleted(@Param("orgId") Long orgId,
                                           @Param("cameraCode") String cameraCode,
                                           @Param("excludeId") Long excludeId);

    /**
     * 逻辑删除前释放编号，避免同机构新建同编号点位撞唯一键。
     *
     * @param cameraId 点位ID
     * @return 影响行数
     */
    @Update("UPDATE emg_duty_patrol_camera SET camera_code=CONCAT(LEFT(camera_code, 48), '#D', camera_id) "
            + "WHERE camera_id=#{cameraId}")
    int releaseCameraCode(@Param("cameraId") Long cameraId);
}
