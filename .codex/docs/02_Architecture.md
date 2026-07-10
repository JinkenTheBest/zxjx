# 02 系统架构设计

## 2.1 总体架构

系统采用前后端分离架构。

```text
PC 管理后台 web-admin
        ↓ REST API
后端服务 backend
        ↓
MySQL / Redis / 文件存储
        ↑ REST API
手机 H5 mobile-h5
```

PC 后台负责管理类操作；手机 H5 负责现场高频操作。两者共享同一个后端 API。

## 2.2 前后端职责边界

后端负责：

- 登录认证
- 权限校验
- 数据权限过滤
- 业务状态机
- 审批流程
- 申请单版本
- 报表统计
- 文件上传
- 操作日志

前端负责：

- 页面展示
- 表单输入
- 路由控制
- 菜单渲染
- 接口调用
- 本地 UI 状态

重要规则：

- 前端可以隐藏按钮，但不能作为权限依据。
- 所有权限判断必须在后端再次校验。
- 前端不能直接构造越权查询条件。
- 后端返回的数据必须已经过数据权限过滤。

## 2.3 推荐模块划分

后端模块：

```text
common      公共返回、异常、工具、基础枚举
system      部门、用户、角色、权限、数据权限
project     项目管理
process     工序模板、项目工序
report      报工
apply       领料申请、费用申请、申请单版本
approval    系统内审批流
dashboard   报表看板
file        附件上传
```

前端 PC 模块：

```text
login
layout
dashboard
project
process
report
apply
approval
system
file
```

手机 H5 模块：

```text
login
home
my-process
work-report
apply
approval
profile
```

## 2.4 登录认证

第一版使用账号密码登录 + JWT。

```text
POST /api/auth/login
  ↓
返回 accessToken、用户信息、菜单权限、按钮权限
  ↓
前端保存 token
  ↓
后续请求 Header 携带 Authorization: Bearer <token>
```

Token 中至少包含：

- userId
- deptId
- roleId
- username
- expireAt

后端每次请求从 token 解析当前用户，并根据数据库状态二次校验用户是否启用。

## 2.5 菜单和按钮权限

登录成功后，后端返回当前用户的菜单树和按钮权限码。

前端只根据返回结果渲染菜单和按钮。按钮隐藏只是体验，后端 Controller 仍需通过权限注解或权限服务校验。

权限码建议：

```text
project:list
project:create
project:update
project:assign
project:delete
process:list
process:update
report:create
apply:create
apply:submit
approval:approve
approval:reject
dashboard:view
```

## 2.6 数据权限

菜单权限解决“能不能进页面”，数据权限解决“能看到哪些数据”。

数据范围：

```text
ALL        全部数据
DEPT_TREE  本部门及下级部门
DEPT       本部门
ASSIGNED   分配给我的
SELF       我创建/我提交/我负责
NONE       不可见
```

数据权限不建议用角色-部门 N:N。第一版使用 `sys_role_data_scope` 表维护每个角色对每类资源的范围。

## 2.7 部署架构

推荐 Docker Compose：

```text
nginx
  - /admin -> web-admin 静态资源
  - /m -> mobile-h5 静态资源
  - /api -> backend
backend
mysql
redis，可选
minio，可选
```

第一版可以将文件上传到服务器本地目录：

```text
/data/repair-system/uploads
```

后续再替换为 MinIO 或 OSS。

## 2.8 性能预期

100 人使用规模不大，重点不是高并发，而是稳定性和权限正确性。

建议：

- 列表接口必须分页。
- 常用查询字段建索引。
- 文件上传限制大小。
- 报表先用实时 SQL 聚合，后续数据量大再做统计表。
- 日志表定期归档。
