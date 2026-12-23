package com.example.system.controller;

import com.example.common.annotation.Log;
import com.example.common.core.Result;
import com.example.common.enums.BusinessType;
import com.example.system.domain.dto.MenuSaveDTO;
import com.example.system.domain.entity.SysMenu;
import com.example.system.domain.vo.MenuTreeVO;
import com.example.system.service.SysMenuService;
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
@RequestMapping("/system/menu")
public class SysMenuController {

    private final SysMenuService menuService;
    @org.springframework.beans.factory.annotation.Autowired
    private com.example.system.security.AuthorizationScope authorizationScope;

    @GetMapping("/options")
    @PreAuthorize("hasAnyAuthority('system:role:add', 'system:role:edit')")
    public Result<List<SysMenu>> options() {
        return Result.success(authorizationScope.assignableMenus());
    }

    @GetMapping("/tree")
    public Result<List<MenuTreeVO>> currentUserMenuTree() {
        return Result.success(menuService.getCurrentUserMenuTree());
    }

    @GetMapping
    @PreAuthorize("hasAuthority('system:menu:list')")
    public Result<List<SysMenu>> list() {
        return Result.success(menuService.list());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('system:menu:query', 'system:menu:edit')")
    public Result<SysMenu> get(@PathVariable("id") Long id) {
        var actor = com.example.common.utils.SecurityUtils.getLoginUser();
        if (actor == null || actor.getPermissions() == null
                || !actor.getPermissions().contains("system:menu:query")) {
            authorizationScope.checkMenus(List.of(id));
        }
        return Result.success(menuService.getById(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('system:menu:add')")
    @Log(title = "菜单管理", businessType = BusinessType.INSERT)
    public Result<Void> add(@Valid @RequestBody MenuSaveDTO dto) {
        menuService.saveMenu(dto);
        return Result.success();
    }

    @PutMapping
    @PreAuthorize("hasAuthority('system:menu:edit')")
    @Log(title = "菜单管理", businessType = BusinessType.UPDATE)
    public Result<Void> edit(@Valid @RequestBody MenuSaveDTO dto) {
        menuService.updateMenu(dto);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('system:menu:delete')")
    @Log(title = "菜单管理", businessType = BusinessType.DELETE)
    public Result<Void> delete(@PathVariable("id") Long id) {
        menuService.deleteMenu(id);
        return Result.success();
    }
}
