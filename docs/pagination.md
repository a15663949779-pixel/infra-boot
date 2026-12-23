# 系统分页约定

所有管理列表使用 `PageQuery` 接收分页参数，返回 `Result<PageResult<T>>`。本次不需要数据库结构变更；前后端须一起更新，开发环境重启后端后再使用新页面。

## 接口范围

| 接口 | 列表 |
|---|---|
| GET /api/system/user | 用户 |
| GET /api/system/role | 角色 |
| GET /api/system/dict/type/list | 字典类型 |
| GET /api/system/dict/data/list | 字典数据，必传 dictType |
| GET /api/system/operlog/list | 操作日志 |
| GET /api/system/file/list | 文件，保留现有权限限制 |
| GET /api/system/file/cleanup/logs | 文件清理日志，保留现有权限限制 |

菜单/权限树、角色下拉全量选项、按类型获取字典选项不分页，保证树结构与选项完整。

## 请求与响应

- `pageNum` 默认 1，无效的非正数回退到 1。
- `pageSize` 默认 10，无效的非正数回退到 10；最大 100。
- 超出最后一页时回退到第一页；无记录时返回第一页和空数组。
- `orderBy` 可选，只允许当前列表的排序键白名单；不支持的键返回业务码 400。
- `isAsc` 默认 false；传 true 为升序。
- 原有业务筛选字段继续保留。操作日志 beginTime/endTime 为 YYYY-MM-DD，文件时间筛选为 YYYY-MM-DD HH:mm:ss。

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "total": 25,
    "list": [],
    "pageNum": 2,
    "pageSize": 10
  }
}
```

上例的 list 省略实际记录。分页总数与数据都由数据库计算，不在前端切分全部数据。

## 排序白名单

| 列表 | orderBy |
|---|---|
| 用户 | id、username、phone、status、createTime |
| 角色 | id、roleName、roleKey、sort、createTime |
| 字典类型 | dictId、dictName、dictType、createTime |
| 字典数据 | dictCode、dictSort、dictLabel、createTime |
| 操作日志 | id、operTime、costTime、operName、status |
| 文件 | fileId、originalName、fileSize、createTime |
| 清理日志 | logId、createTime、executionTime、status |

服务端用固定映射将键转换为列名，禁止将请求文本直接作为 SQL 排序表达式。默认排序含唯一 ID，减少创建时间或排序号相同造成的跨页重复。

## 前端与兼容性

字典类型、字典数据、操作日志响应由 `records` 改为 `list`，文件及清理日志 API 同步采用该格式。外部调用方需一起调整。

页面统一使用 Pagination 组件：修改每页条数回到第一页，搜索回到第一页，接收服务端校正后的页码。删除当前末页数据后，重新查询并按服务端响应更新分页位置。

## 验证

`SystemPaginationIntegrationTest` 用独立 H2 内存数据库执行真实 MyBatis-Plus 分页 SQL，并通过 MockMvc 验证七类接口的参数绑定、总数、第二页、数量上限、越界、空结果、删除末页、筛选和排序校验。安全回归测试继续保留。
