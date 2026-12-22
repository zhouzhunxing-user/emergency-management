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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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
     * 当前机构可见的区域坐标：全省通用记录 + 本机构及下级机构记录。
     * <p>
     * 同名区域按“本机构 &gt; 下级机构（orgId 升序）&gt; 全省通用”优先级去重，
     * 保证本机构自定义坐标真正覆盖全局坐标，含下级视图也能看到下级区域而不被误归“其他”。
     *
     * @return 区域坐标列表
     */
    public List<VisualRegion> list() {
        Long currentOrgId = bizScope.currentOrgId();
        List<Long> readable = bizScope.readableOrgIds();
        Set<Long> orgIds = new LinkedHashSet<>();
        orgIds.add(0L);
        if (readable != null) {
            for (Long id : readable) {
                if (id != null) {
                    orgIds.add(id);
                }
            }
        }
        List<VisualRegion> rows = regionMapper.selectList(new LambdaQueryWrapper<VisualRegion>()
                .in(VisualRegion::getOrgId, orgIds));
        rows.sort(Comparator
                .comparingInt((VisualRegion region) -> priority(region.getOrgId(), currentOrgId))
                .thenComparing(region -> region.getOrgId() == null ? Long.MAX_VALUE : region.getOrgId())
                .thenComparing(region -> region.getRegionId() == null ? Long.MAX_VALUE : region.getRegionId()));
        Map<String, VisualRegion> unique = new LinkedHashMap<>();
        for (VisualRegion region : rows) {
            String name = StringUtils.hasText(region.getRegionName()) ? region.getRegionName().strip() : "";
            // 无名记录不参与同名合并，用 regionId 占位避免被丢弃
            String key = name.isEmpty() ? "#" + region.getRegionId() : name;
            unique.putIfAbsent(key, region);
        }
        List<VisualRegion> result = new ArrayList<>(unique.values());
        result.sort(Comparator
                .comparing((VisualRegion region) -> region.getSortOrder() == null ? Integer.MAX_VALUE : region.getSortOrder())
                .thenComparing(region -> region.getRegionId() == null ? Long.MAX_VALUE : region.getRegionId()));
        return result;
    }

    /** 同名坐标优先级：本机构 0，下级机构 1，全省通用 2 */
    private int priority(Long orgId, Long currentOrgId) {
        if (orgId == null) {
            return 3;
        }
        if (orgId.equals(currentOrgId)) {
            return 0;
        }
        return orgId == 0L ? 2 : 1;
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
     * 区域ID到标准区域名称的映射，供事件统计按 regionId 精准归桶。
     *
     * @return 区域ID到名称的映射
     */
    public Map<Long, String> regionNameMap() {
        Map<Long, String> result = new LinkedHashMap<>();
        for (VisualRegion region : list()) {
            if (region.getRegionId() != null && StringUtils.hasText(region.getRegionName())) {
                result.put(region.getRegionId(), region.getRegionName().strip());
            }
        }
        return result;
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
        assertNameUnique(region.getRegionName(), bizScope.currentOrgId(), null);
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
        assertNameUnique(region.getRegionName(), existing.getOrgId(), regionId);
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

    /** 同机构下区域名称唯一，重名会让坐标覆盖与筛选下钻产生歧义 */
    private void assertNameUnique(String regionName, Long orgId, Long excludeRegionId) {
        VisualRegion exist = regionMapper.selectOne(new LambdaQueryWrapper<VisualRegion>()
                .eq(VisualRegion::getOrgId, orgId)
                .eq(VisualRegion::getRegionName, regionName)
                .ne(excludeRegionId != null, VisualRegion::getRegionId, excludeRegionId)
                .last("LIMIT 1"));
        if (exist != null) {
            throw new ServiceException("当前机构已存在同名区域坐标");
        }
    }

    /**
     * 校验区域名称与坐标。
     */
    private void validate(VisualRegion region) {
        if (region == null || !StringUtils.hasText(region.getRegionName())) {
            throw new ServiceException("区域名称不能为空");
        }
        region.setRegionName(region.getRegionName().strip());
        // 空白路段与城市统一归一为 NULL，避免前端清空时写入空串
        region.setRoad(StringUtils.hasText(region.getRoad()) ? region.getRoad().strip() : null);
        region.setCityName(StringUtils.hasText(region.getCityName()) ? region.getCityName().strip() : null);
        if (region.getLng() == null || region.getLat() == null) {
            throw new ServiceException("请填写经度与纬度");
        }
        if (region.getLng().abs().compareTo(java.math.BigDecimal.valueOf(180)) > 0
                || region.getLat().abs().compareTo(java.math.BigDecimal.valueOf(90)) > 0) {
            throw new ServiceException("经纬度超出有效范围");
        }
    }
}
