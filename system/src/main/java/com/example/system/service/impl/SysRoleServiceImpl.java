package com.example.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.common.core.PageResult;
import com.example.common.exception.BusinessException;
import com.example.system.domain.dto.RoleQueryDTO;
import com.example.system.domain.dto.RoleSaveDTO;
import com.example.system.domain.entity.SysRole;
import com.example.system.domain.entity.SysRoleMenu;
import com.example.system.domain.entity.SysUserRole;
import com.example.system.mapper.SysRoleMapper;
import com.example.system.mapper.SysRoleMenuMapper;
import com.example.system.mapper.SysUserRoleMapper;
import com.example.system.service.SysRoleService;
import com.example.system.security.AuthorizationScope;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SysRoleServiceImpl extends ServiceImpl<SysRoleMapper, SysRole> implements SysRoleService {

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.example.system.security.EffectiveRoleResolver effectiveRoles;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private java.util.List<com.example.common.security.ReferenceGuard> referenceGuards = java.util.List.of();

    private final SysRoleMenuMapper roleMenuMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final AuthorizationScope authorizationScope;

    @Override
    public List<Long> getMenuIds(Long roleId) {
        return roleMenuMapper.selectList(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, roleId))
                .stream()
                .map(SysRoleMenu::getMenuId)
                .toList();
    }

    @Override
    public PageResult<SysRole> selectRolePage(RoleQueryDTO query) {
        IPage<SysRole> page = query.toPage(Map.of("id", "id", "roleName", "role_name", "roleKey", "role_key", "sort", "sort", "createTime", "create_time"));
        LambdaQueryWrapper<SysRole> wrapper = new LambdaQueryWrapper<SysRole>()
                .like(StringUtils.hasText(query.getRoleName()), SysRole::getRoleName, query.getRoleName())
                .like(StringUtils.hasText(query.getRoleKey()), SysRole::getRoleKey, query.getRoleKey())
                .eq(query.getStatus() != null, SysRole::getStatus, query.getStatus())
                .orderByAsc(SysRole::getSort)
                .orderByDesc(SysRole::getId);

        return PageResult.build(page(page, wrapper));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveRole(RoleSaveDTO dto) {
        referenceGuards.forEach(com.example.common.security.ReferenceGuard::lock);
        authorizationScope.checkRoleKey(dto.getRoleKey());
        authorizationScope.checkMenus(dto.getMenuIds());
        SysRole role = new SysRole();
        BeanUtils.copyProperties(dto, role, "id");
        role.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        save(role);
        saveRoleMenus(role.getId(), dto.getMenuIds());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateRole(RoleSaveDTO dto) {
        referenceGuards.forEach(com.example.common.security.ReferenceGuard::lock);
        authorizationScope.checkRole(dto.getId());
        authorizationScope.checkRoleKey(dto.getRoleKey());
        authorizationScope.checkMenus(dto.getMenuIds());
        SysRole role = getById(dto.getId());
        if (role == null) {
            throw new BusinessException("角色不存在");
        }
        if (Long.valueOf(1L).equals(dto.getId()) && (!Integer.valueOf(1).equals(dto.getStatus())
                || !"admin".equals(dto.getRoleKey()))) {
            throw new org.springframework.security.access.AccessDeniedException("不能禁用或重命名管理员角色");
        }
        BeanUtils.copyProperties(dto, role);
        updateById(role);
        saveRoleMenus(role.getId(), dto.getMenuIds());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteRole(Long id) {
        referenceGuards.forEach(com.example.common.security.ReferenceGuard::lock);
        authorizationScope.checkDeleteRole(id);
        referenceGuards.forEach(g -> g.role(id));
        removeById(id);
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, id));
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getRoleId, id));
    }

    private void saveRoleMenus(Long roleId, List<Long> menuIds) {
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, roleId));
        if (menuIds == null || menuIds.isEmpty()) {
            return;
        }
        menuIds.stream().distinct().forEach(menuId -> {
            SysRoleMenu roleMenu = new SysRoleMenu();
            roleMenu.setRoleId(roleId);
            roleMenu.setMenuId(menuId);
            roleMenuMapper.insert(roleMenu);
        });
    }
}
