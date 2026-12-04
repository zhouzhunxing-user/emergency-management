package com.jtzn.emergency.resource.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;

@Mapper
public interface ResourceMaterialMapper extends BaseMapper<ResourceMaterial> {

    /**
     * 条件原子扣减库存，防并发超发。
     *
     * @param materialId 物资ID
     * @param qty        扣减数量（正数）
     * @return 更新行数（0 表示库存不足或记录不存在）
     */
    @Update("UPDATE emg_resource_material SET quantity = quantity - #{qty} "
            + "WHERE material_id = #{materialId} AND deleted = 0 AND quantity >= #{qty}")
    int deductIfEnough(@Param("materialId") Long materialId, @Param("qty") BigDecimal qty);

    /**
     * 原子累加库存。
     *
     * @param materialId 物资ID
     * @param qty        增加数量（正数）
     * @return 更新行数
     */
    @Update("UPDATE emg_resource_material SET quantity = quantity + #{qty} "
            + "WHERE material_id = #{materialId} AND deleted = 0")
    int addQuantity(@Param("materialId") Long materialId, @Param("qty") BigDecimal qty);

    /**
     * 原子累加库存并更新最近批次号。
     *
     * @param materialId 物资ID
     * @param qty        增加数量（正数）
     * @param batchNo    批次号
     * @return 更新行数
     */
    @Update("UPDATE emg_resource_material SET quantity = quantity + #{qty}, batch_no = #{batchNo} "
            + "WHERE material_id = #{materialId} AND deleted = 0")
    int addQuantityAndBatch(@Param("materialId") Long materialId, @Param("qty") BigDecimal qty,
                            @Param("batchNo") String batchNo);
}
