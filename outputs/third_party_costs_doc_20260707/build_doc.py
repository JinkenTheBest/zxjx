from docx import Document
from docx.shared import Inches, Pt, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_TABLE_ALIGNMENT, WD_CELL_VERTICAL_ALIGNMENT
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from pathlib import Path

OUT = Path(r"D:\pyrep\zxjx\outputs\third_party_costs_doc_20260707")
DOCX = OUT / "附件五-第三方收费项目清单.docx"

NAVY = "1F4E78"
BLUE = "2E74B5"
DARK_BLUE = "1F4D78"
LIGHT_BLUE = "E8F1FA"
GRAY_FILL = "F2F4F7"
GOLD_FILL = "FFF2CC"
GREEN_FILL = "E2F0D9"
BORDER = "D9E2F3"
TEXT = "1F2937"
MUTED = "666666"

BASE_FONT = "Microsoft YaHei"
LATIN_FONT = "Calibri"

def set_run_font(run, size=None, bold=None, color=None, italic=None):
    run.font.name = BASE_FONT
    rpr = run._element.get_or_add_rPr()
    rfonts = rpr.rFonts
    if rfonts is None:
        rfonts = OxmlElement("w:rFonts")
        rpr.append(rfonts)
    rfonts.set(qn("w:ascii"), LATIN_FONT)
    rfonts.set(qn("w:hAnsi"), LATIN_FONT)
    rfonts.set(qn("w:eastAsia"), BASE_FONT)
    if size is not None:
        run.font.size = Pt(size)
    if bold is not None:
        run.bold = bold
    if italic is not None:
        run.italic = italic
    if color is not None:
        run.font.color.rgb = RGBColor.from_string(color)

def set_paragraph_font(paragraph, size=10.5, color=TEXT, bold=False):
    for run in paragraph.runs:
        set_run_font(run, size=size, color=color, bold=bold)

def set_cell_shading(cell, fill):
    tc_pr = cell._tc.get_or_add_tcPr()
    shd = tc_pr.find(qn("w:shd"))
    if shd is None:
        shd = OxmlElement("w:shd")
        tc_pr.append(shd)
    shd.set(qn("w:fill"), fill)

def set_cell_margins(cell, top=80, start=120, bottom=80, end=120):
    tc_pr = cell._tc.get_or_add_tcPr()
    tc_mar = tc_pr.first_child_found_in("w:tcMar")
    if tc_mar is None:
        tc_mar = OxmlElement("w:tcMar")
        tc_pr.append(tc_mar)
    for name, value in [("top", top), ("start", start), ("bottom", bottom), ("end", end)]:
        node = tc_mar.find(qn(f"w:{name}"))
        if node is None:
            node = OxmlElement(f"w:{name}")
            tc_mar.append(node)
        node.set(qn("w:w"), str(value))
        node.set(qn("w:type"), "dxa")

def set_table_borders(table, color=BORDER, size="4"):
    tbl_pr = table._tbl.tblPr
    borders = tbl_pr.first_child_found_in("w:tblBorders")
    if borders is None:
        borders = OxmlElement("w:tblBorders")
        tbl_pr.append(borders)
    for edge in ["top", "left", "bottom", "right", "insideH", "insideV"]:
        element = borders.find(qn(f"w:{edge}"))
        if element is None:
            element = OxmlElement(f"w:{edge}")
            borders.append(element)
        element.set(qn("w:val"), "single")
        element.set(qn("w:sz"), size)
        element.set(qn("w:space"), "0")
        element.set(qn("w:color"), color)

def set_repeat_table_header(row):
    tr_pr = row._tr.get_or_add_trPr()
    tbl_header = OxmlElement("w:tblHeader")
    tbl_header.set(qn("w:val"), "true")
    tr_pr.append(tbl_header)

def set_cell_width(cell, width_in):
    tc_pr = cell._tc.get_or_add_tcPr()
    tc_w = tc_pr.first_child_found_in("w:tcW")
    if tc_w is None:
        tc_w = OxmlElement("w:tcW")
        tc_pr.append(tc_w)
    tc_w.set(qn("w:type"), "dxa")
    tc_w.set(qn("w:w"), str(int(width_in * 1440)))

def style_table(table, widths=None, header_fill=GRAY_FILL, font_size=8.6):
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = False
    set_table_borders(table)
    for r_idx, row in enumerate(table.rows):
        if r_idx == 0:
            set_repeat_table_header(row)
        for c_idx, cell in enumerate(row.cells):
            if widths:
                set_cell_width(cell, widths[c_idx])
            set_cell_margins(cell)
            cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
            if r_idx == 0:
                set_cell_shading(cell, header_fill)
            for p in cell.paragraphs:
                p.paragraph_format.space_before = Pt(0)
                p.paragraph_format.space_after = Pt(2)
                p.paragraph_format.line_spacing = 1.08
                if r_idx == 0:
                    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
                for run in p.runs:
                    set_run_font(run, size=font_size, color=TEXT, bold=(r_idx == 0))

def add_heading(doc, text, level=1):
    p = doc.add_paragraph()
    p.style = f"Heading {level}"
    run = p.add_run(text)
    if level == 1:
        set_run_font(run, size=16, bold=True, color=BLUE)
        p.paragraph_format.space_before = Pt(16)
        p.paragraph_format.space_after = Pt(8)
    elif level == 2:
        set_run_font(run, size=13, bold=True, color=BLUE)
        p.paragraph_format.space_before = Pt(12)
        p.paragraph_format.space_after = Pt(6)
    else:
        set_run_font(run, size=12, bold=True, color=DARK_BLUE)
        p.paragraph_format.space_before = Pt(8)
        p.paragraph_format.space_after = Pt(4)
    return p

def add_body(doc, text):
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(0)
    p.paragraph_format.space_after = Pt(6)
    p.paragraph_format.line_spacing = 1.10
    run = p.add_run(text)
    set_run_font(run, size=10.5, color=TEXT)
    return p

def add_bullet(doc, text):
    p = doc.add_paragraph(style="List Bullet")
    p.paragraph_format.left_indent = Inches(0.25)
    p.paragraph_format.first_line_indent = Inches(-0.25)
    p.paragraph_format.space_after = Pt(4)
    p.paragraph_format.line_spacing = 1.15
    run = p.add_run(text)
    set_run_font(run, size=10.5, color=TEXT)
    return p

def add_callout(doc, title, body, fill=GOLD_FILL):
    table = doc.add_table(rows=1, cols=1)
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = False
    set_table_borders(table, color="E6D7A8")
    cell = table.cell(0, 0)
    set_cell_width(cell, 6.5)
    set_cell_margins(cell, top=120, bottom=120, start=160, end=160)
    set_cell_shading(cell, fill)
    p = cell.paragraphs[0]
    p.paragraph_format.space_after = Pt(4)
    r = p.add_run(title)
    set_run_font(r, size=10.5, bold=True, color=TEXT)
    p2 = cell.add_paragraph()
    p2.paragraph_format.space_after = Pt(0)
    r2 = p2.add_run(body)
    set_run_font(r2, size=10, color=TEXT)
    spacer = doc.add_paragraph()
    spacer.paragraph_format.space_after = Pt(2)

def setup_styles(doc):
    section = doc.sections[0]
    section.page_width = Inches(8.5)
    section.page_height = Inches(11)
    section.top_margin = Inches(1)
    section.bottom_margin = Inches(1)
    section.left_margin = Inches(1)
    section.right_margin = Inches(1)
    section.header_distance = Inches(0.492)
    section.footer_distance = Inches(0.492)
    normal = doc.styles["Normal"]
    normal.font.name = BASE_FONT
    rpr = normal._element.get_or_add_rPr()
    rfonts = rpr.rFonts
    if rfonts is None:
        rfonts = OxmlElement("w:rFonts")
        rpr.append(rfonts)
    rfonts.set(qn("w:ascii"), LATIN_FONT)
    rfonts.set(qn("w:hAnsi"), LATIN_FONT)
    rfonts.set(qn("w:eastAsia"), BASE_FONT)
    normal.font.size = Pt(10.5)
    normal.font.color.rgb = RGBColor.from_string(TEXT)
    normal.paragraph_format.space_after = Pt(6)
    normal.paragraph_format.line_spacing = 1.10

    for name, size, color, before, after in [
        ("Heading 1", 16, BLUE, 16, 8),
        ("Heading 2", 13, BLUE, 12, 6),
        ("Heading 3", 12, DARK_BLUE, 8, 4),
    ]:
        st = doc.styles[name]
        st.font.name = BASE_FONT
        rpr = st._element.get_or_add_rPr()
        rfonts = rpr.rFonts
        if rfonts is None:
            rfonts = OxmlElement("w:rFonts")
            rpr.append(rfonts)
        rfonts.set(qn("w:eastAsia"), BASE_FONT)
        rfonts.set(qn("w:ascii"), LATIN_FONT)
        rfonts.set(qn("w:hAnsi"), LATIN_FONT)
        st.font.size = Pt(size)
        st.font.bold = True
        st.font.color.rgb = RGBColor.from_string(color)
        st.paragraph_format.space_before = Pt(before)
        st.paragraph_format.space_after = Pt(after)

def add_header_footer(doc):
    section = doc.sections[0]
    header = section.header
    p = header.paragraphs[0]
    p.text = "附件五：第三方收费项目清单"
    p.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    set_paragraph_font(p, size=9, color=MUTED)
    footer = section.footer
    fp = footer.paragraphs[0]
    fp.text = "太原东山智鑫机械制造有限公司维修/加工项目管理系统 | 第三方费用预算附件"
    fp.alignment = WD_ALIGN_PARAGRAPH.CENTER
    set_paragraph_font(fp, size=8.5, color=MUTED)

def add_masthead(doc):
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(8)
    p.paragraph_format.space_after = Pt(2)
    run = p.add_run("附件五")
    set_run_font(run, size=11, bold=True, color=BLUE)
    title = doc.add_paragraph()
    title.paragraph_format.space_after = Pt(6)
    r = title.add_run("第三方收费项目清单")
    set_run_font(r, size=24, bold=True, color="000000")
    sub = doc.add_paragraph()
    sub.paragraph_format.space_after = Pt(14)
    r = sub.add_run("轻量维修/加工项目管理系统 | 云资源、存储、安全与运维预算")
    set_run_font(r, size=12.5, color=MUTED)

    rows = [
        ("项目名称", "太原东山智鑫机械制造有限公司维修/加工项目管理系统"),
        ("编制日期", "2026年7月7日"),
        ("适用阶段", "MVP 试运行、100 人可用版、V1.0 正式生产部署"),
        ("价格口径", "预算区间，实际以甲方选定厂商、地域、活动价、资源包和正式账单为准"),
    ]
    table = doc.add_table(rows=len(rows), cols=2)
    table.alignment = WD_TABLE_ALIGNMENT.LEFT
    table.autofit = False
    set_table_borders(table)
    widths = [1.25, 5.25]
    for i, (label, value) in enumerate(rows):
        table.cell(i, 0).text = label
        table.cell(i, 1).text = value
        for c, w in enumerate(widths):
            cell = table.cell(i, c)
            set_cell_width(cell, w)
            set_cell_margins(cell, top=80, bottom=80, start=120, end=120)
            cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
            for p in cell.paragraphs:
                p.paragraph_format.space_after = Pt(0)
                for run in p.runs:
                    set_run_font(run, size=9.5, bold=(c == 0), color=TEXT)
        set_cell_shading(table.cell(i, 0), GRAY_FILL)
    doc.add_paragraph()

def add_summary_tables(doc):
    add_heading(doc, "一、编制依据与筛选原则", 1)
    add_body(doc, "本清单依据当前项目需求、架构设计、开发计划、验收标准和使用说明编制。当前系统定位为轻量维修/加工项目管理系统，支持 PC 管理侧、手机 H5、系统内审批、报工照片上传、报表统计和规则型 AI 结果展示，计划部署到云服务器，约 100 人使用。")
    add_body(doc, "因此，本附件只列入与当前部署和运行直接相关的第三方收费项目；未在当前项目范围内的在线支付、地图定位、电子签章、OCR、原生 App 推送等不纳入本次预算。")
    add_callout(doc, "推荐结论", "正式生产环境建议按“正式生产推荐版”采购：云服务器、云数据库 MySQL、Redis、OSS、备份、基础监控、日志服务、域名和 SSL 证书。CDN、WAF、短信、真实大模型 API 和 Embedding 费用作为可选增强项或后续扩展项单独确认。")

    add_heading(doc, "二、推荐配置与年度预算", 1)
    table = doc.add_table(rows=1, cols=5)
    headers = ["方案", "适用场景", "主要配置", "年预算", "建议"]
    for i, h in enumerate(headers):
        table.cell(0, i).text = h
    data = [
        ["基础试运行版", "小范围试用、内网或低频访问", "单台云服务器、自建 MySQL/Redis、本地或 OSS 文件存储、基础 HTTPS", "约 0.8万-1.8万元/年", "仅适合试运行，不建议作为长期正式生产配置"],
        ["正式生产推荐版", "约 100 人使用，PC/H5 同时运行", "4核8G 云服务器、RDS MySQL 2核4G、Redis 1G-2G、OSS 200G、备份、监控、日志", "约 1.8万-3.5万元/年", "建议作为合同默认预算口径"],
        ["增强版", "公网正式运行、安全要求较高或后续 AI 扩展", "推荐版基础上增加 CDN、WAF、日志增强、真实大模型 API、Embedding 或 pgvector 云数据库", "约 3万-8万元/年起", "按实际启用项另行确认，AI 和安全产品费用波动较大"],
    ]
    for row in data:
        cells = table.add_row().cells
        for i, val in enumerate(row):
            cells[i].text = val
    style_table(table, widths=[1.0, 1.35, 2.0, 1.0, 1.15], header_fill=LIGHT_BLUE, font_size=8.8)
    for idx in range(1, len(table.rows)):
        set_cell_shading(table.rows[idx].cells[3], GREEN_FILL if idx == 2 else GOLD_FILL)
    doc.add_paragraph()

def add_cost_details(doc):
    add_heading(doc, "三、第三方收费项目明细", 1)
    add_body(doc, "金额单位为人民币。下表为预算区间，采购前应使用云厂商价格计算器按地域、规格、购买时长、活动折扣、资源包和续费政策重新核价。")
    headers = ["收费项/厂商", "配置详情", "有什么用", "怎么算价", "参考价格", "纳入建议"]
    rows = [
        ["域名注册及备案\n阿里云万网/腾讯云 DNSPod/华为云", "1 个主域名，按需配置 admin、api、m 等子域名；大陆服务器上线需 ICP 备案", "作为 PC 后台、H5 和 API 的访问入口", "按域名后缀和年限计费；备案本身通常免费，代办可能收费", "60-150元/年\n备案0-1000元", "必选"],
        ["SSL 证书\nLet's Encrypt/阿里云/腾讯云", "单域名 DV 证书；如需泛域名或企业型证书另行购买", "启用 HTTPS，保护登录、审批、照片上传等传输安全", "免费证书需自动续签；商业证书按证书类型、域名数和年限计费", "0-800元/年", "必选"],
        ["云服务器与公网带宽\n阿里云 ECS/腾讯云 CVM/华为云 ECS", "正式推荐 4核8G、Linux、100G SSD/ESSD、5M 公网带宽", "部署 Nginx、后端服务、静态资源、定时任务和运维脚本", "实例规格 + 云盘容量 + 公网带宽 + 使用时长；建议包年包月", "3000-7000元/年", "必选"],
        ["云数据库 MySQL\n阿里云 RDS/腾讯云 CDB/华为云 RDS", "MySQL 8.0，高可用版，2核4G，100G 存储，自动备份 7-30 天", "存储项目、工序、报工、审批、库存、成本、权限等核心业务数据", "实例规格 + 存储容量 + 备份空间 + 时长；高可用版高于单机版", "5000-12000元/年", "推荐纳入正式版"],
        ["Redis 缓存\n阿里云 Redis/腾讯云 Redis/自建", "1G-2G 标准版，100 人规模通常够用", "缓存登录、权限、临时状态、热点数据和任务状态", "按内存规格、架构和购买时长计费；也可自建但增加运维责任", "800-3000元/年", "推荐纳入正式版"],
        ["对象存储 OSS/COS/OBS\n阿里云 OSS/腾讯云 COS/华为云 OBS", "标准存储 200G 起，私有 Bucket，HTTPS 访问，生命周期管理", "存储 H5 报工照片、附件、导出文件，避免占满服务器本地磁盘", "存储容量 + 请求次数 + 外网下行流量 + 数据处理；照片越多费用越高", "300-1500元/年", "推荐纳入正式版"],
        ["PostgreSQL + pgvector\n阿里云 RDS PostgreSQL/自建", "2核4G、100G 起；用于 pgvector 扩展或向量存储边界", "当前项目已有向量存储边界；真实模型/检索接入前可先预留", "云数据库按规格、存储、备份计费；自建则占用服务器资源", "3000-10000元/年", "按 AI 方案确认"],
        ["备份与快照\n云快照/RDS 备份/云备份", "ECS 快照、数据库自动备份、OSS 生命周期或备份策略", "支持误删恢复、系统回滚、数据库故障恢复", "按快照容量、备份容量、保留周期和跨地域复制计费", "500-2000元/年", "必选"],
        ["监控告警\n阿里云云监控/腾讯云云监控/华为云 CES", "CPU、内存、磁盘、带宽、数据库连接数、接口可用性告警", "提前发现宕机、磁盘满、数据库异常和带宽异常", "基础监控多为免费；高级探测、短信/电话告警或企业版按量收费", "0-1000元/年", "必选"],
        ["日志服务\n阿里云 SLS/腾讯云 CLS/华为云 LTS", "应用日志、错误日志、Nginx 访问日志保留 30-90 天", "用于故障排查、操作审计、安全追踪和访问统计", "按写入量、存储量、索引流量和保留天数计费", "500-3000元/年", "推荐"],
        ["CDN 加速\n阿里云 CDN/腾讯云 CDN/华为云 CDN", "H5 静态资源和图片附件加速，可按流量包采购", "提升手机端访问速度，降低源站带宽压力", "按流量、带宽峰值或资源包计费；访问量越大费用越高", "500-3000元/年", "按访问量启用"],
        ["Web 应用防火墙 WAF\n阿里云 WAF/腾讯云 WAF/华为云 WAF", "入门版或基础版，保护公网域名和 API", "防 SQL 注入、XSS、恶意扫描和常见 Web 攻击", "按版本、域名数、QPS、规则扩展包和时长计费", "3000-12000元/年", "公网增强项"],
        ["邮件/短信通知\n企业邮箱/阿里云短信/腾讯云短信", "邮件可用甲方已有企业邮箱；短信预估 5000-20000 条/年", "用于系统通知、审批提醒、异常告警或验证码", "邮件按账号或发送量；短信按条数，常见约 0.03-0.06元/条", "0-1200元/年", "按通知方案启用"],
        ["真实大模型 API 与 Embedding\n阿里云百炼/腾讯混元/百度千帆等", "用于自然语言总结、问答、知识库检索；需确认模型、Embedding 维度和检索策略", "当前项目已有规则型 AI；该项用于后续接入真实模型能力", "按输入/输出 token、模型档位、并发和调用量计费，建议设月度上限", "500-5000元/月起", "预留，不纳入基础报价"],
        ["容器镜像仓库/CI/CD\n阿里云 ACR/云效/Gitee/GitHub Actions", "基础镜像仓库、构建流水线、部署流水线，可先手动发版", "便于 Docker 镜像保存、版本发布、回滚和后续多环境部署", "基础能力可能免费；企业版按实例、容量、并发、构建分钟计费", "0-3000元/年", "按运维方式启用"],
    ]
    table = doc.add_table(rows=1, cols=len(headers))
    for i, h in enumerate(headers):
        table.cell(0, i).text = h
    for row in rows:
        cells = table.add_row().cells
        for i, val in enumerate(row):
            cells[i].text = val
    style_table(table, widths=[1.15, 1.35, 1.25, 1.35, 0.8, 0.6], header_fill=LIGHT_BLUE, font_size=7.7)
    for r_idx in range(1, len(table.rows)):
        advice = table.rows[r_idx].cells[5].text
        if "必选" in advice:
            fill = GREEN_FILL
        elif "推荐" in advice or "正式" in advice:
            fill = LIGHT_BLUE
        elif "预留" in advice:
            fill = GOLD_FILL
        else:
            fill = "FFFFFF"
        set_cell_shading(table.rows[r_idx].cells[5], fill)
    doc.add_paragraph()

def add_terms(doc):
    add_heading(doc, "四、报价边界与结算方式", 1)
    for text in [
        "第三方服务费用建议由甲方自购，或由甲方授权乙方代购；域名、云账号、证书、数据库、对象存储、备份数据和账单主体建议归甲方所有。",
        "表中金额为年度预算区间，不作为云厂商最终成交价。实际费用受地域、规格、购买时长、活动价、资源包、续费折扣和实际用量影响。",
        "云服务器、数据库、Redis、OSS、备份、监控、日志服务属于正式生产环境建议纳入项；CDN、WAF、短信、AI 大模型等按启用情况另行结算。",
        "因照片附件增长、带宽流量增加、短信条数增加、AI 调用量增加、安全产品升级、数据库扩容等产生的新增或超额费用，以第三方实际账单为准。",
        "系统上线前应使用选定厂商的价格计算器重新核价，并形成正式采购清单。",
    ]:
        add_bullet(doc, text)

    add_heading(doc, "五、本次不纳入基础预算的项目", 1)
    add_body(doc, "根据当前项目需求和计划文件，以下内容不属于第一版必要第三方费用，不纳入基础报价。如后续甲方明确提出，再单独评估和报价：")
    for text in [
        "钉钉审批、企业微信审批、微信小程序和原生 App。",
        "在线支付、财务凭证、电子合同或电子签章。",
        "OCR 票据识别、地图定位、外勤轨迹、复杂消息推送。",
        "高防 DDoS、负载均衡、多可用区高可用、等保测评等高级安全合规项。",
    ]:
        add_bullet(doc, text)

    add_heading(doc, "六、价格复核来源", 1)
    add_body(doc, "以下链接用于采购前复核计费口径，正式价格以厂商报价单和账单为准：")
    refs = [
        "阿里云价格总览：https://www.aliyun.com/price/product",
        "ECS 计费概述：https://help.aliyun.com/zh/ecs/billing-overview",
        "RDS MySQL 产品页：https://cn.aliyun.com/product/rds-for-mysql",
        "OSS 产品页：https://cn.aliyun.com/product/oss",
        "CDN 计费概述：https://help.aliyun.com/zh/cdn/product-overview/billing-overview",
        "SSL 证书产品页：https://www.aliyun.com/product/cas",
        "短信服务产品页：https://www.aliyun.com/product/sms",
        "阿里云百炼产品页：https://www.aliyun.com/product/bailian",
    ]
    for ref in refs:
        add_bullet(doc, ref)

def build():
    doc = Document()
    setup_styles(doc)
    add_header_footer(doc)
    add_masthead(doc)
    add_summary_tables(doc)
    add_cost_details(doc)
    add_terms(doc)
    doc.core_properties.title = "附件五：第三方收费项目清单"
    doc.core_properties.subject = "维修/加工项目管理系统第三方云资源及服务预算"
    doc.core_properties.author = "Codex"
    doc.save(DOCX)
    print(str(DOCX))

if __name__ == "__main__":
    build()
