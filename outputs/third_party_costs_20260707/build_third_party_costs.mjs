import fs from "node:fs/promises";
import path from "node:path";
import { SpreadsheetFile, Workbook } from "@oai/artifact-tool";

const outputDir = "D:/pyrep/zxjx/outputs/third_party_costs_20260707";
await fs.mkdir(outputDir, { recursive: true });

const wb = Workbook.create();
const summary = wb.worksheets.add("费用汇总");
const detail = wb.worksheets.add("第三方收费清单");
const configs = wb.worksheets.add("配置方案");
const notes = wb.worksheets.add("报价说明");

const colors = {
  navy: "#1F4E78",
  blue: "#5B9BD5",
  lightBlue: "#D9EAF7",
  paleBlue: "#EEF6FC",
  gold: "#F4B183",
  paleGold: "#FFF2CC",
  green: "#70AD47",
  paleGreen: "#E2F0D9",
  gray: "#F2F2F2",
  border: "#D9E2F3",
  text: "#1F2937",
  red: "#C00000"
};

function title(sheet, range, text, subtitle) {
  const r = sheet.getRange(range);
  r.merge();
  r.values = [[text]];
  r.format = {
    fill: colors.navy,
    font: { bold: true, color: "#FFFFFF", size: 16 },
    wrapText: true
  };
  r.format.rowHeightPx = 34;
  if (subtitle) {
    const [start, end] = range.split(":");
    const subRow = Number(start.match(/\d+/)[0]) + 1;
    const cols = end.match(/[A-Z]+/)[0];
    const sub = sheet.getRange(`A${subRow}:${cols}${subRow}`);
    sub.merge();
    sub.values = [[subtitle]];
    sub.format = { fill: colors.paleBlue, font: { color: colors.text, size: 10 }, wrapText: true };
    sub.format.rowHeightPx = 34;
  }
}

function styleHeader(range) {
  range.format = {
    fill: colors.blue,
    font: { bold: true, color: "#FFFFFF" },
    wrapText: true,
    borders: { preset: "all", style: "thin", color: "#FFFFFF" }
  };
}

function styleBlock(range) {
  range.format = {
    borders: { preset: "all", style: "thin", color: colors.border },
    wrapText: true,
    font: { color: colors.text }
  };
}

const rows = [
  [1,"基础资源","域名注册及续费","阿里云万网 / 腾讯云 DNSPod / 华为云","1 个主域名，建议 .com 或 .cn；可另配 admin、api、m 等子域名","用于 PC 后台、H5、接口访问地址；备案和证书绑定都依赖域名","按域名后缀和注册年限计费；常见 .com/.cn 按年续费",60,150,"必选","是","是","是","https://wanwang.aliyun.com；最终以域名注册商报价为准"],
  [2,"安全访问","SSL 证书","Let's Encrypt / 阿里云数字证书 / 腾讯云 SSL","单域名 DV 证书；如需 *.domain.com 泛域名证书则另计","启用 HTTPS，保护登录、审批、附件上传等传输安全","免费 DV 可满足基础 HTTPS；商业 DV/OV/泛域名按证书类型和年限计费",0,800,"必选","是","是","是","免费证书需自动续签；商业证书按 CA 和类型定价"],
  [3,"计算资源","云服务器 ECS/CVM","阿里云 ECS / 腾讯云 CVM / 华为云 ECS","正式推荐 4核8G、Linux、100G SSD/ESSD、5M 固定公网带宽","部署后端服务、Nginx、PC/H5 静态资源、定时任务和运维脚本","实例规格 + 云盘容量 + 公网带宽 + 使用时长；建议包年包月",3000,7000,"必选","是","是","是","https://help.aliyun.com/zh/ecs/billing-overview"],
  [4,"数据库","云数据库 MySQL","阿里云 RDS MySQL / 腾讯云 CDB / 华为云 RDS","MySQL 8.0，高可用版，2核4G，100G 存储，自动备份 7-30 天","存储项目、工序、报工、审批、库存、成本、权限等核心业务数据","实例规格 + 存储容量 + 备份空间 + 时长；高可用版高于单机版",5000,12000,"必选","否","是","是","https://cn.aliyun.com/product/rds-for-mysql；也可自建 MySQL 降低现金成本但增加运维风险"],
  [5,"缓存","Redis 缓存","阿里云 Redis / 腾讯云 Redis / 自建 Redis","1G-2G 标准版；小规模 100 人场景够用","缓存登录、权限、临时状态、热点数据和任务状态","按内存规格、架构和时长计费；可云 Redis 或自建",800,3000,"推荐","否","是","是","生产环境建议云 Redis；测试环境可自建"],
  [6,"文件存储","对象存储 OSS/COS/OBS","阿里云 OSS / 腾讯云 COS / 华为云 OBS","标准存储 200G 起，私有 Bucket，HTTPS 访问，生命周期管理","存储报工照片、附件、导出文件、资料文档，避免占满服务器磁盘","存储容量 + 请求次数 + 外网下行流量 + 数据处理；图片多时费用随流量增长",300,1500,"必选","是","是","是","https://cn.aliyun.com/product/oss"],
  [7,"网络加速","CDN 加速","阿里云 CDN / 腾讯云 CDN / 华为云 CDN","H5 静态资源和图片附件加速；可预估 500GB-2TB/年流量","提升手机端访问速度，降低源站带宽压力","按流量、带宽峰值或资源包计费；访问量越大费用越高",500,3000,"推荐","否","否","是","https://help.aliyun.com/zh/cdn/product-overview/billing-overview"],
  [8,"备份容灾","快照与备份","阿里云快照 / RDS 备份 / 云备份 CBS","ECS 系统盘/数据盘快照，数据库自动备份，OSS 生命周期备份","用于误删恢复、系统回滚、数据库故障恢复","按快照容量、备份容量、保留周期和跨地域复制流量计费",500,2000,"必选","是","是","是","ECS 计费项包含快照；RDS 备份超出免费额度可能收费"],
  [9,"监控告警","云监控与告警","阿里云云监控 / 腾讯云云监控 / 华为云 CES","CPU、内存、磁盘、带宽、数据库连接数、接口可用性告警","提前发现宕机、磁盘满、数据库异常、带宽异常等问题","基础监控多为免费；高级探测、短信/电话告警或企业版按量收费",0,1000,"必选","是","是","是","建议至少启用邮件/短信告警；短信告警可能另计"],
  [10,"日志审计","日志服务","阿里云 SLS / 腾讯云 CLS / 华为云 LTS","应用日志、错误日志、Nginx 访问日志保留 30-90 天","便于定位报错、追溯操作、统计访问和审计安全事件","按写入量、存储量、索引流量、保留天数计费",500,3000,"推荐","否","是","是","日志量取决于接口访问量和保留周期"],
  [11,"安全防护","Web 应用防火墙 WAF","阿里云 WAF / 腾讯云 WAF / 华为云 WAF","入门版/基础版；防 SQL 注入、XSS、恶意扫描、CC 攻击","保护公网 Web/API，降低常见攻击风险","按版本、域名数、QPS、规则扩展包和时长计费",3000,12000,"推荐","否","否","是","公网生产系统建议作为增强项"],
  [12,"安全防护","DDoS 基础防护/高防","阿里云 DDoS / 腾讯云大禹 / 华为云 Anti-DDoS","默认基础防护；高防按业务风险购买","防御大流量攻击导致系统不可访问","基础防护通常随云资源提供；高防按防护峰值、线路和时长计费",0,20000,"按需","否","否","是","普通内部管理系统可先不买高防"],
  [13,"消息通知","短信服务","阿里云短信 / 腾讯云短信 / 华为云短信","预估 5000-20000 条/年；验证码、审批提醒、异常提醒","用于登录验证码、审批提醒、告警通知等","按发送条数计费，常见约 0.03-0.06 元/条；模板审核通过后使用",150,1200,"按需","否","否","是","当前系统可先不用短信，后续开启再结算"],
  [14,"消息通知","邮件服务/企业邮箱 SMTP","阿里云邮件推送 / 腾讯企业邮 / 甲方自有邮箱","SMTP 账号或邮件推送服务；低频通知可用已有企业邮箱","用于找回密码、系统通知、报表发送、异常通知","企业邮箱按账号/年计费；邮件推送按发送量或套餐计费",0,1000,"按需","否","是","是","若甲方已有企业邮箱，可不新增费用"],
  [15,"组织协同","企业微信/钉钉接口","企业微信 / 钉钉 / 第三方 ISV","内部应用、消息通知、组织同步；一期可预留不接入","用于审批消息、移动通知、组织架构同步","平台接口通常不直接收费；认证、短信、ISV 代办或高级能力另计",0,3000,"预留","否","否","是","当前一期明确不接企业微信/小程序，后续另行确认"],
  [16,"AI 能力","大模型 API","阿里云百炼 / 百度千帆 / 腾讯混元 / 智谱等","预估 100万-1000万 tokens/月；用于经营分析、问答、辅助建议","让 AI 从规则分析升级为自然语言总结、问答、建议生成","按输入/输出 token、模型档位、并发和调用量计费；预算建议先设月封顶",6000,60000,"预留","否","否","是","当前项目已有规则型 AI；真实模型接入需另定方案"],
  [17,"AI 能力","Embedding/向量模型 API","阿里云百炼 / OpenAI 兼容服务 / 百度千帆","用于文档、项目资料、报表内容向量化；预估 100万-1000万 tokens/月","支持知识库检索、相似资料搜索、RAG 问答","按 token 或调用次数计费；与知识库文档量和更新频率相关",1200,12000,"预留","否","否","是","未启用真实知识库前可不采购"],
  [18,"AI 存储","PostgreSQL + pgvector","阿里云 RDS PostgreSQL / 自建 PostgreSQL","2核4G、100G 起；安装或启用 pgvector 扩展","存储向量索引和 AI 检索边界，支持后续知识库/相似检索","云数据库按实例规格、存储、备份计费；自建则占用服务器资源",3000,10000,"按需","否","否","是","代码已有 pgvector 边界，真实检索需确认部署方式"],
  [19,"智能识别","OCR 识别服务","阿里云 OCR / 腾讯云 OCR / 百度智能云 OCR","发票、单据、图片文字识别，按调用量启用","后续可用于票据、材料单、维修单图片识别","按接口调用次数或资源包计费；不同识别类型单价不同",0,5000,"预留","否","否","是","当前需求未包含 OCR，先预留"],
  [20,"电子签署","电子签章/电子合同","e签宝 / 法大大 / 上上签","企业认证、签署次数、印章管理、合同模板","用于合同、验收单、审批单电子签署和存证","按企业认证、账号数、签署次数或套餐计费",0,20000,"预留","否","否","是","如甲方要求电子验收/合同再采购"],
  [21,"地图定位","地图/定位服务","高德地图 / 腾讯地图 / 百度地图","地址解析、定位、路线、地图展示 API","用于外勤定位、项目地址、现场打卡等扩展场景","低频调用通常有免费额度；超额按调用量计费",0,2000,"预留","否","否","是","当前项目未包含地图定位"],
  [22,"合规","ICP备案/公安备案","工信部备案 / 公安备案 / 云厂商备案服务","中国大陆云服务器绑定域名上线必须备案","保证域名可在大陆服务器正常对外访问","备案本身通常免费；如委托代办、资料服务可能收费",0,1000,"必选","是","是","是","由甲方主体完成，域名和服务器主体需一致或符合备案要求"],
  [23,"交付运维","容器镜像仓库","阿里云 ACR / 腾讯云 TCR / 华为云 SWR","基础版镜像仓库；保存后端/前端 Docker 镜像","便于版本发布、回滚和多环境部署","个人版/基础能力可能免费；企业版按实例、容量、流量计费",0,2000,"推荐","否","是","是","Docker 部署建议配置"],
  [24,"交付运维","CI/CD 流水线","阿里云云效 / GitHub Actions / Gitee Go / Jenkins 自建","自动构建、测试、打包、部署；低频发布可手动","提升发版稳定性，减少手工部署失误","云 DevOps 按构建分钟、并发、制品容量或套餐计费；自建消耗服务器资源",0,3000,"按需","否","否","是","首期可手动发布，稳定后再接流水线"],
  [25,"安全运维","堡垒机/运维审计","阿里云堡垒机 / 腾讯云堡垒机 / 华为云 CBH","1-5 台资产，若干运维账号，登录审计和命令审计","控制服务器登录权限，保留运维操作记录","按资产数、账号数、版本和时长计费",0,15000,"按需","否","否","是","安全要求高或等保场景建议采购"],
  [26,"高可用","负载均衡 SLB/CLB","阿里云 SLB/NLB / 腾讯云 CLB / 华为云 ELB","单实例入口，后端可挂多台服务器；HTTPS 卸载可选","后续双机部署、高可用、平滑升级时使用","按实例规格、LCU/连接数、流量和时长计费",0,6000,"按需","否","否","是","单机正式版可先不用，高可用版本再启用"],
  [27,"运维服务","证书续签/云资源代维服务","乙方或第三方运维服务商","证书续签检查、云资源巡检、备份检查、故障响应","降低证书过期、磁盘满、备份失效等运维风险","按服务周期、响应时间、巡检频率和服务范围计费",1000,5000,"推荐","否","是","是","如乙方合同已包含运维服务，可不重复列支"]
];

// Detail sheet
// Column letters A:N
// Widths approximate in Excel characters
const widths = [7,12,20,24,36,42,42,12,12,12,12,12,14,42];
for (let i = 0; i < widths.length; i++) {
  detail.getRangeByIndexes(0, i, 40, 1).format.columnWidth = widths[i];
}
detail.showGridLines = false;
title(detail, "A1:N1", "附件五：第三方收费项目清单（含配置与预算）", "预算按国内主流云厂商首年包年口径估算，实际采购以甲方选定厂商、地域、活动价、资源包和账单为准。金额单位：人民币元/年，除特别说明外。");
const headers = [["序号","类别","有哪些收费项","厂商是哪个","配置详情","有什么用","怎么算价","预算低","预算高","推荐级别","基础版纳入","推荐版纳入","增强版纳入","备注/来源"]];
detail.getRange("A4:N4").values = headers;
styleHeader(detail.getRange("A4:N4"));
detail.getRangeByIndexes(4,0,rows.length,headers[0].length).values = rows;
styleBlock(detail.getRangeByIndexes(4,0,rows.length,headers[0].length));
detail.getRangeByIndexes(4,7,rows.length,2).format.numberFormat = "#,##0";
detail.getRange("A4:N31").format.borders = { preset: "all", style: "thin", color: colors.border };
detail.getRange("A5:A31").format = { font: { bold: true }, fill: "#FAFAFA" };
detail.getRange("J5:J31").conditionalFormats.add("containsText", { text: "必选", format: { fill: colors.paleGreen, font: { bold: true, color: "#375623" } } });
detail.getRange("J5:J31").conditionalFormats.add("containsText", { text: "推荐", format: { fill: colors.paleBlue, font: { bold: true, color: "#1F4E78" } } });
detail.getRange("J5:J31").conditionalFormats.add("containsText", { text: "预留", format: { fill: colors.paleGold, font: { bold: true, color: "#7F6000" } } });
detail.getRange("K5:M31").conditionalFormats.add("containsText", { text: "是", format: { fill: colors.paleGreen, font: { bold: true, color: "#375623" } } });
detail.freezePanes.freezeRows(4);
try {
  const tbl = detail.tables.add("A4:N31", true, "ThirdPartyCostItems");
  tbl.showFilterButton = true;
  tbl.showBandedColumns = false;
  tbl.style = "TableStyleMedium2";
} catch (err) {
  console.log(`table creation skipped: ${err.message}`);
}

// Summary sheet
summary.showGridLines = false;
for (let i = 0; i < 10; i++) summary.getRangeByIndexes(0, i, 25, 1).format.columnWidth = [18,18,18,18,18,18,18,18,18,18][i] || 18;
title(summary, "A1:J1", "第三方收费项目预算汇总", "三档预算自动读取“第三方收费清单”中的纳入标记。可在主清单 K-M 列调整是否纳入，对应汇总会自动变化。");
summary.getRange("A4:E4").values = [["方案","适用场景","预算低","预算高","建议"]];
styleHeader(summary.getRange("A4:E4"));
summary.getRange("A5:E7").values = [
  ["基础上线版","能上线访问，适合试运行或内网/小范围使用",null,null,"最低可用，但数据库/Redis可自建，运维压力较高"],
  ["正式生产推荐版","约 100 人使用，包含独立数据库、Redis、OSS、日志和基础运维",null,null,"推荐作为合同默认预算口径"],
  ["增强版","含 CDN、WAF、AI、短信、高可用、安全运维等增强项",null,null,"适合正式公网、管理要求较高或 AI 扩展阶段"]
];
summary.getRange("C5:D7").formulas = [
  ["=SUMIF('第三方收费清单'!$K$5:$K$31,\"是\",'第三方收费清单'!$H$5:$H$31)","=SUMIF('第三方收费清单'!$K$5:$K$31,\"是\",'第三方收费清单'!$I$5:$I$31)"],
  ["=SUMIF('第三方收费清单'!$L$5:$L$31,\"是\",'第三方收费清单'!$H$5:$H$31)","=SUMIF('第三方收费清单'!$L$5:$L$31,\"是\",'第三方收费清单'!$I$5:$I$31)"],
  ["=SUMIF('第三方收费清单'!$M$5:$M$31,\"是\",'第三方收费清单'!$H$5:$H$31)","=SUMIF('第三方收费清单'!$M$5:$M$31,\"是\",'第三方收费清单'!$I$5:$I$31)"]
];
styleBlock(summary.getRange("A5:E7"));
summary.getRange("C5:D7").format.numberFormat = "#,##0";
summary.getRange("A9:J9").values = [["推荐写入合同的费用边界"]];
summary.getRange("A9:J9").merge();
summary.getRange("A9:J9").format = { fill: colors.gold, font: { bold: true, color: "#000000" } };
summary.getRange("A10:J15").values = [[
  "第三方云资源建议按“正式生产推荐版”计入首年预算。WAF、CDN、短信、AI 大模型、Embedding、OCR、电子签章、堡垒机、高防、等保等属于增强或预留项，按甲方实际启用情况和第三方账单另行结算。所有云资源账号、域名、证书、数据库、OSS Bucket、备份数据和账单主体建议归甲方所有。"
]];
summary.getRange("A10:J15").merge();
summary.getRange("A10:J15").format = { fill: colors.paleGold, wrapText: true, font: { color: colors.text } };
summary.getRange("A17:E17").values = [["关键假设","取值","影响","是否可调整","备注"]];
styleHeader(summary.getRange("A17:E17"));
summary.getRange("A18:E23").values = [
  ["用户规模","约 100 人","决定服务器、数据库、带宽初始规格","可调整","用户数明显增加时需扩容"],
  ["部署方式","Docker + Nginx + MySQL + Redis + OSS","决定基础云资源组合","可调整","与当前项目架构匹配"],
  ["文件增长","报工照片、附件约 200G 起步","影响 OSS 和流量费用","可调整","照片越多，OSS/CDN费用越高"],
  ["安全要求","默认公网 HTTPS，增强版含 WAF/堡垒机","影响安全产品预算","可调整","如内网部署可降低公网安全费用"],
  ["AI 接入","当前规则型 AI，真实大模型为预留","影响 AI API/Embedding/pgvector 预算","可调整","未接真实模型时不产生 API 费"],
  ["价格口径","首年预算价，非实时成交价","受地域、活动、资源包、采购方式影响","需确认","下单前用云厂商价格计算器复核"]
];
styleBlock(summary.getRange("A18:E23"));
summary.freezePanes.freezeRows(4);

// Config sheet
configs.showGridLines = false;
for (let i = 0; i < 8; i++) configs.getRangeByIndexes(0, i, 40, 1).format.columnWidth = [20,28,28,28,24,18,18,32][i];
title(configs, "A1:H1", "配置方案建议", "三档配置用于采购和合同预算沟通；正式购买前应按选定地域、厂商和活动价复核。色块仅用于区分推荐程度。");
configs.getRange("A4:H4").values = [["资源","基础上线版","正式生产推荐版","增强版","计价逻辑","基础预算","推荐预算","说明"]];
styleHeader(configs.getRange("A4:H4"));
configs.getRange("A5:H16").values = [
  ["云服务器","2核4G/80G/3M","4核8G/100G/5M","双 4核8G 或 8核16G/SLB","CPU+内存+云盘+带宽",1500,7000,"推荐版适合 100 人左右试运行/正式运行"],
  ["数据库","自建 MySQL","RDS MySQL 2核4G/100G","RDS 4核8G/200G/高可用","规格+存储+备份",0,12000,"核心数据建议使用云数据库"],
  ["Redis","自建或不单独采购","云 Redis 1G-2G","云 Redis 4G+主从","内存规格+时长",0,3000,"缓存和会话更稳定"],
  ["对象存储","OSS 100G-200G","OSS 200G+私有 Bucket","OSS+CDN+生命周期","容量+请求+外网流量",300,1500,"照片/附件强烈建议放对象存储"],
  ["带宽/CDN","3M-5M","5M 固定带宽","CDN 流量包+源站带宽","带宽或流量",500,3000,"图片访问量大时建议 CDN"],
  ["安全","HTTPS+安全组","HTTPS+备份+监控","WAF+堡垒机+DDoS按需","产品版本+域名/QPS/资产数",0,30000,"增强版视安全要求决定"],
  ["监控日志","基础云监控","云监控+日志 30-90 天","日志审计+告警升级","日志量+保留周期",0,4000,"排查问题和审计用"],
  ["短信/邮件","不用或甲方已有","邮件通知，短信按需","短信+邮件+企微/钉钉","条数/账号/接口",0,5000,"审批提醒可后续开启"],
  ["AI 大模型","不接真实模型","规则型 AI + 结果展示","大模型+Embedding+向量检索","token+调用量+向量库",0,82000,"当前真实大模型费用为预留项"],
  ["合规","ICP备案","ICP备案+基础安全","等保/测评/电子签章按需","测评机构/服务商报价",0,50000,"如甲方要求合规另行报价"],
  ["首年合计参考","约 0.8万-1.8万","约 1.8万-3.2万","约 2.8万-10万+","按主清单纳入项合计",8000,32000,"增强版跨度大，取决于 AI/安全/合规"],
  ["推荐选择","仅试运行","默认推荐","后续增强","按阶段采购",0,0,"先买刚需，保留可扩展能力"]
];
styleBlock(configs.getRange("A5:H16"));
configs.getRange("F5:G16").format.numberFormat = "#,##0";
configs.getRange("C5:C16").format = { fill: colors.paleGreen, wrapText: true };
configs.getRange("D5:D16").format = { fill: colors.paleGold, wrapText: true };
configs.freezePanes.freezeRows(4);

// Notes sheet
notes.showGridLines = false;
for (let i = 0; i < 6; i++) notes.getRangeByIndexes(0, i, 35, 1).format.columnWidth = [24,60,22,22,20,50][i];
title(notes, "A1:F1", "报价说明与来源", "本表价格为预算口径，不替代云厂商正式报价单。采购前应使用选定厂商价格计算器按地域、规格、购买时长、活动折扣重新核价。", );
notes.getRange("A4:F4").values = [["说明项","内容","影响范围","处理建议","责任方","来源/链接"]];
styleHeader(notes.getRange("A4:F4"));
notes.getRange("A5:F14").values = [
  ["价格口径","表内价格为首年预算区间，非实时成交价；活动价、地域、资源包、续费折扣都会改变最终金额","所有收费项","合同写预算区间，采购前出正式云厂商报价单","甲方/乙方","https://www.aliyun.com/price/product"],
  ["ECS 计费","云服务器通常由计算资源、镜像、云盘、公网带宽、快照等组成","云服务器、带宽、快照","按实例规格、磁盘、带宽和购买时长复核","云厂商","https://help.aliyun.com/zh/ecs/billing-overview"],
  ["RDS 计费","云数据库费用受规格、存储、备份、高可用架构影响","MySQL/PostgreSQL","核心业务建议云数据库，高可用优先","云厂商","https://cn.aliyun.com/product/rds-for-mysql"],
  ["OSS 计费","对象存储费用受存储容量、请求次数、外网下行流量和数据处理影响","照片、附件、导出文件","私有 Bucket + 生命周期管理，图片多时关注流量","云厂商","https://cn.aliyun.com/product/oss"],
  ["CDN 计费","CDN 通常按流量、带宽峰值或资源包计费","H5、静态资源、图片","访问量不大可暂不开，图片访问多时再启用","云厂商","https://help.aliyun.com/zh/cdn/product-overview/billing-overview"],
  ["SSL 证书","免费 DV 可满足基础 HTTPS；商业证书按证书类型、域名数量和年限收费","域名 HTTPS","基础版可用免费证书，但要配置自动续签","甲方/乙方","https://www.aliyun.com/product/cas"],
  ["短信计费","短信通常按发送条数计费，模板、签名需审核","验证码、审批提醒、告警","没有短信需求可不启用；启用后按量结算","甲方","https://www.aliyun.com/product/sms"],
  ["AI 计费","真实大模型和 Embedding 按 token、模型档位、并发、调用量计费","AI 问答、总结、知识库","先设月度预算上限，避免调用量不可控","甲方/乙方","https://www.aliyun.com/product/bailian"],
  ["可选项边界","WAF、堡垒机、高防、等保、电子签章、OCR、地图等不是当前 MVP 必须项","增强功能和合规","没有明确业务要求时写预留，不纳入基础报价","甲方","按实际选择的第三方服务商报价"],
  ["账号归属","域名、云账号、OSS、数据库、证书、备份和账单建议归甲方所有","资产归属和后续运维","由甲方自购或授权乙方代购，账号权限交接清楚","甲方","合同条款约定"]
];
styleBlock(notes.getRange("A5:F14"));
notes.getRange("A16:F16").values = [["建议合同表述"]];
notes.getRange("A16:F16").merge();
notes.getRange("A16:F16").format = { fill: colors.gold, font: { bold: true, color: "#000000" } };
notes.getRange("A17:F22").values = [["第三方服务费用由甲方自购或委托乙方代购，服务账号、域名、证书、数据库、对象存储、备份数据及相关资产归甲方所有。因云服务器规格升级、存储容量增长、短信条数、AI 调用量、带宽流量、安全产品升级、等保测评、电子签章等产生的新增或超额费用，以第三方实际账单或正式报价单为准另行结算。"]];
notes.getRange("A17:F22").merge();
notes.getRange("A17:F22").format = { fill: colors.paleGold, wrapText: true, font: { color: colors.text } };
notes.freezePanes.freezeRows(4);

// General row heights and wrapping
for (const sh of [summary, detail, configs, notes]) {
  const used = sh.getUsedRange(true);
  used.format.wrapText = true;
  used.format.font = { name: "Microsoft YaHei", size: 10, color: colors.text };
  used.format.autofitRows();
}

// Restore title/header font after general font assignment where needed
summary.getRange("A1:J1").format = { fill: colors.navy, font: { bold: true, color: "#FFFFFF", size: 16 }, wrapText: true };
detail.getRange("A1:N1").format = { fill: colors.navy, font: { bold: true, color: "#FFFFFF", size: 16 }, wrapText: true };
configs.getRange("A1:H1").format = { fill: colors.navy, font: { bold: true, color: "#FFFFFF", size: 16 }, wrapText: true };
notes.getRange("A1:F1").format = { fill: colors.navy, font: { bold: true, color: "#FFFFFF", size: 16 }, wrapText: true };
styleHeader(summary.getRange("A4:E4"));
styleHeader(summary.getRange("A17:E17"));
styleHeader(detail.getRange("A4:N4"));
styleHeader(configs.getRange("A4:H4"));
styleHeader(notes.getRange("A4:F4"));

const checks = [];
checks.push(await wb.inspect({ kind: "table", sheetId: "费用汇总", range: "A4:E7", include: "values,formulas", tableMaxRows: 10, tableMaxCols: 8, maxChars: 4000 }));
checks.push(await wb.inspect({ kind: "match", searchTerm: "#REF!|#DIV/0!|#VALUE!|#NAME\\?|#N/A", options: { useRegex: true, maxResults: 100 }, summary: "formula error scan", maxChars: 2000 }));
for (const [i, c] of checks.entries()) {
  console.log(`CHECK_${i+1}`);
  console.log(c.ndjson);
}

for (const sheetName of ["费用汇总", "第三方收费清单", "配置方案", "报价说明"]) {
  const preview = await wb.render({ sheetName, autoCrop: "all", scale: 1, format: "png" });
  const bytes = new Uint8Array(await preview.arrayBuffer());
  const safe = sheetName.replace(/[\\/:*?"<>|]/g, "_");
  await fs.writeFile(path.join(outputDir, `${safe}.png`), bytes);
}

const output = await SpreadsheetFile.exportXlsx(wb);
await output.save(path.join(outputDir, "第三方收费项目清单.xlsx"));
console.log(path.join(outputDir, "第三方收费项目清单.xlsx"));
