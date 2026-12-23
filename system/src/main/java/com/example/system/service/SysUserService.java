package com.example.system.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.example.common.core.PageResult;
import com.example.system.domain.dto.PasswordUpdateDTO;
import com.example.system.domain.dto.ProfileUpdateDTO;
import com.example.system.domain.dto.UserQueryDTO;
import com.example.system.domain.dto.UserSaveDTO;
import com.example.system.domain.entity.SysUser;
import com.example.system.domain.vo.UserInfoVO;

import java.util.List;
import java.util.Set;

public interface SysUserService extends IService<SysUser> {

    SysUser getByUsername(String username);

    List<String> getRoleKeys(Long userId);

    Set<String> getPermissions(Long userId);

    default com.example.system.security.UserAuthorization getAuthorization(Long userId) {
        return new com.example.system.security.UserAuthorization(getRoleKeys(userId), getPermissions(userId));
    }

    List<Long> getRoleIds(Long userId);

    UserInfoVO getCurrentUserInfo();

    void updateProfile(ProfileUpdateDTO dto);

    void changePassword(PasswordUpdateDTO dto);

    PageResult<SysUser> selectUserPage(UserQueryDTO query);

    void saveUser(UserSaveDTO dto);

    void updateUser(UserSaveDTO dto);

    void deleteUser(Long id);
}
