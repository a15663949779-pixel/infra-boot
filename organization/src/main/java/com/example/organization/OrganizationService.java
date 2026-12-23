package com.example.organization;

import com.example.common.core.PageResult;
import com.example.common.exception.BusinessException;
import com.example.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import java.util.*;
import static com.example.organization.OrgStore.id;

@Service @RequiredArgsConstructor
@Transactional(readOnly=true)
public class OrganizationService {
 private final OrgStore db;
 private final OrgIdentityPort identity;
 private record Scope(boolean all,Set<Long> read,Set<Long> manage) {}
 private List<Map<String,Object>> nodes(){return db.rows("SELECT id,parent_id,org_code,org_name,org_type,status,path,depth,sort,version FROM sys_org WHERE deleted=0 ORDER BY sort,id",Map.of());}
 private boolean managesAll(){
  var actor=SecurityUtils.getLoginUser();if(actor==null)throw new AccessDeniedException("未登录");
  return Objects.equals(actor.getUserId(),1L)||(actor.getPermissions()!=null&&actor.getPermissions().contains("system:org:manageAll"));
 }
 private Scope scope(){return managesAll()?new Scope(true,Set.of(),Set.of()):scope(nodes());}
 private Scope scope(List<Map<String,Object>> nodes){
  if(managesAll())return new Scope(true,Set.of(),Set.of());
  var actor=SecurityUtils.getLoginUser();
  var links=db.rows("SELECT m.org_id,p.post_type FROM sys_org_member m JOIN sys_org_post p ON p.id=m.post_id JOIN sys_org o ON o.id=m.org_id WHERE m.user_id=:uid AND "+OrgRoleGrants.ACTIVE,Map.of("uid",actor.getUserId()));
  Set<Long> read=new HashSet<>(),manage=new HashSet<>();
  for(var link:links){
   long root=id(link,"orgId");read.add(root);
   if("LEADER".equals(link.get("postType")))for(var node:nodes)if(path(node).contains("/"+root+"/")){read.add(id(node,"id"));manage.add(id(node,"id"));}
  }return new Scope(false,read,manage);
 }
 private static String path(Map<String,Object> r){return (String)r.get("path");}
 private Map<String,Object> org(long orgId){return one("org",orgId);}
 private Map<String,Object> one(String kind,long key){var rows=db.rows("SELECT * FROM "+table(kind)+" WHERE id=:id"+(kind.equals("member")?"":" AND deleted=0"),Map.of("id",key));if(rows.isEmpty())throw new BusinessException("记录不存在");return rows.get(0);}
 private static String table(String kind){return switch(kind){case "org"->"sys_org";case "post"->"sys_org_post";case "member"->"sys_org_member";default->throw new IllegalArgumentException("kind");};}
 private void manage(long orgId,Scope s){if(!s.all && !s.manage.contains(orgId))throw new AccessDeniedException("只能管理负责机构及其下级机构");}
 private void enabledOrg(long key){var o=org(key);if(db.count("SELECT COUNT(*) FROM sys_org WHERE LOCATE(CONCAT('/',id,'/'),:path)>0 AND (status<>1 OR deleted<>0)",Map.of("path",path(o)))>0)throw new BusinessException("机构或上级机构已停用");}
 private void root(Scope s){if(!s.all)throw new AccessDeniedException("需要全机构管理权限");}
 public List<Map<String,Object>> tree(){
  var nodes=nodes();var s=scope(nodes);Set<Long> visible=new HashSet<>(s.read);
  if(!s.all)for(var n:nodes)if(s.read.contains(id(n,"id")))for(String part:path(n).split("/"))if(!part.isEmpty())visible.add(Long.valueOf(part));
  Map<Long,Map<String,Object>> tree=new LinkedHashMap<>();
  for(var n:nodes){long key=id(n,"id");if(!s.all&&!visible.contains(key))continue;
   Map<String,Object> v=new LinkedHashMap<>();for(String f:List.of("id","parentId","orgCode","orgName","orgType","status","path","sort","version"))v.put(f,n.get(f));
   v.put("manageable",s.all||s.manage.contains(key));v.put("selectable",s.all||s.read.contains(key));v.put("children",new ArrayList<Map<String,Object>>());tree.put(key,v);
  }
  List<Map<String,Object>> roots=new ArrayList<>();
  for(var n:tree.values()){var parent=tree.get(id(n,"parentId"));if(parent==null)roots.add(n);else children(parent).add(n);}return roots;
 }
 @SuppressWarnings("unchecked") private static List<Map<String,Object>> children(Map<String,Object> n){return (List<Map<String,Object>>)n.get("children");}
 public PageResult<Map<String,Object>> list(String kind,OrgQuery q){
  var page=q.<Map<String,Object>>toPage();
  var s=scope();
  if(!s.all && s.read.isEmpty())return PageResult.build(page);
  Map<String,Object> params=new HashMap<>();
  String where=" WHERE 1=1"+(kind.equals("member")?"":" AND x.deleted=0");
  String select,from,search,type,orgColumn,pathColumn;
  switch(kind){
   case "org":select="x.*,parent.org_name parent_name";from="sys_org x LEFT JOIN sys_org parent ON parent.id=x.parent_id";search="x.org_name";type="x.org_type";orgColumn="x.id";pathColumn="x.path";break;
   case "post":select="x.*,o.org_name";from="sys_org_post x JOIN sys_org o ON o.id=x.org_id";search="x.post_name";type="x.post_type";orgColumn="x.org_id";pathColumn="o.path";break;
   case "member":select="x.*,o.org_name,p.post_name,u.username,u.nickname,CASE WHEN pri.member_id=x.id THEN 1 ELSE 0 END is_primary";from="sys_org_member x JOIN sys_org o ON o.id=x.org_id JOIN sys_org_post p ON p.id=x.post_id JOIN sys_user u ON u.id=x.user_id LEFT JOIN sys_org_primary pri ON pri.user_id=x.user_id";search="CONCAT(u.username,' ',COALESCE(u.nickname,''),' ',p.post_name)";type="x.appointment_type";orgColumn="x.org_id";pathColumn="o.path";break;
   default:throw new IllegalArgumentException("kind");
  }
  if(!s.all){where+=" AND "+orgColumn+" IN (:ids)";params.put("ids",s.read);}
  if(q.getOrgId()!=null && q.getOrgId()>0){
   var chosen=org(q.getOrgId());
   // A context ancestor can narrow visible descendants, but never expands scope.
   if(Boolean.TRUE.equals(q.getIncludeDescendants())){where+=" AND "+pathColumn+" LIKE :orgPath";params.put("orgPath",path(chosen)+"%");}
   else{where+=" AND "+orgColumn+"=:orgId";params.put("orgId",q.getOrgId());}
  }
  if(q.getKeyword()!=null&&!q.getKeyword().isBlank()){where+=" AND "+search+" LIKE :keyword";params.put("keyword","%"+q.getKeyword().trim()+"%");}
  if(q.getStatus()!=null){where+=" AND x.status=:status";params.put("status",q.getStatus());}
  if(q.getType()!=null&&!q.getType().isBlank()){where+=" AND "+type+"=:type";params.put("type",q.getType());}
  long total=db.count("SELECT COUNT(*) FROM "+from+where,params);page.setTotal(total);
  if(total==0)return PageResult.build(page.setCurrent(1));
  if((page.getCurrent()-1)*page.getSize()>=total)page.setCurrent(1);
  params.put("limit",page.getSize());params.put("offset",(page.getCurrent()-1)*page.getSize());
  var rows=db.rows("SELECT "+select+" FROM "+from+where+" ORDER BY "+(kind.equals("member")?"x.id DESC":"x.sort,x.id")+" LIMIT :limit OFFSET :offset",params);
  if(kind.equals("post"))enrichPosts(rows);
  page.setRecords(rows);return PageResult.build(page);
 }
 /** Enrich only the returned page, with a fixed number of queries regardless of page size. */
 private void enrichPosts(List<Map<String,Object>> posts){
  if(posts.isEmpty())return;
  var ids=posts.stream().map(row->id(row,"id")).toList();
  var params=Map.of("ids",ids);
  Map<Long,List<Long>> roleIds=new HashMap<>();
  for(var link:db.rows("SELECT post_id,role_id FROM sys_org_post_role WHERE post_id IN (:ids) ORDER BY post_id,role_id",params))
   roleIds.computeIfAbsent(id(link,"postId"),ignored->new ArrayList<>()).add(id(link,"roleId"));
  Map<Long,Long> counts=new HashMap<>();
  for(var count:db.rows("SELECT post_id,COUNT(*) member_count FROM sys_org_member WHERE post_id IN (:ids) GROUP BY post_id",params))
   counts.put(id(count,"postId"),id(count,"memberCount"));
  for(var post:posts){long key=id(post,"id");post.put("roleIds",roleIds.getOrDefault(key,List.of()));post.put("memberCount",counts.getOrDefault(key,0L));}
 }
 private List<Long> roles(long post){return db.rows("SELECT role_id FROM sys_org_post_role WHERE post_id=:id",Map.of("id",post)).stream().map(x->id(x,"roleId")).toList();}
 private void version(Map<String,Object> existing,OrgCommand c){if(c.getVersion()==null || id(existing,"version")!=c.getVersion())throw new BusinessException(409,"记录已变化，请刷新后重试");}
 private void required(String value,String label){if(value==null||value.isBlank())throw new BusinessException(label+"不能为空");}
 private Map<String,Object> params(OrgCommand c){
  Map<String,Object> p=new HashMap<>();p.put("id",c.getId());p.put("version",c.getVersion());p.put("code",c.getCode());p.put("name",c.getName());p.put("type",c.getType());p.put("sort",c.getSort());p.put("status",c.getStatus());p.put("remark",c.getRemark());p.put("actor",SecurityUtils.getUserId());p.put("org",c.getOrgId());return p;
 }
 private void changed(int affected){if(affected!=1)throw new BusinessException(409,"记录已变化，请刷新后重试");}
 @Transactional(rollbackFor=Exception.class)
 public long saveOrg(OrgCommand c){
  db.lock();var scope=scope();required(c.getCode(),"机构编码");required(c.getName(),"机构名称");identity.dictionary("sys_org_type",c.getType());
  long parent=c.getParentId()==null?0:c.getParentId();
  String prefix="/";int depth=1;
  if(parent==0)root(scope);else{manage(parent,scope);var p=org(parent);enabledOrg(parent);if(id(p,"status")!=1)throw new BusinessException("上级机构已停用");prefix=path(p);depth=(int)id(p,"depth")+1;}
  if(depth>16)throw new BusinessException("机构层级不能超过16级");
  var p=params(c);p.put("parent",parent);p.put("depth",depth);p.put("phone",c.getPhone());p.put("email",c.getEmail());
  long key;
  if(c.getId()==null){
   p.put("path",prefix);key=db.insert("INSERT INTO sys_org(parent_id,org_code,org_name,org_type,path,depth,sort,status,phone,email,remark,create_by,update_by) VALUES(:parent,:code,:name,:type,:path,:depth,:sort,:status,:phone,:email,:remark,:actor,:actor)",p);
   db.update("UPDATE sys_org SET path=:path WHERE id=:id",Map.of("path",prefix+key+"/","id",key));
  }else{
   key=c.getId();manage(key,scope);var old=org(key);version(old,c);
   if(prefix.contains("/"+key+"/"))throw new BusinessException("不能移动到自身或下级机构");
   String oldPath=path(old),newPath=prefix+key+"/";int delta=depth-(int)id(old,"depth");
   if(delta>0 && db.count("SELECT COUNT(*) FROM sys_org WHERE deleted=0 AND path LIKE :prefix AND depth+:delta>16",Map.of("prefix",oldPath+"%","delta",delta))>0)
    throw new BusinessException("机构层级不能超过16级");
   p.put("path",newPath);changed(db.update("UPDATE sys_org SET parent_id=:parent,org_code=:code,org_name=:name,org_type=:type,path=:path,depth=:depth,sort=:sort,status=:status,phone=:phone,email=:email,remark=:remark,version=version+1,update_by=:actor,update_time=CURRENT_TIMESTAMP WHERE id=:id AND version=:version",p));
   if(!oldPath.equals(newPath))db.update("UPDATE sys_org SET path=CONCAT(:prefix,SUBSTRING(path,:suffix)),depth=depth+:delta,version=version+1,update_by=:actor,update_time=CURRENT_TIMESTAMP WHERE deleted=0 AND path LIKE :oldPrefix AND id<>:id",Map.of("prefix",newPath,"suffix",oldPath.length()+1,"delta",delta,"actor",SecurityUtils.getUserId(),"oldPrefix",oldPath+"%","id",key));
  }return key;
 }
 @Transactional(rollbackFor=Exception.class)
 public long savePost(OrgCommand c){
  db.lock();var scope=scope();if(c.getOrgId()==null)throw new BusinessException("请选择机构");manage(c.getOrgId(),scope);enabledOrg(c.getOrgId());required(c.getCode(),"岗位编码");required(c.getName(),"岗位名称");identity.dictionary("sys_org_post_type",c.getType());identity.checkRoles(c.getRoleIds());
  var p=params(c);long key;
  if(c.getId()==null)key=db.insert("INSERT INTO sys_org_post(org_id,post_code,post_name,post_type,sort,status,remark,create_by,update_by) VALUES(:org,:code,:name,:type,:sort,:status,:remark,:actor,:actor)",p);
  else{key=c.getId();var old=one("post",key);manage(id(old,"orgId"),scope);version(old,c);identity.checkExistingRoles(roles(key));
   if(id(old,"orgId")!=c.getOrgId() && db.count("SELECT COUNT(*) FROM sys_org_member WHERE post_id=:id",Map.of("id",key))>0)throw new BusinessException("岗位仍有任职人员，不能变更所属机构");
   // Altering grants affects every incumbent; protect higher-privilege users as well.
   for(var member:db.rows("SELECT user_id FROM sys_org_member WHERE post_id=:id",Map.of("id",key)))identity.checkExistingUser(id(member,"userId"));
   changed(db.update("UPDATE sys_org_post SET org_id=:org,post_code=:code,post_name=:name,post_type=:type,sort=:sort,status=:status,remark=:remark,version=version+1,update_by=:actor,update_time=CURRENT_TIMESTAMP WHERE id=:id AND version=:version",p));
  }
  db.update("DELETE FROM sys_org_post_role WHERE post_id=:id",Map.of("id",key));
  for(Long role:new HashSet<>(c.getRoleIds()))db.update("INSERT INTO sys_org_post_role(post_id,role_id) VALUES(:post,:role)",Map.of("post",key,"role",role));return key;
 }
 @Transactional(rollbackFor=Exception.class)
 public long saveMember(OrgCommand c){
  db.lock();var scope=scope();
  if(c.getOrgId()==null||c.getPostId()==null||c.getUserId()==null)throw new BusinessException("请选择机构、岗位和用户");
  manage(c.getOrgId(),scope);
  Map<String,Object> existing=null;
  if(c.getId()!=null){
   existing=one("member",c.getId());manage(id(existing,"orgId"),scope);version(existing,c);
   if(id(existing,"userId")!=c.getUserId())throw new BusinessException("不能变更任职用户，请删除后重新添加");
   identity.checkExistingUser(id(existing,"userId"));identity.checkExistingRoles(roles(id(existing,"postId")));
  }
  // Revocation must still work after a user, post, role, or ancestor is disabled.
  // Keeping all endpoints unchanged makes this a removal of grants, not a transfer.
  boolean revoking=existing!=null && Objects.equals(c.getStatus(),0)
    && id(existing,"orgId")==c.getOrgId() && id(existing,"postId")==c.getPostId();
  if(!revoking){
   enabledOrg(c.getOrgId());identity.checkUser(c.getUserId());identity.checkRoles(roles(c.getPostId()));
   var post=one("post",c.getPostId());
   if(id(post,"orgId")!=c.getOrgId()||id(post,"status")!=1)throw new BusinessException("岗位与机构不匹配或已停用");
  }
  identity.dictionary("sys_org_appointment_type",c.getType());
  var p=params(c);p.put("user",c.getUserId());p.put("post",c.getPostId());long key;
  if(existing==null)key=db.insert("INSERT INTO sys_org_member(user_id,org_id,post_id,appointment_type,status,create_by,update_by) VALUES(:user,:org,:post,:type,:status,:actor,:actor)",p);
  else{
   key=c.getId();
   changed(db.update("UPDATE sys_org_member SET org_id=:org,post_id=:post,appointment_type=:type,status=:status,version=version+1,update_by=:actor,update_time=CURRENT_TIMESTAMP WHERE id=:id AND version=:version",p));
  }
  maintainPrimary(c.getUserId(),Boolean.TRUE.equals(c.getPrimary())&&c.getStatus()==1?key:null,scope);return key;
 }
 private void maintainPrimary(long user,Long preferred,Scope scope){
  var current=db.rows("SELECT pri.member_id,m.org_id,m.status FROM sys_org_primary pri JOIN sys_org_member m ON m.id=pri.member_id WHERE pri.user_id=:u",Map.of("u",user));
  if(preferred!=null&&!current.isEmpty()&&!Objects.equals(preferred,id(current.get(0),"memberId")))
   manage(id(current.get(0),"orgId"),scope);
  if(preferred==null&&!current.isEmpty()&&id(current.get(0),"status")==1)return;
  Long choice=preferred;
  if(choice==null){var active=db.rows("SELECT id FROM sys_org_member WHERE user_id=:u AND status=1 ORDER BY id",Map.of("u",user));if(!active.isEmpty())choice=id(active.get(0),"id");}
  if(!current.isEmpty()&&Objects.equals(choice,id(current.get(0),"memberId")))return;
  if(!current.isEmpty())db.update("UPDATE sys_org_member SET version=version+1 WHERE id=:id",Map.of("id",id(current.get(0),"memberId")));
  db.update("DELETE FROM sys_org_primary WHERE user_id=:u",Map.of("u",user));
  if(choice!=null)db.update("INSERT INTO sys_org_primary(user_id,member_id) VALUES(:u,:m)",Map.of("u",user,"m",choice));
 }
 @Transactional(rollbackFor=Exception.class)
 public void remove(String kind,long key,int version){
  db.lock();var scope=scope();var row=one(kind,key);var c=new OrgCommand();c.setVersion(version);version(row,c);manage(kind.equals("org")?key:id(row,"orgId"),scope);
  switch(kind){
   case "org":if(db.count("SELECT COUNT(*) FROM sys_org WHERE parent_id=:id AND deleted=0",Map.of("id",key))>0||db.count("SELECT COUNT(*) FROM sys_org_post WHERE org_id=:id AND deleted=0",Map.of("id",key))>0)throw new BusinessException("请先移除下级机构和岗位");break;
   case "post":identity.checkExistingRoles(roles(key));if(db.count("SELECT COUNT(*) FROM sys_org_member WHERE post_id=:id",Map.of("id",key))>0)throw new BusinessException("请先移除岗位任职人员");db.update("DELETE FROM sys_org_post_role WHERE post_id=:id",Map.of("id",key));break;
   case "member":identity.checkExistingUser(id(row,"userId"));identity.checkExistingRoles(roles(id(row,"postId")));break;
   default:throw new IllegalArgumentException("kind");
  }
  if(kind.equals("member")){db.update("DELETE FROM sys_org_member WHERE id=:id",Map.of("id",key));maintainPrimary(id(row,"userId"),null,scope);}
  else changed(db.update("UPDATE "+table(kind)+" SET deleted=1,version=version+1,update_by=:actor,update_time=CURRENT_TIMESTAMP WHERE id=:id AND version=:version",Map.of("actor",SecurityUtils.getUserId(),"id",key,"version",version)));
 }
 public List<Map<String,Object>> rolesOptions(){return identity.roles();}
 public PageResult<Map<String,Object>> userOptions(OrgQuery q){return identity.users(q);}
}
