# PH2-002 二期增量结构与权限脚本组织

任务状态唯一来源为[二期任务表](../docs/PHASE2_DEVELOPMENT_TASKS.md)。本文件是部署组织说明，不代表其他模块已实现或获准发布。

## 现有线上库升级：先确认数据库基线

在客户端选中实际线上业务库，运行[只读预检](project_phase2_production_preflight.sql)，导出全部结果集。预检不读取业务行，不修改数据库。若有迁移记录，可同时提供已执行的脚本名。

本轮交付：[一期线上库 → 二期单文件升级 SQL](project_phase2_production_upgrade_20261112.sql)。按用户提供的 `ruoyi-vue-pro`、MySQL 8.4.11、64 张一期项目表及旧仓结果编排。仅对该基线使用，已有部分二期迁移时须重新核对，不能整份重跑。

备份并暂停业务写入后，显式选中目标库，用 MySQL 客户端批处理执行（文件含 `DELIMITER`，不要用 `--force`）。记录完整输出，检查结束标记；若中途报错，保留现场并核对已生效步骤。文件不调用初始化、回退或本机授权脚本。

按已确认规则把原 `default` 仓映射至同租户物料库，保留数量、金额、单据关联和无实体目标仓的历史外协记录。脚本不补造历史批次，输出正余额行数；如果存在正余额且无可用批次，上线前要核对实际库存批次，否则按批次出库会受限。菜单定义随脚本补齐，已有角色、租户套餐授权不变；新菜单和成本调整审批流程按线上分工配置。

本机无网络、带任务标签的 MySQL 8.4.10 隔离库用一期空结构与合成单据全程演练成功。异常快照在业务 DDL 前停止，9 项升级后断言通过。未连接或修改线上库。

## PH2-095 已升级生产库增量（2026-11-17）

已完成 2026-11-12 二期升级的生产库使用[合并增量 SQL](project_phase2_production_increment_20261117.sql)。备份并暂停业务写入后，选中目标业务库，用支持 DELIMITER 的 MySQL 客户端批处理执行，禁止使用 --force。脚本先检查意见列、角色表、租户 166（zxjx）及角色冲突，再转换审批意见列并规范三类内置角色。已有角色原地更新，保留角色编号及其用户、菜单和流程关联。财务使用 `project_finance`，库管使用 `project_warehouse_keeper`，采购员使用 `project_purchase`。执行后检查角色结果和「PH2-095 生产增量执行完成」。可重复执行，已完成的步骤会跳过。

MySQL 字符集变更会单独提交。脚本报错时先查看已输出的步骤结果，再核对原因后重跑。流程模板的发布、办理人配置和流程绑定仍在应用中完成。

## PH2-097～099 生产结构增量（2026-11-20）

[生产结构 SQL](project_phase2_production_increment_20261120.sql)适用于已完成 11 月 12 日二期结构升级的 MySQL 8.4 业务库。包含采购手填物料字段及入库前允许暂未关联物料、项目毛利率精度扩容、外协最终应付金额和收货快照字段。已执行 11 月 17 日增量且尚未应用这九项结构变更的环境，本次只执行此文件。11 月 17 日的审批意见及内置角色增量仍按原发布说明独立处理。PH2-096 使用现有结构。

发布时先备份目标库并暂停业务写入，明确选中目标库，再用支持 `DELIMITER` 的 MySQL 批处理客户端执行，勿使用 `--force`。执行账号须能创建和清理辅助过程、创建临时表并变更所列结构。脚本先预检二期采购精度、物料唯一键和相关表列，再执行结构变更。核对九个目标列定义和末行「PH2-097/098/099 生产结构增量执行完成」，随后部署对应应用版本。已达到目标定义的列会跳过。MySQL DDL 逐条提交，若中途失败，核对报错和已生效步骤后可重跑同一文件。

已完成 11 月 20 日九项结构变更的环境无需重跑生产结构 SQL，包括已执行过含独立 H5 权限的旧合并版。只应用过旧 H5 独立权限的环境仍需按结构基线判断是否执行本文件。验收菜单结构修复见下节。

2026-11-20 按用户授权将原 PH2-097～099 结构版应用到本机共享开发库 `yudao-mysql/ruoyi-vue-pro`。执行前完整备份至 `.local-backups/ruoyi-vue-pro-before-ph2-097-099-20261120-103904311.sql`，共 17,930,497 字节。第一次预检在业务 DDL 前发现存量毛利率列注释编码差异，结构版调整为原样保留注释，并在隔离 MySQL 8.4 复验 12/12（包含两种 SQL 模式）。本机重试核对九个目标列、五表 89 条历史记录的编号／金额／抽取的快照字段及原毛利率注释，结果一致。本机 H5 权限使用已授权的独立脚本执行。

此前包含 H5 独立权限的合并版在本机无网络 MySQL 8.4 隔离容器验证 4/4，覆盖首次执行、重复执行、H5 菜单冲突和业务结构冲突。该结果保留为旧版验证记录。

当前结构版在本机无网络 MySQL 8.4 隔离容器验证 4/4，覆盖未登记及已登记历史 H5 独立权限两种基线的首次执行与重跑。四次均核对九项结构、五表历史值与原毛利率注释，以及菜单、套餐和角色授权逐行一致。

## PH2-100 价税结构增量（2026-11-20）

[项目价税结构 SQL](project_phase2_tax_amount_migration_20261120.sql)在完整二期结构与上述 11 月 20 日增量之后执行。扩充实际成本、冲销、工费与分摊的精度，加入来源税率及税后结果。旧供应商默认税率值保留，旧表单与列表的对应配置隐藏。有效价税在新建、审核入账或授权更正时产生，旧业务数据不回填。

新库的相关表定义已同步到 `db/schema.sql`。完成二期价税升级的库可重跑本增量，旧二期迁移按各自基线要求执行。使用支持 `DELIMITER` 的客户端，在备份并停写后明确选择获准业务库。检查末行「PH2-100 项目价税结构增量执行完成」再部署应用。共享开发库和生产库应用仍须单独授权。

## PH2-063 验收菜单结构修复（2026-11-20）

H5 与 PC 共用原验收查看权限 `project:acceptance-application:query`。已装库单独执行[验收菜单结构修复 SQL](project_phase2_acceptance_menu_structure_migration_20261120.sql)，把查看、新增和既有处理按钮放在同一个「项目管理」目录下供独立勾选。脚本仅调整既有动作菜单的父级，保留原菜单编号、权限码、状态、套餐和角色授权。初始化库的 [seed.sql](seed.sql) 已同步动作菜单父级。

执行前备份目标库并暂停权限配置写入，选中目标业务库后以支持 `DELIMITER` 的 MySQL 客户端批处理，勿使用 `--force`。先校验项目根、原查看和动作菜单，冲突时回滚并报告原因。成功后记录完成标记和 `changed_parent_rows`，重跑时该值为 0。角色和套餐配置仍沿原方式保存已选菜单及项目根目录。

原查看菜单停用且其下仍挂有启用动作时，迁移在更新前退出，保留查看菜单停用带来的权限限制。已停用的动作可以调整父级，继续保留停用状态。

既有 `process` 和旧库可能存在的 `update` 均保留原权限码，仅有旧 `update` 时，处理接口仍沿用其现行 `process` 权限校验。历史 [H5 独立查看权限脚本](project_phase2_h5_acceptance_query_permission_migration_20261120.sql)及执行记录继续保留，已有历史菜单和授权数据原样保留。

本机无网络 MySQL 8.4 隔离验证 12/12，覆盖四类处理权限基线的首次执行和重跑、三类菜单冲突回滚，以及新库种子。仅查看、仅新增和仅现行处理授权在各自基线按原授权可见，套餐、角色关联与历史停用或删除记录逐行核对通过。

## PH2-095 审批文本字符集（2026-11-11，已应用本机共享库）

脚本：[project_flowable_utf8mb4_migration_20261111.sql](project_flowable_utf8mb4_migration_20261111.sql)。将 Flowable 的 7 张表中 10 个文本及名称列改为 `utf8mb4`，保留原数据。本机执行前已停写并备份，迁移后已逐表核对原值。其它环境须安排备份和停写后单独执行。

2026-11-13 [审批意见字符集独立脚本](project_flowable_comment_utf8mb4_20261113.sql)修复了 `ACT_HI_COMMENT.MESSAGE_` 拒绝含表情符号的审批意见。该列不在 11 月 12 日二期升级范围内。生产部署使用上面的合并增量，保留现有意见、意见正文 BLOB 和其它列。

## PH2-095 业务角色预置（2026-11-16）

[11 月 16 日的角色预置脚本](project_phase2_builtin_roles_20261116.sql)是历史版本。现有库使用上述合并增量规范角色标识。新初始化库的租户 1 由 [seed.sql](seed.sql) 预置相同的三类内置角色。内置类型沿用系统对角色编辑、删除和数据范围调整的限制。

## PH2-034 库存成本调整三表（2026-10-29，已应用本机共享库）

脚本：[project_stock_cost_adjustment_migration_20261029.sql](project_stock_cost_adjustment_migration_20261029.sql)。仅新增调整申请、红蓝计价凭证、受影响领料结果三张表；原批次价格历史和操作日志继续复用，不回填旧数据、不调整价格、不变更权限或流程配置。

固定SQL经双审及协调11项专库验证；共享执行器22项安全测试和协调独验通过后，用户明确允许完整备份再执行。16:40新鲜完整备份`.local-backups/ruoyi-vue-pro-before-ph2-034-stock-cost-20261029164001971410.sql`共11,992,193字节；原188张表、20,348条记录及旧结构逐值保持，仅新增三张空表，85列、11索引和5个CHECK契约通过，宿主实际exit0。执行日志`.planning/ph2-034-stock-cost-20261029/shared/shared-apply-20261029163951634382.log`。

本次未刷新服务、未做恢复演练；流程、接口和页面接入另行开发，UI留用户手验。迁移完成不代表价格红冲业务链已完成或获准生产发布。

## PH2-034 成本调整配置与精确授权（2026-10-29，已应用本机共享库）

已按用户明确确认的角色范围，依次执行`project_stock_cost_adjustment_config_migration_20261029.sql`、`project_stock_cost_adjustment_grant_20261029.sql`。六项权限为查看、发起、草稿修改、提交、仓库核对、财务审核；管理员186全项，采购194前四项，库管191查看/核对，财务188查看/审核，经管193查看，均为租户166，加入套餐111。仅补必要导航，不授予旧业务操作权限。

SQL专库23项、协调关键独验5项、共享执行器安全21项及固定审核通过。18:37完整备份`.local-backups/ruoyi-vue-pro-before-ph2-034-stock-cost-20261029183707649075.sql`共12,001,144字节；root宿主执行器实际退出0。原191表20,349行基线，新增一个待配置对象、六菜单、十五角色关联，套餐111仅追加六菜单；全部其它旧结构和原值保持。日志`.planning/ph2-034-stock-cost-20261029/shared-permissions/shared-permissions-apply-20261029183656785542.log`。

未配置审批流程或办理人，未刷新服务，未做恢复演练；不代表真实HTTP、审批链或用户手验通过。

## PH2-036 验收入库来源价额精度（2026-10-29，已应用本机共享库）

脚本：[project_phase2_product_inbound_precision_20261029.sql](project_phase2_product_inbound_precision_20261029.sql)。仅将`project_product_inbound_item.unit_price`从DECIMAL(18,2)扩为DECIMAL(24,8)，`amount`从DECIMAL(18,2)扩为DECIMAL(42,12)；保留旧数值和其余列属性，不重算旧金额、不补批次、不改权限。业务最终入账仍先汇总后四舍五入到2位。

冻结SQL及执行器经固定审核，协调宿主业务19/19、原仓库33/33及执行器安全替身16/16通过后，用户明确允许完整备份再执行。13:30:19新鲜完整备份`.local-backups/ruoyi-vue-pro-before-ph2-036-product-inbound-20261029133016627670.sql`完成（11,955,551字节）；13:30:35固定本机`yudao-mysql/ruoyi-vue-pro`迁移及全值核验通过，实际进程exit0。188表、20,245记录的原数值及其他结构保持；日志`.planning/ph2-036-product-inbound-20261029/shared/shared-apply-20261029133007513209.log`。未做恢复演练，未刷新服务，真实验收确认及完整价格链UI仍待后续，不以数据库迁移替代业务验收。

## PH2-035 首次库存初始化迁移（2026-10-26，已应用本机共享库）

已核验脚本顺序：[流水精度](project_phase2_stock_initialization_precision_20261026.sql) → [初始化权限](project_phase2_stock_initialization_permission_20261026.sql) → [四角色与套餐授权](project_phase2_stock_initialization_grant_20261026.sql)，见[配套说明](project_phase2_stock_initialization_20261026.md)。只扩流水单价至24,8、计算金额至42,12，旧数值不变；权限范围仅租户166角色186/191/193/194及套餐111。两轮独立宿主MySQL8.0.46各106项断言通过，限定复审通过；执行器纯stub15项及协调只读共享前置通过，不等于共享应用或恢复演练。

用户本次明确授权后，协调于13:17:25～13:18:00执行已审执行器，退出0。新鲜完整备份`.local-backups/ruoyi-vue-pro-before-ph2-035-init-20261026131730670318.sql`共11,879,535字节，187表、19,983旧行；三阶段全值白名单核验通过，旧数量和金额数值不变，仅两列精度、一项按钮、四角色关联及套餐111追加发生允许变化。日志`.planning/ph2-035-initialization-20261026/shared/shared-apply-20261026131725522248.log`，独立限定执行审核通过。协调再只读确认两列目标精度、四角色各一条授权、套餐包含权限且初始化批次仍为0；没有录入测试业务数据。备份未做恢复演练。

初始化后端受限账号事实查询已修复，限定审核及协调宿主106/106通过，页面43/43通过。用户自行Refresh后13:24:43启动完成，当前账号真实入口、必填/零值、八位价格、取消及已有库存历史拒绝通过；请求前后所选库存及流水/批次/确认记录数量未变化，证据见初始化目录runtime-verification.md。实际初始化成功写入、多角色及完整批次详情仍未验收，不以迁移完成代替PH2-035整包完成。

## 本模块执行清单

1. 核对目标库已有完整一期结构，尤其是成本流水的来源、幂等、反向来源唯一键及工时字段。缺少时停止，不能用全量`schema.sql`覆盖现有数据库。
2. 在应用新版本启动前执行[成本基础迁移](project_phase2_cost_foundation_migration_20260922.sql)，按[配套说明](project_phase2_cost_foundation_migration_20260922.md)核对成功结果及退出码。
3. 本模块无新增菜单、按钮权限或人工修改成本接口，复用现有成本流水查询权限；不创建空菜单或自动给角色授权。
4. 后续模块只有在对应PH2任务获准、实现并验收后，才能将真实脚本加入本清单。结构脚本先于应用启动，权限脚本在对应接口与页面可用后执行。

## 后续模块的脚本边界与依赖

下表是分工与顺序约束，不是当前存在的SQL文件清单。脚本使用`project_phase2_<领域>_migration_<日期>.sql`，权限脚本单独使用`project_phase2_<领域>_permission_migration_<日期>.sql`；具体日期、字段及权限标识随模块核对现有代码确定。

| 所属任务 | 增量边界 | 结构前置与权限范围 |
|---|---|---|
| PH2-004～007 客户 | 客户档案、项目关联、租户名称唯一约束 | 成本基础后；客户查询/新增/编辑及项目改挂的已确认入口 |
| PH2-009、013～019 工费 | 维修普通工费、工序快照、改派事实与数量报工 | 项目、工序及人员基线；月份相关须D01确认；不增加普通工费修改/删除入口 |
| PH2-020～024 验收返工 | 加工唯一初验、维修批次、返工金额与审计 | 工费与验收基线；D02确认后处理跨月；按确认角色配置更正权限 |
| PH2-025～029 采购 | 明细归属、采购节点定价 | 采购和审批基线；单价链受D03/D04约束；不在申请阶段开放定价 |
| PH2-030～038 仓库 | 明细仓库、批次追溯、库存与红冲关联 | 采购价格字段先于入库/领料；仓库二选一方案、D04及适用D06须确认；不生成退料/作废等排除入口 |
| PH2-041～045 月度费用 | 费用头单、项目分配明细、修订关系 | 人工基数与仓库链就绪，D01/D02确认；录入/确认/明细及允许修改入口 |
| PH2-046～048 公司成本 | 独立公司费用及来源关联 | 领料、月费归集前置；不使用虚构项目；手工运营费用不可修改/删除 |
| PH2-049～050 运费 | 运费头单、项目分配明细 | 项目及成本基础；仅确认的新增/查询入口，不开放修改/删除 |

开发先后以模块编排为准，不能仅凭此结构依赖表跨模块派工。2026-09-24用户确认PH2-046/047独立基础及手工登记提前实施；PH2-048实际派生归集仍在采购—仓库—月费连续实施组内。

## 当前字段与约束对照

| 数据库 | Java | PC接口类型 / 用途 |
|---|---|---|
| `project_cost_ledger.source_document_id BIGINT NULL` | `Long sourceDocumentId`（DO/DTO/RespVO） | 可选字符串ID，来源头单追溯 |
| `project_cost_ledger.person_id BIGINT NULL` | `Long personId`（DO/DTO/RespVO） | 可选字符串ID，人员归属 |
| `project_cost_ledger.amount DECIMAL(18,2)` | `BigDecimal amount` | 沿用字符串金额，当前有效成本 |
| `project_cost_ledger.occur_date DATE` | `LocalDate occurDate` | 沿用日期字符串，不代替待确认统计月份 |
| `project_cost_revision.ledger_id BIGINT` | `Long ledgerId` | 内部审计关联，无新增写接口 |
| `revision_key VARCHAR(100)` | `String revisionKey` | 来源领域持久化操作键，不能使用每次请求随机键 |
| `before_amount / after_amount DECIMAL(18,2)` | `BigDecimal beforeAmount / afterAmount` | 独立审计，不参与有效成本求和 |
| `reason VARCHAR(500)` | `String reason` | 修订原因；审计人员/时间/租户沿用基类 |

来源唯一键包含租户；修订唯一键为`(tenant_id,revision_key)`，历史读取索引为`(tenant_id,ledger_id,id)`。数据库约束和应用租户过滤共同生效，不能用唯一键代替访问权限。当前金额精度只镜像既有流水；D04确认后仓库任务必须核对完整链路，不可将本表视为八位精度裁决。

## 验证与失败恢复

当前脚本在带`task=ph2-001`标签的本机专用MySQL验证：首次和重复执行、旧数据保留、缺表/列/索引拒绝、既有结构不符拒绝、同租户幂等键冲突及跨租户同键共存。应用验证另覆盖真实租户查询与事务回滚，不能用SQL约束测试冒充接口权限验收。

每个后续脚本必须提供同等检查和失败说明。MySQL DDL隐式提交，失败时保留现场核对已生效结构，修复环境或依赖后重跑；禁止`--force`、自动清库、删除历史数据或自动回退新增审计表。共享库迁移和发布另行授权。未知字段、待确认精度和权限不得提前建成正式结构。

## PH2-016 数量报工（2026-09-24）

脚本：`project_phase2_quantity_report_migration_20260924.sql`。只将报工表`work_hours`、`report_content`改为可空，历史值保留；新数量必填由接口和领域校验执行。迁移有命名锁、字段定义检查和重复执行验证，失败停止，不自动改旧数据。

已按用户授权备份共享业务库至`.local-backups/ruoyi-vue-pro-before-ph2-quantity-report-20260924-163411.sql`后执行，迁移前后历史报工逐值一致。宿主专属容器`zxjx-ph2-016-017-mysql-20260924`（`zxjx.task=PH2-016`）验证重复执行与历史值保留；证据`.planning/ph2-quantity-report-20260924/migration-idempotency.log`、`shared-migration.log`。运行后端仍须在当前VSCode执行Refresh。

## PH2-013 工序模板计划字段（2026-09-23）

脚本：`project_phase2_template_plan_migration_20260923.sql`。仅模板明细新增初始总工费DECIMAL(18,2)、目标数量DECIMAL(18,4)、计划开始/结束DATE四列，旧行保留NULL；新保存与生成必须校验完整。未增加实际人工记账，不提前实现跨月分摊。具备迁移锁、缺表/不兼容字段拒绝及重复执行检查。业务库已按用户授权备份后执行；宿主测试证据见`.planning/ph2-template-20260923/`。

## PH2-014 工序生成快照（2026-09-23）

脚本：project_phase2_process_snapshot_migration_20260923.sql。仅新增工序任务initial_labor_amount与target_qty，核验既有计划日期类型；旧工序不回填。缺表/不兼容定义显式失败，重复执行保留数据。宿主专用MySQL与事务测试通过，业务库已按用户授权完整备份后执行，证据见.planning/ph2-template-20260923/。

## PH2-039 外协维修虚拟收发（2026-09-23）

脚本：project_phase2_outsourcing_virtual_migration_20260923.sql。新增订单virtual_flow默认0，历史单只读；新单由服务端标为1。发出来源仓字段改为可空，保留所有旧值，不改写历史库存和成本。临时MySQL首次、重复、旧值保留及缺表/字段不兼容拒绝通过。本机业务库已备份后迁移，证据及备份路径见.planning/ph2-outsourcing-20260923/。

## PH2-049～050 运费（2026-09-24）

依次执行`project_phase2_freight_migration_20260924.sql`和`project_phase2_freight_permission_migration_20260924.sql`。结构脚本检查既有项目、成本及审计依赖，新增`project_freight`、`project_freight_allocation`；发生日期为DATE，金额DECIMAL(18,2)，请求键及项目分配有租户内唯一约束。权限脚本仅新增运费查询/新增菜单，不自动授权角色或租户套餐，无编辑/删除入口。

宿主专用容器`zxjx-ph2-049-050-mysql-20260924`（标签`codex.task=PH2-049-PH2-050`）验证首次、重复执行保留数据、缺依赖/不兼容结构及菜单冲突显式拒绝。证据：`.planning/ph2-freight-20260924/migration.log`。DDL失败时停止并核对已生效结构，不清库、不使用`--force`。

已按用户授权备份后迁移本机业务库`ruoyi-vue-pro`：备份`.local-backups/ruoyi-vue-pro-before-ph2-freight-20260924-092839.sql`（4,727,045字节），执行及核验记录`.planning/ph2-freight-20260924/shared-migration.log`；菜单8007（查询）、8008（新增）。应用仍需通过用户当前VS Code终端执行`script/backend-dev.ps1 -Action Refresh`加载新代码；真实页面/附件与运行中HTTP联调尚待验收。

## PH2-046～047 公司成本独立基础及手工登记（2026-09-24）

依次执行`project_phase2_company_cost_migration_20260924.sql`和`project_phase2_company_cost_permission_migration_20260924.sql`。新增独立`project_company_cost`，日期DATE、金额DECIMAL(18,2)、租户/操作人/请求键唯一约束；不创建虚拟项目，不修改项目或客户成本。权限为查看/新增，无编辑/删除。PH2-048领料、月费派生及有效金额修订仍待上游，本迁移不表示该链路完成。

宿主专用容器`zxjx-ph2-046-047-mysql-20260924`（标签`codex.task=PH2-046-PH2-047`）验证结构/菜单首次重复、旧值保留、缺依赖及不兼容定义拒绝，见`.planning/ph2-company-cost-20260924/migration.log`；定向授权重复执行及其他角色保持见`grant-test-final.log`。DDL失败须停止核对已生效结构，不清库或强制继续。

已按用户授权完整备份后迁移共享业务库：备份`.local-backups/ruoyi-vue-pro-before-ph2-company-cost-20260924-113824.sql`，执行证据`shared-migration.log`。公司成本表0笔；菜单8009查询、8010新增。用户明确确认套餐111增加这两项，并仅给租户166的zxjx管理员角色186分配；其他租户角色记录迁移前后相同。套餐内另6个租户仅获得可配置能力，没有给其角色赋权。运行后端须在当前VSCode执行Refresh；真实登录HTTP及浏览器页面验收未完成。

## PH2-018 工序增派／改派追加工费（2026-10-20）

脚本：`project_process_labor_migration_20261020.sql`。只新增`project_process_labor`不可追溯改人的工费事实表，不改写模板初始金额、不回填旧工序。未开始追加只存事实，实际开始消费由PH2-019实施；已开始追加由领域服务按操作日入账，本迁移不替代应用规则。

执行前须完整备份，并确认项目、工序快照、成本基础、操作审计及派工历史既有迁移已完成。脚本核验五类前置表／必要字段与成本流水租户幂等唯一键，使用命名锁`zxjx_ph2_018_process_labor`。已存在的事实表必须满足所有约定字段类型、nullable、自增主键、InnoDB／utf8mb4、request_id的`utf8mb4_bin`排序及精确的`(tenant_id,process_task_id,kind,operator_user_id,request_id)`唯一键，不允许前缀键或额外唯一键改变正常追加行为；不兼容定义中文SIGNAL停止，不自动修旧表。

宿主专用容器`ph2-018-labor-mysql`（`codex.task=PH2-018`）内独立子库验证首次、重复保留既有123.45记录、大小写请求键R/r共存、缺前置／错误金额精度／错误租户唯一键／错误排序／nullable不符拒绝及失败释放锁，见`.planning/ph2-018-migration-verified.log`，可复跑测试驱动`.planning/ph2-018-migration-verify.py`（使用专属新子库，已有夹具库须先只读核对，不能在共享库运行）。真实应用事务补证为`.planning/ph2-018-real-history-mapper.log`五项通过，包含真实history/fact关联及审计失败整体回滚。

失败恢复：MySQL DDL隐式提交，失败后保留现场和报错，核对已生效结构与依赖，经确认修正环境后重新执行；异常处理释放命名锁并RESIGNAL。禁止`--force`、清库、自动修不兼容表、删除历史数据或自动回退新事实表。共享开发表此前已由用户明确授权、协调备份后创建；本轮仅加强脚本并在隔离库验证，未重跑共享DDL，不表示获准生产发布。

## PH2-024 逐月实际返工工费（2026-10-21）

脚本：`project_rework_labor_migration_20261021.sql`。仅新增`project_rework_labor`原始上报事实表，金额DECIMAL(18,2)、费用日期DATE；原始金额/日期/备注不被更正覆盖，当前有效值由成本流水读取。请求唯一键为租户/返工/操作人/请求标识，标识使用utf8mb4_bin；不建立月份唯一键，不回填旧返工或改写旧工费。

迁移检查项目、返工、成本流水、成本修订及操作审计前置；对新表14字段、可空/默认/审计定义、引擎/字符集、主键/幂等键及查询索引显式核验，不兼容时中文拒绝并释放命名锁`zxjx_ph2_024_rework_labor`，不自动修表。宿主专属容器`ph2-024-rework-labor-mysql`（`codex.task=PH2-024`）首次、重复执行原值保留、完整键范围、缺前置及错误定义等27项通过；协调独立复跑同样27项通过，见`.planning/ph2-024-coordinator-migration.log`，测试驱动`.planning/ph2-024-20261021/migration-test.ps1`。

用户单独授权后，完整备份共享开发库`ruoyi-vue-pro`至`.local-backups/ruoyi-vue-pro-before-ph2-024-20261021-100634.sql`（9,022,796字节且含完成标记），再执行上述脚本。新表0行；旧返工全字段、成本关联金额日期、修订及审计内容前后相同，证据`.planning/ph2-024-20261021/shared-migration.log`。本次不授权生产发布或业务测试写入。DDL失败仍保留现场和备份，不强制继续、不自动删表回退。

## PH2-041/044 月度费用及分摊（2026-10-21）

结构按顺序执行`project_monthly_expense_migration_20261021.sql`、`project_monthly_expense_allocation_migration_20261021.sql`：仅新增记录、分组、请求命令、月份守卫、项目分摊五表。前置为项目成本及公司成本基础，不回填历史月费或人工。专属PH2-041容器验证后，协调独立新子库首次/重复执行通过，见`.planning/ph2-041-20261021/ddl-coordinator.log`。

菜单定义脚本为`project_phase2_monthly_expense_permission_migration_20261021.sql`，只定义query/create/update/confirm。独立授权脚本`project_phase2_monthly_expense_grant_20261021.sql`仅按用户确认，给租户166管理员186及采购194四项权限，并加入套餐111；不自动给其他角色授权。协调宿主独立验证首次/重复、配置拒绝、两类实际写后事务回滚及同连接释放锁通过，见`grant-coordinator.log`。

用户单独批准后，协调完整备份本机`yudao-mysql`内`ruoyi-vue-pro`，包括routines/triggers/events，保存至`.local-backups/ruoyi-vue-pro-before-ph2-041-20261021-154710.sql`（9,036,093字节且含完成标记）。上述两结构、菜单及精准授权依次执行，宿主退出0；五新表为空，四权限有效，两个角色各四项且套餐精确追加。旧业务、原角色授权全字段及其他角色/套餐前后一致；没有创建月费业务记录。执行脚本`.planning/ph2-041-20261021/apply-shared-migration.ps1`，记录`shared-migration.log`。

应用须在B2原工费触发验收后，通过当前VSCode后端Refresh加载；本记录不证明真实HTTP/UI或生产发布。DDL失败保留现场及备份，不自动删表或强制继续；授权脚本事务失败保留原授权，整份迁移必须串行执行。

## PH2-031 批次追溯数据基础（2026-10-26）

脚本：`project_phase2_stock_batch_migration_20261026.sql`，配套说明见同名`.md`。在PH2-035真实仓库及PH2-030明细选仓结构之后，仅新增`project_stock_batch`、`project_stock_batch_consumption`、`project_stock_batch_price_revision`三表；不回填历史批次、不改库存/成本/原单、不增加菜单权限。原价/有效价及耗用快照分别保存，单价`DECIMAL(24,8)`、数量`DECIMAL(18,4)`、耗用乘积`DECIMAL(42,12)`，最终两位汇总入账由后续领域服务处理。

脚本先核对全部既有目标表字段、默认值、引擎及租户唯一键/索引，再创建缺表；不兼容中文拒绝并释放命名锁。MySQL DDL隐式提交，失败保留现场，禁止`--force`、自动清库或删除历史数据。

专用本机Docker容器`ph2-031-batch-mysql-20261026`（`codex.task=PH2-031`、`purpose=batch-trace-test`，127.0.0.1:13336）内MySQL8.0.46验证首次/重复、合成旧数据逐值保留、无回填、租户唯一键、精度、缺前置/不兼容拒绝及同连接失败释放锁。执行与协调独立均38项断言通过、退出0，证据`.planning/ph2-031-20261026/migration/green-2-evidence.json`和`coordinator-evidence.json`。首轮32/1诊断输出解析失败保留在`green-evidence.json`；只修测试解析，未改生产SQL。模型与内部查询另有协调宿主21项真实H2/Mapper/租户插件测试；均已完成限定独立审核。

**2026-10-26按用户独立授权已应用共享开发库。** 执行器独立审核、协调宿主15项安全测试通过后，11:14:53～11:15:07执行退出0。新鲜完整备份`.local-backups/ruoyi-vue-pro-before-ph2-031-20261026111458051802.sql`11872243字节，包含routines/events/triggers及完成标记；184旧表19981旧行前后完整字节保持，只新增三张空表。证据`.planning/ph2-031-20261026/shared/shared-apply-20261026111453872969.log`。未操作应用服务；不代表恢复演练、真实初始化、FIFO、审批、调价或成本链已经接入，也不授权生产发布。
