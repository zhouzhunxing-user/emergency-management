package com.jtzn.emergency.duty.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyContact;
import com.jtzn.emergency.duty.mapper.DutyContactMapper;
import com.jtzn.emergency.duty.pojo.request.directory.DutyContactRequest;
import com.jtzn.emergency.duty.pojo.response.directory.DutyDirectoryVO.Contact;
import com.jtzn.emergency.duty.pojo.response.directory.DutyDirectoryVO.Employee;
import com.jtzn.emergency.duty.pojo.response.directory.DutyDirectoryVO;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.AuthPrincipal;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.service.OrgScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 企业主数据查询以及本人联系人业务。 */
@Service
@RequiredArgsConstructor
public class DutyDirectoryService {
    /** 业务时区，通讯录时间统一按北京时间落库 */
    private static final ZoneId ZONE_CN = ZoneId.of("Asia/Shanghai");
    private static final int EXPORT_LIMIT = 5000;
    private final DutyContactMapper mapper;
    private final OrgScopeService orgScopeService;

    public PageResult<Employee> employees(String keyword, String department, int page, int size) {
        AuthPrincipal current = principal();
        Set<Long> orgIds = current.includeChildren()
                ? orgScopeService.getOrgAndDescendantIds(current.orgId()) : Set.of(current.orgId());
        if (orgIds.isEmpty()) return new PageResult<>(List.of(), 0);
        return PageResult.of(mapper.employees(page(page, size), orgIds, contains(keyword), contains(department)));
    }

    public PageResult<Contact> contacts(String keyword, String category, int page, int size) {
        var result = mapper.selectPage(page(page, size), search(personalScope(), keyword, category));
        return new PageResult<>(result.getRecords().stream().map(this::toContact).toList(), result.getTotal());
    }

    public List<String> categories() {
        AuthPrincipal current = personalScope();
        return mapper.categories(current.orgId(), current.userId());
    }

    /**
     * 个人通讯录近 N 天生日提醒（全量联系人聚合，不受当前分页限制）。
     *
     * @param days 提前天数，默认 30
     * @return 按剩余天数升序的生日列表
     */
    public List<DutyDirectoryVO.Birthday> upcomingBirthdays(int days) {
        AuthPrincipal current = personalScope();
        int range = Math.min(Math.max(days, 1), 366);
        java.time.LocalDate today = java.time.LocalDate.now(ZONE_CN);
        List<DutyContact> contacts = mapper.selectList(ownedQuery(current)
                .isNotNull(DutyContact::getBirthday));
        return contacts.stream()
                .map(contact -> {
                    java.time.LocalDate birthday = contact.getBirthday();
                    java.time.LocalDate next = birthday.withYear(today.getYear());
                    if (next.isBefore(today)) {
                        next = birthday.withYear(today.getYear() + 1);
                    }
                    int remaining = (int) java.time.temporal.ChronoUnit.DAYS.between(today, next);
                    return new DutyDirectoryVO.Birthday(contact.getContactId(), contact.getDisplayName(),
                            birthday, remaining);
                })
                .filter(item -> item.days() <= range)
                .sorted(java.util.Comparator.comparingInt(DutyDirectoryVO.Birthday::days)
                        .thenComparing(DutyDirectoryVO.Birthday::displayName,
                                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Contact create(DutyContactRequest request) {
        return insert(personalScope(), request);
    }

    @Transactional(rollbackFor = Exception.class)
    public int importContacts(List<DutyContactRequest> contacts) {
        AuthPrincipal current = personalScope();
        int number = 0;
        for (DutyContactRequest request : contacts) {
            number++;
            try {
                insert(current, request);
            } catch (ServiceException ex) {
                throw new ServiceException("第 " + number + " 行：" + ex.getMessage() + "，未导入任何联系人");
            }
        }
        return number;
    }

    @Transactional(rollbackFor = Exception.class)
    public Contact update(long id, int version, DutyContactRequest request) {
        AuthPrincipal current = personalScope();
        DutyContact saved = owned(current, id);
        DutyContact updated = fromRequest(current, request);
        try {
            int count = mapper.update(null, writable(current, id, version)
                    .set(DutyContact::getDisplayName, updated.getDisplayName())
                    .set(DutyContact::getPhone, updated.getPhone()).set(DutyContact::getCategory, updated.getCategory())
                    .set(DutyContact::getRemark, updated.getRemark()).set(DutyContact::getBirthday, updated.getBirthday())
                    .set(DutyContact::getUpdateBy, current.userId())
                    .set(DutyContact::getVersion, version + 1).set(DutyContact::getUpdateTime, LocalDateTime.now(ZONE_CN)));
            if (count != 1) throw new ServiceException("联系人已变更，请刷新后重试");
        } catch (DuplicateKeyException ex) {
            throw new ServiceException("个人通讯录已存在此号码");
        }
        saved.setDisplayName(updated.getDisplayName());
        saved.setPhone(updated.getPhone());
        saved.setCategory(updated.getCategory());
        saved.setRemark(updated.getRemark());
        saved.setBirthday(updated.getBirthday());
        saved.setVersion(version + 1);
        saved.setUpdateTime(LocalDateTime.now(ZONE_CN));
        return toContact(saved);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(long id, int version) {
        AuthPrincipal current = personalScope();
        owned(current, id);
        if (mapper.delete(writable(current, id, version)) != 1) {
            throw new ServiceException("联系人已变更，请刷新后重试");
        }
    }

    /** 不导出所有者、来源键或管理字段；可直接用同一模板重新导入。 */
    public String export(String keyword, String category) {
        var query = search(personalScope(), keyword, category).last("LIMIT " + (EXPORT_LIMIT + 1));
        List<DutyContact> records = mapper.selectList(query);
        if (records.size() > EXPORT_LIMIT) throw new ServiceException("导出超过 5000 条，请缩小筛选范围");
        return "\uFEFF姓名,联系电话,分组,备注,生日\r\n" + records.stream()
                .map(row -> Stream.of(row.getDisplayName(), row.getPhone(), row.getCategory(),
                                row.getRemark() == null ? "" : row.getRemark(),
                                row.getBirthday() == null ? "" : row.getBirthday().toString())
                        .map(DutyDirectoryService::csvCell).collect(Collectors.joining(",")))
                .collect(Collectors.joining("\r\n"));
    }

    static String csvCell(String value) {
        String safe = value == null ? "" : value;
        String stripped = safe.stripLeading();
        if ((!stripped.isEmpty() && "=+-@".indexOf(stripped.charAt(0)) >= 0)
                || (!safe.isEmpty() && "\t\r\n".indexOf(safe.charAt(0)) >= 0)) safe = "'" + safe;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    private Contact insert(AuthPrincipal current, DutyContactRequest request) {
        DutyContact entity = fromRequest(current, request);
        entity.setDataSource("MANUAL");
        entity.setVersion(0);
        entity.setCreateTime(LocalDateTime.now(ZONE_CN));
        entity.setUpdateTime(entity.getCreateTime());
        entity.setCreateBy(current.userId());
        try {
            mapper.insert(entity);
            return toContact(entity);
        } catch (DuplicateKeyException ex) {
            throw new ServiceException("个人通讯录已存在此号码");
        }
    }

    private DutyContact fromRequest(AuthPrincipal current, DutyContactRequest request) {
        String phone = request.phone().strip().replaceAll("[ ()-]", "");
        if (!phone.matches("[+]?[0-9]{7,25}")) throw new ServiceException("联系电话需包含 7 至 25 位数字，可带国际区号");
        DutyContact entity = new DutyContact();
        entity.setOrgId(current.orgId());
        entity.setOwnerId(current.userId());
        entity.setUpdateBy(current.userId());
        entity.setDisplayName(request.displayName().strip());
        entity.setPhone(phone);
        entity.setCategory(request.category() == null || request.category().isBlank() ? "未分组" : request.category().strip());
        entity.setRemark(request.remark() == null ? "" : request.remark().strip());
        entity.setBirthday(request.birthday());
        return entity;
    }

    private LambdaQueryWrapper<DutyContact> search(AuthPrincipal current, String keyword, String category) {
        var query = ownedQuery(current);
        String term = contains(keyword);
        if (term != null) query.and(part -> part.apply("display_name LIKE {0} ESCAPE '!'", term)
                .or().apply("phone LIKE {0} ESCAPE '!'", term));
        if (category != null && !category.isBlank()) query.eq(DutyContact::getCategory, category.strip());
        return query.orderByAsc(DutyContact::getDisplayName, DutyContact::getContactId);
    }

    private LambdaQueryWrapper<DutyContact> ownedQuery(AuthPrincipal current) {
        return new LambdaQueryWrapper<DutyContact>().eq(DutyContact::getOrgId, current.orgId())
                .eq(DutyContact::getOwnerId, current.userId());
    }

    private DutyContact owned(AuthPrincipal current, long id) {
        DutyContact entity = mapper.selectOne(ownedQuery(current).eq(DutyContact::getContactId, id));
        if (entity == null) throw new ServiceException("联系人不存在或不可访问");
        return entity;
    }

    private LambdaUpdateWrapper<DutyContact> writable(AuthPrincipal current, long id, int version) {
        return new LambdaUpdateWrapper<DutyContact>().eq(DutyContact::getOrgId, current.orgId())
                .eq(DutyContact::getOwnerId, current.userId()).eq(DutyContact::getContactId, id)
                .eq(DutyContact::getVersion, version);
    }

    private AuthPrincipal principal() {
        return SecurityUtils.getCurrentPrincipal().orElseThrow(() -> new AccessDeniedException("登录已失效"));
    }

    private AuthPrincipal personalScope() {
        AuthPrincipal current = principal();
        if (current.includeChildren()) throw new AccessDeniedException("监管视图不提供个人通讯录");
        return current;
    }

    private static <T> Page<T> page(int page, int size) {
        return new Page<>(Math.min(Math.max(1, page), 10000), Math.min(Math.max(1, size), 100));
    }

    private static String contains(String value) {
        if (value == null || value.isBlank()) return null;
        return "%" + value.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    private Contact toContact(DutyContact row) {
        return new Contact(row.getContactId(), row.getDisplayName(), row.getPhone(), row.getCategory(),
                row.getRemark(), row.getBirthday(), row.getDataSource(), row.getVersion(),
                row.getCreateTime(), row.getUpdateTime());
    }
}
