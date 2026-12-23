package com.example.organization;
import com.example.common.security.RoleGrantSource;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.*;
@Component @RequiredArgsConstructor
public class OrgRoleGrants implements RoleGrantSource {
 private final OrgStore store;
 public static final String ACTIVE=" m.status=1 AND p.status=1 AND p.deleted=0 AND o.status=1 AND o.deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_org a WHERE LOCATE(CONCAT('/',a.id,'/'),o.path)>0 AND (a.status<>1 OR a.deleted<>0)) ";
 public List<Long> roleIds(Long userId,boolean activeOnly){
  return store.rows("SELECT DISTINCT pr.role_id FROM sys_org_member m JOIN sys_org_post p ON p.id=m.post_id JOIN sys_org o ON o.id=m.org_id JOIN sys_org_post_role pr ON pr.post_id=p.id WHERE m.user_id=:uid"+(activeOnly?" AND "+ACTIVE:""),Map.of("uid",userId)).stream().map(x->OrgStore.id(x,"roleId")).toList();
 }
}
