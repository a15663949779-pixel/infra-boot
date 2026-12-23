package com.example.system.security;
import com.example.system.mapper.*;
import com.example.system.domain.entity.*;
import com.example.common.security.RoleGrantSource;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
class EffectiveRoleResolverTest {
 @Test void mergesDirectAndDomainRolesDeduplicatesAndFiltersDisabledOrDeleted() {
  var links=mock(SysUserRoleMapper.class);var roles=mock(SysRoleMapper.class);
  var config=new com.baomidou.mybatisplus.core.MybatisConfiguration();
  com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(new org.apache.ibatis.builder.MapperBuilderAssistant(config,"effective"),SysUserRole.class);
  var direct=new SysUserRole();direct.setRoleId(2L);when(links.selectList(any())).thenReturn(List.of(direct));
  var enabled=new SysRole();enabled.setId(2L);enabled.setStatus(1);
  var disabled=new SysRole();disabled.setId(3L);disabled.setStatus(0);
  when(roles.selectByIds(anyCollection())).thenReturn(List.of(enabled,disabled));
  RoleGrantSource source=(uid,active)->active?List.of(2L,3L,4L):List.of(2L,3L,4L,5L);
  var resolver=new EffectiveRoleResolver(links,roles,List.of(source));
  assertEquals(List.of(2L),resolver.ids(7L,true));assertEquals(List.of(2L,3L),resolver.ids(7L,false));
  verify(roles,times(2)).selectByIds(anyCollection());verify(roles,never()).selectById(anyLong());
 }
}
