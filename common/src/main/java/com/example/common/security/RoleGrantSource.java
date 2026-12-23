package com.example.common.security;
import java.util.List;
/** Optional domain grants; RBAC remains independent of organization tables. */
public interface RoleGrantSource {
    List<Long> roleIds(Long userId, boolean activeOnly);
}
