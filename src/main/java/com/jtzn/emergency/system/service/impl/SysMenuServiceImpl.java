package com.jtzn.emergency.system.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.AuthCacheEvict;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysMenu;
import com.jtzn.emergency.system.entity.SysOrgMenuOverride;
import com.jtzn.emergency.system.mapper.SysMenuMapper;
import com.jtzn.emergency.system.mapper.SysOrgMenuOverrideMapper;
import com.jtzn.emergency.system.mapper.SysRoleMenuMapper;
import com.jtzn.emergency.system.pojo.request.SysMenuRequest;
import com.jtzn.emergency.system.pojo.response.MenuOptionsVO;
import com.jtzn.emergency.system.service.OrgDataScope;
import com.jtzn.emergency.system.service.SysMenuService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 菜单管理服务实现：平台模板 + 机构级独立覆盖 + 上级只读查看。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysMenuServiceImpl implements SysMenuService {

    private static final Set<String> MENU_TYPES = Set.of("D", "M", "F");

    /** 核心管理菜单（工作台、系统管理、角色管理、菜单管理）禁止机构管理员停用，避免锁定系统管理入口 */
    private static final Set<Long> CORE_MENU_IDS = Set.of(1L, 60L, 63L, 64L);

    private static final String READ_ONLY_MESSAGE = "上级查看下级配置为只读，请切回本级后再操作";

    /** 与前端 views 目录及系统管理页面契约保持一致的有效组件键。 */
    private static final List<String> COMPONENTS = List.of(
            // 首页
            "dashboard/DashboardView",
            // 值班值守
            "duty/DutyRecordList",
            "duty/ScheduleView",
            "duty/AttendanceView",
            "duty/AssuranceView",
            "duty/CommunicationView",
            "duty/HandoverView",
            "duty/PatrolView",
            // 应急资源
            "resource/ResourceOverviewView",
            "resource/ResourceLedgerView",
            "resource/ResourceMaterialsView",
            "resource/ResourceKnowledgeView",
            "resource/ResourceShareView",
            // 应急预案
            "plan/PlanLibraryView",
            "plan/PlanEditorView",
            "plan/PlanGenerateView",
            "plan/PlanTemplateView",
            "plan/PlanTraceView",
            "plan/PlanDrillView",
            // 审批中心
            "approval/ApprovalCenterView",
            // 评估复盘
            "evaluation/EvaluationOverviewView",
            "evaluation/EvaluationSystemView",
            "evaluation/EvaluationCapabilityView",
            "evaluation/EvaluationPlanView",
            "evaluation/EvaluationEffectView",
            "evaluation/EvaluationLossView",
            // 可视化
            "visualization/VisualDashboardView",
            "visualization/VisualQueryView",
            "visualization/VisualAnalysisView",
            "visualization/VisualMapView",
            "visualization/ReportView",
            "visualization/ReportPrintView",
            // 配置中心
            "config/BusinessConfigView",
            // 系统管理
            "system/UserManagementView",
            "system/OrgManagementView",
            "system/DeptManagementView",
            "system/RoleManagementView",
            "system/MenuManagementView",
            "system/DictManagementView",
            "system/AuditLogView",
            // 兜底占位
            "placeholder/ModulePlaceholder"
    );

    private static final List<String> ICONS = List.of(
            "HomeFilled", "Bell", "Box", "Document", "DataAnalysis", "TrendCharts", "Setting",
            "User", "UserFilled", "OfficeBuilding", "Grid", "Avatar", "Lock", "Key",
            "Menu", "Folder", "Tickets", "Collection", "Files", "Edit", "Delete", "Tools", "Calendar", "Clock"
    );

    private final SysMenuMapper menuMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysOrgMenuOverrideMapper overrideMapper;
    private final OrgDataScope orgDataScope;
    private final BizScope bizScope;

    @Override
    public List<SysMenu> tree() {
        List<SysMenu> menus = loadAll();
        if (isPlatformTemplateView()) {
            menus.forEach(menu -> menu.setCustomized(false));
        } else {
            applyOverrides(menus, loadOverrideMap(bizScope.currentOrgId()));
        }
        Map<Long, SysMenu> nodeMap = new LinkedHashMap<>();
        for (SysMenu menu : menus) {
            menu.setChildren(new ArrayList<>());
            nodeMap.put(menu.getMenuId(), menu);
        }
        List<SysMenu> roots = new ArrayList<>();
        for (SysMenu menu : menus) {
            SysMenu parent = nodeMap.get(menu.getParentId());
            if (parent == null) {
                roots.add(menu);
            } else {
                parent.getChildren().add(menu);
            }
        }
        sortTree(roots);
        return roots;
    }

    @Override
    public SysMenu getById(Long menuId) {
        SysMenu menu = getTemplateMenu(menuId);
        if (isPlatformTemplateView()) {
            menu.setCustomized(false);
        } else {
            SysOrgMenuOverride override = overrideMapper.selectByOrgAndMenu(bizScope.currentOrgId(), menuId);
            applyOverride(menu, override);
        }
        menu.setChildren(new ArrayList<>());
        return menu;
    }

    @Override
    public MenuOptionsVO options() {
        MenuOptionsVO options = new MenuOptionsVO();
        options.setComponents(COMPONENTS);
        options.setIcons(ICONS);
        return options;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuthCacheEvict
    public void add(SysMenuRequest request) {
        assertPlatformTemplateWritable();
        List<SysMenu> all = loadAll();
        validate(request, null, all);
        SysMenu menu = new SysMenu();
        BeanUtil.copyProperties(request, menu);
        menu.setMenuId(null);
        applyDefaults(menu);
        log.info("新增菜单前：{}", snapshot(menu));
        menuMapper.insert(menu);
        log.info("新增菜单成功：{}", snapshot(menu));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuthCacheEvict
    public void update(SysMenuRequest request) {
        if (request.getMenuId() == null) {
            throw new ServiceException("菜单ID不能为空");
        }
        assertLocalView();
        if (orgDataScope.isPlatformAdmin()) {
            updatePlatformTemplate(request);
            return;
        }
        overrideOrgMenu(request);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuthCacheEvict
    public void delete(Long menuId) {
        assertPlatformTemplateWritable();
        SysMenu menu = getTemplateMenu(menuId);
        if (menuMapper.selectCount(new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getParentId, menuId)) > 0) {
            throw new ServiceException("该菜单存在子菜单，不能删除");
        }
        if (roleMenuMapper.countByMenuId(menuId) > 0) {
            throw new ServiceException("该菜单已分配角色，不能删除");
        }
        log.info("删除菜单前：{}", snapshot(menu));
        menuMapper.deleteById(menuId);
        overrideMapper.deleteByMenuId(menuId);
        log.info("删除菜单成功：menuId={}", menuId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuthCacheEvict
    public void resetOverride(Long menuId) {
        if (menuId == null) {
            throw new ServiceException("菜单ID不能为空");
        }
        assertLocalView();
        Long orgId = bizScope.currentOrgId();
        int removed = overrideMapper.deleteByOrgAndMenu(orgId, menuId);
        log.info("恢复菜单默认配置：orgId={}, menuId={}, removed={}", orgId, menuId, removed);
    }

    /**
     * 平台超管维护 sys_menu 平台模板。
     */
    private void updatePlatformTemplate(SysMenuRequest request) {
        SysMenu before = getTemplateMenu(request.getMenuId());
        List<SysMenu> all = loadAll();
        validate(request, request.getMenuId(), all);
        SysMenu menu = new SysMenu();
        BeanUtil.copyProperties(request, menu);
        menu.setMenuId(request.getMenuId());
        applyDefaults(menu);
        log.info("编辑菜单前：{}；编辑后：{}", snapshot(before), snapshot(menu));
        menuMapper.update(menu, new LambdaUpdateWrapper<SysMenu>()
                .eq(SysMenu::getMenuId, menu.getMenuId())
                .set(SysMenu::getRoute, menu.getRoute())
                .set(SysMenu::getComponent, menu.getComponent())
                .set(SysMenu::getPerms, menu.getPerms())
                .set(SysMenu::getIcon, menu.getIcon()));
    }

    /**
     * 机构管理员在本级仅覆写本机构配置，不修改 sys_menu 平台模板。
     */
    private void overrideOrgMenu(SysMenuRequest request) {
        SysMenu template = getTemplateMenu(request.getMenuId());
        String menuName = request.getMenuName() == null ? null : request.getMenuName().trim();
        if (!StringUtils.hasText(menuName)) {
            throw new ServiceException("菜单名称不能为空");
        }
        validateFlag(request.getVisible(), "可见状态");
        validateFlag(request.getStatus(), "状态");
        Integer sortOrder = request.getSortOrder() != null ? request.getSortOrder() : template.getSortOrder();
        String icon = StringUtils.hasText(request.getIcon()) ? request.getIcon().trim() : null;
        Integer visible = request.getVisible() != null ? request.getVisible() : template.getVisible();
        Integer status = request.getStatus() != null ? request.getStatus() : template.getStatus();
        if ("F".equals(template.getMenuType())) {
            icon = null;
            visible = 0;
        }
        if (CORE_MENU_IDS.contains(request.getMenuId()) && Integer.valueOf(0).equals(status)) {
            throw new ServiceException("核心管理菜单不能停用，以免锁定系统管理入口");
        }
        Long orgId = bizScope.currentOrgId();
        boolean sameAsTemplate = Objects.equals(menuName, template.getMenuName())
                && Objects.equals(sortOrder, template.getSortOrder())
                && (icon == null || Objects.equals(icon, template.getIcon()))
                && Objects.equals(visible, template.getVisible())
                && Objects.equals(status, template.getStatus());
        if (sameAsTemplate) {
            overrideMapper.deleteByOrgAndMenu(orgId, request.getMenuId());
            log.info("机构菜单覆写与模板一致，清除覆盖记录：orgId={}, menuId={}", orgId, request.getMenuId());
            return;
        }
        Long operatorId = SecurityUtils.getCurrentUserId().orElse(null);
        overrideMapper.upsert(orgId, request.getMenuId(), menuName, sortOrder, icon, visible, status, operatorId);
        log.info("机构菜单覆写：orgId={}, menuId={}, menuName={}, sortOrder={}, icon={}, visible={}, status={}",
                orgId, request.getMenuId(), menuName, sortOrder, icon, visible, status);
    }

    /**
     * 新增/删除平台菜单模板仅平台超管在本级可执行。
     */
    private void assertPlatformTemplateWritable() {
        if (!orgDataScope.isPlatformAdmin() || !bizScope.isViewingHomeOrg()) {
            throw new AccessDeniedException("仅系统管理员可新增或删除平台菜单模板");
        }
    }

    /**
     * 菜单覆写写操作仅允许在本级（未含下级且未切换到下级机构）执行。
     */
    private void assertLocalView() {
        if (bizScope.includeChildren() || !bizScope.isViewingHomeOrg()) {
            throw new AccessDeniedException(READ_ONLY_MESSAGE);
        }
    }

    /**
     * 当前是否为平台模板视角：平台超管在本级查看时不叠加任何机构覆盖。
     */
    private boolean isPlatformTemplateView() {
        return orgDataScope.isPlatformAdmin() && bizScope.isViewingHomeOrg();
    }

    /**
     * 加载平台模板菜单。
     */
    private SysMenu getTemplateMenu(Long menuId) {
        SysMenu menu = menuMapper.selectById(menuId);
        if (menu == null) {
            throw new ServiceException("菜单不存在或已被删除");
        }
        return menu;
    }

    /**
     * 加载全部平台菜单并排序。
     */
    private List<SysMenu> loadAll() {
        return menuMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                .orderByAsc(SysMenu::getParentId)
                .orderByAsc(SysMenu::getSortOrder)
                .orderByAsc(SysMenu::getMenuId));
    }

    /**
     * 加载机构菜单覆盖映射。
     */
    private Map<Long, SysOrgMenuOverride> loadOverrideMap(Long orgId) {
        Map<Long, SysOrgMenuOverride> result = new LinkedHashMap<>();
        if (orgId == null) {
            return result;
        }
        List<SysOrgMenuOverride> overrides = overrideMapper.selectByOrgId(orgId);
        if (overrides == null) {
            return result;
        }
        for (SysOrgMenuOverride override : overrides) {
            if (override != null && override.getMenuId() != null) {
                result.put(override.getMenuId(), override);
            }
        }
        return result;
    }

    /**
     * 合并机构覆盖配置。
     */
    private void applyOverrides(List<SysMenu> menus, Map<Long, SysOrgMenuOverride> overrideMap) {
        for (SysMenu menu : menus) {
            applyOverride(menu, overrideMap.get(menu.getMenuId()));
        }
    }

    /**
     * 合并单条菜单的机构覆盖配置。
     */
    private void applyOverride(SysMenu menu, SysOrgMenuOverride override) {
        if (override == null) {
            menu.setCustomized(false);
            return;
        }
        if (override.getMenuName() != null) {
            menu.setMenuName(override.getMenuName());
        }
        if (override.getSortOrder() != null) {
            menu.setSortOrder(override.getSortOrder());
        }
        if (override.getIcon() != null) {
            menu.setIcon(override.getIcon());
        }
        if (override.getVisible() != null) {
            menu.setVisible(override.getVisible());
        }
        if (override.getStatus() != null) {
            menu.setStatus(override.getStatus());
        }
        menu.setCustomized(true);
    }

    /**
     * 校验菜单结构、必填项、权限和组件。
     */
    private void validate(SysMenuRequest request, Long menuId, List<SysMenu> all) {
        if (!MENU_TYPES.contains(request.getMenuType())) {
            throw new ServiceException("菜单类型不正确");
        }
        validateFlag(request.getVisible(), "可见状态");
        validateFlag(request.getStatus(), "状态");
        validateFlag(request.getIsCache(), "缓存状态");
        Map<Long, SysMenu> menuMap = all.stream().collect(Collectors.toMap(SysMenu::getMenuId, menu -> menu));
        SysMenu parent = null;
        if (!Long.valueOf(0L).equals(request.getParentId())) {
            parent = menuMap.get(request.getParentId());
            if (parent == null) {
                throw new ServiceException("上级菜单不存在或已被删除");
            }
            if ("F".equals(parent.getMenuType())) {
                throw new ServiceException("按钮下不能挂载菜单");
            }
            if (menuId != null && isDescendant(menuId, request.getParentId(), menuMap)) {
                throw new ServiceException("不能将菜单移动到自身或其下级");
            }
        }
        if ("F".equals(request.getMenuType())) {
            if (parent == null || !"M".equals(parent.getMenuType())) {
                throw new ServiceException("按钮必须挂在页面下");
            }
            if (StringUtils.hasText(request.getRoute()) || StringUtils.hasText(request.getComponent())) {
                throw new ServiceException("按钮不能配置路由或组件");
            }
            if (!StringUtils.hasText(request.getPerms())) {
                throw new ServiceException("按钮必须配置权限标识");
            }
        } else if ("M".equals(request.getMenuType())) {
            if (!StringUtils.hasText(request.getRoute()) || !StringUtils.hasText(request.getComponent())
                    || !StringUtils.hasText(request.getPerms())) {
                throw new ServiceException("菜单页面必须配置路由、组件和权限标识");
            }
            if (!COMPONENTS.contains(request.getComponent())) {
                throw new ServiceException("组件键不在有效白名单中");
            }
        }
        if (menuId != null) {
            SysMenu current = menuMap.get(menuId);
            boolean hasChildren = all.stream().anyMatch(menu -> menuId.equals(menu.getParentId()));
            if (hasChildren && "F".equals(request.getMenuType())) {
                throw new ServiceException("存在子菜单时不能改为按钮");
            }
            if (hasChildren && "M".equals(current.getMenuType()) && !"M".equals(request.getMenuType())
                    && all.stream().anyMatch(menu -> menuId.equals(menu.getParentId()) && "F".equals(menu.getMenuType()))) {
                throw new ServiceException("页面下存在按钮时不能改为目录");
            }
        }
        checkPermsUnique(request.getPerms(), menuId);
    }

    /**
     * 校验权限标识唯一。
     */
    private void checkPermsUnique(String perms, Long excludeMenuId) {
        if (!StringUtils.hasText(perms)) {
            return;
        }
        SysMenu existing = menuMapper.selectAnyByPerms(perms);
        if (existing == null || Objects.equals(existing.getMenuId(), excludeMenuId)) {
            return;
        }
        if (Integer.valueOf(1).equals(existing.getDeleted())) {
            throw new ServiceException("该权限标识已被历史删除记录占用，请更换权限标识");
        }
        throw new ServiceException("权限标识已存在");
    }

    /**
     * 判断候选上级是否为当前菜单后代。
     */
    private boolean isDescendant(Long menuId, Long candidateParentId, Map<Long, SysMenu> menuMap) {
        SysMenu current = menuMap.get(candidateParentId);
        while (current != null) {
            if (menuId.equals(current.getMenuId())) {
                return true;
            }
            if (Long.valueOf(0L).equals(current.getParentId())) {
                break;
            }
            current = menuMap.get(current.getParentId());
        }
        return false;
    }

    /**
     * 填充默认值并规范按钮字段。
     */
    private void applyDefaults(SysMenu menu) {
        if (menu.getSortOrder() == null) {
            menu.setSortOrder(0);
        }
        if (menu.getStatus() == null) {
            menu.setStatus(1);
        }
        if (menu.getVisible() == null) {
            menu.setVisible(1);
        }
        if (menu.getIsCache() == null) {
            menu.setIsCache("M".equals(menu.getMenuType()) ? 1 : 0);
        }
        if ("F".equals(menu.getMenuType())) {
            menu.setVisible(0);
            menu.setRoute(null);
            menu.setComponent(null);
            menu.setIsCache(0);
        }
        if ("D".equals(menu.getMenuType())) {
            menu.setIsCache(0);
        }
    }

    /**
     * 校验0/1状态。
     */
    private void validateFlag(Integer value, String label) {
        if (value != null && !Integer.valueOf(1).equals(value) && !Integer.valueOf(0).equals(value)) {
            throw new ServiceException(label + "不正确");
        }
    }

    /**
     * 递归排序。
     */
    private void sortTree(List<SysMenu> menus) {
        menus.sort(Comparator.comparing(SysMenu::getSortOrder, Comparator.nullsLast(Integer::compareTo))
                .thenComparing(SysMenu::getMenuId));
        menus.forEach(menu -> sortTree(menu.getChildren()));
    }

    /**
     * 生成日志快照。
     */
    private String snapshot(SysMenu menu) {
        return String.format("menuId=%s,parentId=%s,menuName=%s,menuType=%s,route=%s,component=%s,perms=%s,status=%s",
                menu.getMenuId(), menu.getParentId(), menu.getMenuName(), menu.getMenuType(), menu.getRoute(),
                menu.getComponent(), menu.getPerms(), menu.getStatus());
    }
}
