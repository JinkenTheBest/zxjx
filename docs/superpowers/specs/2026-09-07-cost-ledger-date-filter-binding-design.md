# PC 成本台账日期筛选绑定修复设计

**状态：** 用户已确认修复，等待书面规格复核
**适用任务：** `MAT-067`

## 1. 现象

PC 成本台账选择发生日期范围后，请求报错：Spring 无法把 `occurDate[0]=2026-08-31` 从字符串转换为 `LocalDate`，列表进入加载失败状态。

## 2. 根因

- 日期控件使用 `value-format="YYYY-MM-DD"`，前端请求类型为 `[string, string]`，日期值本身正确。
- 全局 Axios 使用 `qs.stringify`，数组按 `occurDate[0]`、`occurDate[1]` 发送；截图中的异常也明确指向 `occurDate[0]`。
- 后端 `ProjectCostLedgerPageReqVO.occurDate` 声明为 `LocalDate[]`，但没有明确 `yyyy-MM-dd` 的 Spring MVC 绑定格式。
- 现有 Controller 测试直接创建 `LocalDate[]` 并调用方法，绕过了 HTTP 字符串参数绑定，因此不能发现该问题。

## 3. 方案

在 `ProjectCostLedgerPageReqVO.occurDate` 上增加：

```java
@DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
```

复用项目已有的 `DateUtils.FORMAT_YEAR_MONTH_DAY`，不新增日期格式常量。

不修改以下内容：

- 不改日期控件和 `YYYY-MM-DD` 前端值格式。
- 不改全局 Axios 数组序列化，避免影响全站其它数组参数。
- 不改成本台账 Mapper 的区间查询和数据权限。
- 不改数据库及已有成本流水。

## 4. 错误处理

- 合法的两个日期应绑定为 `LocalDate[]` 并执行闭区间查询。
- 非法日期仍返回明确参数错误，不能静默清空日期条件后查询全量数据。
- 只有一个边界值或开始日晚于结束日时，沿用现有请求校验；若现有校验不足，必须先报告为独立产品缺口，不在本修复中猜测语义。

## 5. 验收

- 在 PC 成本台账选择 `2026-08-31` 至 `2026-08-31` 后，请求不再出现 `LocalDate` 转换异常。
- 后端收到两个 `LocalDate` 边界，返回数据只包含该闭区间内记录。
- 清空日期条件后仍可查询全部授权范围数据。
- 非法日期请求仍显式失败。
- 按手动验收任务规则不新增或运行自动测试；通过本机后端目标模块编译、真实 GET 参数请求和 PC Vite 页面手验留证。

## 6. 已发现但不纳入本任务

只读扫描发现回款记录的 `receiptDate` 以及部分 `LocalDateTime[]` 请求字段也缺少显式格式注解，存在同类风险。用户当前截图和确认范围是成本台账发生日期，因此 `MAT-067` 只修 `occurDate`；其他页面必须在实际手验确认后单独登记，不能顺手扩大修改。
