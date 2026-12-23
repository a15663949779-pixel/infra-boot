package com.example.system.controller;

import com.example.common.exception.GlobalExceptionHandler;
import com.example.common.security.LoginUser;
import com.example.system.security.AuthorizationScope;
import com.example.system.service.SysRoleService;
import com.example.system.service.SysUserService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.Set;
import java.util.List;
import com.example.system.service.SysMenuService;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringJUnitConfig(ScopedEditingAccessTest.Config.class)
class ScopedEditingAccessTest {
    @Configuration @EnableMethodSecurity
    static class Config {
        @Bean AuthorizationScope scope() { return mock(AuthorizationScope.class); }
        @Bean SysUserService users() { return mock(SysUserService.class); }
        @Bean SysMenuService menus() { return mock(SysMenuService.class); }
        @Bean SysMenuController menuController(SysMenuService menus) { return new SysMenuController(menus); }
        @Bean SysRoleService roles() { return mock(SysRoleService.class); }
        @Bean SysUserController userController(SysUserService users) { return new SysUserController(users); }
        @Bean SysRoleController roleController(SysRoleService roles) { return new SysRoleController(roles); }
    }
    @Autowired SysUserController users;
    @Autowired SysRoleController roles;
    @Autowired SysMenuController menus;
    @Autowired SysMenuService menuService;
    @Autowired AuthorizationScope scope;
    @Autowired SysUserService userService;
    @Autowired SysRoleService roleService;
    MockMvc mvc;

    @BeforeEach void setup() {
        reset(scope, userService, roleService, menuService);
        mvc = MockMvcBuilders.standaloneSetup(users, roles, menus).setControllerAdvice(new GlobalExceptionHandler()).build();
        doThrow(new AccessDeniedException("outside scope")).when(scope).checkUser(1L, false);
        doThrow(new AccessDeniedException("outside scope")).when(scope).checkRole(1L);
        doThrow(new AccessDeniedException("outside scope")).when(scope).checkMenus(List.of(1L));
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    void login(String permission) {
        var user = LoginUser.builder().userId(42L).username("editor").permissions(Set.of(permission)).build();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }
    @Test void userEditorCanLoadEditableDetailsWithoutQueryPermission() throws Exception {
        login("system:user:edit");
        mvc.perform(get("/system/user/2")).andExpect(jsonPath("$.code").value(200));
        mvc.perform(get("/system/user/2/roles")).andExpect(jsonPath("$.code").value(200));
        verify(scope, times(2)).checkUser(2L, false);
    }
    @Test void userEditorCannotReadAnOutOfScopeUserThroughEditingDetails() throws Exception {
        login("system:user:edit");
        mvc.perform(get("/system/user/1")).andExpect(jsonPath("$.code").value(403));
        mvc.perform(get("/system/user/1/roles")).andExpect(jsonPath("$.code").value(403));
        verifyNoInteractions(userService);
    }
    @Test void roleEditorCanLoadEditableDetailsWithoutQueryPermission() throws Exception {
        login("system:role:edit");
        mvc.perform(get("/system/role/2")).andExpect(jsonPath("$.code").value(200));
        mvc.perform(get("/system/role/2/menus")).andExpect(jsonPath("$.code").value(200));
        verify(scope, times(2)).checkRole(2L);
    }
    @Test void roleEditorCannotReadAnOutOfScopeRoleThroughEditingDetails() throws Exception {
        login("system:role:edit");
        mvc.perform(get("/system/role/1")).andExpect(jsonPath("$.code").value(403));
        mvc.perform(get("/system/role/1/menus")).andExpect(jsonPath("$.code").value(403));
        verifyNoInteractions(roleService);
    }
    @Test void listPermissionAloneDoesNotPermitDetailsOrAssignments() throws Exception {
        login("system:user:list");
        mvc.perform(get("/system/user/2")).andExpect(jsonPath("$.code").value(403));
        mvc.perform(get("/system/user/2/roles")).andExpect(jsonPath("$.code").value(403));
        verifyNoInteractions(userService, scope);
    }
    @Test void menuEditorCanLoadEditableDetailsWithoutQueryPermission() throws Exception {
        login("system:menu:edit");
        mvc.perform(get("/system/menu/2")).andExpect(jsonPath("$.code").value(200));
        verify(scope).checkMenus(List.of(2L));
    }
    @Test void menuEditorCannotReadOutOfScopeDetails() throws Exception {
        login("system:menu:edit");
        mvc.perform(get("/system/menu/1")).andExpect(jsonPath("$.code").value(403));
        verifyNoInteractions(menuService);
    }
    @Test void menuListPermissionAloneCannotReadDetails() throws Exception {
        login("system:menu:list");
        mvc.perform(get("/system/menu/2")).andExpect(jsonPath("$.code").value(403));
        verifyNoInteractions(menuService, scope);
    }
    @Test void dedicatedQueryPermissionKeepsExistingReadSemantics() throws Exception {
        login("system:user:query");
        mvc.perform(get("/system/user/1")).andExpect(jsonPath("$.code").value(200));
        verifyNoInteractions(scope);
    }
}
