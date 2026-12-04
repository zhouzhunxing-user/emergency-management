package com.jtzn.emergency.duty.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.duty.entity.DutyAttendanceRule;
import com.jtzn.emergency.duty.entity.DutyScheduleCell;
import com.jtzn.emergency.duty.entity.DutyScheduleShift;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.entity.DutySpecialDate;
import com.jtzn.emergency.duty.mapper.DutyAttendanceRuleMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleCellMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleShiftMapper;
import com.jtzn.emergency.duty.mapper.DutyShiftMapper;
import com.jtzn.emergency.duty.mapper.DutySpecialDateMapper;
import com.jtzn.emergency.duty.pojo.request.dutyConfig.DutyAttendanceRuleRequest;
import com.jtzn.emergency.duty.pojo.request.dutyConfig.DutyShiftRequest;
import com.jtzn.emergency.duty.pojo.request.dutyConfig.DutySpecialDateRequest;
import com.jtzn.emergency.duty.service.DutyConfigService;
import com.jtzn.emergency.duty.support.DutyShiftCsv;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * 值守业务配置服务实现，配置按当前机构隔离。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DutyConfigServiceImpl implements DutyConfigService {

    private final DutyShiftMapper shiftMapper;
    private final DutyScheduleShiftMapper scheduleShiftMapper;
    private final DutyScheduleCellMapper scheduleCellMapper;
    private final SysOrgMapper orgMapper;
    private final DutyAttendanceRuleMapper attendanceRuleMapper;
    private final DutySpecialDateMapper specialDateMapper;

    @Override
    public List<DutyShift> listShifts() {
        return shiftMapper.selectList(new LambdaQueryWrapper<DutyShift>()
                .eq(DutyShift::getOrgId, currentOrgId())
                .orderByAsc(DutyShift::getSortOrder)
                .orderByAsc(DutyShift::getStartTime)
                .orderByAsc(DutyShift::getShiftId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addShift(DutyShiftRequest request) {
        Long orgId = currentOrgId();
        lockShiftConfiguration(orgId);
        validateShift(request);
        checkShiftNameUnique(orgId, request.getShiftName(), null);
        DutyShift entity = new DutyShift();
        copyShift(request, entity);
        entity.setOrgId(orgId);
        applyShiftDefaults(entity);
        shiftMapper.insert(entity);
        log.info("新增值守班次：orgId={}，shiftId={}，name={}", orgId, entity.getShiftId(), entity.getShiftName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateShift(DutyShiftRequest request) {
        if (request.getShiftId() == null) {
            throw new ServiceException("班次ID不能为空");
        }
        Long orgId = currentOrgId();
        lockShiftConfiguration(orgId);
        DutyShift entity = getShift(request.getShiftId(), orgId);
        validateShift(request);
        checkShiftNameUnique(orgId, request.getShiftName(), request.getShiftId());
        copyShift(request, entity);
        applyShiftDefaults(entity);
        shiftMapper.updateById(entity);
        log.info("编辑值守班次：orgId={}，shiftId={}，name={}", orgId, entity.getShiftId(), entity.getShiftName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteShift(Long shiftId) {
        Long orgId = currentOrgId();
        lockShiftConfiguration(orgId);
        DutyShift entity = getShift(shiftId, orgId);
        long refShifts = scheduleShiftMapper.selectCount(new LambdaQueryWrapper<DutyScheduleShift>()
                .eq(DutyScheduleShift::getShiftId, shiftId));
        long refCells = scheduleCellMapper.selectCount(new LambdaQueryWrapper<DutyScheduleCell>()
                .eq(DutyScheduleCell::getShiftId, shiftId));
        if (refShifts > 0 || refCells > 0) {
            throw new ServiceException("该班次已被历史或当前排班引用，请改为停用而非删除");
        }
        shiftMapper.deleteById(entity.getShiftId());
        log.info("删除值守班次：orgId={}，shiftId={}，name={}", orgId, shiftId, entity.getShiftName());
    }

    @Override
    public String exportShiftsCsv() {
        return DutyShiftCsv.export(listShifts());
    }

    @Override
    public String shiftTemplateCsv() {
        return DutyShiftCsv.template();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int importShifts(MultipartFile file) {
        var rows = DutyShiftCsv.read(file);
        int index = 1;
        for (var row : rows) {
            DutyShiftRequest request = new DutyShiftRequest();
            request.setShiftName(row.name());
            request.setStartTime(row.start());
            request.setEndTime(row.end());
            request.setCrossDay(row.crossDay());
            request.setSortOrder(row.sort() == null ? index : row.sort());
            request.setStatus(row.status());
            request.setRemark(row.remark());
            addShift(request);
            index++;
        }
        log.info("导入值守班次：orgId={}，count={}", currentOrgId(), rows.size());
        return rows.size();
    }

    @Override
    public DutyAttendanceRule getAttendanceRule() {
        return getAttendanceRule(currentOrgId());
    }

    @Override
    public DutyAttendanceRule getAttendanceRule(Long orgId) {
        DutyAttendanceRule rule = attendanceRuleMapper.selectOne(new LambdaQueryWrapper<DutyAttendanceRule>()
                .eq(DutyAttendanceRule::getOrgId, orgId)
                .last("LIMIT 1"));
        return rule == null ? defaultRule(orgId) : rule;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveAttendanceRule(DutyAttendanceRuleRequest request) {
        requireLocal();
        validateRule(request);
        Long orgId = currentOrgId();
        DutyAttendanceRule entity = attendanceRuleMapper.selectOne(new LambdaQueryWrapper<DutyAttendanceRule>()
                .eq(DutyAttendanceRule::getOrgId, orgId)
                .last("LIMIT 1"));
        boolean insert = entity == null;
        if (insert) {
            entity = defaultRule(orgId);
        }
        entity.setLateToleranceMinutes(request.getLateToleranceMinutes());
        entity.setEarlyToleranceMinutes(request.getEarlyToleranceMinutes());
        entity.setOvertimeMonthlyLimit(request.getOvertimeMonthlyLimit());
        // 工作时长与签到要求暂未参与业务校验；不传则保留原值，兼容旧调用方。
        if (request.getWorkHoursPerDay() != null) entity.setWorkHoursPerDay(request.getWorkHoursPerDay());
        if (request.getCheckinRequired() != null) entity.setCheckinRequired(request.getCheckinRequired());
        if (request.getReminderEnabled() != null) entity.setReminderEnabled(request.getReminderEnabled());
        if (request.getHandoverReviewRequired() != null) {
            entity.setHandoverReviewRequired(request.getHandoverReviewRequired());
        }
        if (request.getAssessmentPassRate() != null) {
            entity.setAssessmentPassRate(request.getAssessmentPassRate());
        }
        if (insert) {
            attendanceRuleMapper.insert(entity);
        } else {
            attendanceRuleMapper.updateById(entity);
        }
        log.info("保存考勤规则：orgId={}，ruleId={}", orgId, entity.getRuleId());
    }

    @Override
    public List<DutySpecialDate> listSpecialDates() {
        return specialDateMapper.selectList(new LambdaQueryWrapper<DutySpecialDate>()
                .eq(DutySpecialDate::getOrgId, currentOrgId())
                .orderByDesc(DutySpecialDate::getSpecialDate)
                .orderByDesc(DutySpecialDate::getSpecialDateId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addSpecialDate(DutySpecialDateRequest request) {
        requireLocal();
        Long orgId = currentOrgId();
        checkSpecialDateUnique(orgId, request.getSpecialDate(), null);
        DutySpecialDate entity = new DutySpecialDate();
        copySpecialDate(request, entity);
        entity.setOrgId(orgId);
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
        validateStatus(entity.getStatus());
        specialDateMapper.insert(entity);
        log.info("新增特殊日期：orgId={}，specialDateId={}，date={}", orgId,
                entity.getSpecialDateId(), entity.getSpecialDate());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSpecialDate(DutySpecialDateRequest request) {
        requireLocal();
        if (request.getSpecialDateId() == null) {
            throw new ServiceException("特殊日期ID不能为空");
        }
        Long orgId = currentOrgId();
        DutySpecialDate entity = getSpecialDate(request.getSpecialDateId(), orgId);
        checkSpecialDateUnique(orgId, request.getSpecialDate(), request.getSpecialDateId());
        copySpecialDate(request, entity);
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
        validateStatus(entity.getStatus());
        specialDateMapper.updateById(entity);
        log.info("编辑特殊日期：orgId={}，specialDateId={}，date={}", orgId,
                entity.getSpecialDateId(), entity.getSpecialDate());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSpecialDate(Long specialDateId) {
        requireLocal();
        Long orgId = currentOrgId();
        DutySpecialDate entity = getSpecialDate(specialDateId, orgId);
        specialDateMapper.deleteById(entity.getSpecialDateId());
        log.info("删除特殊日期：orgId={}，specialDateId={}，date={}", orgId,
                specialDateId, entity.getSpecialDate());
    }

    private DutyShift getShift(Long shiftId, Long orgId) {
        DutyShift entity = shiftId == null ? null : shiftMapper.selectById(shiftId);
        if (entity == null || !Objects.equals(orgId, entity.getOrgId())) {
            throw new ServiceException("班次不存在或不属于当前机构");
        }
        return entity;
    }

    private DutySpecialDate getSpecialDate(Long specialDateId, Long orgId) {
        DutySpecialDate entity = specialDateId == null ? null : specialDateMapper.selectById(specialDateId);
        if (entity == null || !Objects.equals(orgId, entity.getOrgId())) {
            throw new ServiceException("特殊日期不存在或不属于当前机构");
        }
        return entity;
    }

    private void copyShift(DutyShiftRequest request, DutyShift entity) {
        entity.setShiftName(request.getShiftName().trim());
        entity.setStartTime(request.getStartTime());
        entity.setEndTime(request.getEndTime());
        entity.setCrossDay(request.getCrossDay());
        entity.setSortOrder(request.getSortOrder());
        entity.setStatus(request.getStatus());
        entity.setRemark(request.getRemark());
    }

    private void copySpecialDate(DutySpecialDateRequest request, DutySpecialDate entity) {
        entity.setSpecialDate(request.getSpecialDate());
        entity.setDateName(request.getDateName().trim());
        entity.setDateType(request.getDateType());
        entity.setRemark(request.getRemark());
        entity.setStatus(request.getStatus());
    }

    private void applyShiftDefaults(DutyShift entity) {
        if (entity.getSortOrder() == null) {
            entity.setSortOrder(0);
        }
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
        validateStatus(entity.getStatus());
        validateFlag(entity.getCrossDay(), "是否跨天");
        boolean crossDay = Integer.valueOf(1).equals(entity.getCrossDay());
        if (crossDay && entity.getEndTime().isAfter(entity.getStartTime())) {
            throw new ServiceException("跨天班次的结束时间不能晚于开始时间");
        }
        if (!crossDay && !entity.getEndTime().isAfter(entity.getStartTime())) {
            throw new ServiceException("非跨天班次的结束时间必须晚于开始时间");
        }
    }

    private void lockShiftConfiguration(Long orgId) {
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false) || orgMapper.lockDutyConfiguration(orgId) == null) {
            throw new AccessDeniedException("请在本级机构维护班次配置");
        }
    }

    private void requireLocal() {
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            throw new AccessDeniedException("含下级监管视图只读，请切换为本级后再维护配置");
        }
    }

    private void validateShift(DutyShiftRequest request) {
        if (request.getStartTime() == null || request.getEndTime() == null) {
            throw new ServiceException("班次开始和结束时间不能为空");
        }
        validateFlag(request.getCrossDay(), "是否跨天");
    }

    private void validateRule(DutyAttendanceRuleRequest request) {
        if (request.getCheckinRequired() != null) validateFlag(request.getCheckinRequired(), "签到要求");
        if (request.getReminderEnabled() != null) validateFlag(request.getReminderEnabled(), "考勤提醒");
        if (request.getWorkHoursPerDay() != null && request.getWorkHoursPerDay().compareTo(BigDecimal.ONE) < 0) {
            throw new ServiceException("每日工作时长不能小于1小时");
        }
    }

    private void validateFlag(Integer value, String label) {
        if (!Integer.valueOf(0).equals(value) && !Integer.valueOf(1).equals(value)) {
            throw new ServiceException(label + "取值不正确");
        }
    }

    private void validateStatus(Integer status) {
        if (!Integer.valueOf(0).equals(status) && !Integer.valueOf(1).equals(status)) {
            throw new ServiceException("状态取值不正确");
        }
    }

    private void checkShiftNameUnique(Long orgId, String shiftName, Long excludeId) {
        LambdaQueryWrapper<DutyShift> wrapper = new LambdaQueryWrapper<DutyShift>()
                .eq(DutyShift::getOrgId, orgId)
                .eq(DutyShift::getShiftName, shiftName.trim());
        if (excludeId != null) {
            wrapper.ne(DutyShift::getShiftId, excludeId);
        }
        if (shiftMapper.selectCount(wrapper) > 0) {
            throw new ServiceException("当前机构已存在同名班次");
        }
    }

    private void checkSpecialDateUnique(Long orgId, java.time.LocalDate date, Long excludeId) {
        LambdaQueryWrapper<DutySpecialDate> wrapper = new LambdaQueryWrapper<DutySpecialDate>()
                .eq(DutySpecialDate::getOrgId, orgId)
                .eq(DutySpecialDate::getSpecialDate, date);
        if (excludeId != null) {
            wrapper.ne(DutySpecialDate::getSpecialDateId, excludeId);
        }
        if (specialDateMapper.selectCount(wrapper) > 0) {
            throw new ServiceException("该日期已配置，请直接编辑");
        }
    }

    private DutyAttendanceRule defaultRule(Long orgId) {
        DutyAttendanceRule rule = new DutyAttendanceRule();
        rule.setOrgId(orgId);
        rule.setLateToleranceMinutes(10);
        rule.setEarlyToleranceMinutes(10);
        rule.setWorkHoursPerDay(BigDecimal.valueOf(8));
        rule.setOvertimeMonthlyLimit(36);
        rule.setCheckinRequired(1);
        rule.setReminderEnabled(1);
        rule.setHandoverReviewRequired(0);
        rule.setAssessmentPassRate(95);
        return rule;
    }

    private Long currentOrgId() {
        return SecurityUtils.getCurrentOrgId()
                .orElseThrow(() -> new AccessDeniedException("当前机构信息缺失"));
    }
}
