# VS Code后端启动与DevTools

本机工具位于项目`.local-tools`，脚本仅设置当前进程环境，不修改系统Java/Maven配置。Java调试扩展`vscjava.vscode-java-debug`已安装。

## 启动前

- 在VS Code中打开`D:\pyrep\zxjx`目录，等待Java项目导入完成。
- 确认48080未被旧后端占用。停止已有容器需用户授权，启动脚本不会自动停止其他进程。
- 当前源码对应的增量SQL须先应用到获准的业务库。除成本基础外，客户模块涉及`db/project_phase2_customer_migration_20260922.sql`及`db/project_phase2_project_customer_migration_20260922.sql`，顺序为客户档案→项目关联；共享库执行需独立授权。结构迁移完成后再Refresh或启动新源码，避免项目查询缺少customer_id字段。启动脚本不自动迁移、不清库。
- `local,hostdev`连接本机已有容器：MySQL13306、Redis16380、pgvector15433；沿用local配置的凭据。首次依赖准备命令为`powershell -NoProfile -File .\script\backend-dev.ps1 -Action Prepare`。

## 一键启动

打开“运行和调试”，选择“后端：本地热更新（终端日志）”，按F5。预启动任务会先增量编译，成功后通过Java调试器运行入口，日志显示在VS Code集成终端。使用调试工具栏停止本次进程。

## 终端启动

在VS Code PowerShell终端中执行：

```powershell
Set-Location D:\pyrep\zxjx
.\script\backend-dev.ps1 -Action Start
```

日志保留在前台，Ctrl+C停止。不要同时运行终端启动和F5启动。脚本先编译server、project-biz及其上游模块，再解析依赖、生成`target/dev-classpath.jar`并以短命令启动Java，避免Windows命令行长度限制（CreateProcess error=206）。编译失败时不启动，防止直接运行上次遗留的项目模块class。

## 热更新

保存修改后按Ctrl+Shift+B，或在第二个终端执行：

```powershell
.\script\backend-dev.ps1 -Action Refresh
```

编译成功才更新`.reloadtrigger`，DevTools随后重启应用上下文；编译失败不发出重启通知。请在启动终端确认新的启动成功日志。DevTools是自动重启机制，不承诺任意代码修改都能无重启替换。

F5使用VS Code导入的工作区模块类路径；终端启动的classpath JAR显式加载project-api/project-biz及server编译目录，因此当前项目模块修改不读取旧jar。修改其他依赖模块或pom依赖后，先停止应用，重新Prepare再启动。数据库结构更改仍须独立迁移。

若VS Code停在“Activating Extensions”，先核对Java扩展日志；本机已通过`.vscode/settings.json`的`java.configuration.runtimes`指定便携JDK8。修改后执行命令面板`Developer: Reload Window`，等待Java导入完成再F5。启动配置中的`javaExec`只负责运行应用，不能替代扩展的项目JDK配置。

类路径回归检查（不启动应用）：`powershell -NoProfile -File .\script\tests\verify-backend-dev-classpath.ps1`，需先有Start生成的依赖清单。

普通Maven构建不启用`devtools` profile；生产可执行jar默认排除DevTools。开发配置没有开启远程DevTools。

参考：[Spring Boot 2.7 DevTools](https://docs.spring.io/spring-boot/docs/2.7.x/reference/html/using.html#using.devtools)、[VS Code Java调试](https://code.visualstudio.com/docs/java/java-debugging)。

## 客户模块菜单与页面

客户源码入口为PC `/project/customer`，菜单组件为`project/customer/index`。结构迁移只准备客户档案和项目关联字段，不会自动增加菜单；页面与接口就绪后还需执行`db/project_phase2_customer_permission_migration_20260922.sql`。该脚本只增加客户菜单和新增/编辑权限定义，不给角色或租户套餐自动授权。

增加菜单后，重新登录以获取最新菜单和权限。普通角色由现有权限管理配置客户查看、新增、编辑；客户详情中的经营汇总不另设财务权限，所属项目仍受项目数据范围限制。

PC源码由5173的Vite自动更新；后端增加客户统计接口后仍需在当前VS Code执行上面的Refresh命令，并在原启动终端确认DevTools重新启动成功。后端重启与前端菜单获取是两个步骤。

## 维修普通工费模块

2026-09-23已在备份后应用`db/project_phase2_repair_labor_migration_20260923.sql`和`db/project_phase2_repair_labor_permission_migration_20260923.sql`。新增录入权限为`project:repair-labor:create`，普通角色沿权限管理分配，不自动授权。

在当前VS Code终端运行`.\script\backend-dev.ps1 -Action Refresh`，确认原启动终端出现启动成功日志。PC在项目档案中查看维修项目，详情包含普通工费记录、累计及新增入口；加工项目不显示该区域。

H5使用`mobile-uni`，通过VS Code“终端→运行任务→前端：uni-app H5热更新（5175）”启动，直连48080，不经过代理。2026-10-21用户确认旧`mobile-h5`弃用，后续只维护uni-app H5和微信小程序。也可在VS Code PowerShell终端运行：

```powershell
$env:VITE_API_BASE_URL='http://127.0.0.1:48080/admin-api'
Set-Location D:\pyrep\zxjx\mobile-uni
npm run dev:h5 -- --host 127.0.0.1 --port 5175 --strictPort
```

待手验：新增维修直接开始；分别录入今天100和未来日期200，普通工费及实际成本累计300；昨天日期拒绝、重复点击不重复。已有已提交初验的项目显示全项目锁定。首次初验提交端的并发联动由PH2-022验证，最新开发及验证状态以任务表为准。

## 初验与首批锁费手动验收

PH2-020～022复用原菜单与权限，不需要新增菜单或数据库字段。源码更新后，先在当前VS Code执行上述Refresh，并在原终端确认启动成功；PC由5173热更新，H5按上述5175任务启动。自动测试不代表运行中的后端已加载新代码。

1. 加工项目：末道报满数量后仍须点击完成；成功后查看已提交的整项目初验单及来源工序。重试完成不得新建第二张初验。完成请求失败时，页面应保留错误提示，不能先显示已完成。
2. 维修项目：项目数量100，先记录普通工费，再提交10件初验。尚未质检处理时，项目已进入验收中，普通工费区域显示全项目锁定并禁止新增；继续提交20件须有另一初验单号，剩余可申请70件。
3. 已提交初验的取消或不合格状态不能解除普通工费锁；返工仍使用返工记录入口。返工费用日期及授权更正属于PH2-023，不以普通工费锁定替代该任务。
4. 不具备原入口权限或项目数据范围的账号应被拒绝；失败后保留表单输入，重复提交不重复建单或计费。

使用专门的验收项目核对上述流程；这组新规则不包含历史数据清理、归并或回填。
