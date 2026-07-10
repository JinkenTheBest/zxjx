# -*- coding: utf-8 -*-
from docx import Document
from docx.shared import Inches, Pt, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_TABLE_ALIGNMENT, WD_CELL_VERTICAL_ALIGNMENT
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from pathlib import Path

out = Path(r'D:\pyrep\zxjx\docs\main-flow-development-confirmation-checklist.docx')
out.parent.mkdir(parents=True, exist_ok=True)

doc = Document()
section = doc.sections[0]
section.page_width = Inches(8.5)
section.page_height = Inches(11)
section.top_margin = Inches(1)
section.bottom_margin = Inches(1)
section.left_margin = Inches(1)
section.right_margin = Inches(1)
section.header_distance = Inches(0.492)
section.footer_distance = Inches(0.492)

BASE_FONT = 'Calibri'
CN_FONT = 'Microsoft YaHei'
BLUE = RGBColor(0x2E, 0x74, 0xB5)
DARK_BLUE = RGBColor(0x1F, 0x4D, 0x78)
INK = RGBColor(0x20, 0x2A, 0x37)
MUTED = RGBColor(0x66, 0x70, 0x85)
HEADER_FILL = 'E8EEF5'
SECTION_FILL = 'F4F6F9'

styles = doc.styles
normal = styles['Normal']
normal.font.name = BASE_FONT
normal.font.size = Pt(11)
normal.font.color.rgb = INK
normal._element.rPr.rFonts.set(qn('w:eastAsia'), CN_FONT)
normal.paragraph_format.space_after = Pt(6)
normal.paragraph_format.line_spacing = 1.25

for name, size, color, before, after in [
    ('Heading 1', 16, BLUE, 18, 10),
    ('Heading 2', 13, BLUE, 14, 7),
    ('Heading 3', 12, DARK_BLUE, 10, 5),
]:
    st = styles[name]
    st.font.name = BASE_FONT
    st.font.size = Pt(size)
    st.font.color.rgb = color
    st.font.bold = True
    st._element.rPr.rFonts.set(qn('w:eastAsia'), CN_FONT)
    st.paragraph_format.space_before = Pt(before)
    st.paragraph_format.space_after = Pt(after)
    st.paragraph_format.line_spacing = 1.25


def set_run_font(run, size=None, bold=None, color=None):
    run.font.name = BASE_FONT
    run._element.rPr.rFonts.set(qn('w:eastAsia'), CN_FONT)
    if size is not None:
        run.font.size = Pt(size)
    if bold is not None:
        run.font.bold = bold
    if color is not None:
        run.font.color.rgb = color


def shade_cell(cell, fill):
    tcPr = cell._tc.get_or_add_tcPr()
    shd = tcPr.find(qn('w:shd'))
    if shd is None:
        shd = OxmlElement('w:shd')
        tcPr.append(shd)
    shd.set(qn('w:fill'), fill)


def set_cell_margins(cell, top=80, start=120, bottom=80, end=120):
    tcPr = cell._tc.get_or_add_tcPr()
    tcMar = tcPr.first_child_found_in('w:tcMar')
    if tcMar is None:
        tcMar = OxmlElement('w:tcMar')
        tcPr.append(tcMar)
    for m, v in [('top', top), ('start', start), ('bottom', bottom), ('end', end)]:
        node = tcMar.find(qn(f'w:{m}'))
        if node is None:
            node = OxmlElement(f'w:{m}')
            tcMar.append(node)
        node.set(qn('w:w'), str(v))
        node.set(qn('w:type'), 'dxa')


def set_cell_text(cell, text, bold=False, size=9.2, color=INK, align=None):
    cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
    p = cell.paragraphs[0]
    if align is not None:
        p.alignment = align
    p.paragraph_format.space_after = Pt(0)
    p.paragraph_format.line_spacing = 1.15
    for r in p.runs:
        r.text = ''
    run = p.add_run(str(text))
    set_run_font(run, size=size, bold=bold, color=color)
    set_cell_margins(cell)


def set_table_geometry(table, widths_dxa, indent_dxa=120):
    tbl = table._tbl
    tblPr = tbl.tblPr
    tblW = tblPr.find(qn('w:tblW'))
    if tblW is None:
        tblW = OxmlElement('w:tblW')
        tblPr.append(tblW)
    tblW.set(qn('w:type'), 'dxa')
    tblW.set(qn('w:w'), str(sum(widths_dxa)))
    tblInd = tblPr.find(qn('w:tblInd'))
    if tblInd is None:
        tblInd = OxmlElement('w:tblInd')
        tblPr.append(tblInd)
    tblInd.set(qn('w:type'), 'dxa')
    tblInd.set(qn('w:w'), str(indent_dxa))
    tblLayout = tblPr.find(qn('w:tblLayout'))
    if tblLayout is None:
        tblLayout = OxmlElement('w:tblLayout')
        tblPr.append(tblLayout)
    tblLayout.set(qn('w:type'), 'fixed')
    existing_grid = tbl.tblGrid
    if existing_grid is not None:
        tbl.remove(existing_grid)
    grid = OxmlElement('w:tblGrid')
    for width in widths_dxa:
        col = OxmlElement('w:gridCol')
        col.set(qn('w:w'), str(width))
        grid.append(col)
    tbl.insert(0, grid)
    for row in table.rows:
        for idx, cell in enumerate(row.cells):
            tcPr = cell._tc.get_or_add_tcPr()
            tcW = tcPr.find(qn('w:tcW'))
            if tcW is None:
                tcW = OxmlElement('w:tcW')
                tcPr.append(tcW)
            tcW.set(qn('w:type'), 'dxa')
            tcW.set(qn('w:w'), str(widths_dxa[idx]))


def add_title(text, subtitle):
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(0)
    p.paragraph_format.space_after = Pt(3)
    run = p.add_run(text)
    set_run_font(run, size=22, bold=True, color=RGBColor(0x0B, 0x25, 0x45))
    p2 = doc.add_paragraph()
    p2.paragraph_format.space_after = Pt(12)
    r2 = p2.add_run(subtitle)
    set_run_font(r2, size=10.5, color=MUTED)


def add_note(title, body):
    table = doc.add_table(rows=1, cols=1)
    table.alignment = WD_TABLE_ALIGNMENT.LEFT
    table.style = 'Table Grid'
    set_table_geometry(table, [9360])
    cell = table.cell(0, 0)
    shade_cell(cell, SECTION_FILL)
    set_cell_margins(cell, top=120, bottom=120, start=160, end=160)
    p = cell.paragraphs[0]
    p.paragraph_format.space_after = Pt(3)
    r = p.add_run(title)
    set_run_font(r, size=10.5, bold=True, color=DARK_BLUE)
    p2 = cell.add_paragraph()
    p2.paragraph_format.space_after = Pt(0)
    r2 = p2.add_run(body)
    set_run_font(r2, size=9.5, color=INK)
    doc.add_paragraph().paragraph_format.space_after = Pt(2)


def add_section_heading(text):
    doc.add_heading(text, level=1)


def add_check_table(rows):
    headers = ['编号', '确认事项', '需要确认的问题', '选项 / 影响提示', '确认结果']
    widths = [720, 1440, 3000, 2760, 1440]
    table = doc.add_table(rows=1, cols=5)
    table.alignment = WD_TABLE_ALIGNMENT.LEFT
    table.style = 'Table Grid'
    set_table_geometry(table, widths)
    for i, h in enumerate(headers):
        cell = table.rows[0].cells[i]
        shade_cell(cell, HEADER_FILL)
        set_cell_text(cell, h, bold=True, size=9.5, color=DARK_BLUE, align=WD_ALIGN_PARAGRAPH.CENTER)
    for row in rows:
        cells = table.add_row().cells
        for i, val in enumerate(row):
            align = WD_ALIGN_PARAGRAPH.CENTER if i in (0, 4) else WD_ALIGN_PARAGRAPH.LEFT
            set_cell_text(cells[i], val, size=9.0, align=align)
    doc.add_paragraph().paragraph_format.space_after = Pt(3)


def add_simple_table(rows):
    widths = [1800, 7560]
    table = doc.add_table(rows=1, cols=2)
    table.alignment = WD_TABLE_ALIGNMENT.LEFT
    table.style = 'Table Grid'
    set_table_geometry(table, widths)
    for i, h in enumerate(['项目', '内容']):
        cell = table.rows[0].cells[i]
        shade_cell(cell, HEADER_FILL)
        set_cell_text(cell, h, bold=True, size=9.5, color=DARK_BLUE, align=WD_ALIGN_PARAGRAPH.CENTER)
    for k, v in rows:
        cells = table.add_row().cells
        set_cell_text(cells[0], k, bold=True, size=9.2, color=DARK_BLUE, align=WD_ALIGN_PARAGRAPH.CENTER)
        set_cell_text(cells[1], v, size=9.2)
    doc.add_paragraph().paragraph_format.space_after = Pt(3)

header = section.header.paragraphs[0]
header.text = '主流程开发确认清单'
header.alignment = WD_ALIGN_PARAGRAPH.RIGHT
for run in header.runs:
    set_run_font(run, size=9, color=MUTED)
footer = section.footer.paragraphs[0]
footer.text = '供业务确认后进入开发拆分与排期'
footer.alignment = WD_ALIGN_PARAGRAPH.CENTER
for run in footer.runs:
    set_run_font(run, size=9, color=MUTED)

add_title('主流程开发确认清单', '用于确认工作联系单/订单、派工、技术准备、验收、返修、入库、出库及自定义字段等开发前置规则')
add_note('填写说明', '请业务负责人逐项填写“确认结果”。P0 项建议全部确认后再进入核心流程开发；P1 可在首轮开发前确认；P2 可后置到二期或单独专题。')

add_section_heading('一、已确认事项')
add_simple_table([
    ('工作联系单 / 订单', '工作联系单本质上就是项目/订单主单，优先复用并扩展 project_base，不新增独立工作联系单表。'),
    ('项目编号', '项目编号可以使用 UUID。若后续需要业务编号规则，应另行确认。'),
    ('成品入库', '入库必须增加库存，并写入库存流水。'),
    ('出库 / 发货', '出库或发货必须扣减库存，并写入库存流水。'),
    ('自定义字段', '所有主流程单据都要支持可配置自定义字段，但状态、库存、编号、项目关联、审计字段和流水关联必须保留为固定字段。'),
])

add_section_heading('二、P0 必须确认 - 不确认不建议直接开发')
p0 = [
    ('P0-01', '主流程最终节点', '订单/开单 -> 派工 -> 技术/生产准备 -> 生产执行 -> 验收 -> 入库 -> 出库/发货，是否作为最终主线？是否还有缺失节点？', '若主线不定，状态机、菜单、权限、数据模型都会反复返工。', ''),
    ('P0-02', '工作联系单字段补齐', '工作联系单作为项目/订单后，是否必须补齐纸质单字段：客户、日期、产品名称型号、数量、单位、维修/制作、备注、经营部、生产部、维修车间？', '可选择固定字段或自定义字段。业务检索、统计、打印所需字段建议固定化。', ''),
    ('P0-03', '派工单归属', '派工单是独立单据，还是复用 project_process_task？是否需要保留纸质“修制品指令书”的单据样式？', '独立单据更贴近纸质流程；复用工序任务开发较快但单据语义较弱。', ''),
    ('P0-04', '派工变更规则', '派工是否允许多次派工、补派工、改派、撤回派工？是否要记录派工历史？', '这是状态机和审计规则，不能用临时代码猜。若允许改派，需确认旧负责人任务如何处理。', ''),
    ('P0-05', '派工粒度', '派工到车间、班组、个人，还是三者都支持？一个工序是否只能一个主负责人？', '影响表结构、权限、移动端“我的任务”和数据权限。', ''),
    ('P0-06', '技术准备节点', '技术准备是独立节点、派工单字段、还是生产执行前确认？是否需要审批？', '审批会进入 BPM；确认则只需操作记录和状态流转。', ''),
    ('P0-07', '技术资料交底', '图纸、工艺、技术要求、安全注意事项是否必须作为技术准备固定字段？是否必须上传附件？', '若需检索/打印/验收追溯，建议固定字段；补充项可走自定义字段。', ''),
    ('P0-08', '生产执行记录', '生产执行主要通过报工记录承载，还是需要独立生产执行单？', '复用报工开发较快；独立执行单更适合过程状态和工时/安全/质检汇总。', ''),
    ('P0-09', '验收单归属', '产品验收是否需要独立验收单？还是入库单上直接记录验收员和验收结果？', '独立验收单更适合返修闭环；入库单验收较简单。', ''),
    ('P0-10', '验收结果', '验收结果是否只有合格/不合格？是否需要让步接收、部分合格、退回等结果？', '影响入库是否允许、返修是否触发、统计口径。', ''),
    ('P0-11', '不合格流向', '验收不合格后，是退回生产执行、进入返修单，还是返回派工重新安排？', '这是闭环主状态机关键分支。', ''),
    ('P0-12', '返修闭环', '返修是否允许多轮循环？每轮是否记录原因、整改人、整改措施、复验结果？', '多轮返修需要轮次/父子关系/历史记录；单轮实现较简单。', ''),
    ('P0-13', '复验单', '复验是否独立单据，还是验收单的下一次记录？', '独立单据利于追溯；复用验收记录需明确轮次字段。', ''),
    ('P0-14', '计划审批单归属', '计划审批单是独立审批单，还是复用现有领料/费用审批？审批内容包括用料、费用、工期、工艺、外协中的哪些？', '若独立审批，需要新增 BPM 对象、状态机、权限和回调。', ''),
    ('P0-15', '主状态机', '项目/订单主单有哪些状态？例如草稿、已开单、已派工、技术准备中、生产中、待验收、返修中、已入库、已发货、已关闭、已作废。', '必须列出允许动作、前置状态、目标状态、操作角色。', ''),
    ('P0-16', '单据状态机', '派工单、技术准备单、验收单、返修单、入库单、出库单各自有哪些状态？', '每张单据至少要明确草稿/已确认/已作废/已关闭等状态是否存在。', ''),
    ('P0-17', '库存对象口径', '入库/出库操作的是成品、半成品、维修件，还是继续复用 project_material？是否需要独立产品/成品档案？', '若成品和材料混用，会影响库存查询、成本和报表口径。', ''),
    ('P0-18', '入库确认规则', '入库是否允许撤销？确认后是否禁止修改？入库数量能否部分入库？', '影响库存流水幂等、反向流水和单据锁定规则。', ''),
    ('P0-19', '出库确认规则', '出库是否允许撤销？库存不足是否直接禁止？是否允许部分出库/多次发货？', '影响可用库存、发货状态、客户收货确认。', ''),
    ('P0-20', '库存流水幂等', '同一入库/出库单重复确认时，是直接拒绝、幂等返回成功，还是允许反复生成流水？', '建议幂等且不重复生成流水。需业务确认。', ''),
    ('P0-21', '权限角色', '经营部、生产部、车间、技术、验收、仓库、财务分别能创建、修改、确认、审批、作废哪些单据？', '权限不清会导致菜单、接口、数据权限返工。', ''),
    ('P0-22', 'PC / H5 边界', '哪些操作在 PC 做，哪些操作在手机 H5 做？车间报工、验收、入库、出库是否需要移动端？', '影响前端工作量、接口形态和权限边界。', ''),
    ('P0-23', '自定义字段落地范围', '每张主流程单据是否都需要独立对象定义、表单配置、列表配置、字段权限、搜索索引？', '仅有 custom_data 不等于完整可配置；需要确认配置管理范围。', ''),
    ('P0-24', '自定义字段与固定字段边界', '哪些字段必须固定化？哪些允许作为自定义字段？', '状态、库存、编号、项目关联、操作人、审计、流水链接不能放进自定义字段替代。', ''),
]
add_check_table(p0)

add_section_heading('三、P1 建议确认 - 首轮开发前尽量确认')
p1 = [
    ('P1-01', '单据编号规则', '派工单、验收单、返修单、入库单、出库单是否使用 UUID，还是使用 RK-202607-001 这类业务编号？', '业务编号更利于纸质流转和对账；UUID 更快但不友好。', ''),
    ('P1-02', '打印样式', '是否需要按现有纸质单据原样打印工作联系单、指令书、入库单、送货单？', '若需要，字段和布局需先稳定。', ''),
    ('P1-03', '附件/照片要求', '哪些单据必须支持附件或拍照？验收、返修、报工是否必须有图片证据？', '影响 H5 上传、存储目录、验收规则。', ''),
    ('P1-04', '客户签收', '出库/送货单是否需要客户签收、车牌、收货人、签收时间？', '影响发货完成状态和追溯。', ''),
    ('P1-05', '费用/成本联动', '返修、领料、外协、人工工时是否自动归集到项目成本？', '影响成本台账与利润统计。', ''),
    ('P1-06', '报表口径', '主流程需要哪些固定报表：在制、待验收、返修率、入库量、发货量、库存、工时、延期？', '影响字段固定化和查询索引。', ''),
    ('P1-07', '数据权限', '项目、工序、报工、验收、库存单据是否按部门/负责人隔离？仓库/财务是否能看全部？', '影响 SQL 数据权限和接口返回范围。', ''),
    ('P1-08', '作废/删除规则', '各单据允许物理删除、逻辑删除，还是只能作废？确认后是否可作废？', '影响审计和库存反冲。', ''),
    ('P1-09', '历史追溯', '派工变更、验收返修、出入库撤销是否需要完整操作日志可查询？', '若需要，不能只覆盖主表字段。', ''),
    ('P1-10', '字段权限', '不同角色是否能看到/编辑不同自定义字段？是否按审批节点控制字段只读/隐藏？', '现有字段权限体系可承载，但要确认规则。', ''),
    ('P1-11', '数据导入', '是否需要从 Excel 导入项目/物料/产品/库存初始数据？', '影响初始化和验收准备。', ''),
    ('P1-12', '消息通知', '派工、待验收、不合格返修、入库、出库是否要通知相关人员？', '影响站内信、任务中心或移动端提醒。', ''),
]
add_check_table(p1)

add_section_heading('四、P2 可后置 - 二期或专题确认')
p2 = [
    ('P2-01', 'AI 介入主流程', '是否在开单、领料、返修、库存异常时触发 AI 风险分析？', '可后置，不阻塞主流程状态机。', ''),
    ('P2-02', '向量检索/知识库', '图纸、工艺、历史返修记录是否进入知识库检索？', '需要模型、embedding 维度、数据权限策略。', ''),
    ('P2-03', '质量追溯', '是否需要按产品、批次、客户、工序追溯质量问题？', '可能需要批次/序列号模型。', ''),
    ('P2-04', '外协/委外', '是否存在外协维修/加工流程？是否需要外协出入库和对账？', '建议独立专题确认。', ''),
    ('P2-05', '100 人试运行', '验收是否需要真实并发/多角色试运行记录？', '属于环境和组织验证，不是单纯代码项。', ''),
    ('P2-06', '高级报表', '是否需要利润排行、返修统计、产能统计、客户维度趋势等高级报表？', '等主流程数据稳定后再做更稳。', ''),
]
add_check_table(p2)

add_section_heading('五、开发分批建议')
add_simple_table([
    ('第一批', '只做已确认内容：project_base 承载订单/项目、成品入库增加库存、成品出库扣减库存、所有已确认单据接入自定义字段框架。'),
    ('第二批', '在 P0 状态机确认后开发派工、技术准备、验收、返修/复验闭环。'),
    ('第三批', '在审批归属确认后开发计划审批单或复用审批流，并补齐 BPM 配置、权限和回调。'),
    ('并行边界', '子代理可做只读审计、文档、前端低耦合页面；状态机、库存流水、BPM、seed、权限测试必须主线串行。'),
])

add_section_heading('六、确认签署')
add_simple_table([
    ('业务负责人', '姓名 / 日期：'),
    ('生产负责人', '姓名 / 日期：'),
    ('仓库负责人', '姓名 / 日期：'),
    ('技术负责人', '姓名 / 日期：'),
    ('项目负责人', '姓名 / 日期：'),
])

for p in doc.paragraphs:
    for run in p.runs:
        set_run_font(run)

doc.save(out)
print(str(out))
