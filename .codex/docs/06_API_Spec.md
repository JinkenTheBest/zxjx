# 06 API 设计规范

## 6.1 通用规范

API 前缀：

```text
/api
```

统一返回：

```json
{
  "code": 0,
  "message": "ok",
  "data": {}
}
```

分页返回：

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "records": [],
    "total": 100,
    "pageNo": 1,
    "pageSize": 20
  }
}
```

HTTP Header：

```text
Authorization: Bearer <accessToken>
```

## 6.2 认证接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | /api/auth/login | 登录 |
| POST | /api/auth/logout | 退出 |
| GET | /api/auth/me | 当前用户信息 |
| GET | /api/auth/menus | 当前用户菜单 |

## 6.3 系统管理接口

### 部门

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | /api/system/depts/tree | 部门树 |
| POST | /api/system/depts | 新增部门 |
| PUT | /api/system/depts/{id} | 修改部门 |
| DELETE | /api/system/depts/{id} | 删除部门 |

### 用户

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | /api/system/users | 用户分页 |
| POST | /api/system/users | 新增用户 |
| PUT | /api/system/users/{id} | 修改用户 |
| PUT | /api/system/users/{id}/status | 启停用户 |
| POST | /api/system/users/{id}/reset-password | 重置密码 |

### 角色权限

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | /api/system/roles | 角色列表 |
| POST | /api/system/roles | 新增角色 |
| PUT | /api/system/roles/{id} | 修改角色 |
| PUT | /api/system/roles/{id}/permissions | 设置角色权限 |
| PUT | /api/system/roles/{id}/data-scopes | 设置角色数据权限 |
| GET | /api/system/permissions/tree | 权限树 |

## 6.4 项目接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | /api/projects | 项目分页，必须数据权限过滤 |
| POST | /api/projects | 新增项目 |
| GET | /api/projects/{id} | 项目详情 |
| PUT | /api/projects/{id} | 修改项目 |
| POST | /api/projects/{id}/assign | 分配项目主部门和负责人 |
| POST | /api/projects/{id}/start | 项目开工 |
| POST | /api/projects/{id}/finish | 项目完工 |
| POST | /api/projects/{id}/close | 项目关闭 |
| GET | /api/projects/{id}/processes | 项目工序列表 |

新增项目请求示例：

```json
{
  "projectName": "液压支架维修",
  "projectType": "REPAIR",
  "customerName": "某煤矿",
  "businessUserId": 12,
  "ownerDeptId": 3,
  "ownerUserId": 21,
  "projectContent": "液压支架拆解、检测、维修、试验",
  "plannedFinishDate": "2026-07-30"
}
```

## 6.5 工序接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | /api/process-templates | 工序模板列表 |
| POST | /api/process-templates | 新增模板 |
| PUT | /api/process-templates/{id} | 修改模板 |
| POST | /api/projects/{projectId}/processes/from-template | 按模板生成项目工序 |
| POST | /api/projects/{projectId}/processes | 手动新增工序 |
| PUT | /api/project-processes/{id} | 修改项目工序 |
| POST | /api/project-processes/{id}/assign | 分配工序 |
| POST | /api/project-processes/{id}/start | 工序开工 |
| POST | /api/project-processes/{id}/finish | 工序完工 |

## 6.6 报工接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | /api/work-reports | 报工列表 |
| POST | /api/work-reports | 新增报工 |
| GET | /api/work-reports/{id} | 报工详情 |
| PUT | /api/work-reports/{id} | 修改报工，仅限未锁定 |
| POST | /api/work-reports/{id}/revoke | 撤销报工 |

手机端常用：

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | /api/mobile/my-processes | 我的工序 |
| POST | /api/mobile/work-reports | 手机报工 |

## 6.7 申请单接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | /api/applies | 申请单分页 |
| POST | /api/applies | 创建申请单草稿 |
| GET | /api/applies/{id} | 申请单详情 |
| PUT | /api/applies/{id} | 修改草稿或驳回单 |
| POST | /api/applies/{id}/submit | 提交审批 |
| POST | /api/applies/{id}/change | 变更生成新版本 |
| POST | /api/applies/{id}/cancel | 取消申请 |
| POST | /api/applies/{id}/confirm | 采购/财务确认 |
| GET | /api/applies/{id}/versions | 版本链 |

## 6.8 审批接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | /api/approval/tasks/my | 我的待办 |
| GET | /api/approval/tasks/done | 我的已办 |
| POST | /api/approval/tasks/{taskId}/approve | 审批通过 |
| POST | /api/approval/tasks/{taskId}/reject | 审批驳回 |
| GET | /api/approval/instances/{id}/history | 审批历史 |

审批通过请求：

```json
{
  "comment": "同意"
}
```

审批驳回请求：

```json
{
  "comment": "材料数量需重新核对"
}
```

## 6.9 报表接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | /api/dashboard/overview | 首页概览 |
| GET | /api/dashboard/project-progress | 项目进度 |
| GET | /api/dashboard/work-hours | 工时统计 |
| GET | /api/dashboard/material | 领料统计 |
| GET | /api/dashboard/expense | 费用统计 |
| GET | /api/dashboard/overdue-projects | 逾期项目 |

## 6.10 文件接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | /api/files/upload | 上传文件 |
| GET | /api/files/{id} | 文件信息 |
| DELETE | /api/files/{id} | 删除附件 |

文件上传成功返回：

```json
{
  "id": 1001,
  "fileName": "现场照片.jpg",
  "fileUrl": "/uploads/2026/06/xxx.jpg",
  "mimeType": "image/jpeg",
  "fileSize": 123456
}
```
