package com.jtzn.emergency.visualization.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.visualization.entity.VisualRegion;
import com.jtzn.emergency.visualization.mapper.VisualRegionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 可视化区域坐标的查询与维护。
 */
@Service
@RequiredArgsConstructor
public class VisualRegionService {

    private final VisualRegionMapper regionMapper;
    private final BizScope bizScope;

    /**
     * 当前机构可见的区域坐标：全省通用记录加本机构记录。
     *
     * @return 区域坐标列表
     */
    public List<VisualRegion> list() {
        Long orgId = bizScope.currentOrgId();
        return regionMapper.selectList(new LambdaQueryWrapper<VisualRegion>()
                .and(wrapper -> wrapper.eq(VisualRegion::getOrgId, 0L).or().eq(VisualRegion::getOrgId, orgId))
                .orderByAsc(VisualRegion::getSortOrder)
                .orderByAsc(VisualRegion::getRegionId));
    }

    /**
     * 已配置坐标的区域名称，用于把未配置区域的事件归入“其他”。
     *
     * @return 区域名称集合
     */
    public Set<String> knownRegionNames() {
        Set<String> names = new LinkedHashSet<>();
        for (VisualRegion region : list()) {
            if (StringUtils.hasText(region.getRegionName())) {
                names.add(region.getRegionName().strip());
            }
        }
        return names;
    }

    /**
     * 新增区域坐标。
     *
     * @param region 区域坐标
     * @return 区域ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long create(VisualRegion region) {
        bizScope.assertLocalWrite();
        validate(region);
        region.setRegionId(null);
        region.setOrgId(bizScope.currentOrgId());
        regionMapper.insert(region);
        return region.getRegionId();
    }

    /**
     * 修改本机构的区域坐标。
     *
     * @param regionId 区域ID
     * @param region   区域坐标
     */
    @Transactional(rollbackFor = Exception.class)
    public void update(Long regionId, VisualRegion region) {
        bizScope.assertLocalWrite();
        VisualRegion existing = requireEditable(regionId);
        validate(region);
        existing.setRegionName(region.getRegionName());
        existing.setRoad(region.getRoad());
        existing.setCityName(region.getCityName());
        existing.setLng(region.getLng());
        existing.setLat(region.getLat());
        existing.setSortOrder(region.getSortOrder() == null ? existing.getSortOrder() : region.getSortOrder());
        regionMapper.updateById(existing);
    }

    /**
     * 删除本机构的区域坐标。
     *
     * @param regionId 区域ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long regionId) {
        bizScope.assertLocalWrite();
        requireEditable(regionId);
        regionMapper.deleteById(regionId);
    }

    /**
     * 取本机构可编辑的区域；全省通用记录只读。
     */
    private VisualRegion requireEditable(Long regionId) {
        VisualRegion region = regionMapper.selectById(regionId);
        if (region == null) {
            throw new ServiceException("区域坐标不存在");
        }
        if (!Objects.equals(region.getOrgId(), bizScope.currentOrgId())) {
            throw new ServiceException("全省通用区域坐标不可修改，请新增本机构记录");
        }
        return region;
    }

    /**
     * 校验区域名称与坐标。
     */
    private void validate(VisualRegion region) {
        if (region == null || !StringUtils.hasText(region.getRegionName())) {
            throw new ServiceException("区域名称不能为空");
        }
        region.setRegionName(region.getRegionName().strip());
        if (region.getLng() == null || region.getLat() == null) {
            throw new ServiceException("请填写经度与纬度");
        }
        if (region.getLng().abs().compareTo(java.math.BigDecimal.valueOf(180)) > 0
                || region.getLat().abs().compareTo(java.math.BigDecimal.valueOf(90)) > 0) {
            throw new ServiceException("经纬度超出有效范围");
        }
    }
}
