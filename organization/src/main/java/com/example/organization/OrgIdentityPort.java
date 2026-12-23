package com.example.organization;
import com.example.common.core.PageResult;
import java.util.*;
public interface OrgIdentityPort {
 void checkUser(Long id);
 default void checkExistingUser(Long id){checkUser(id);}
 default void checkExistingRoles(List<Long> ids){checkRoles(ids);}
 void checkRoles(List<Long> ids);
 List<Map<String,Object>> roles();
 PageResult<Map<String,Object>> users(OrgQuery query);
 void dictionary(String type,String value);
}
