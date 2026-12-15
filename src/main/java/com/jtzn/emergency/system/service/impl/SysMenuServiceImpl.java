package com.jtzn.emergency.system.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.system.entity.SysMenu;
import com.jtzn.emergency.system.mapper.SysMenuMapper;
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
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 菜单管理服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysMenuServiceImpl implements SysMenuService {

    private static final Set<String> MENU_TYPES = Set.of("D", "M", "F");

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
    private final OrgDataScope orgDataScope;

    @Override
    public List<SysMenu> tree() {
        List<SysMenu> menus = loadAll();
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
        SysMenu menu = menuMapper.selectById(menuId);
        if (menu == null) {
            throw new ServiceException("菜单不存在或已被删除");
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
    public void add(SysMenuRequest request) {
        assertPlatformAdmin();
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
    public void update(SysMenuRequest request) {
        assertPlatformAdmin();
        if (request.getMenuId() == null) {
            throw new ServiceException("菜单ID不能为空");
        }
        SysMenu before = getById(request.getMenuId());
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

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long menuId) {
        assertPlatformAdmin();
        SysMenu menu = getById(menuId);
        if (menuMapper.selectCount(new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getParentId, menuId)) > 0) {
            throw new ServiceException("该菜单存在子菜单，不能删除");
        }
        if (roleMenuMapper.countByMenuId(menuId) > 0) {
            throw new ServiceException("该菜单已分配角色，不能删除");
        }
        log.info("删除菜单前：{}", snapshot(menu));
        menuMapper.deleteById(menuId);
        log.info("删除菜单成功：menuId={}", menuId);
    }

    /**
     * 菜单写操作仅平台超管可执行，机构管理员只保留菜单查看能力。
     */
    private void assertPlatformAdmin() {
        if (!orgDataScope.isPlatformAdmin()) {
            throw new AccessDeniedException("仅系统管理员可维护平台级配置");
        }
    }

    /**
     * 加载全部菜单并排序。
     */
    private List<SysMenu> loadAll() {
        return menuMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                .orderByAsc(SysMenu::getParentId)
                .orderByAsc(SysMenu::getSortOrder)
                .orderByAsc(SysMenu::getMenuId));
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
        LambdaQueryWrapper<SysMenu> wrapper = new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getPerms, perms);
        if (excludeMenuId != null) {
            wrapper.ne(SysMenu::getMenuId, excludeMenuId);
        }
        if (menuMapper.selectCount(wrapper) > 0) {
            throw new ServiceException("权限标识已存在");
        }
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
