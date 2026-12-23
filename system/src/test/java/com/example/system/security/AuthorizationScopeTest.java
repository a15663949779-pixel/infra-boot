package com.example.system.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.common.security.LoginUser;
import com.example.system.domain.entity.*;
import com.example.system.mapper.*;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.junit.jupiter.api.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuthorizationScopeTest {
    private final SysRoleMapper roles = mock(SysRoleMapper.class);
    private final SysMenuMapper menus = mock(SysMenuMapper.class);
    private final SysRoleMenuMapper roleMenus = mock(SysRoleMenuMapper.class);
    private final SysUserRoleMapper userRoles = mock(SysUserRoleMapper.class);
    private final AuthorizationScope scope = new AuthorizationScope(roles, menus, roleMenus, userRoles);
    private final Map<Long, SysRole> roleData = new HashMap<>();
    private final Map<Long, SysMenu> menuData = new HashMap<>();
    private final Map<Long, List<Long>> roleMenuData = new HashMap<>();
    private final Map<Long, List<Long>> userRoleData = new HashMap<>();

    @BeforeEach
    void setup() {
        for (Class<?> type : List.of(SysUserRole.class, SysRoleMenu.class)) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "test"), type);
        }
        addRole(1L, "admin", 1, List.of(999L));
        addRole(2L, "operator", 1, List.of(100L, 101L));
        addRole(3L, "sensitive", 1, List.of(999L));
        addRole(4L, "disabled", 0, List.of(100L));
        addMenu(100L, "system:user:list");
        addMenu(101L, "system:user:edit");
        addMenu(999L, "system:secret:edit");
        userRoleData.put(42L, List.of(2L));
        userRoleData.put(77L, List.of(3L));
        userRoleData.put(88L, List.of(2L));
        login(42L);
        when(roles.selectById(anyLong())).thenAnswer(i -> roleData.get(i.<Long>getArgument(0)));
        when(roles.selectByIds(anyCollection())).thenAnswer(i -> i.<Collection<Long>>getArgument(0).stream()
                .map(roleData::get).filter(Objects::nonNull).toList());
        when(menus.selectByIds(anyCollection())).thenAnswer(i -> i.<Collection<Long>>getArgument(0).stream()
                .map(menuData::get).filter(Objects::nonNull).toList());
        when(menus.selectList(any())).thenAnswer(i -> new ArrayList<>(menuData.values()));
        when(roleMenus.selectList(any())).thenAnswer(i -> ids(i.getArgument(0)).stream()
                .flatMap(roleId -> roleMenuData.getOrDefault(roleId, List.of()).stream()
                        .map(menuId -> { SysRoleMenu link = new SysRoleMenu(); link.setRoleId(roleId); link.setMenuId(menuId); return link; })).toList());
        when(userRoles.selectList(any())).thenAnswer(i -> userRoleData.getOrDefault(id(i.getArgument(0)), List.of())
                .stream().map(roleId -> { SysUserRole link = new SysUserRole(); link.setRoleId(roleId); return link; }).toList());
    }

    @Test void latentOrganizationRolesAlsoProtectTargetUserFromPasswordReset() {
        userRoleData.put(77L,List.of());
        com.example.common.security.RoleGrantSource source=(userId,active)->userId.equals(77L)?List.of(3L):List.of();
        var resolver=new EffectiveRoleResolver(userRoles,roles,List.of(source));
        org.springframework.test.util.ReflectionTestUtils.setField(scope,"effectiveRoles",resolver);
        assertThrows(AccessDeniedException.class,()->scope.checkUser(77L,false));
    }
    @Test void organizationRoleMenusParticipateInGrantBoundary() {
        userRoleData.put(42L,List.of());
        com.example.common.security.RoleGrantSource source=(userId,active)->userId.equals(42L)?List.of(2L):List.of();
        var resolver=new EffectiveRoleResolver(userRoles,roles,List.of(source));
        org.springframework.test.util.ReflectionTestUtils.setField(scope,"effectiveRoles",resolver);
        assertDoesNotThrow(()->scope.checkMenus(List.of(100L,101L)));
        assertThrows(AccessDeniedException.class,()->scope.checkMenus(List.of(999L)));
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void allowsOnlyRolesInsideCurrentGrantScope() { assertDoesNotThrow(() -> scope.checkAssignableRoles(List.of(2L))); }
    @Test void rejectsAdminRoleEvenIfItsMenusAreEmpty() {
        roleMenuData.put(1L, List.of());
        assertThrows(AccessDeniedException.class, () -> scope.checkAssignableRoles(List.of(1L)));
    }
    @Test void rejectsRoleWithAdditionalPermissions() { assertThrows(AccessDeniedException.class, () -> scope.checkAssignableRoles(List.of(3L))); }
    @Test void rejectsDisabledAndUnknownRoles() {
        assertThrows(AccessDeniedException.class, () -> scope.checkAssignableRoles(List.of(4L)));
        assertThrows(AccessDeniedException.class, () -> scope.checkAssignableRoles(List.of(999L)));
    }
    @Test void cannotResetPasswordOrStripRolesOfHigherPrivilegedUser() { assertThrows(AccessDeniedException.class, () -> scope.checkUser(77L, false)); }
    @Test void permitsEditingUserInsideScope() { assertDoesNotThrow(() -> scope.checkUser(88L, false)); }
    @Test void cannotModifySuperAdminOrDeleteSelf() {
        assertThrows(AccessDeniedException.class, () -> scope.checkUser(1L, false));
        assertThrows(AccessDeniedException.class, () -> scope.checkUser(42L, true));
    }
    @Test void roleCannotBeGrantedUnknownOrUnassignedMenus() {
        assertThrows(AccessDeniedException.class, () -> scope.checkMenus(List.of(999L)));
        assertThrows(AccessDeniedException.class, () -> scope.checkMenus(List.of(12345L)));
    }
    @Test void cannotEscalateByChangingMenuPermissionStringOrReservedRoleKey() {
        assertThrows(AccessDeniedException.class, () -> scope.checkPermission("system:secret:edit"));
        assertThrows(AccessDeniedException.class, () -> scope.checkRoleKey("admin"));
    }
    @Test void superAdminCanGrantOutsideOwnMenuScopeButCannotDeleteProtectedObjects() {
        login(1L);
        assertDoesNotThrow(() -> scope.checkAssignableRoles(List.of(3L)));
        assertThrows(AccessDeniedException.class, () -> scope.checkDeleteRole(1L));
        assertThrows(AccessDeniedException.class, () -> scope.checkUser(1L, true));
    }
    @Test void unauthenticatedServiceCallsAreRejected() {
        SecurityContextHolder.clearContext();
        assertThrows(AccessDeniedException.class, () -> scope.checkAssignableRoles(List.of()));
    }

    @Test void userRoleOptionsContainOnlyEnabledRolesWithinGrantBoundary() {
        assertEquals(List.of(2L), scope.assignableRoles(roleData.values().stream()
                .sorted(Comparator.comparing(SysRole::getId)).toList()).stream().map(SysRole::getId).toList());
    }

    @Test void menuOptionsIncludeSafeAncestorsButNeverUnheldPermissionOrUnrelatedSibling() {
        addMenu(50L, null);
        addMenu(102L, "system:user:list");
        menuData.get(100L).setParentId(50L);
        var ids = scope.assignableMenus().stream().map(SysMenu::getId).collect(java.util.stream.Collectors.toSet());
        assertEquals(Set.of(50L, 100L, 101L), ids);
        assertDoesNotThrow(() -> scope.checkMenus(List.of(50L, 100L)));
        assertThrows(AccessDeniedException.class, () -> scope.checkMenus(List.of(102L)));
    }

    private List<Long> ids(LambdaQueryWrapper<?> wrapper) {
        wrapper.getSqlSegment();
        return wrapper.getParamNameValuePairs().values().stream().map(value -> ((Number) value).longValue()).toList();
    }

    private long id(LambdaQueryWrapper<?> wrapper) {
        wrapper.getSqlSegment();
        return ((Number) wrapper.getParamNameValuePairs().values().iterator().next()).longValue();
    }
    private void login(Long id) {
        LoginUser user = LoginUser.builder().userId(id).permissions(Set.of("system:user:list", "system:user:edit")).build();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }
    private void addRole(Long id, String key, int status, List<Long> ids) {
        SysRole role = new SysRole(); role.setId(id); role.setRoleKey(key); role.setStatus(status);
        roleData.put(id, role); roleMenuData.put(id, ids);
    }
    private void addMenu(Long id, String permission) {
        SysMenu menu = new SysMenu(); menu.setId(id); menu.setPerms(permission); menu.setStatus(1); menu.setParentId(0L); menu.setSort(0); menuData.put(id, menu);
    }
}
