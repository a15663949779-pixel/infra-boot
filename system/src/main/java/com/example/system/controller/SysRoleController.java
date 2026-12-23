package com.example.system.controller;

import com.example.common.annotation.Log;
import com.example.common.core.PageResult;
import com.example.common.core.Result;
import com.example.common.enums.BusinessType;
import com.example.system.domain.dto.RoleQueryDTO;
import com.example.system.domain.dto.RoleSaveDTO;
import com.example.system.domain.entity.SysRole;
import com.example.system.service.SysRoleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/system/role")
public class SysRoleController {

    private final SysRoleService roleService;
    @org.springframework.beans.factory.annotation.Autowired
    private com.example.system.security.AuthorizationScope authorizationScope;

    @GetMapping("/options")
    @PreAuthorize("hasAnyAuthority('system:user:add', 'system:user:edit')")
    public Result<List<SysRole>> options() {
        return Result.success(authorizationScope.assignableRoles(roleService.list()));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('system:role:list')")
    public Result<PageResult<SysRole>> list(RoleQueryDTO query) {
        return Result.success(roleService.selectRolePage(query));
    }

    @GetMapping("/all")
    @PreAuthorize("hasAuthority('system:role:list')")
    public Result<List<SysRole>> all() {
        return Result.success(roleService.list());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('system:role:query', 'system:role:edit')")
    public Result<SysRole> get(@PathVariable("id") Long id) {
        checkDetailAccess(id);
        return Result.success(roleService.getById(id));
    }

    @GetMapping("/{id}/menus")
    @PreAuthorize("hasAnyAuthority('system:role:query', 'system:role:edit')")
    public Result<List<Long>> menus(@PathVariable("id") Long id) {
        checkDetailAccess(id);
        return Result.success(roleService.getMenuIds(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('system:role:add')")
    @Log(title = "角色管理", businessType = BusinessType.INSERT)
    public Result<Void> add(@Valid @RequestBody RoleSaveDTO dto) {
        roleService.saveRole(dto);
        return Result.success();
    }

    @PutMapping
    @PreAuthorize("hasAuthority('system:role:edit')")
    @Log(title = "角色管理", businessType = BusinessType.UPDATE)
    public Result<Void> edit(@Valid @RequestBody RoleSaveDTO dto) {
        roleService.updateRole(dto);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('system:role:delete')")
    @Log(title = "角色管理", businessType = BusinessType.DELETE)
    public Result<Void> delete(@PathVariable("id") Long id) {
        roleService.deleteRole(id);
        return Result.success();
    }

    private void checkDetailAccess(Long id) {
        var actor = com.example.common.utils.SecurityUtils.getLoginUser();
        if (actor == null || actor.getPermissions() == null
                || !actor.getPermissions().contains("system:role:query")) {
            authorizationScope.checkRole(id);
        }
    }
}
