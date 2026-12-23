package com.example.organization;
import com.example.common.security.LoginUser;
import com.example.common.exception.BusinessException;
import com.example.common.core.PageResult;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.example.organization.OrgStore.id;
@SpringJUnitConfig(OrganizationIntegrationTest.Config.class)
class OrganizationIntegrationTest {
 @Configuration @EnableTransactionManagement static class Config {
  @Bean DataSource dataSource(){var ds=new JdbcDataSource();ds.setURL("jdbc:h2:mem:organization;MODE=MySQL;DB_CLOSE_DELAY=-1");return ds;}
  @Bean NamedParameterJdbcTemplate jdbc(DataSource ds){return new NamedParameterJdbcTemplate(ds);}
  @Bean OrgStore store(NamedParameterJdbcTemplate jdbc){return new OrgStore(jdbc);}
  @Bean DataSourceTransactionManager transactionManager(DataSource ds){return new DataSourceTransactionManager(ds);}
  @Bean OrgIdentityPort identity(OrgStore db){return new OrgIdentityPort(){
   public void checkUser(Long id){if(id==null||db.count("SELECT COUNT(*) FROM sys_user WHERE id=:id AND status=1 AND deleted=0",Map.of("id",id))==0)throw new BusinessException("用户不可用");}
   public void checkExistingUser(Long id){if(db.count("SELECT COUNT(*) FROM sys_user WHERE id=:id AND deleted=0",Map.of("id",id))==0)throw new BusinessException("用户不存在");}
   public void checkRoles(List<Long> ids){if(ids.contains(1L)||ids.contains(99L))throw new AccessDeniedException("授予超出范围");}
   public void dictionary(String type,String value){if(value==null||db.count("SELECT COUNT(*) FROM sys_dict_data WHERE dict_type=:t AND dict_value=:v AND status=1 AND deleted=0",Map.of("t",type,"v",value))==0)throw new BusinessException("字典不可用");}
   public List<Map<String,Object>> roles(){return List.of();}
   public PageResult<Map<String,Object>> users(OrgQuery q){return new PageResult<>();}
  };}
  @Bean OrganizationService service(OrgStore db,OrgIdentityPort port){return new OrganizationService(db,port);}
  @Bean OrgRoleGrants grants(OrgStore db){return new OrgRoleGrants(db);}
  @Bean OrgReferences references(OrgStore db){return new OrgReferences(db);}
 }
 @Autowired DataSource ds;
 @Autowired OrgStore db;
 @Autowired OrganizationService service;
 @Autowired OrgRoleGrants grants;
 @Autowired OrgReferences references;
 @Autowired DataSourceTransactionManager tx;
 @BeforeEach void init() throws Exception {
  var jdbc=new org.springframework.jdbc.core.JdbcTemplate(ds);jdbc.execute("DROP ALL OBJECTS");
  jdbc.execute("CREATE TABLE sys_user(id BIGINT PRIMARY KEY,username VARCHAR(64),nickname VARCHAR(64),status INT DEFAULT 1,deleted INT DEFAULT 0)");
  jdbc.execute("INSERT INTO sys_user(id,username,nickname) VALUES(1,'admin','管理员'),(2,'alice','甲'),(3,'bob','乙'),(4,'leader','负责人')");
  jdbc.execute("CREATE TABLE sys_role(id BIGINT PRIMARY KEY,role_name VARCHAR(64),role_key VARCHAR(64),status INT DEFAULT 1,deleted INT DEFAULT 0)");
  jdbc.execute("INSERT INTO sys_role(id,role_key) VALUES(1,'admin'),(2,'reader'),(3,'editor'),(99,'outside')");
  jdbc.execute("CREATE TABLE sys_menu(id BIGINT PRIMARY KEY AUTO_INCREMENT,parent_id BIGINT,menu_name VARCHAR(64),path VARCHAR(128),component VARCHAR(128),perms VARCHAR(128),icon VARCHAR(64),menu_type INT,sort INT,visible INT,status INT,deleted INT DEFAULT 0)");
  jdbc.execute("INSERT INTO sys_menu(parent_id,path,menu_type) VALUES(0,'/system',0)");
  jdbc.execute("CREATE TABLE sys_role_menu(role_id BIGINT,menu_id BIGINT,PRIMARY KEY(role_id,menu_id))");
  jdbc.execute("CREATE TABLE sys_dict_type(dict_id BIGINT PRIMARY KEY AUTO_INCREMENT,dict_name VARCHAR(100),dict_type VARCHAR(100) UNIQUE,status INT,deleted INT DEFAULT 0)");
  jdbc.execute("CREATE TABLE sys_dict_data(dict_code BIGINT PRIMARY KEY AUTO_INCREMENT,dict_sort INT,dict_label VARCHAR(100),dict_value VARCHAR(100),dict_type VARCHAR(100),list_class VARCHAR(100),status INT,deleted INT DEFAULT 0)");
  String sql=new String(new ClassPathResource("db/organization.sql").getInputStream().readAllBytes(),StandardCharsets.UTF_8).replace("ENGINE=InnoDB DEFAULT CHARSET=utf8mb4","");
  var migration=new ResourceDatabasePopulator(new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8)));migration.setSqlScriptEncoding("UTF-8");
  migration.execute(ds);
  migration.execute(ds); // Prove restart safety and stable seed identifiers.
  login(1);
 }
 @AfterEach void clear(){SecurityContextHolder.clearContext();}
 void login(long user){var u=LoginUser.builder().userId(user).username("user").permissions(Set.of()).build();SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(u,null,u.getAuthorities()));}
 OrgCommand orgCommand(String code,long parent){var c=new OrgCommand();c.setCode(code);c.setName(code);c.setType("DEPARTMENT");c.setParentId(parent);return c;}
 long org(String code,long parent){return service.saveOrg(orgCommand(code,parent));}
 long post(long org,String code,String type,List<Long> roles){var c=new OrgCommand();c.setOrgId(org);c.setCode(code);c.setName(code);c.setType(type);c.setRoleIds(roles);return service.savePost(c);}
 OrgCommand member(long user,long org,long post){var c=new OrgCommand();c.setUserId(user);c.setOrgId(org);c.setPostId(post);c.setType("FULL_TIME");return c;}
 Map<String,Object> row(String table,long key){return db.rows("SELECT * FROM "+table+" WHERE id=:id",Map.of("id",key)).get(0);}
 @Test void startupMigrationIsIdempotentAndSeedsDictionaryAndMenus(){assertEquals("总部",db.rows("SELECT org_name FROM sys_org WHERE org_code='ROOT'",Map.of()).get(0).get("orgName"));assertEquals(1,db.count("SELECT COUNT(*) FROM sys_org",Map.of()));assertEquals(9,db.count("SELECT COUNT(*) FROM sys_dict_data",Map.of()));assertEquals(14,db.count("SELECT COUNT(*) FROM sys_menu WHERE perms LIKE 'system:org:%'",Map.of()));}
 @Test void movingSubtreeUpdatesEveryPathAndRejectsCycles(){long a=org("A",1),b=org("B",a),c=org("C",b),d=org("D",1);var edit=orgCommand("A",d);edit.setId(a);edit.setVersion(0);service.saveOrg(edit);assertEquals("/1/"+d+"/"+a+"/"+b+"/"+c+"/",row("sys_org",c).get("path"));assertEquals(5,id(row("sys_org",c),"depth"));edit.setVersion(1);edit.setParentId(c);assertThrows(BusinessException.class,()->service.saveOrg(edit));assertEquals(d,id(row("sys_org",a),"parentId"));}
 @Test void optimisticVersionRejectsStaleUpdatesAndDeletes(){long a=org("A",1);var c=orgCommand("Renamed",1);c.setId(a);c.setVersion(0);service.saveOrg(c);assertThrows(BusinessException.class,()->service.saveOrg(c));assertThrows(BusinessException.class,()->service.remove("org",a,0));}
 @Test void enforcesDepthLimit(){long parent=1;for(int i=2;i<=16;i++)parent=org("DEP"+i,parent);long p=parent;assertThrows(BusinessException.class,()->org("TOO_DEEP",p));}
 @Test void listsUseSharedPaginationAndResetOverflow(){for(int i=0;i<25;i++)org("DEPT"+i,1);var q=new OrgQuery();q.setOrgId(1L);q.setPageSize(10);q.setPageNum(2);var data=service.list("org",q);assertEquals(26,data.getTotal());assertEquals(10,data.getList().size());assertEquals(2,data.getPageNum());q.setPageNum(999);assertEquals(1,service.list("org",q).getPageNum());q.setPageSize(999);assertEquals(100,service.list("org",q).getPageSize());}
 @Test void membershipEnforcesPostOrganizationAndDuplicateConstraints(){long a=org("A",1),b=org("B",1);long p=post(a,"P","MEMBER",List.of(2L));assertThrows(BusinessException.class,()->service.saveMember(member(2,b,p)));service.saveMember(member(2,a,p));assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->service.saveMember(member(2,a,p)));}
 @Test void primaryAppointmentSwitchesAndFallsBackOnDisableOrDelete(){long a=org("A",1),p1=post(a,"P1","MEMBER",List.of()),p2=post(a,"P2","EXPERT",List.of());long m1=service.saveMember(member(2,a,p1));var second=member(2,a,p2);second.setPrimary(true);long m2=service.saveMember(second);assertEquals(m2,db.count("SELECT member_id FROM sys_org_primary WHERE user_id=2",Map.of()));assertEquals(1,id(row("sys_org_member",m1),"version"));second.setId(m2);second.setVersion(0);second.setStatus(0);service.saveMember(second);assertEquals(m1,db.count("SELECT member_id FROM sys_org_primary WHERE user_id=2",Map.of()));service.remove("member",m1,1);assertEquals(0,db.count("SELECT COUNT(*) FROM sys_org_primary",Map.of()));}
 @Test void postGrantsStopImmediatelyWhenAncestorDisabledButLatentScopeRemains(){long a=org("A",1),b=org("B",a),p=post(b,"P","MEMBER",List.of(2L));service.saveMember(member(2,b,p));assertEquals(List.of(2L),grants.roleIds(2L,true));var c=orgCommand("A",1);c.setId(a);c.setVersion(0);c.setStatus(0);service.saveOrg(c);assertTrue(grants.roleIds(2L,true).isEmpty());assertEquals(List.of(2L),grants.roleIds(2L,false));assertThrows(BusinessException.class,()->post(b,"Disabled","MEMBER",List.of()));}
 @Test void regularMemberSeesOnlyOwnOrgAndAncestorContextCannotBeManaged(){long a=org("A",1),b=org("B",1),p=post(a,"P","MEMBER",List.of());service.saveMember(member(2,a,p));login(2);var tree=service.tree();assertEquals(1,tree.size());assertEquals(false,tree.get(0).get("selectable"));var q=new OrgQuery();q.setOrgId(1L);assertEquals(1,service.list("org",q).getTotal());assertThrows(AccessDeniedException.class,()->org("OTHER",a));assertTrue(service.list("org",new OrgQuery()).getList().stream().noneMatch(x->id(x,"id")==b));}
 @Test void leaderManagesSubtreeButCannotMoveItIntoUnrelatedBranch(){long a=org("A",1),b=org("B",1),p=post(a,"L","LEADER",List.of());service.saveMember(member(4,a,p));login(4);org("Child",a);var edit=orgCommand("A",b);edit.setId(a);edit.setVersion(0);assertThrows(AccessDeniedException.class,()->service.saveOrg(edit));assertThrows(AccessDeniedException.class,()->org("Root",0));}
 @Test void outOfScopeRoleAssignmentRollsBackEntirePost(){long a=org("A",1);assertThrows(AccessDeniedException.class,()->post(a,"BAD","MEMBER",List.of(99L)));assertEquals(0,db.count("SELECT COUNT(*) FROM sys_org_post WHERE org_id=:id",Map.of("id",a)));}
 @Test void deletionAndDictionaryGuardsProtectExistingReferences(){long a=org("A",1),p=post(a,"P","MEMBER",List.of(2L));service.saveMember(member(2,a,p));assertThrows(BusinessException.class,()->service.remove("org",a,0));assertThrows(BusinessException.class,()->service.remove("post",p,0));var t=new TransactionTemplate(tx);assertThrows(BusinessException.class,()->t.execute(x->{references.user(2L);return null;}));assertThrows(BusinessException.class,()->t.execute(x->{references.role(2L);return null;}));assertThrows(BusinessException.class,()->t.execute(x->{references.dictionary("sys_org_post_type","MEMBER");return null;}));}
 @Test void disabledUserAppointmentCanStillBeRevoked(){long a=org("A",1),p=post(a,"P","MEMBER",List.of());long m=service.saveMember(member(2,a,p));db.update("UPDATE sys_user SET status=0 WHERE id=2",Map.of());service.remove("member",m,0);assertEquals(0,db.count("SELECT COUNT(*) FROM sys_org_member WHERE user_id=2",Map.of()));}
 @Test void invalidDictionaryCodesAreRejected(){var c=orgCommand("A",1);c.setType("INVENTED");assertThrows(BusinessException.class,()->service.saveOrg(c));}
 @Test void memberAndPostListsHaveAccurateCounts(){long a=org("A",1),p=post(a,"P","MEMBER",List.of(2L,3L));service.saveMember(member(2,a,p));service.saveMember(member(3,a,p));var q=new OrgQuery();q.setOrgId(a);assertEquals(2,service.list("member",q).getTotal());var posts=service.list("post",q);assertEquals(2,id(posts.getList().get(0),"memberCount"));assertEquals(List.of(2L,3L),posts.getList().get(0).get("roleIds"));}

 @Test void editingAnOrgWithoutMovingItPreservesDescendantVersions(){
  long a=org("A",1),b=org("B",a),c=org("C",b);
  var edit=orgCommand("A",1);edit.setId(a);edit.setVersion(0);edit.setName("Updated label");
  service.saveOrg(edit);
  assertEquals(1,id(row("sys_org",a),"version"));
  assertEquals(0,id(row("sys_org",b),"version"));
  assertEquals(0,id(row("sys_org",c),"version"));
  assertEquals("/1/"+a+"/"+b+"/"+c+"/",row("sys_org",c).get("path"));
 }

 @Test void subtreeMoveRejectsADeepDescendantBeforeChangingAnyPaths(){
  long a=org("A",1),child=org("CHILD",a),target=1;
  for(int i=2;i<=15;i++)target=org("TARGET"+i,target);
  var edit=orgCommand("A",target);edit.setId(a);edit.setVersion(0);
  assertThrows(BusinessException.class,()->service.saveOrg(edit));
  assertEquals("/1/"+a+"/",row("sys_org",a).get("path"));
  assertEquals("/1/"+a+"/"+child+"/",row("sys_org",child).get("path"));
  assertEquals(0,id(row("sys_org",a),"version"));
 }

 @Test void existingAppointmentCanBeDisabledAfterItsUserPostAndAncestorAreDisabled(){
  long a=org("A",1),b=org("B",a),p=post(b,"P","MEMBER",List.of(2L));
  long m=service.saveMember(member(2,b,p));
  db.update("UPDATE sys_user SET status=0 WHERE id=2",Map.of());
  db.update("UPDATE sys_org_post SET status=0 WHERE id=:id",Map.of("id",p));
  var parent=orgCommand("A",1);parent.setId(a);parent.setVersion(0);parent.setStatus(0);
  service.saveOrg(parent);
  var revoke=member(2,b,p);revoke.setId(m);revoke.setVersion(0);revoke.setStatus(0);
  service.saveMember(revoke);
  assertEquals(0,id(row("sys_org_member",m),"status"));
  assertEquals(0,db.count("SELECT COUNT(*) FROM sys_org_primary WHERE user_id=2",Map.of()));
  revoke.setStatus(1);revoke.setVersion(1);
  assertThrows(BusinessException.class,()->service.saveMember(revoke));
 }

 @Test void postPageEnrichmentKeepsCountsAndRolesWithAConstantQueryCount(){
  long a=org("A",1);
  for(int i=0;i<25;i++){
   long p=post(a,"P"+i,"MEMBER",i%2==0?List.of(3L,2L):List.of());
   if(i%3==0)service.saveMember(member(2,a,p));
  }
  var q=new OrgQuery();q.setIncludeDescendants(false);q.setPageSize(10);
  var jdbc=new org.springframework.jdbc.core.JdbcTemplate(ds);
  jdbc.execute("SET QUERY_STATISTICS TRUE");
  try{
   service.list("post",q);
   assertEquals(4,selectCount(jdbc));
   jdbc.execute("SET QUERY_STATISTICS FALSE");jdbc.execute("SET QUERY_STATISTICS TRUE");
   q.setPageSize(100);
   var result=service.list("post",q);
   assertEquals(4,selectCount(jdbc));
   assertEquals(26,result.getTotal()); // Includes the root's seeded leader post.
   for(var value:result.getList()){
    if(id(value,"orgId")!=a)continue;
    int index=Integer.parseInt(((String)value.get("postCode")).substring(1));
    assertEquals(index%3==0?1:0,id(value,"memberCount"));
    assertEquals(index%2==0?List.of(2L,3L):List.of(),value.get("roleIds"));
   }
  }finally{jdbc.execute("SET QUERY_STATISTICS FALSE");}
 }

 private long selectCount(org.springframework.jdbc.core.JdbcTemplate jdbc){
  return jdbc.queryForObject("SELECT COALESCE(SUM(EXECUTION_COUNT),0) FROM INFORMATION_SCHEMA.QUERY_STATISTICS WHERE UPPER(SQL_STATEMENT) LIKE 'SELECT %' AND UPPER(SQL_STATEMENT) NOT LIKE '%INFORMATION_SCHEMA.QUERY_STATISTICS%'",Long.class);
 }

 @Test void replayingMigrationDoesNotResurrectDeletedDictionaryOptionsOrMenus() throws Exception {
  db.update("UPDATE sys_dict_data SET deleted=1 WHERE dict_type='sys_org_post_type' AND dict_value='EXPERT'",Map.of());
  db.update("UPDATE sys_menu SET deleted=1 WHERE perms='system:org:query'",Map.of());
  String sql=new String(new ClassPathResource("db/organization.sql").getInputStream().readAllBytes(),StandardCharsets.UTF_8).replace("ENGINE=InnoDB DEFAULT CHARSET=utf8mb4","");
  var migration=new ResourceDatabasePopulator(new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8)));
  migration.setSqlScriptEncoding("UTF-8");migration.execute(ds);
  assertEquals(0,db.count("SELECT COUNT(*) FROM sys_dict_data WHERE dict_type='sys_org_post_type' AND dict_value='EXPERT' AND deleted=0",Map.of()));
  assertEquals(0,db.count("SELECT COUNT(*) FROM sys_menu WHERE perms='system:org:query' AND deleted=0",Map.of()));
  assertEquals(1,db.count("SELECT COUNT(*) FROM sys_org_schema_version WHERE version=1",Map.of()));
 }

 @Test void concurrentStaleOrgEditsAreSerializedAndOnlyOneSucceeds() throws Exception {
  long a=org("A",1);var start=new java.util.concurrent.CountDownLatch(1);
  var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
  java.util.concurrent.Callable<Boolean> edit=()->{
   login(1);
   try{
    start.await();var command=orgCommand("A",1);command.setId(a);command.setVersion(0);
    try{service.saveOrg(command);return true;}catch(BusinessException stale){assertEquals(409,stale.getCode());return false;}
   }finally{SecurityContextHolder.clearContext();}
  };
  try{
   var first=pool.submit(edit);var second=pool.submit(edit);start.countDown();
   boolean aWon=first.get(10,java.util.concurrent.TimeUnit.SECONDS),bWon=second.get(10,java.util.concurrent.TimeUnit.SECONDS);
   assertNotEquals(aWon,bWon);assertEquals(1,id(row("sys_org",a),"version"));
  }finally{pool.shutdownNow();}
 }

 @Test void localLeaderCannotReplaceAPrimaryAppointmentInAnotherBranch(){
  long a=org("A",1),b=org("B",1);
  long local=post(a,"LOCAL","MEMBER",List.of()),other=post(b,"OTHER","MEMBER",List.of());
  long leadership=post(a,"LEADER","LEADER",List.of());
  long original=service.saveMember(member(2,b,other));
  service.saveMember(member(4,a,leadership));
  login(4);
  var appointment=member(2,a,local);appointment.setPrimary(true);
  assertThrows(AccessDeniedException.class,()->service.saveMember(appointment));
  assertEquals(original,db.count("SELECT member_id FROM sys_org_primary WHERE user_id=2",Map.of()));
  assertEquals(0,db.count("SELECT COUNT(*) FROM sys_org_member WHERE user_id=2 AND org_id=:id",Map.of("id",a)));
  appointment.setPrimary(false);service.saveMember(appointment);
  assertEquals(original,db.count("SELECT member_id FROM sys_org_primary WHERE user_id=2",Map.of()));
 }
}
