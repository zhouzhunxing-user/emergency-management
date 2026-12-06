package com.jtzn.emergency.resource.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.resource.entity.ResourceStockMove;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ResourceStockMoveMapper extends BaseMapper<ResourceStockMove> {

    @Select("SELECT move_no FROM emg_resource_stock_move WHERE move_no LIKE CONCAT(#{prefix}, '%') "
            + "ORDER BY LENGTH(move_no) DESC, move_no DESC LIMIT 1")
    String selectMaxMoveNo(@Param("prefix") String prefix);
}
