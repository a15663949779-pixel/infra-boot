package com.example.system.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.common.exception.BusinessException;
import com.example.common.security.LoginUser;
import com.example.common.utils.SecurityUtils;
import com.example.system.domain.dto.MenuSaveDTO;
import com.example.system.domain.entity.SysMenu;
import com.example.system.domain.vo.MenuTreeVO;
import com.example.system.mapper.SysMenuMapper;
import com.example.system.mapper.SysRoleMenuMapper;
import com.example.system.domain.entity.SysRoleMenu;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.system.service.SysMenuService;
import com.example.system.security.AuthorizationScope;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.HashSet;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SysMenuServiceImpl extends ServiceImpl<SysMenuMapper, SysMenu> implements SysMenuService {

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.example.system.security.EffectiveRoleResolver effectiveRoles;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private java.util.List<com.example.common.security.ReferenceGuard> referenceGuards = java.util.List.of();
    @org.springframework.beans.factory.annotation.Autowired
    private SysRoleMenuMapper roleMenuMapper;

    private final AuthorizationScope authorizationScope;

    @Override
    public List<MenuTreeVO> getCurrentUserMenuTree() {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null) {
            throw new BusinessException(401, "未登录");
        }
        if (effectiveRoles == null) return buildMenuTree(baseMapper.selectMenusByUserId(loginUser.getUserId()));
        List<Long> ids = effectiveRoles.ids(loginUser.getUserId(),true);
        return buildMenuTree(ids.isEmpty() ? List.of() : baseMapper.selectMenusByRoleIds(ids));
    }

    @Override
    public List<MenuTreeVO> buildMenuTree(List<SysMenu> menus) {
        Map<Long, MenuTreeVO> nodeMap = new LinkedHashMap<>();
        menus.stream()
                .sorted(Comparator.comparing(SysMenu::getSort, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(SysMenu::getId))
                .forEach(menu -> {
                    MenuTreeVO vo = new MenuTreeVO();
                    BeanUtils.copyProperties(menu, vo);
                    nodeMap.put(menu.getId(), vo);
                });
        Set<Long> cycles = cycleIds(nodeMap);
        nodeMap.values().forEach(node -> {
            if (!Objects.equals(node.getId(), node.getParentId()) && !Objects.equals(node.getParentId(), 0L)
                    && nodeMap.containsKey(node.getParentId()) && !cycles.contains(node.getId())) {
                nodeMap.get(node.getParentId()).getChildren().add(node);
            }
        });
        return nodeMap.values().stream()
                .filter(node -> Objects.equals(node.getParentId(), 0L) || !nodeMap.containsKey(node.getParentId())
                        || cycles.contains(node.getId()))
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveMenu(MenuSaveDTO dto) {
        referenceGuards.forEach(com.example.common.security.ReferenceGuard::lock);
        authorizationScope.checkPermission(dto.getPerms());
        validateParent(null, dto.getParentId());
        SysMenu menu = new SysMenu();
        BeanUtils.copyProperties(dto, menu, "id");
        menu.setParentId(dto.getParentId() == null ? 0L : dto.getParentId());
        menu.setMenuType(dto.getMenuType() == null ? 0 : dto.getMenuType());
        menu.setVisible(dto.getVisible() == null ? 1 : dto.getVisible());
        menu.setSort(dto.getSort() == null ? 0 : dto.getSort());
        menu.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        save(menu);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMenu(MenuSaveDTO dto) {
        referenceGuards.forEach(com.example.common.security.ReferenceGuard::lock);
        if (dto.getId() == null) throw new BusinessException("菜单ID不能为空");
        authorizationScope.checkMenus(List.of(dto.getId()));
        authorizationScope.checkPermission(dto.getPerms());
        SysMenu existing = getById(dto.getId());
        if (existing == null) {
            throw new BusinessException("菜单不存在");
        }
        Long parentId = dto.getParentId() == null ? existing.getParentId() : dto.getParentId();
        validateParent(dto.getId(), parentId);
        if (Objects.equals(dto.getMenuType(), 2) && hasChildren(dto.getId())) {
            throw new BusinessException("包含子菜单的节点不能改为按钮");
        }
        BeanUtils.copyProperties(dto, existing);
        existing.setParentId(parentId);
        if (Objects.equals(dto.getId(), 1L)) {
            existing.setPath("/dashboard");
            existing.setComponent("Layout");
        }
        updateById(existing);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMenu(Long id) {
        referenceGuards.forEach(com.example.common.security.ReferenceGuard::lock);
        authorizationScope.checkMenus(List.of(id));
        if (hasChildren(id)) throw new BusinessException("请先删除子菜单");
        removeById(id);
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getMenuId, id));
    }

    private boolean hasChildren(Long id) {
        return baseMapper.selectCount(new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getParentId, id)) > 0;
    }

    private void validateParent(Long id, Long parentId) {
        Set<Long> visited = new HashSet<>();
        Long current = parentId == null ? 0L : parentId;
        while (!Objects.equals(current, 0L)) {
            if (Objects.equals(id, current) || !visited.add(current)) {
                throw new BusinessException("上级菜单不能是自身或子菜单");
            }
            SysMenu parent = getById(current);
            if (parent == null) throw new BusinessException("上级菜单不存在");
            if (Objects.equals(current, parentId) && Objects.equals(parent.getMenuType(), 2)) {
                throw new BusinessException("按钮不能作为上级菜单");
            }
            current = parent.getParentId() == null ? 0L : parent.getParentId();
        }
    }

    private Set<Long> cycleIds(Map<Long, MenuTreeVO> nodes) {
        Set<Long> resolved = new HashSet<>();
        Set<Long> cycles = new HashSet<>();
        for (Long id : nodes.keySet()) {
            Map<Long, Integer> positions = new LinkedHashMap<>();
            Long current = id;
            while (nodes.containsKey(current) && !resolved.contains(current) && !positions.containsKey(current)) {
                positions.put(current, positions.size());
                current = nodes.get(current).getParentId();
            }
            if (positions.containsKey(current)) {
                int start = positions.get(current);
                positions.forEach((key, position) -> { if (position >= start) cycles.add(key); });
            }
            resolved.addAll(positions.keySet());
        }
        return cycles;
    }
}
