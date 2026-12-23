package com.example.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.common.core.PageResult;
import com.example.common.exception.BusinessException;
import com.example.common.security.LoginUser;
import com.example.common.utils.SecurityUtils;
import com.example.system.domain.dto.PasswordUpdateDTO;
import com.example.system.domain.dto.ProfileUpdateDTO;
import com.example.system.domain.dto.UserQueryDTO;
import com.example.system.domain.dto.UserSaveDTO;
import com.example.system.domain.entity.SysUser;
import com.example.system.domain.entity.SysFile;
import com.example.system.domain.entity.SysUserRole;
import com.example.system.domain.vo.UserInfoVO;
import com.example.system.mapper.SysFileMapper;
import com.example.system.mapper.SysUserMapper;
import com.example.system.mapper.SysUserRoleMapper;
import com.example.system.service.SysFileService;
import com.example.system.service.SysUserService;
import com.example.system.security.AuthorizationScope;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SysUserServiceImpl extends ServiceImpl<SysUserMapper, SysUser> implements SysUserService {

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.example.system.security.EffectiveRoleResolver effectiveRoles;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private java.util.List<com.example.common.security.ReferenceGuard> referenceGuards = java.util.List.of();

    private final SysUserRoleMapper userRoleMapper;
    private final SysFileMapper sysFileMapper;
    private final SysFileService sysFileService;
    private final PasswordEncoder passwordEncoder;
    private final AuthorizationScope authorizationScope;

    @Override
    public SysUser getByUsername(String username) {
        return getOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username)
                .eq(SysUser::getDeleted, 0), false);
    }

    @Override
    public List<String> getRoleKeys(Long userId) {
        if (effectiveRoles == null) return baseMapper.selectRoleKeysByUserId(userId);
        List<Long> ids = effectiveRoles.ids(userId,true);
        return ids.isEmpty() ? List.of() : baseMapper.selectRoleKeysByRoleIds(ids);
    }

    @Override
    public Set<String> getPermissions(Long userId) {
        if (effectiveRoles == null) return baseMapper.selectPermissionsByUserId(userId);
        List<Long> ids = effectiveRoles.ids(userId,true);
        return ids.isEmpty() ? Set.of() : baseMapper.selectPermissionsByRoleIds(ids);
    }

    @Override
    public com.example.system.security.UserAuthorization getAuthorization(Long userId) {
        if (effectiveRoles == null) return SysUserService.super.getAuthorization(userId);
        var roles = effectiveRoles.resolve(userId, true);
        var ids = roles.stream().map(com.example.system.domain.entity.SysRole::getId).toList();
        return new com.example.system.security.UserAuthorization(
                roles.stream().map(com.example.system.domain.entity.SysRole::getRoleKey)
                        .filter(StringUtils::hasText).distinct().toList(),
                ids.isEmpty() ? Set.of() : baseMapper.selectPermissionsByRoleIds(ids));
    }

    @Override
    public List<Long> getRoleIds(Long userId) {
        return userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, userId))
                .stream()
                .map(SysUserRole::getRoleId)
                .toList();
    }

    @Override
    public UserInfoVO getCurrentUserInfo() {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null) {
            throw new BusinessException(401, "未登录");
        }
        SysUser user = getById(loginUser.getUserId());
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }
        String avatarUrl = null;
        if (user.getAvatar() != null) {
            SysFile file = sysFileMapper.selectById(user.getAvatar());
            if (file != null) {
                avatarUrl = file.getFileUrl();
            }
        }
        return UserInfoVO.builder()
                .userId(user.getId())
                .username(user.getUsername())
                .nickname(user.getNickname())
                .email(user.getEmail())
                .phone(user.getPhone())
                .avatar(avatarUrl)
                .roles(loginUser.getRoles())
                .permissions(loginUser.getPermissions())
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProfile(ProfileUpdateDTO dto) {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null) {
            throw new BusinessException(401, "未登录");
        }
        SysUser user = getById(loginUser.getUserId());
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }
        if (dto.getNickname() != null) {
            user.setNickname(dto.getNickname());
        }
        if (dto.getEmail() != null) {
            user.setEmail(dto.getEmail());
        }
        if (dto.getPhone() != null) {
            user.setPhone(dto.getPhone());
        }
        if (dto.getAvatar() != null) {
            sysFileService.validateAvatar(dto.getAvatar());
            Long oldAvatarId = user.getAvatar();
            user.setAvatar(dto.getAvatar());
            if (oldAvatarId != null && !oldAvatarId.equals(dto.getAvatar())) {
                SysFile oldAvatar = sysFileMapper.selectById(oldAvatarId);
                // Unknown historical ownership must never grant permission to delete another resource.
                if (oldAvatar != null && loginUser.getUserId().equals(oldAvatar.getOwnerId())) {
                    // Metadata joins the profile transaction; physical deletion happens after commit.
                    sysFileService.deleteByIds(List.of(oldAvatarId));
                }
            }
        }
        updateById(user);
    }

    @Override
    public void changePassword(PasswordUpdateDTO dto) {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null) {
            throw new BusinessException(401, "未登录");
        }
        SysUser user = getById(loginUser.getUserId());
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }
        if (!passwordEncoder.matches(dto.getOldPassword(), user.getPassword())) {
            throw new BusinessException("旧密码不正确");
        }
        user.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        updateById(user);
    }

    @Override
    public PageResult<SysUser> selectUserPage(UserQueryDTO query) {
        IPage<SysUser> page = query.toPage(Map.of("id", "id", "username", "username", "phone", "phone", "status", "status", "createTime", "create_time"));

        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .like(StringUtils.hasText(query.getUsername()), SysUser::getUsername, query.getUsername())
                .like(StringUtils.hasText(query.getPhone()), SysUser::getPhone, query.getPhone())
                .eq(query.getStatus() != null, SysUser::getStatus, query.getStatus())
                .orderByDesc(SysUser::getId);

        return PageResult.build(page(page, wrapper));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveUser(UserSaveDTO dto) {
        referenceGuards.forEach(com.example.common.security.ReferenceGuard::lock);
        authorizationScope.checkAssignableRoles(dto.getRoleIds());
        if (getByUsername(dto.getUsername()) != null) {
            throw new BusinessException("用户名已存在");
        }
        SysUser user = new SysUser();
        BeanUtils.copyProperties(dto, user, "id", "password");
        user.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        user.setPassword(passwordEncoder.encode(StringUtils.hasText(dto.getPassword()) ? dto.getPassword() : "123456"));
        save(user);
        saveUserRoles(user.getId(), dto.getRoleIds());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateUser(UserSaveDTO dto) {
        referenceGuards.forEach(com.example.common.security.ReferenceGuard::lock);
        authorizationScope.checkUser(dto.getId(), false);
        authorizationScope.checkAssignableRoles(dto.getRoleIds());
        if (Long.valueOf(1L).equals(dto.getId()) && (!Integer.valueOf(1).equals(dto.getStatus())
                || dto.getRoleIds() == null || !dto.getRoleIds().contains(1L))) {
            throw new org.springframework.security.access.AccessDeniedException("不能禁用超级管理员或移除其管理员角色");
        }
        SysUser user = getById(dto.getId());
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        SysUser sameName = getByUsername(dto.getUsername());
        if (sameName != null && !sameName.getId().equals(dto.getId())) {
            throw new BusinessException("用户名已存在");
        }
        BeanUtils.copyProperties(dto, user, "id", "password");
        if (StringUtils.hasText(dto.getPassword())) {
            user.setPassword(passwordEncoder.encode(dto.getPassword()));
        }
        updateById(user);
        saveUserRoles(user.getId(), dto.getRoleIds());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteUser(Long id) {
        referenceGuards.forEach(com.example.common.security.ReferenceGuard::lock);
        authorizationScope.checkUser(id, true);
        referenceGuards.forEach(g -> g.user(id));
        removeById(id);
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, id));
    }

    private void saveUserRoles(Long userId, List<Long> roleIds) {
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, userId));
        if (roleIds == null || roleIds.isEmpty()) {
            return;
        }
        roleIds.stream().distinct().forEach(roleId -> {
            SysUserRole userRole = new SysUserRole();
            userRole.setUserId(userId);
            userRole.setRoleId(roleId);
            userRoleMapper.insert(userRole);
        });
    }
}
