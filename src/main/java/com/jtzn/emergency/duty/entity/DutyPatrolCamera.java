package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/** 视频巡查点位目录。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("emg_duty_patrol_camera")
public class DutyPatrolCamera extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long cameraId;
    private Long orgId;
    private String cameraCode;
    private String cameraName;
    private String pointName;
    private String videoSource;
    /** 可清空：编辑时显式清空播放地址需真正落库 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String playbackPath;
    private String connectionStatus;
    /** 可选挂载仓库ID */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long warehouseId;
    /** 点位经度 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal longitude;
    /** 点位纬度 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal latitude;
}
