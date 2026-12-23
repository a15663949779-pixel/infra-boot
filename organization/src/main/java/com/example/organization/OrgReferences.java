package com.example.organization;
import com.example.common.security.ReferenceGuard;
import com.example.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
@Component @RequiredArgsConstructor
public class OrgReferences implements ReferenceGuard {
 private final OrgStore store;
 public void lock(){store.lock();}
 private void check(String sql,java.util.Map<String,?> p){store.lock();if(store.count(sql,p)>0)throw new BusinessException("仍被机构模块引用，请先解除关联");}
 public void user(Long id){check("SELECT COUNT(*) FROM sys_org_member WHERE user_id=:id",java.util.Map.of("id",id));}
 public void role(Long id){check("SELECT COUNT(*) FROM sys_org_post_role WHERE role_id=:id",java.util.Map.of("id",id));}
 public void dictionary(String type,String value){
  String table,column;
  switch(type){case "sys_org_type":table="sys_org";column="org_type";break;case "sys_org_post_type":table="sys_org_post";column="post_type";break;case "sys_org_appointment_type":table="sys_org_member";column="appointment_type";break;default:return;}
  var p=new java.util.HashMap<String,Object>();p.put("value",value);
  check("SELECT COUNT(*) FROM "+table+" WHERE "+(value==null?"1=1":column+"=:value")+(table.equals("sys_org_member")?"":" AND deleted=0"),p);
 }
}
