package com.example.organization;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import lombok.RequiredArgsConstructor;
import java.util.*;
@Repository @RequiredArgsConstructor
public class OrgStore {
 private final NamedParameterJdbcTemplate jdbc;
 public List<Map<String,Object>> rows(String sql, Map<String,?> params) {
  return jdbc.query(sql,params,(rs,n)->{
   Map<String,Object> row=new LinkedHashMap<>();
   for(int i=1;i<=rs.getMetaData().getColumnCount();i++) {
    String label=rs.getMetaData().getColumnLabel(i).toLowerCase(java.util.Locale.ROOT);
    StringBuilder key=new StringBuilder();boolean upper=false;
    for(char ch:label.toCharArray()){if(ch=='_')upper=true;else {key.append(upper?Character.toUpperCase(ch):ch);upper=false;}}
    row.put(key.toString(),rs.getObject(i));
   } return row;
  });
 }
 public long count(String sql,Map<String,?> p){return jdbc.queryForObject(sql,p,Long.class);}
 public int update(String sql,Map<String,?> p){return jdbc.update(sql,p);}
 public long insert(String sql,Map<String,?> p){var key=new GeneratedKeyHolder();jdbc.update(sql,new MapSqlParameterSource(p),key,new String[]{"id"});return Objects.requireNonNull(key.getKey()).longValue();}
 public void lock(){jdbc.queryForObject("SELECT id FROM sys_org_guard WHERE id=1 FOR UPDATE",Map.of(),Long.class);}
 public static long id(Map<String,Object> row,String field){Object v=row.get(field);return v==null?0:((Number)v).longValue();}
}
