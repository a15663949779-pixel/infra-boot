-- Non-destructive organization migration. Existing RBAC/dictionary tables are prerequisites.
CREATE TABLE IF NOT EXISTS sys_org_schema_version (version int PRIMARY KEY,applied_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS sys_org_guard (id bigint PRIMARY KEY);
INSERT INTO sys_org_guard(id) SELECT 1 WHERE NOT EXISTS (SELECT 1 FROM sys_org_guard WHERE id=1);
CREATE TABLE IF NOT EXISTS sys_org (
 id bigint PRIMARY KEY AUTO_INCREMENT,parent_id bigint NOT NULL DEFAULT 0,org_code varchar(64) NOT NULL UNIQUE,
 org_name varchar(100) NOT NULL,org_type varchar(100) NOT NULL,path varchar(512) NOT NULL,depth int NOT NULL,
 sort int NOT NULL DEFAULT 0,status tinyint NOT NULL DEFAULT 1,phone varchar(32),email varchar(128),remark varchar(500),
 version int NOT NULL DEFAULT 0,create_by bigint,update_by bigint,create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
 update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,deleted tinyint NOT NULL DEFAULT 0,
 KEY idx_org_parent(parent_id,deleted,sort),KEY idx_org_path(path)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS sys_org_post (
 id bigint PRIMARY KEY AUTO_INCREMENT,org_id bigint NOT NULL,post_code varchar(64) NOT NULL,post_name varchar(100) NOT NULL,
 post_type varchar(100) NOT NULL,sort int NOT NULL DEFAULT 0,status tinyint NOT NULL DEFAULT 1,remark varchar(500),
 version int NOT NULL DEFAULT 0,create_by bigint,update_by bigint,create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
 update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,deleted tinyint NOT NULL DEFAULT 0,
 UNIQUE KEY uk_post_code(org_id,post_code),UNIQUE KEY uk_post_org(id,org_id),
 CONSTRAINT fk_post_org FOREIGN KEY(org_id) REFERENCES sys_org(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS sys_org_member (
 id bigint PRIMARY KEY AUTO_INCREMENT,user_id bigint NOT NULL,org_id bigint NOT NULL,post_id bigint NOT NULL,
 appointment_type varchar(100) NOT NULL,status tinyint NOT NULL DEFAULT 1,version int NOT NULL DEFAULT 0,
 create_by bigint,update_by bigint,create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE KEY uk_member(user_id,post_id),UNIQUE KEY uk_member_user(user_id,id),KEY idx_member_org(org_id,status),
 CONSTRAINT fk_member_user FOREIGN KEY(user_id) REFERENCES sys_user(id),
 CONSTRAINT fk_member_post FOREIGN KEY(post_id,org_id) REFERENCES sys_org_post(id,org_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS sys_org_post_role (
 post_id bigint NOT NULL,role_id bigint NOT NULL,PRIMARY KEY(post_id,role_id),
 CONSTRAINT fk_post_role_post FOREIGN KEY(post_id) REFERENCES sys_org_post(id),
 CONSTRAINT fk_post_role_role FOREIGN KEY(role_id) REFERENCES sys_role(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS sys_org_primary (
 user_id bigint PRIMARY KEY,member_id bigint NOT NULL UNIQUE,
 CONSTRAINT fk_primary_member FOREIGN KEY(user_id,member_id) REFERENCES sys_org_member(user_id,id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO sys_dict_type(dict_name,dict_type,status) SELECT '机构类型','sys_org_type',1 WHERE NOT EXISTS(SELECT 1 FROM sys_dict_type WHERE dict_type='sys_org_type');
INSERT INTO sys_dict_data(dict_sort,dict_label,dict_value,dict_type,list_class,status) SELECT 0,'公司','COMPANY','sys_org_type','primary',1 WHERE NOT EXISTS(SELECT 1 FROM sys_dict_data WHERE dict_type='sys_org_type' AND dict_value='COMPANY');
INSERT INTO sys_dict_data(dict_sort,dict_label,dict_value,dict_type,list_class,status) SELECT 1,'部门','DEPARTMENT','sys_org_type','primary',1 WHERE NOT EXISTS(SELECT 1 FROM sys_dict_data WHERE dict_type='sys_org_type' AND dict_value='DEPARTMENT');
INSERT INTO sys_dict_data(dict_sort,dict_label,dict_value,dict_type,list_class,status) SELECT 2,'团队','TEAM','sys_org_type','primary',1 WHERE NOT EXISTS(SELECT 1 FROM sys_dict_data WHERE dict_type='sys_org_type' AND dict_value='TEAM');
INSERT INTO sys_dict_type(dict_name,dict_type,status) SELECT '岗位类别','sys_org_post_type',1 WHERE NOT EXISTS(SELECT 1 FROM sys_dict_type WHERE dict_type='sys_org_post_type');
INSERT INTO sys_dict_data(dict_sort,dict_label,dict_value,dict_type,list_class,status) SELECT 0,'负责人','LEADER','sys_org_post_type','primary',1 WHERE NOT EXISTS(SELECT 1 FROM sys_dict_data WHERE dict_type='sys_org_post_type' AND dict_value='LEADER');
INSERT INTO sys_dict_data(dict_sort,dict_label,dict_value,dict_type,list_class,status) SELECT 1,'副负责人','DEPUTY','sys_org_post_type','primary',1 WHERE NOT EXISTS(SELECT 1 FROM sys_dict_data WHERE dict_type='sys_org_post_type' AND dict_value='DEPUTY');
INSERT INTO sys_dict_data(dict_sort,dict_label,dict_value,dict_type,list_class,status) SELECT 2,'成员','MEMBER','sys_org_post_type','primary',1 WHERE NOT EXISTS(SELECT 1 FROM sys_dict_data WHERE dict_type='sys_org_post_type' AND dict_value='MEMBER');
INSERT INTO sys_dict_data(dict_sort,dict_label,dict_value,dict_type,list_class,status) SELECT 3,'专家','EXPERT','sys_org_post_type','primary',1 WHERE NOT EXISTS(SELECT 1 FROM sys_dict_data WHERE dict_type='sys_org_post_type' AND dict_value='EXPERT');
INSERT INTO sys_dict_type(dict_name,dict_type,status) SELECT '任职类型','sys_org_appointment_type',1 WHERE NOT EXISTS(SELECT 1 FROM sys_dict_type WHERE dict_type='sys_org_appointment_type');
INSERT INTO sys_dict_data(dict_sort,dict_label,dict_value,dict_type,list_class,status) SELECT 0,'全职','FULL_TIME','sys_org_appointment_type','primary',1 WHERE NOT EXISTS(SELECT 1 FROM sys_dict_data WHERE dict_type='sys_org_appointment_type' AND dict_value='FULL_TIME');
INSERT INTO sys_dict_data(dict_sort,dict_label,dict_value,dict_type,list_class,status) SELECT 1,'兼任','PART_TIME','sys_org_appointment_type','primary',1 WHERE NOT EXISTS(SELECT 1 FROM sys_dict_data WHERE dict_type='sys_org_appointment_type' AND dict_value='PART_TIME');
INSERT INTO sys_org(parent_id,org_code,org_name,org_type,path,depth) SELECT 0,'ROOT','总部','COMPANY','/',1 WHERE NOT EXISTS(SELECT 1 FROM sys_org WHERE org_code='ROOT');
UPDATE sys_org SET path=CONCAT('/',id,'/') WHERE org_code='ROOT' AND path='/';
INSERT INTO sys_org_post(org_id,post_code,post_name,post_type) SELECT id,'LEADER','机构负责人','LEADER' FROM sys_org o WHERE org_code='ROOT' AND NOT EXISTS(SELECT 1 FROM sys_org_post p WHERE p.org_id=o.id AND p.post_code='LEADER');
INSERT INTO sys_menu(parent_id,menu_name,path,component,perms,icon,menu_type,sort,visible,status) SELECT id,'机构管理','org','system/org/index','system:org:list','tree-table',1,6,1,1 FROM sys_menu WHERE path='/system' AND menu_type=0 AND deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.component='system/org/index') LIMIT 1;
INSERT INTO sys_menu(parent_id,menu_name,path,component,perms,icon,menu_type,sort,visible,status) SELECT id,'岗位职称','org-post','system/org-post/index','system:org:post:list','tree-table',1,7,1,1 FROM sys_menu WHERE path='/system' AND menu_type=0 AND deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.component='system/org-post/index') LIMIT 1;
INSERT INTO sys_menu(parent_id,menu_name,perms,menu_type,sort,visible,status) SELECT id,'机构查询','system:org:query',2,0,0,1 FROM sys_menu WHERE component='system/org/index' AND deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.perms='system:org:query') LIMIT 1;
INSERT INTO sys_menu(parent_id,menu_name,perms,menu_type,sort,visible,status) SELECT id,'新增机构','system:org:add',2,0,0,1 FROM sys_menu WHERE component='system/org/index' AND deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.perms='system:org:add') LIMIT 1;
INSERT INTO sys_menu(parent_id,menu_name,perms,menu_type,sort,visible,status) SELECT id,'修改机构','system:org:edit',2,0,0,1 FROM sys_menu WHERE component='system/org/index' AND deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.perms='system:org:edit') LIMIT 1;
INSERT INTO sys_menu(parent_id,menu_name,perms,menu_type,sort,visible,status) SELECT id,'删除机构','system:org:remove',2,0,0,1 FROM sys_menu WHERE component='system/org/index' AND deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.perms='system:org:remove') LIMIT 1;
INSERT INTO sys_menu(parent_id,menu_name,perms,menu_type,sort,visible,status) SELECT id,'管理全部机构','system:org:manageAll',2,0,0,1 FROM sys_menu WHERE component='system/org/index' AND deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.perms='system:org:manageAll') LIMIT 1;
INSERT INTO sys_menu(parent_id,menu_name,perms,menu_type,sort,visible,status) SELECT id,'任职查询','system:org:member:list',2,0,0,1 FROM sys_menu WHERE component='system/org/index' AND deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.perms='system:org:member:list') LIMIT 1;
INSERT INTO sys_menu(parent_id,menu_name,perms,menu_type,sort,visible,status) SELECT id,'新增任职','system:org:member:add',2,0,0,1 FROM sys_menu WHERE component='system/org/index' AND deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.perms='system:org:member:add') LIMIT 1;
INSERT INTO sys_menu(parent_id,menu_name,perms,menu_type,sort,visible,status) SELECT id,'修改任职','system:org:member:edit',2,0,0,1 FROM sys_menu WHERE component='system/org/index' AND deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.perms='system:org:member:edit') LIMIT 1;
INSERT INTO sys_menu(parent_id,menu_name,perms,menu_type,sort,visible,status) SELECT id,'删除任职','system:org:member:remove',2,0,0,1 FROM sys_menu WHERE component='system/org/index' AND deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.perms='system:org:member:remove') LIMIT 1;
INSERT INTO sys_menu(parent_id,menu_name,perms,menu_type,sort,visible,status) SELECT id,'新增岗位','system:org:post:add',2,0,0,1 FROM sys_menu WHERE component='system/org-post/index' AND deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.perms='system:org:post:add') LIMIT 1;
INSERT INTO sys_menu(parent_id,menu_name,perms,menu_type,sort,visible,status) SELECT id,'修改岗位','system:org:post:edit',2,0,0,1 FROM sys_menu WHERE component='system/org-post/index' AND deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.perms='system:org:post:edit') LIMIT 1;
INSERT INTO sys_menu(parent_id,menu_name,perms,menu_type,sort,visible,status) SELECT id,'删除岗位','system:org:post:remove',2,0,0,1 FROM sys_menu WHERE component='system/org-post/index' AND deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.perms='system:org:post:remove') LIMIT 1;
INSERT INTO sys_role_menu(role_id,menu_id) SELECT 1,id FROM sys_menu m WHERE perms LIKE 'system:org:%' AND deleted=0 AND NOT EXISTS(SELECT 1 FROM sys_role_menu rm WHERE rm.role_id=1 AND rm.menu_id=m.id);

-- Mark complete only after all statements succeed; failed installations can retry.
INSERT INTO sys_org_schema_version(version) SELECT 1 WHERE NOT EXISTS(SELECT 1 FROM sys_org_schema_version WHERE version=1);
