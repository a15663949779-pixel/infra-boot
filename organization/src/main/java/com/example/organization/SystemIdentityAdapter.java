package com.example.organization;
import com.example.system.security.AuthorizationScope;
import com.example.system.mapper.*;
import com.example.common.core.PageResult;
import com.example.common.exception.BusinessException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.system.domain.entity.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.*;
@Component @RequiredArgsConstructor
public class SystemIdentityAdapter implements OrgIdentityPort {
 private final AuthorizationScope scope;
 private final SysUserMapper users;
 private final SysRoleMapper roles;
 private final OrgStore store;
 public void checkUser(Long id){SysUser u=users.selectById(id);if(u==null || !Objects.equals(u.getStatus(),1))throw new BusinessException("请选择启用的用户");scope.checkUser(id,false);}
 public void checkExistingUser(Long id){scope.checkUser(id,false);}
 public void checkExistingRoles(List<Long> ids){ids.forEach(scope::checkRole);}
 public void checkRoles(List<Long> ids){
  if(ids==null)throw new BusinessException("角色列表不能为空");
  var requested=new LinkedHashSet<>(ids);
  if(requested.contains(null))throw new BusinessException("角色不能为空");
  if(!requested.isEmpty()){
   var found=roles.selectByIds(requested);
   if(found.size()!=requested.size()||found.stream().anyMatch(this::isAdministrator))
    throw new BusinessException("请选择有效的非超级管理员角色");
  }
  scope.checkAssignableRoles(new ArrayList<>(requested));
 }
 private boolean isAdministrator(SysRole role){return Objects.equals(role.getId(),1L)||"admin".equalsIgnoreCase(role.getRoleKey());}
 public List<Map<String,Object>> roles(){
  var candidates=roles.selectList(new LambdaQueryWrapper<SysRole>().eq(SysRole::getStatus,1).orderByAsc(SysRole::getSort).orderByAsc(SysRole::getId));
  return scope.assignableRoles(candidates).stream().filter(role->!isAdministrator(role))
    .map(role->Map.<String,Object>of("id",role.getId(),"name",role.getRoleName(),"key",role.getRoleKey())).toList();
 }
 public PageResult<Map<String,Object>> users(OrgQuery q){
  var page=q.<SysUser>toPage();
  var w=new LambdaQueryWrapper<SysUser>().eq(SysUser::getStatus,1).and(q.getKeyword()!=null && !q.getKeyword().isBlank(),x->x.like(SysUser::getUsername,q.getKeyword()).or().like(SysUser::getNickname,q.getKeyword())).orderByAsc(SysUser::getId);
  users.selectPage(page,w);
  // Candidates expose identifiers only; mutation always rechecks target-user and role boundaries.
  return PageResult.build(page,u->Map.<String,Object>of("id",u.getId(),"name",u.getNickname()==null?u.getUsername():u.getNickname(),"username",u.getUsername()));
 }
 public void dictionary(String type,String value){
  if(value==null || store.count("SELECT COUNT(*) FROM sys_dict_data d JOIN sys_dict_type t ON t.dict_type=d.dict_type WHERE d.dict_type=:type AND d.dict_value=:value AND d.status=1 AND d.deleted=0 AND t.status=1 AND t.deleted=0",Map.of("type",type,"value",value))==0)throw new BusinessException("字典选项不存在或已停用");
 }
}
