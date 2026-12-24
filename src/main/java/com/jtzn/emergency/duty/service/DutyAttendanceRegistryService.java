package com.jtzn.emergency.duty.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyAttendanceDevice;
import com.jtzn.emergency.duty.entity.DutyTemporaryPerson;
import com.jtzn.emergency.duty.mapper.DutyAttendanceDeviceMapper;
import com.jtzn.emergency.duty.mapper.DutyTemporaryPersonMapper;
import com.jtzn.emergency.duty.pojo.request.dutyAttendance.AttendanceRegistryRequest;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendanceRegistryVO;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.AuthPrincipal;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysDept;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysDeptMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.service.OrgScopeService;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class DutyAttendanceRegistryService {
    private final BizScope bizScope;
    private final DutyTemporaryPersonMapper personMapper;
    private final DutyAttendanceDeviceMapper deviceMapper;
    private final SysDeptMapper deptMapper;
    private final SysUserMapper userMapper;
    private final OrgScopeService scopeService;
    private final Validator validator;

    public PageResult<AttendanceRegistryVO.Person> people(int page, int size, String keyword, String type) {
        checkType(type, Set.of("FORMAL", "TEMPORARY", "CONTRACTOR"));
        return PageResult.of(personMapper.find(page(page, size), readableOrgs(), keyword(keyword), type));
    }

    public PageResult<AttendanceRegistryVO.Device> devices(int page, int size, String keyword, String type) {
        checkType(type, Set.of("FACE", "FINGERPRINT"));
        return PageResult.of(deviceMapper.find(page(page, size), readableOrgs(), keyword(keyword), type));
    }

    public AttendanceRegistryVO.Options options() {
        Long orgId = writableOrg();
        var departments = deptMapper.selectList(new LambdaQueryWrapper<SysDept>()
                        .select(SysDept::getDeptId, SysDept::getDeptName)
                        .eq(SysDept::getOrgId, orgId).eq(SysDept::getStatus, 1)
                        .orderByAsc(SysDept::getSortOrder, SysDept::getDeptId)).stream()
                .map(row -> new AttendanceRegistryVO.Option(row.getDeptId(), row.getDeptName())).toList();
        var owners = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                        .select(SysUser::getUserId, SysUser::getUsername, SysUser::getNickName)
                        .eq(SysUser::getOrgId, orgId).eq(SysUser::getStatus, 1)
                        .orderByAsc(SysUser::getUserId)).stream()
                .map(row -> new AttendanceRegistryVO.Option(row.getUserId(),
                        (StringUtils.hasText(row.getNickName()) ? row.getNickName() : row.getUsername())
                                + "（" + row.getUsername() + "）")).toList();
        return new AttendanceRegistryVO.Options(departments, owners);
    }

    @Transactional(rollbackFor = Exception.class)
    public void assign(Long userId, AttendanceRegistryRequest.Assignment request) {
        Long orgId = writableOrg();
        requireLocalUser(orgId, userId, false);
        personMapper.saveAssignment(orgId, userId, request.jobType());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long savePerson(Long id, AttendanceRegistryRequest.Person request) {
        Long orgId = writableOrg();
        var person = id == null ? new DutyTemporaryPerson() : personMapper.selectOne(
                new LambdaQueryWrapper<DutyTemporaryPerson>().eq(DutyTemporaryPerson::getPersonId, id)
                        .eq(DutyTemporaryPerson::getOrgId, orgId).last("FOR UPDATE"));
        if (person == null) throw new ServiceException("本级机构未找到该人员");
        requireDepartment(orgId, request.deptId(), person.getDeptId());
        String number = org.springframework.util.StringUtils.hasText(request.personnelNo())
                ? request.personnelNo().strip()
                : "TMP-" + java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai"))
                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                        + "-" + String.format("%03d", (int) (Math.abs(System.nanoTime()) % 1000));
        if (userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getOrgId, orgId)
                .eq(SysUser::getExternalEmployeeNo, number)) > 0) {
            throw new ServiceException("该编号已被本级正式人员使用");
        }
        person.setOrgId(orgId);
        person.setPersonnelNo(number);
        person.setPersonName(request.personName().strip());
        person.setPersonType(request.personType());
        person.setDeptId(request.deptId());
        person.setJobType(request.jobType());
        person.setEnabled(request.enabled());
        try {
            if (id == null) personMapper.insert(person); else personMapper.updateById(person);
        } catch (DuplicateKeyException ex) {
            throw new ServiceException("本级机构已存在该人员编号");
        }
        return person.getPersonId();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveDevice(Long id, AttendanceRegistryRequest.Device request) {
        return saveDevice(writableOrg(), id, request);
    }

    @Transactional(rollbackFor = Exception.class)
    public int importDevices(MultipartFile file) {
        Long orgId = writableOrg();
        var rows = DutyDeviceCsv.read(file);
        for (var row : rows) {
            var errors = validator.validate(row.device());
            if (!errors.isEmpty()) {
                throw new ServiceException("第 " + row.line() + " 行：" + DutyDeviceCsv.validationMessage(errors));
            }
            try {
                saveDevice(orgId, null, row.device());
            } catch (ServiceException ex) {
                throw new ServiceException("第 " + row.line() + " 行：" + ex.getMessage());
            }
        }
        return rows.size();
    }

    public String exportDevices(String keyword, String type) {
        checkType(type, Set.of("FACE", "FINGERPRINT"));
        var result = deviceMapper.find(new Page<>(1, 5000), readableOrgs(), keyword(keyword), type);
        if (result.getTotal() > 5000) throw new ServiceException("结果超过 5000 条，请缩小查询范围后导出");
        return DutyDeviceCsv.export(result.getRecords());
    }

    private Long saveDevice(Long orgId, Long id, AttendanceRegistryRequest.Device request) {
        var device = id == null ? new DutyAttendanceDevice() : deviceMapper.selectOne(
                new LambdaQueryWrapper<DutyAttendanceDevice>().eq(DutyAttendanceDevice::getDeviceId, id)
                        .eq(DutyAttendanceDevice::getOrgId, orgId).last("FOR UPDATE"));
        if (device == null) throw new ServiceException("本级机构未找到该设备");
        Long ownerId = request.ownerId() != null ? request.ownerId() : bizScope.userId();
        requireDepartment(orgId, request.deptId(), device.getDeptId());
        requireLocalUser(orgId, ownerId, !ownerId.equals(device.getOwnerId()));
        String deviceNo = org.springframework.util.StringUtils.hasText(request.deviceNo())
                ? request.deviceNo().strip()
                : "DEV-" + java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai"))
                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                        + "-" + String.format("%03d", (int) (Math.abs(System.nanoTime()) % 1000));
        java.time.LocalDate enabledOn = request.enabledOn() != null
                ? request.enabledOn()
                : java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
        device.setOrgId(orgId);
        device.setDeviceNo(deviceNo);
        device.setDeviceType(request.deviceType());
        device.setLocationType(request.locationType());
        device.setLocation(request.location().strip());
        device.setDeptId(request.deptId());
        device.setJobType(request.jobType());
        device.setEnabledOn(enabledOn);
        device.setOwnerId(ownerId);
        device.setEnabled(request.enabled());
        try {
            if (id == null) deviceMapper.insert(device); else deviceMapper.updateById(device);
        } catch (DuplicateKeyException ex) {
            throw new ServiceException("本级机构已存在该设备编号");
        }
        return device.getDeviceId();
    }

    private void requireDepartment(Long orgId, Long id, Long existing) {
        if (deptMapper.selectCount(new LambdaQueryWrapper<SysDept>().eq(SysDept::getDeptId, id)
                .eq(SysDept::getOrgId, orgId).eq(!id.equals(existing), SysDept::getStatus, 1)) == 0) {
            throw new ServiceException("请选择本级机构有效部门");
        }
    }

    private void requireLocalUser(Long orgId, Long userId, boolean activeOnly) {
        if (userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUserId, userId)
                .eq(SysUser::getOrgId, orgId).eq(activeOnly, SysUser::getStatus, 1)) == 0) {
            throw new ServiceException("请选择本级机构有效人员");
        }
    }

    private Set<Long> readableOrgs() {
        // 统一委托 BizScope：本级可读本级、含下级可读本级及全部下级
        Set<Long> ids = new LinkedHashSet<>(bizScope.readableOrgIds());
        if (ids.isEmpty()) {
            throw new AccessDeniedException("当前机构不可用");
        }
        return ids;
    }

    private Long writableOrg() {
        var actor = principal();
        if (actor.includeChildren()) throw new AccessDeniedException("含下级模式只读，请切换到本级范围");
        return actor.orgId();
    }

    private AuthPrincipal principal() {
        return SecurityUtils.getCurrentPrincipal().orElseThrow(() -> new AccessDeniedException("请先登录"));
    }

    private static <T> Page<T> page(int page, int size) {
        if (page < 1 || size < 1 || size > 100) throw new ServiceException("分页参数无效");
        return new Page<>(page, size);
    }

    private static String keyword(String value) {
        if (!StringUtils.hasText(value)) return null;
        if (value.strip().length() > 100) throw new ServiceException("筛选词不得超过 100 字");
        return value.strip();
    }

    private static void checkType(String type, Set<String> allowed) {
        if (type != null && !allowed.contains(type)) throw new ServiceException("筛选类型无效");
    }
}
