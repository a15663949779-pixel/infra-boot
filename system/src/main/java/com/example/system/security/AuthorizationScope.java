package com.example.system.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.common.security.LoginUser;
import com.example.common.utils.SecurityUtils;
import com.example.system.domain.entity.*;
import com.example.system.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.*;

/** Grant boundaries are checked against persisted role/menu associations, not submitted IDs. */
@Component
@RequiredArgsConstructor
public class AuthorizationScope {
    private final SysRoleMapper roleMapper;
    private final SysMenuMapper menuMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysUserRoleMapper userRoleMapper;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private EffectiveRoleResolver effectiveRoles;
    public void checkUser(Long userId, boolean deleting) {
        LoginUser actor = actor();
        if (deleting && (Objects.equals(userId, 1L) || Objects.equals(userId, actor.getUserId()))) {
            deny();
        }
        if (isAdmin(actor)) return;
        if (Objects.equals(userId, 1L)) deny();
        checkRoles(effectiveRoles == null ? directRoleIds(userId) : effectiveRoles.ids(userId, false), false);
    }

    public void checkAssignableRoles(List<Long> roleIds) {
        actor();
        checkRoles(roleIds, true);
    }

    public void checkRole(Long roleId) {
        checkRoles(Collections.singletonList(roleId), false);
    }

    public void checkRoleKey(String key) {
        if (!isAdmin(actor()) && "admin".equalsIgnoreCase(key)) deny();
    }

    public void checkDeleteRole(Long id) {
        if (Objects.equals(id, 1L)) deny();
        checkRole(id);
    }

    public void checkMenus(List<Long> ids) {
        LoginUser actor = actor();
        if (ids == null || ids.isEmpty()) return;
        Set<Long> requested = new HashSet<>(ids);
        if (requested.contains(null)) deny();
        List<SysMenu> menus = menuMapper.selectByIds(requested);
        if (menus.size() != requested.size()) deny();
        if (isAdmin(actor)) return;
        Set<Long> available = assignableMenus().stream().map(SysMenu::getId)
                .collect(java.util.stream.Collectors.toSet());
        if (!available.containsAll(requested)) deny();
        for (SysMenu menu : menus) checkPermission(menu.getPerms());
    }

    /** Context ancestors are safe to grant only when their own permission is already held. */
    public List<SysMenu> assignableMenus() {
        LoginUser actor = actor();
        // The administrator must see inactive nodes too, so editing a role never
        // silently strips the inactive grants that are already assigned to it.
        if (isAdmin(actor)) return menuMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                .orderByAsc(SysMenu::getSort).orderByAsc(SysMenu::getId));
        List<Long> actorRoleIds;
        if (effectiveRoles != null) {
            actorRoleIds = effectiveRoles.ids(actor.getUserId(), true);
        } else {
            var direct = directRoleIds(actor.getUserId());
            actorRoleIds = direct.isEmpty() ? List.of() : roleMapper.selectByIds(direct).stream()
                    .filter(role -> Objects.equals(role.getStatus(), 1)).map(SysRole::getId).toList();
        }
        Set<Long> granted = new HashSet<>(menuIds(actorRoleIds));
        if (granted.isEmpty()) return List.of();
        Map<Long, SysMenu> all = new LinkedHashMap<>();
        menuMapper.selectList(new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getStatus, 1)
                .orderByAsc(SysMenu::getSort).orderByAsc(SysMenu::getId)).forEach(menu -> all.put(menu.getId(), menu));
        Set<Long> included = new HashSet<>();
        for (Long id : granted) {
            SysMenu menu = all.get(id);
            Set<Long> path = new HashSet<>();
            while (menu != null && path.add(menu.getId())) {
                if (canGrantPermission(actor, menu.getPerms())) included.add(menu.getId());
                menu = all.get(menu.getParentId());
            }
        }
        return all.values().stream().filter(menu -> included.contains(menu.getId())).toList();
    }

    public List<SysRole> assignableRoles(List<SysRole> candidates) {
        LoginUser actor = actor();
        var enabled = candidates.stream().filter(role -> Objects.equals(role.getStatus(), 1))
                .filter(role -> !Objects.equals(role.getDeleted(), 1)).toList();
        if (isAdmin(actor) || enabled.isEmpty()) return enabled;
        Set<Long> available = assignableMenus().stream().map(SysMenu::getId)
                .collect(java.util.stream.Collectors.toSet());
        Map<Long, List<Long>> links = new HashMap<>();
        roleMenuMapper.selectList(new LambdaQueryWrapper<SysRoleMenu>()
                .in(SysRoleMenu::getRoleId, enabled.stream().map(SysRole::getId).toList()))
                .forEach(link -> links.computeIfAbsent(link.getRoleId(), ignored -> new ArrayList<>()).add(link.getMenuId()));
        return enabled.stream().filter(role -> !Objects.equals(role.getId(), 1L)
                        && !"admin".equalsIgnoreCase(role.getRoleKey()))
                .filter(role -> available.containsAll(links.getOrDefault(role.getId(), List.of()))).toList();
    }

    private boolean canGrantPermission(LoginUser actor, String permission) {
        return permission == null || permission.isBlank()
                || (actor.getPermissions() != null && actor.getPermissions().contains(permission.trim()));
    }

    public void checkPermission(String permission) {
        LoginUser actor = actor();
        if (isAdmin(actor) || permission == null || permission.isBlank()) return;
        if (actor.getPermissions() == null || !actor.getPermissions().contains(permission.trim())) deny();
    }

    private void checkRoles(List<Long> roleIds, boolean requireActive) {
        LoginUser actor = actor();
        if (roleIds == null || roleIds.isEmpty()) return;
        Set<Long> requested = new LinkedHashSet<>(roleIds);
        if (requested.contains(null)) deny();
        List<SysRole> roles = roleMapper.selectByIds(requested);
        if (roles.size() != requested.size()) deny();
        if (requireActive && roles.stream().anyMatch(role -> !Objects.equals(role.getStatus(), 1))) deny();
        if (isAdmin(actor)) return;
        if (roles.stream().anyMatch(role -> Objects.equals(role.getId(), 1L)
                || "admin".equalsIgnoreCase(role.getRoleKey()))) deny();
        checkMenus(menuIds(new ArrayList<>(requested)));
    }

    private List<Long> directRoleIds(Long userId) {
        return userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                .eq(SysUserRole::getUserId, userId)).stream().map(SysUserRole::getRoleId).distinct().toList();
    }

    private List<Long> menuIds(List<Long> roleIds) {
        if (roleIds.isEmpty()) return List.of();
        return roleMenuMapper.selectList(new LambdaQueryWrapper<SysRoleMenu>()
                .in(SysRoleMenu::getRoleId, roleIds)).stream().map(SysRoleMenu::getMenuId).distinct().toList();
    }

    private LoginUser actor() {
        LoginUser user = SecurityUtils.getLoginUser();
        if (user == null) throw new AccessDeniedException("未登录");
        return user;
    }

    private boolean isAdmin(LoginUser user) {
        return Objects.equals(user.getUserId(), 1L);
    }

    private void deny() {
        throw new AccessDeniedException("不能操作或授予超出自身范围的用户、角色和权限");
    }
}
