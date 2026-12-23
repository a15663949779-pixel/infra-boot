# 机构、岗位和任职

机构功能由独立 `organization` 模块提供；`admin` 装配模块，`system` 不依赖机构模块。RBAC 通过 `RoleGrantSource` 合并领域授予的角色，通过 `ReferenceGuard` 保护跨模块引用。机构服务经 `OrgIdentityPort` 调用身份、授权与字典能力，系统适配器负责连接既有实现。

## 数据与职责

| 表 | 职责与约束 |
| --- | --- |
| sys_org | 多根机构树；父节点、含自身的路径、深度；编码唯一；乐观版本、审计人与时间、逻辑删除 |
| sys_org_post | 机构内的岗位职称，例如“技术负责人”；机构内编码唯一；岗位类别来自字典 |
| sys_org_member | 用户任职；一人可兼任多个岗位；用户与岗位唯一；复合外键保证岗位属于所选机构 |
| sys_org_post_role | 岗位与现有 RBAC 角色的多对多关系；禁止绑定超级管理员角色 |
| sys_org_primary | 每用户一个主职；复合外键确保主职属于该用户；撤销主职时自动选择其余启用任职 |
| sys_org_guard | 事务内行锁，串行化组织写入及身份、字典引用修改，避免跨节点并发形成循环或悬空引用 |
| sys_org_schema_version | 记录成功应用的机构迁移版本，避免重启时重复播种覆盖管理员配置 |

职称是岗位名称，不是 RBAC 角色。例如“研发中心负责人”是一个岗位，可以关联“项目审批人”等角色。任职不复制角色到 `sys_user_role`，人员兼岗不会覆盖直接授权，离岗不会误删直接授权。

机构树最多 16 层。移动节点时在同一事务中批量更新整个子树的路径、深度及版本；禁止循环移动。普通属性修改只更新当前节点，保留后代的版本。编辑、删除必须携带版本，过期返回业务码 409。编码在逻辑删除后保留，不允许复用，便于历史审计。

## 字典

- `sys_org_type`：COMPANY 公司、DEPARTMENT 部门、TEAM 团队。
- `sys_org_post_type`：LEADER 负责人、DEPUTY 副负责人、MEMBER 成员、EXPERT 专家。
- `sys_org_appointment_type`：FULL_TIME 全职、PART_TIME 兼任。
- 状态继续使用 `sys_normal_disable`。

负责人管理范围由 LEADER 类别识别，显示名称可以修改。保存时校验字典类型、字典项均启用。已被使用的类型或值不允许改码、停用、删除；显示名称和标签可以修改。建议业务系统保留这些代码的语义。

## 权限

仍需 RBAC 的功能权限。用户 ID 1 或具备 `system:org:manageAll` 的用户可以管理全部机构；其他操作者只能管理其有效负责人任职对应的机构及后代。普通任职人员只能查看自身机构，树显示其上级作为定位上下文。上下文节点不授予其他分支数据权限。

岗位角色生效需要：任职启用、岗位启用、机构和所有祖先启用，以及 RBAC 角色启用。现有鉴权每次请求重新加载，因此撤销任职、停用上级或解绑角色会在后续请求失效。前端保存后刷新用户菜单上下文。

新旧岗位角色和目标用户都校验授权边界；停用的任职绑定仍参与“不能操作更高权限用户”的判断。用户有任职时禁止直接删除，角色有岗位绑定时禁止直接删除。机构有下级或岗位、岗位有任职时禁止删除，需显式解除关联。

显式切换主职时，还需拥有原主职所属机构的管理范围，防止局部负责人改动其他机构的主职。停用、删除主职后的自动回退保持原有行为。

用户、岗位或上级已停用时，仍允许将原有任职改为停用以保留记录；此时用户、岗位、机构必须全部保持不变，并继续校验原有授权边界。新增、转岗和重新启用仍需检查所有关联对象均启用。

机构数据范围只应用于机构模块，本次没有擅自改变其他业务模块的数据范围。

## 接口

统一前缀 `/api/system/org`：

| 接口 | 用途 |
| --- | --- |
| GET /tree | 当前用户可见机构树，含 manageable、selectable 及 children |
| GET、POST、PUT / | 机构分页与新增、修改 |
| DELETE /{id}?version=n | 机构删除 |
| GET、POST、PUT /posts | 岗位分页与新增、修改 |
| DELETE /posts/{id}?version=n | 岗位删除 |
| GET、POST、PUT /members | 任职分页与新增、修改 |
| DELETE /members/{id}?version=n | 任职撤销 |
| GET /post-options | 任职编辑使用的机构内岗位分页选项 |
| GET /users | 用户分页选项，仅输出 ID、姓名、用户名 |
| GET /roles | 当前操作者可授予的岗位角色选项 |

列表复用 `PageQuery`、`PageResult`，默认 pageNum=1、pageSize=10，上限100，页码越界返回第一页。支持 orgId、keyword、status、type、includeDescendants；排序固定按顺序与 ID，避免翻页重叠。

岗位分页后批量加载角色及任职人数，避免逐行查询。全机构管理路径下，10 条和 100 条岗位列表均为 4 次 SELECT；指定机构增加一次定位查询，不随分页条数增加查询次数。

保存请求使用 `OrgCommand`：通用字段 id、version、name、code、type、status、sort、remark；机构使用 parentId、phone、email，岗位使用 orgId、roleIds，任职使用 orgId、userId、postId、primary。更新任职不能更换用户。

## 前端复用

菜单位于系统管理下的“机构管理”“岗位职称”，分别映射 `system/org/index` 与 `system/org-post/index`。列表、筛选、表单使用既有页面容器、Element Plus、DictTag 和 Pagination，适配亮色、暗色与窄屏。

```vue
<OrgTree v-model="orgId" @select="reloadList" />
<OrgTreeSelect v-model="form.orgId" only-manageable />
```

`OrgTree` 支持远程加载或传入 data、名称/编码过滤、只选可管理节点、disabledIds、复选与 checkedKeys、自定义节点插槽、错误重试；通过组件 ref 调用 reload、setCurrentKey、getCheckedKeys。

`OrgTreeSelect` 支持 data、onlyManageable、excludeId（禁选整个子树）、allowRoot，供上级机构选择和人员归属选择使用。

## 初始化与升级

首次升级时自动执行 UTF-8 编码的幂等增量脚本 `organization/src/main/resources/db/organization.sql`，同内容也提供在 `sql/migrations/20261020_organization.sql`。脚本仅新增机构表、字典和菜单，预置“总部”及“机构负责人”岗位，不默认指派任何人员或业务角色。多实例通过 MySQL 命名锁协调初始化。

脚本全部成功后在 `sys_org_schema_version` 登记版本 1。后续启动跳过已应用脚本；种子存在性检查也包含软删除记录，避免管理员已删除的默认菜单或字典被重新创建。

已有环境需要已有 RBAC 和字典表；全新环境先按 README 安装基础 SQL，再启动服务。迁移账号需要 CREATE、ALTER、INDEX、REFERENCES 和数据读写权限，生产环境可由发布流程提前执行增量脚本。无需重新运行含 DROP TABLE 的基础脚本。

## 验证

集成测试使用独立 H2 数据库和真实事务，覆盖幂等初始化、中文种子、子树移动和循环防护、最大层级、并发版本、分页、任职归属、主职切换、上级停用失效、可见和管理范围、角色越权回滚、引用保护等。另在实际 MySQL 上验证初始化、RBAC、菜单、机构/岗位 CRUD 和浏览器页面。

组织写操作使用单行事务锁，适合后台管理低频写入；高频组织批量同步场景应另行设计导入任务和分批执行机制。
