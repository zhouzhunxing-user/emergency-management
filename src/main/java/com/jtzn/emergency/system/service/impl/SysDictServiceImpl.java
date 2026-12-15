package com.jtzn.emergency.system.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.exception.ServiceException;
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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 字典管理服务实现。
 */
@Service
@RequiredArgsConstructor
public class SysDictServiceImpl implements SysDictService {

    private final SysDictTypeMapper typeMapper;
    private final SysDictDataMapper dataMapper;
    private final OrgDataScope orgDataScope;

    @Override
    public List<SysDictType> listTypes() {
        return typeMapper.selectList(new LambdaQueryWrapper<SysDictType>()
                .orderByAsc(SysDictType::getDictTypeId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addType(SysDictTypeRequest request) {
        assertPlatformAdmin();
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
        assertPlatformAdmin();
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
        assertPlatformAdmin();
        getRequiredType(id);
        if (dataMapper.selectCount(new LambdaQueryWrapper<SysDictData>().eq(SysDictData::getDictType,
                getRequiredType(id).getDictType())) > 0) {
            throw new ServiceException("该字典类型下存在字典数据，不能删除");
        }
        typeMapper.deleteById(id);
    }

    @Override
    public List<SysDictData> listData(String dictType) {
        LambdaQueryWrapper<SysDictData> wrapper = new LambdaQueryWrapper<SysDictData>()
                .orderByAsc(SysDictData::getSortOrder)
                .orderByAsc(SysDictData::getDictDataId);
        if (StringUtils.hasText(dictType)) {
            wrapper.eq(SysDictData::getDictType, dictType);
        }
        return dataMapper.selectList(wrapper);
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
        List<SysDictData> dataList = dataMapper.selectList(new LambdaQueryWrapper<SysDictData>()
                .in(SysDictData::getDictType, enabledTypes)
                .eq(SysDictData::getStatus, 1)
                .orderByAsc(SysDictData::getSortOrder)
                .orderByAsc(SysDictData::getDictDataId));
        for (SysDictData data : dataList) {
            result.computeIfAbsent(data.getDictType(), key -> new ArrayList<>()).add(data);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addData(SysDictDataRequest request) {
        assertPlatformAdmin();
        checkDataUnique(request.getDictType(), request.getDictValue(), null);
        SysDictData data = new SysDictData();
        BeanUtil.copyProperties(request, data);
        data.setDictDataId(null);
        if (data.getSortOrder() == null) {
            data.setSortOrder(0);
        }
        if (data.getStatus() == null) {
            data.setStatus(1);
        }
        dataMapper.insert(data);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateData(SysDictDataRequest request) {
        assertPlatformAdmin();
        if (request.getDictDataId() == null) {
            throw new ServiceException("字典数据ID不能为空");
        }
        SysDictData data = getRequiredData(request.getDictDataId());
        checkDataUnique(request.getDictType(), request.getDictValue(), request.getDictDataId());
        BeanUtil.copyProperties(request, data, EntityUtils.ignoreNullAndBlank(request));
        dataMapper.updateById(data);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteData(Long id) {
        assertPlatformAdmin();
        getRequiredData(id);
        dataMapper.deleteById(id);
    }

    /**
     * 字典写操作仅平台超管可执行，读接口（类型/数据查询与全站选项）不受影响。
     */
    private void assertPlatformAdmin() {
        if (!orgDataScope.isPlatformAdmin()) {
            throw new AccessDeniedException("仅系统管理员可维护平台级配置");
        }
    }

    /**
     * 获取字典类型。
     *
     * @param id 主键
     * @return 字典类型
     */
    private SysDictType getRequiredType(Long id) {
        SysDictType type = typeMapper.selectById(id);
        if (type == null) {
            throw new ServiceException("字典类型不存在或已被删除");
        }
        return type;
    }

    /**
     * 获取字典数据。
     *
     * @param id 主键
     * @return 字典数据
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
     *
     * @param dictType 字典类型
     * @param excludeId 排除ID
     */
    private void checkTypeUnique(String dictType, Long excludeId) {
        LambdaQueryWrapper<SysDictType> wrapper = new LambdaQueryWrapper<SysDictType>()
                .eq(SysDictType::getDictType, dictType);
        if (excludeId != null) {
            wrapper.ne(SysDictType::getDictTypeId, excludeId);
        }
        if (typeMapper.selectCount(wrapper) > 0) {
            throw new ServiceException("字典类型已存在");
        }
    }

    /**
     * 校验字典类型和值组合唯一。
     *
     * @param dictType 字典类型
     * @param dictValue 字典值
     * @param excludeId 排除ID
     */
    private void checkDataUnique(String dictType, String dictValue, Long excludeId) {
        LambdaQueryWrapper<SysDictData> wrapper = new LambdaQueryWrapper<SysDictData>()
                .eq(SysDictData::getDictType, dictType).eq(SysDictData::getDictValue, dictValue);
        if (excludeId != null) {
            wrapper.ne(SysDictData::getDictDataId, excludeId);
        }
        if (dataMapper.selectCount(wrapper) > 0) {
            throw new ServiceException("字典数据已存在");
        }
    }
}
