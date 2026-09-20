# H5 全局文件上传组件实施计划

> 执行口径：本计划属于 `MAT-017-E/F` 既有范围。所有新开或返工子代理固定使用 `gpt-5.6-luna`、`high` 推理。按用户当前要求只做代码审查，不运行测试、构建、部署或 SHA256 校验。

## 目标

用一个应用级 `FileUploadField.vue` 统一 H5 文件选择、上传进度、失败重试、预览、移除、只读展示和多文件数量限制；页面继续拥有领域表单、权限、状态机和提交动作。彻底删除业务页面中的手填附件 URL 与重复上传状态机。

## 约束

- 不改变后端 API、数据库字段、权限或业务状态机。
- 上传组件通过注入的 `upload(file, onProgress)` 函数复用不同领域端点，不自行判断业务目录。
- `v-model` 仅暴露 `string[]`；不把文件对象写入业务请求。
- 支持单文件/多文件、数量/大小/类型限制、上传中状态、失败项显性错误与重试、预览、移除、readonly。
- 成功上传项在其它文件失败时必须保留；切换业务对象时由页面显式重置。
- Long/Decimal 继续保持字符串，不因接入上传组件改变数据语义。

## Task 1：创建公共组件

**写集**

- 新建 `mobile-h5/src/components/FileUploadField.vue`

**实现**

- 定义 `UploadHandler = (file: File, onProgress: (percent: number) => void) => Promise<string>`。
- 使用 `modelValue: string[]` / `update:modelValue`。
- 暴露 `busy` 与 `valid`，并发上传期间禁止重复选择或移除。
- 每个待上传项保留名称、进度、错误和重试动作；成功 URL 不因后续失败清空。
- readonly 模式只显示安全链接，不显示选择、重试或移除动作。
- 使用现有 H5 设计令牌和响应式规范，不创建第二套主题。

## Task 2：合同页面接线并统一动作锁

**写集**

- `mobile-h5/src/views/ContractListPage.vue`
- `mobile-h5/src/views/ContractDetailPage.vue`

**实现**

- 删除页面局部文件输入、上传进度、失败重试和移除状态机，改用 `FileUploadField`。
- 合同附件保持多文件数组，不得用一次上传覆盖全部 `attachmentUrls`。
- 详情附件改用公共组件 readonly 模式。
- bind/unbind/transfer/void 共用一个动作互斥锁，任一动作执行时其它状态动作不可提交。

## Task 3：返工页面接线

**写集**

- `mobile-h5/src/views/ReworkPage.vue`

**实现**

- 删除“附件 URL”文本框和单 URL 临时状态，使用 `FileUploadField` 多文件模式。
- 继续调用现有返工完成接口并传 `attachmentUrls: string[]`。
- 上传未完成或组件无效时禁止提交；成本继续保持十进制字符串。

## Task 4：验收页面接线

**写集**

- `mobile-h5/src/views/AcceptanceApplicationPage.vue`
- `mobile-h5/src/views/BatchAcceptancePage.vue`

**实现**

- 复用 `mobileAcceptance.uploadAcceptanceAttachment` 注入上传组件。
- 删除局部上传状态机和手填 URL；保留初验/复验字段、权限、Long/Decimal 和状态动作。
- 详情/已上传附件使用 readonly 模式。

## Task 5：签收与报工页面接线

**写集**

- `mobile-h5/src/views/DeliverySignoffPage.vue`
- `mobile-h5/src/views/WorkReportFormPage.vue`

**实现**

- 签收注入现有正式附件上传函数；报工注入专用照片上传函数。
- 保持各自后端目录/端点，不把领域选择写入公共组件。
- 上传失败保留表单和已成功附件；上传中禁止业务提交。

## 协调复审

- 逐文件核对是否仍存在手填附件 URL、原始 `<input type="file">` 或重复上传进度/重试状态机。
- 核对业务 API、字段、权限、动作、Long/Decimal 和错误保留是否未被删减。
- 只做静态代码审查和精确 Git 集成；未经用户明确要求不运行测试、构建或部署。

