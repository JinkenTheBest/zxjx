# PH2-035 首次库存初始化精度及权限迁移

任务：`docs/PHASE2_DEVELOPMENT_TASKS.md#ph2-035`。计划：`docs/superpowers/plans/2026-10-26-ph2-035-stock-initialization.md`。脚本及本机隔离验证通过后，已按用户独立授权应用本机共享库；实际执行记录见文末，不代表应用页面或整包验收。

## 执行顺序和范围

完整备份已授权目标数据库后，以MySQL 8批处理依次执行：

1. `db/project_phase2_stock_initialization_precision_20261026.sql`
2. `db/project_phase2_stock_initialization_permission_20261026.sql`
3. `db/project_phase2_stock_initialization_grant_20261026.sql`

必须指定数据库，禁止`mysql --force`，任一步失败立即停止，不继续下一个脚本。031三表迁移授权不代替本次共享ALTER或权限写入授权。

精度脚本只扩展`project_stock_ledger.unit_price`为`DECIMAL(24,8)`、`amount`为`DECIMAL(42,12)`，保留非空、默认0、原注释、原列顺序、索引及旧值。两列均通过前置检查后才执行ALTER；只接受原18,2或目标精度，其他类型、可空、默认值或生成属性显式拒绝。完整乘积保留12位，最终展示/入账汇总后四舍五入2位由业务层负责。脚本不回填旧批次、不改数量或成本。

权限定义只新增仓库菜单下类型3的`project:stock-initialization:create`按钮。定向授权只追加租户166角色186/191/193/194及套餐111，不自动补其他权限。项目/仓库父菜单及原授权须已存在且有效；缺失或重复时拒绝。权限冲突先按既有排序规则检出，再精确核对原码，大小写或尾空格不符不得当作兼容、覆盖或另建重复项。原菜单、角色、其他套餐及关联保持不变，重复执行不更新审计字段。

## 失败与恢复

三个脚本使用独立命名锁、中文失败节点及非零退出。菜单和授权在事务内执行，异常回滚。MySQL DDL会隐式提交，不能声称精度ALTER可由ROLLBACK撤销；失败后先只读核验实际结构与备份，不自动降精度或恢复旧数据。兼容的目标精度可安全重跑；权限冲突不得通过覆盖现有菜单或撤销旧关联自行解决。

## 本机隔离验证

```powershell
python -B .planning/ph2-035-initialization-20261026/migration/verify-migration.py --evidence green-evidence.json
```

测试固定本机Docker Desktop、容器`ph2-035-initialization-mysql-20261026`，标签`codex.task=PH2-035`、`purpose=stock-initialization-test`，仅监听`127.0.0.1:13338`。使用已有`mysql:8.0`镜像、不拉取，不挂载宿主目录；专属合成测试采用root空密码。只有该容器中的`ph2_035_initialization_migration`会被重建，后端专用`ph2_035_initialization_business`及共享库均不触碰。

旧菜单结构与人工角色来自既有035定向授权夹具，流水使用本包固定18,2旧结构和合成原值。验证首次及幂等、逐列旧值保持、8位单价与12位完整乘积/极值、精度/权限/角色/套餐冲突拒绝、事务不写旧记录和精确授权集合。数值扩精度增加尾零时按Decimal精确值比较，其余原列按字节比较，不用Hash。红测`red-evidence.json`记录原结构和授权不满足三项要求。

迁移测试不证明初始化应用服务、页面权限、真实账号、FIFO、成本记账或生产发布。实际运行结果以证据JSON及协调复核记录为准。

2026-10-26宿主MySQL 8.0.46执行记录：初始红测0过3败；第一轮因测试快照对DECIMAL直接HEX编码而在迁移前停止，失败证据保留；修正为HEX(CAST AS BINARY)并补回滚、同连接解锁及缺前置后第二轮92项通过。独立复审发现权限码大小写边界后，真实红测1过2败复现；限定修订后最终完整106项断言通过、0失败、进程退出0，见`.planning/ph2-035-initialization-20261026/migration/green-final-evidence.json`。原`green-1-evidence.json`、`green-2-evidence.json`、`case-red-evidence.json`均保留，不以旧通过覆盖修订前漏洞。

## 本机共享执行记录

2026-10-26用户明确允许后端审核通过后备份执行。协调核对后端106/106、PC43/43、SQL独立106项及执行器15项既有通过证据后，于13:17:25～13:18:00运行`.planning/ph2-035-initialization-20261026/shared/apply-shared-migration.py --apply`，进程退出0。

目标仅本机Docker Desktop的`yudao-mysql / ruoyi-vue-pro`。完整备份为`.local-backups/ruoyi-vue-pro-before-ph2-035-init-20261026131730670318.sql`，11,879,535字节、末尾完成标记有效；187表、19,983旧行在备份期间保持稳定。精度、菜单定义、定向授权每阶段均通过全库逐值白名单核验；旧数量、金额数值及非授权字段保持，新增一个按钮、四角色关联及套餐111末尾追加。日志为`.planning/ph2-035-initialization-20261026/shared/shared-apply-20261026131725522248.log`，独立限定审核通过。

迁移后协调只读确认`unit_price decimal(24,8)`、`amount decimal(42,12)`，租户166角色186/191/193/194各一条初始化授权，套餐111包含该权限，初始化批次数量仍为0。用户自行Refresh后13:24:43启动完成；当前账号的真实入口、数值校验、取消及已有库存拒绝已限定联验，所选库存及流水/批次/确认记录数量保持。未录入真实或测试初始库存，未操作服务，未做备份恢复演练；成功新增、多角色及完整UI仍待真实资料手验。
