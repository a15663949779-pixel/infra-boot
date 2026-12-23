package com.example.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.system.domain.entity.SysMenu;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SysMenuMapper extends BaseMapper<SysMenu> {

    List<SysMenu> selectMenusByUserId(@Param("userId") Long userId);
    java.util.List<com.example.system.domain.entity.SysMenu> selectMenusByRoleIds(@org.apache.ibatis.annotations.Param("roleIds") java.util.List<Long> roleIds);
}
