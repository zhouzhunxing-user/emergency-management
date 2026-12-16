package com.jtzn.emergency.system.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysDictData;
import com.jtzn.emergency.system.entity.SysDictType;
import com.jtzn.emergency.system.mapper.SysDictDataMapper;
import com.jtzn.emergency.system.mapper.SysDictTypeMapper;
import com.jtzn.emergency.system.pojo.request.SysDictDataRequest;
import com.jtzn.emergency.system.pojo.request.SysDictTypeRequest;
import com.jtzn.emergency.system.service.OrgDataScope;
import com.jtzn.emergency.system.service.SysDictService;
import com.jtzn.emergency.utils.EntityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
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
 * 字典管理服务实现：平台公共模板（org_id = 0）+ 机构级覆盖/自定义（org_id > 0）+ 上级只读查看。
 */
@Service
@RequiredArgsConstructor
public class SysDictServiceImpl implements SysDictService {

    private static final String SOURCE_SYSTEM = "SYSTEM";
    private static final String SOURCE_OVERRIDE = "OVERRIDE";
    private static final String SOURCE_CUSTOM = "CUSTOM";
    private static final String READ_ONLY_MESSAGE = "上级查看下级配置为只读，请切回本级后再操作";

    private final SysDictTypeMapper typeMapper;
    private final SysDictDataMapper dataMapper;
    private final OrgDataScope orgDataScope;
    private final BizScope bizScope;

    @Override
    public List<SysDictType> listTypes() {
        return typeMapper.selectList(new LambdaQueryWrapper<SysDictType>()
                .orderByAsc(SysDictType::getDictTypeId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addType(SysDictTypeRequest request) {
        assertTypeWritable();
        checkTypeUnique(request.getDictType(), null);
        SysDictType type = new SysDictType();
        BeanUtil.copyProperties(request, type);
        type.setDictTypeId(null);
        if (type.getStatus() == null) {
            type.setStatus(1);
        }
        typeMapper.insert(type);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateType(SysDictTypeRequest request) {
        assertTypeWritable();
        if (request.getDictTypeId() == null) {
            throw new ServiceException("字典类型ID不能为空");
        }
        SysDictType type = getRequiredType(request.getDictTypeId());
        checkTypeUnique(request.getDictType(), request.getDictTypeId());
        BeanUtil.copyProperties(request, type, EntityUtils.ignoreNullAndBlank(request));
        typeMapper.updateById(type);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteType(Long id) {
        assertTypeWritable();
        SysDictType type = getRequiredType(id);
        if (dataMapper.selectCount(new LambdaQueryWrapper<SysDictData>().eq(SysDictData::getDictType,
                type.getDictType())) > 0) {
            throw new ServiceException("该字典类型下存在字典数据，不能删除");
        }
        typeMapper.deleteById(id);
    }

    @Override
    public List<SysDictData> listData(String dictType) {
        Long orgId = bizScope.currentOrgId();
        boolean platformTemplate = isPlatformTemplateView();
        LambdaQueryWrapper<SysDictData> wrapper = new LambdaQueryWrapper<SysDictData>()
                .in(SysDictData::getOrgId, platformTemplate ? List.of(0L) : mergeOrgIds(orgId))
                .orderByAsc(SysDictData::getSortOrder)
                .orderByAsc(SysDictData::getDictDataId);
        if (StringUtils.hasText(dictType)) {
            wrapper.eq(SysDictData::getDictType, dictType);
        }
        List<SysDictData> rows = dataMapper.selectList(wrapper);
        if (!platformTemplate) {
            return mergeEffective(rows, orgId);
        }
        for (SysDictData row : rows) {
            row.setSourceType(SOURCE_SYSTEM);
        }
        return rows;
    }

    @Override
    public Map<String, List<SysDictData>> listOptionsByTypes(List<String> dictTypes) {
        Set<String> requested = new LinkedHashSet<>();
        if (dictTypes != null) {
            for (String type : dictTypes) {
                if (StringUtils.hasText(type)) {
                    requested.add(type.strip());
                }
            }
        }
        Map<String, List<SysDictData>> result = new LinkedHashMap<>();
        for (String type : requested) {
            result.put(type, new ArrayList<>());
        }
        if (requested.isEmpty()) {
            return result;
        }
        List<String> enabledTypes = typeMapper.selectList(new LambdaQueryWrapper<SysDictType>()
                        .in(SysDictType::getDictType, requested)
                        .eq(SysDictType::getStatus, 1)).stream()
                .map(SysDictType::getDictType)
                .filter(requested::contains)
                .toList();
        if (enabledTypes.isEmpty()) {
            return result;
        }
        Long orgId = bizScope.currentOrgId();
        List<SysDictData> rows = dataMapper.selectList(new LambdaQueryWrapper<SysDictData>()
                .in(SysDictData::getOrgId, mergeOrgIds(orgId))
                .in(SysDictData::getDictType, enabledTypes)
                .orderByAsc(SysDictData::getSortOrder)
                .orderByAsc(SysDictData::getDictDataId));
        List<SysDictData> merged = mergeEffective(rows, orgId).stream()
                .filter(item -> Integer.valueOf(1).equals(item.getStatus()))
                .toList();
        for (SysDictData data : merged) {
            result.computeIfAbsent(data.getDictType(), key -> new ArrayList<>()).add(data);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addData(SysDictDataRequest request) {
        assertLocalView();
        String dictType = request.getDictType();
        if (!StringUtils.hasText(dictType)) {
            throw new ServiceException("字典类型不能为空");
        }
        if (findTypeByCode(dictType) == null) {
            throw new ServiceException("字典类型不存在或已被删除");
        }
        String dictLabel = request.getDictLabel();
        String dictValue = request.getDictValue();
        Integer sortOrder = request.getSortOrder() == null ? 0 : request.getSortOrder();
        Integer status = request.getStatus() == null ? 1 : request.getStatus();
        Long operatorId = SecurityUtils.getCurrentUserId().orElse(null);
        if (orgDataScope.isPlatformAdmin()) {
            SysDictData existing = dataMapper.selectAnyByKey(0L, dictType, dictValue);
            if (existing != null) {
                if (Integer.valueOf(1).equals(existing.getDeleted())) {
                    dataMapper.restoreAndUpdate(existing.getDictDataId(), dictLabel, sortOrder, status, operatorId);
                    return;
                }
                throw new ServiceException("字典数据已存在");
            }
            SysDictData data = new SysDictData();
            data.setOrgId(0L);
            data.setDictType(dictType);
            data.setDictLabel(dictLabel);
            data.setDictValue(dictValue);
            data.setSortOrder(sortOrder);
            data.setStatus(status);
            dataMapper.insert(data);
            return;
        }
        Long orgId = bizScope.currentOrgId();
        SysDictData platformRow = dataMapper.selectAnyByKey(0L, dictType, dictValue);
        if (platformRow != null && !Integer.valueOf(1).equals(platformRow.getDeleted())) {
            throw new ServiceException("字典数据已存在");
        }
        SysDictData localRow = dataMapper.selectAnyByKey(orgId, dictType, dictValue);
        if (localRow != null) {
            if (Integer.valueOf(1).equals(localRow.getDeleted())) {
                dataMapper.restoreAndUpdate(localRow.getDictDataId(), dictLabel, sortOrder, status, operatorId);
                return;
            }
            throw new ServiceException("字典数据已存在");
        }
        SysDictData data = new SysDictData();
        data.setOrgId(orgId);
        data.setDictType(dictType);
        data.setDictLabel(dictLabel);
        data.setDictValue(dictValue);
        data.setSortOrder(sortOrder);
        data.setStatus(status);
        dataMapper.insert(data);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateData(SysDictDataRequest request) {
        assertLocalView();
        if (request.getDictDataId() == null) {
            throw new ServiceException("字典数据ID不能为空");
        }
        SysDictData target = getRequiredData(request.getDictDataId());
        Long targetOrgId = normalizeOrgId(target.getOrgId());
        if (targetOrgId == 0L) {
            if (orgDataScope.isPlatformAdmin()) {
                updatePlatformData(target, request);
            } else {
                overridePlatformData(target, request, bizScope.currentOrgId());
            }
            return;
        }
        Long orgId = bizScope.currentOrgId();
        if (!targetOrgId.equals(orgId)) {
            throw new AccessDeniedException("只能维护当前机构的数据");
        }
        updateOrgData(target, request, orgId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteData(Long id) {
        assertLocalView();
        if (id == null) {
            throw new ServiceException("字典数据ID不能为空");
        }
        SysDictData target = getRequiredData(id);
        Long targetOrgId = normalizeOrgId(target.getOrgId());
        if (targetOrgId == 0L) {
            if (!orgDataScope.isPlatformAdmin()) {
                throw new ServiceException("平台默认字典项不能删除，可通过停用在本机构隐藏");
            }
            dataMapper.deleteById(id);
            return;
        }
        Long orgId = bizScope.currentOrgId();
        if (!targetOrgId.equals(orgId)) {
            throw new AccessDeniedException("只能维护当前机构的数据");
        }
        dataMapper.physicalDeleteByIdAndOrg(id, orgId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetDataOverride(Long id) {
        assertLocalView();
        if (id == null) {
            throw new ServiceException("字典数据ID不能为空");
        }
        SysDictData target = getRequiredData(id);
        Long targetOrgId = normalizeOrgId(target.getOrgId());
        if (targetOrgId == 0L) {
            throw new ServiceException("平台默认字典项无需恢复默认");
        }
        Long orgId = bizScope.currentOrgId();
        if (!targetOrgId.equals(orgId)) {
            throw new AccessDeniedException("只能维护当前机构的数据");
        }
        SysDictData template = dataMapper.selectAnyByKey(0L, target.getDictType(), target.getDictValue());
        if (template == null || Integer.valueOf(1).equals(template.getDeleted())) {
            throw new ServiceException("不存在对应的平台默认字典项，无法恢复默认");
        }
        dataMapper.physicalDeleteByIdAndOrg(id, orgId);
    }

    /**
     * 平台超管在本级直接维护 org_id = 0 平台公共字典项。
     */
    private void updatePlatformData(SysDictData target, SysDictDataRequest request) {
        String newType = StringUtils.hasText(request.getDictType()) ? request.getDictType() : target.getDictType();
        if (!Objects.equals(newType, target.getDictType()) && findTypeByCode(newType) == null) {
            throw new ServiceException("字典类型不存在或已被删除");
        }
        String newValue = StringUtils.hasText(request.getDictValue()) ? request.getDictValue() : target.getDictValue();
        SysDictData conflict = dataMapper.selectAnyByKey(0L, newType, newValue);
        if (conflict != null && !Objects.equals(conflict.getDictDataId(), target.getDictDataId())) {
            throw new ServiceException("字典数据已存在");
        }
        target.setOrgId(0L);
        target.setDictType(newType);
        target.setDictValue(newValue);
        target.setDictLabel(request.getDictLabel());
        if (request.getSortOrder() != null) {
            target.setSortOrder(request.getSortOrder());
        }
        if (request.getStatus() != null) {
            target.setStatus(request.getStatus());
        }
        dataMapper.updateById(target);
    }

    /**
     * 机构管理员编辑平台默认项：不改原行，仅写入或更新本机构覆盖行。
     */
    private void overridePlatformData(SysDictData target, SysDictDataRequest request, Long orgId) {
        if (StringUtils.hasText(request.getDictType()) && !request.getDictType().equals(target.getDictType())) {
            throw new ServiceException("平台默认字典项的字典类型和键值不能修改");
        }
        if (StringUtils.hasText(request.getDictValue()) && !request.getDictValue().equals(target.getDictValue())) {
            throw new ServiceException("平台默认字典项的字典类型和键值不能修改");
        }
        String dictLabel = request.getDictLabel();
        Integer sortOrder = request.getSortOrder() != null ? request.getSortOrder() : target.getSortOrder();
        Integer status = request.getStatus() != null ? request.getStatus() : target.getStatus();
        SysDictData existing = dataMapper.selectAnyByKey(orgId, target.getDictType(), target.getDictValue());
        if (matchesTemplate(target, dictLabel, sortOrder, status)) {
            if (existing != null) {
                dataMapper.physicalDeleteByIdAndOrg(existing.getDictDataId(), orgId);
            }
            return;
        }
        Long operatorId = SecurityUtils.getCurrentUserId().orElse(null);
        if (existing == null) {
            SysDictData row = new SysDictData();
            row.setOrgId(orgId);
            row.setDictType(target.getDictType());
            row.setDictValue(target.getDictValue());
            row.setDictLabel(dictLabel);
            row.setSortOrder(sortOrder == null ? 0 : sortOrder);
            row.setStatus(status == null ? 1 : status);
            dataMapper.insert(row);
        } else if (Integer.valueOf(1).equals(existing.getDeleted())) {
            dataMapper.restoreAndUpdate(existing.getDictDataId(), dictLabel, sortOrder, status, operatorId);
        } else {
            existing.setDictLabel(dictLabel);
            existing.setSortOrder(sortOrder);
            existing.setStatus(status);
            dataMapper.updateById(existing);
        }
    }

    /**
     * 编辑本机构字典行：覆盖项禁止修改类型/键值，自定义项允许改全部字段并校验唯一性。
     */
    private void updateOrgData(SysDictData target, SysDictDataRequest request, Long orgId) {
        SysDictData platform = dataMapper.selectAnyByKey(0L, target.getDictType(), target.getDictValue());
        boolean isOverride = platform != null && !Integer.valueOf(1).equals(platform.getDeleted());
        String newType = target.getDictType();
        String newValue = target.getDictValue();
        if (isOverride) {
            if (StringUtils.hasText(request.getDictType()) && !request.getDictType().equals(target.getDictType())) {
                throw new ServiceException("覆盖平台默认字典项时不能修改字典类型和键值");
            }
            if (StringUtils.hasText(request.getDictValue()) && !request.getDictValue().equals(target.getDictValue())) {
                throw new ServiceException("覆盖平台默认字典项时不能修改字典类型和键值");
            }
        } else {
            if (StringUtils.hasText(request.getDictType())) {
                newType = request.getDictType();
            }
            if (StringUtils.hasText(request.getDictValue())) {
                newValue = request.getDictValue();
            }
            if (!Objects.equals(newType, target.getDictType()) && findTypeByCode(newType) == null) {
                throw new ServiceException("字典类型不存在或已被删除");
            }
            boolean keyChanged = !Objects.equals(newType, target.getDictType())
                    || !Objects.equals(newValue, target.getDictValue());
            if (keyChanged) {
                SysDictData platformConflict = dataMapper.selectAnyByKey(0L, newType, newValue);
                if (platformConflict != null && !Integer.valueOf(1).equals(platformConflict.getDeleted())) {
                    throw new ServiceException("字典数据已存在");
                }
                SysDictData localConflict = dataMapper.selectAnyByKey(orgId, newType, newValue);
                if (localConflict != null && !Objects.equals(localConflict.getDictDataId(), target.getDictDataId())) {
                    throw new ServiceException("字典数据已存在");
                }
            }
        }
        target.setDictType(newType);
        target.setDictValue(newValue);
        String dictLabel = request.getDictLabel();
        Integer sortOrder = request.getSortOrder() != null ? request.getSortOrder() : target.getSortOrder();
        Integer status = request.getStatus() != null ? request.getStatus() : target.getStatus();
        if (isOverride && matchesTemplate(platform, dictLabel, sortOrder, status)) {
            dataMapper.physicalDeleteByIdAndOrg(target.getDictDataId(), orgId);
            return;
        }
        target.setDictLabel(dictLabel);
        target.setSortOrder(sortOrder);
        target.setStatus(status);
        dataMapper.updateById(target);
    }

    /**
     * 合并平台默认项与当前机构项：同键以机构行生效，并标记来源。
     */
    private List<SysDictData> mergeEffective(List<SysDictData> rows, Long orgId) {
        Map<String, SysDictData> platform = new LinkedHashMap<>();
        Map<String, SysDictData> local = new LinkedHashMap<>();
        if (rows != null) {
            for (SysDictData row : rows) {
                if (row == null) {
                    continue;
                }
                String key = row.getDictType() + "\u0000" + row.getDictValue();
                Long rowOrgId = normalizeOrgId(row.getOrgId());
                if (rowOrgId == 0L) {
                    platform.put(key, row);
                } else if (rowOrgId.equals(orgId)) {
                    local.put(key, row);
                }
            }
        }
        Map<String, SysDictData> merged = new LinkedHashMap<>();
        for (Map.Entry<String, SysDictData> entry : platform.entrySet()) {
            SysDictData localRow = local.get(entry.getKey());
            if (localRow != null) {
                localRow.setSourceType(SOURCE_OVERRIDE);
                merged.put(entry.getKey(), localRow);
            } else {
                entry.getValue().setSourceType(SOURCE_SYSTEM);
                merged.put(entry.getKey(), entry.getValue());
            }
        }
        for (Map.Entry<String, SysDictData> entry : local.entrySet()) {
            if (!platform.containsKey(entry.getKey())) {
                entry.getValue().setSourceType(SOURCE_CUSTOM);
                merged.put(entry.getKey(), entry.getValue());
            }
        }
        List<SysDictData> result = new ArrayList<>(merged.values());
        result.sort(Comparator.comparing(SysDictData::getSortOrder, Comparator.nullsLast(Integer::compareTo))
                .thenComparing(SysDictData::getDictDataId, Comparator.nullsLast(Long::compareTo)));
        return result;
    }

    private List<Long> mergeOrgIds(Long orgId) {
        if (orgId == null || orgId == 0L) {
            return List.of(0L);
        }
        return List.of(0L, orgId);
    }

    private Long normalizeOrgId(Long orgId) {
        return orgId == null ? 0L : orgId;
    }

    /**
     * 当前是否为平台公共模板视角：平台超管在本级查看时不叠加任何机构覆盖行。
     */
    private boolean isPlatformTemplateView() {
        return orgDataScope.isPlatformAdmin() && bizScope.isViewingHomeOrg();
    }

    /**
     * 判断机构字典项最终值与平台公共模板完全一致。
     */
    private boolean matchesTemplate(SysDictData template, String dictLabel, Integer sortOrder, Integer status) {
        return Objects.equals(dictLabel, template.getDictLabel())
                && Objects.equals(normalizeSortOrder(sortOrder), normalizeSortOrder(template.getSortOrder()))
                && Objects.equals(normalizeStatus(status), normalizeStatus(template.getStatus()));
    }

    private Integer normalizeSortOrder(Integer sortOrder) {
        return sortOrder == null ? 0 : sortOrder;
    }

    private Integer normalizeStatus(Integer status) {
        return status == null ? 1 : status;
    }

    /**
     * 字典类型写操作仅平台超管在本级可执行。
     */
    private void assertTypeWritable() {
        if (!orgDataScope.isPlatformAdmin()) {
            throw new AccessDeniedException("仅系统管理员可维护平台级配置");
        }
        assertLocalView();
    }

    /**
     * 字典数据写操作仅允许在本级（未含下级且未切换到下级机构）执行。
     */
    private void assertLocalView() {
        if (bizScope.includeChildren() || !bizScope.isViewingHomeOrg()) {
            throw new AccessDeniedException(READ_ONLY_MESSAGE);
        }
    }

    /**
     * 获取字典类型。
     */
    private SysDictType getRequiredType(Long id) {
        SysDictType type = typeMapper.selectById(id);
        if (type == null) {
            throw new ServiceException("字典类型不存在或已被删除");
        }
        return type;
    }

    /**
     * 按编码查询字典类型。
     */
    private SysDictType findTypeByCode(String dictType) {
        return typeMapper.selectOne(new LambdaQueryWrapper<SysDictType>().eq(SysDictType::getDictType, dictType));
    }

    /**
     * 获取字典数据。
     */
    private SysDictData getRequiredData(Long id) {
        SysDictData data = dataMapper.selectById(id);
        if (data == null) {
            throw new ServiceException("字典数据不存在或已被删除");
        }
        return data;
    }

    /**
     * 校验字典类型唯一。
     */
    private void checkTypeUnique(String dictType, Long excludeId) {
        SysDictType existing = typeMapper.selectAnyByDictType(dictType);
        if (existing == null || Objects.equals(existing.getDictTypeId(), excludeId)) {
            return;
        }
        if (Integer.valueOf(1).equals(existing.getDeleted())) {
            throw new ServiceException("该编码已被历史删除记录占用，请更换编码");
        }
        throw new ServiceException("字典类型已存在");
    }
}
