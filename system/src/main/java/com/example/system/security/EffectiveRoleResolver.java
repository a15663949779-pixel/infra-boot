package com.example.system.security;
import com.example.common.security.RoleGrantSource;
import com.example.system.mapper.*;
import com.example.system.domain.entity.*;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.*;
@Component
@RequiredArgsConstructor
public class EffectiveRoleResolver {
    private final SysUserRoleMapper links;
    private final SysRoleMapper roles;
    private final List<RoleGrantSource> sources;
    public List<Long> ids(Long userId, boolean activeOnly) {
        return resolve(userId, activeOnly).stream().map(SysRole::getId).toList();
    }

    /** Batch validation keeps authentication independent of the number of assigned roles. */
    public List<SysRole> resolve(Long userId, boolean activeOnly) {
        if (userId == null) return List.of();
        Set<Long> ids = new LinkedHashSet<>();
        links.selectList(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId,userId)).forEach(x -> ids.add(x.getRoleId()));
        sources.forEach(s -> ids.addAll(s.roleIds(userId,activeOnly)));
        ids.remove(null);
        if (ids.isEmpty()) return List.of();
        Map<Long, SysRole> found = new HashMap<>();
        roles.selectByIds(ids).stream()
                .filter(role -> !Objects.equals(role.getDeleted(), 1))
                .filter(role -> !activeOnly || Objects.equals(role.getStatus(), 1))
                .forEach(role -> found.put(role.getId(), role));
        return ids.stream().map(found::get).filter(Objects::nonNull).toList();
    }
}
