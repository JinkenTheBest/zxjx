import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import ts from 'typescript'

const root = resolve(import.meta.dirname, '../src')
const query = { reportCode: 'cost_structure', filters: [{ fieldCode: 'amount', operator: 'gt', value: '0.01' }], groupBy: ['dimension'], sorts: [{ fieldCode: 'amount', order: 'desc' }], asOfDate: '2026-10-29' }

// Small uncompressed ZIP fixture containing the two required XLSX entry names.
function workbook(zip64 = false) {
  const entries = ['[Content_Types].xml', 'xl/workbook.xml'], chunks = [], central = []
  let offset = 0
  for (const name of entries) {
    const bytes = Buffer.from(name), local = Buffer.alloc(30 + bytes.length)
    local.writeUInt32LE(0x04034b50); local.writeUInt16LE(20, 4); local.writeUInt16LE(bytes.length, 26); bytes.copy(local, 30)
    const directory = Buffer.alloc(46 + bytes.length)
    directory.writeUInt32LE(0x02014b50); directory.writeUInt16LE(20, 4); directory.writeUInt16LE(20, 6); directory.writeUInt16LE(bytes.length, 28); directory.writeUInt32LE(offset, 42); bytes.copy(directory, 46)
    chunks.push(local); central.push(directory); offset += local.length
  }
  const directory = Buffer.concat(central), end = Buffer.alloc(22)
  end.writeUInt32LE(0x06054b50); end.writeUInt16LE(entries.length, 8); end.writeUInt16LE(entries.length, 10); end.writeUInt32LE(directory.length, 12); end.writeUInt32LE(offset, 16)
  const extension = Buffer.alloc(zip64 ? 76 : 0)
  if (zip64) {
    extension.writeUInt32LE(0x06064b50, 0); extension.writeBigUInt64LE(44n, 4)
    extension.writeBigUInt64LE(BigInt(entries.length), 24); extension.writeBigUInt64LE(BigInt(entries.length), 32)
    extension.writeBigUInt64LE(BigInt(directory.length), 40); extension.writeBigUInt64LE(BigInt(offset), 48)
    extension.writeUInt32LE(0x07064b50, 56); extension.writeBigUInt64LE(BigInt(offset + directory.length), 64); extension.writeUInt32LE(1, 72)
    end.writeUInt16LE(0xffff, 8); end.writeUInt16LE(0xffff, 10); end.writeUInt32LE(0xffffffff, 12); end.writeUInt32LE(0xffffffff, 16)
  }
  const bytes = Buffer.concat([...chunks, directory, extension, end])
  return bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength)
}
const bytes = text => new TextEncoder().encode(text).buffer
const response = data => ({ statusCode: 200, header: { 'Content-Type': 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }, data: data || workbook() })
function preprocess(source, platform) {
  const active = [true]
  return source.split('\n').filter(line => {
    const ifdef = line.match(/^\s*\/\/\s*#ifdef\s+(\S+)/)
    if (ifdef) { active.push(active.at(-1) && ifdef[1] === platform); return false }
    if (/^\s*\/\/\s*#endif/.test(line)) { active.pop(); return false }
    return active.at(-1)
  }).join('\n')
}
function harness(platform, options = {}) {
  const requests = [], writes = [], opened = [], deleted = [], downloads = [], urls = [], revoked = [], redirects = [], storage = new Map()
  let available = true
  const anchor = { href: '', download: '', remove() {}, click() { if (options.clickFail) throw new Error('raw DOM stack'); downloads.push({ href: this.href, name: this.download }) } }
  const env = {
    uni: {
      env: { USER_DATA_PATH: '/private/task-test' },
      getStorageSync: key => storage.get(key), setStorageSync: (key, value) => storage.set(key, value), removeStorageSync: key => storage.delete(key),
      request(req) { requests.push(req); if (options.request) options.request(req); else req.success(response()) },
      reLaunch(req) { redirects.push(req.url); req.success() },
      getFileSystemManager: () => ({
        writeFile(req) { writes.push(req); if (options.write) options.write(req); else req.success({}) },
        unlink(req) { deleted.push(req.filePath); if (options.unlinkFail) req.fail({ errMsg: 'raw file stack' }); else req.success({}) }
      }),
      openDocument(req) { opened.push(req); if (options.open) options.open(req); else req.success({}) }
    },
    document: { createElement: () => anchor, body: { appendChild() {} } },
    URL: { createObjectURL(blob) { if (options.urlFail) throw new Error('raw URL stack'); urls.push(blob); return 'blob:test' }, revokeObjectURL(url) { revoked.push(url) } },
    Blob, ArrayBuffer, Uint8Array, DataView,
    setTimeout(fn) { fn(); return 1 }
  }
  const cache = new Map()
  function load(path) {
    const file = resolve(root, path)
    if (cache.has(file)) return cache.get(file)
    if (!existsSync(file)) return { exportProjectReport: async () => { throw new Error('报表导出：尚未实现') } }
    let source = preprocess(readFileSync(file, 'utf8'), platform).replaceAll('import.meta.env', '{}')
    const exports = {}; cache.set(file, exports)
    const require = name => load(name.startsWith('@/') ? name.slice(2) + '.ts' : resolve(dirname(file), name) + '.ts')
    new Function('exports', 'require', ...Object.keys(env), ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText)(exports, require, ...Object.values(env))
    return exports
  }
  const session = load('platform/session.ts')
  session.saveSession({ accessToken: 'test-token', tenantId: '166' })
  return { ...env, requests, writes, opened, deleted, downloads, urls, revoked, redirects, session, load, export: (...args) => load('platform/reportExport.ts').exportProjectReport(...args), current: () => available, cancel: () => { available = false } }
}
for (const platform of ['H5', 'MP-WEIXIN']) {
  test(`${platform} 接受ZIP64格式Excel并保留原始字节`, async () => {
    const data = workbook(true), h = harness(platform, { request: req => req.success(response(data)) })
    await h.export(query, '报表.xlsx', h.current)
    assert.deepEqual(platform === 'H5' ? await h.urls[0].arrayBuffer() : h.writes[0].data, data)
  })
  test(`${platform} 原生请求同步异常转换为中文业务失败`, async () => {
    const h = harness(platform, { request() { throw new Error('raw native exception') } })
    await assert.rejects(h.export(query, '报表.xlsx', h.current), error => /报表导出/.test(error.message) && !/raw native/.test(error.message))
    assert.equal(h.writes.length + h.downloads.length, 0)
  })
  test(`${platform} JSON响应类型即使携带ZIP字节也不得落盘`, async () => {
    const h = harness(platform, { request: req => req.success({ ...response(), header: { 'content-type': 'application/json' } }) })
    await assert.rejects(h.export(query, '报表.xlsx', h.current), /报表导出.*文件/)
    assert.equal(h.writes.length + h.downloads.length, 0)
  })
  test(`${platform} 同查询条件POST、真实会话头、二进制完整保存`, async () => {
    const h = harness(platform)
    await h.export(query, '成本结构.xlsx', h.current)
    assert.equal(h.requests.length, 1)
    const req = h.requests[0]
    assert.equal(req.url, 'http://127.0.0.1:48080/admin-api/project/report/export')
    assert.equal(req.method, 'POST'); assert.equal(req.responseType, 'arraybuffer')
    assert.equal(req.header.Authorization, 'Bearer test-token'); assert.equal(req.header['tenant-id'], '166')
    assert.deepEqual(JSON.parse(req.data), query)
    if (platform === 'H5') {
      assert.equal(h.downloads[0].name, '成本结构.xlsx'); assert.equal(h.urls[0].type, 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet')
      assert.deepEqual(await h.urls[0].arrayBuffer(), workbook()); assert.deepEqual(h.revoked, ['blob:test']); assert.equal(h.writes.length, 0)
    } else {
      assert.deepEqual(h.writes[0].data, workbook()); assert.match(h.writes[0].filePath, /^\/private\/task-test\/report-\d+-\d+-成本结构\.xlsx$/)
      assert.equal(h.opened[0].filePath, h.writes[0].filePath); assert.equal(h.opened[0].fileType, 'xlsx'); assert.equal(h.opened[0].showMenu, true); assert.equal(h.downloads.length, 0)
    }
  })
  test(`${platform} 离页或撤权之前零请求，下载中撤权零保存`, async () => {
    const h = harness(platform, { request: req => { h.cancel(); req.success(response()) } })
    await assert.rejects(h.export(query, '报表.xlsx', h.current), /报表导出.*(取消|权限|页面)/)
    assert.equal(h.writes.length + h.downloads.length, 0)
    await assert.rejects(h.export(query, '报表.xlsx', h.current), /报表导出/)
    assert.equal(h.requests.length, 1)
  })
  for (const changed of [{ accessToken: 'other', tenantId: '166' }, { accessToken: 'test-token', tenantId: '167' }]) test(`${platform} 请求中切换会话拒绝保存 ${changed.tenantId}`, async () => {
    const h = harness(platform, { request: req => { h.session.saveSession(changed); req.success(response()) } })
    await assert.rejects(h.export(query, '报表.xlsx', h.current), /报表导出.*(会话|登录)/)
    assert.equal(h.writes.length + h.downloads.length, 0)
  })
  test(`${platform} 未登录不发请求，401清会话返回登录`, async () => {
    const h = harness(platform, { request: req => req.success({ ...response(), statusCode: 401 }) })
    await assert.rejects(h.export(query, '报表.xlsx', h.current), /登录/)
    assert.equal(h.session.hasSession(), false); assert.equal(h.redirects.length, 1)
    await assert.rejects(h.export(query, '报表.xlsx', h.current), /登录/)
    assert.equal(h.requests.length, 1); assert.equal(h.writes.length + h.downloads.length, 0)
  })
  for (const invalid of [bytes('{"code":403,"msg":"权限不足"}'), bytes('<html>server error</html>'), new Uint8Array([80, 75, 3, 4]).buffer, new ArrayBuffer(0)]) test(`${platform} 不把非Excel字节保存为文件 ${invalid.byteLength}`, async () => {
    const h = harness(platform, { request: req => req.success(response(invalid)) })
    await assert.rejects(h.export(query, '报表.xlsx', h.current), /报表导出.*(文件|格式|结果)/)
    assert.equal(h.writes.length + h.downloads.length, 0)
  })
  for (const status of [403, 500]) test(`${platform} HTTP ${status} 明确失败`, async () => {
    const h = harness(platform, { request: req => req.success({ ...response(), statusCode: status }) })
    await assert.rejects(h.export(query, '报表.xlsx', h.current), new RegExp(`报表导出.*${status}`))
    assert.equal(h.writes.length + h.downloads.length, 0)
  })
  test(`${platform} 网络失败不保存`, async () => {
    const h = harness(platform, { request: req => req.fail({ errMsg: 'raw network stack' }) })
    await assert.rejects(h.export(query, '报表.xlsx', h.current), /报表导出.*网络/)
    assert.equal(h.writes.length + h.downloads.length, 0)
  })
  test(`${platform} 并发拒绝且首次失败后可重试`, async () => {
    let pending
    const h = harness(platform, { request: req => { pending = req } })
    const first = h.export(query, '报表.xlsx', h.current).then(() => undefined, error => error)
    await assert.rejects(h.export(query, '报表.xlsx', h.current), /正在|重复/)
    pending.fail({}); assert.match((await first).message, /网络/)
    const next = h.export(query, '报表.xlsx', h.current); pending.success(response()); await next
    assert.equal(h.requests.length, 2)
  })
}
test('H5 下载触发失败仍清理对象URL且中文报错', async () => {
  const h = harness('H5', { clickFail: true })
  await assert.rejects(h.export(query, '报表.xlsx', h.current), error => /报表导出.*下载/.test(error.message) && !/raw DOM/.test(error.message))
  assert.deepEqual(h.revoked, ['blob:test'])
})
test('H5 Blob URL生成失败显性化', async () => {
  const h = harness('H5', { urlFail: true })
  await assert.rejects(h.export(query, '报表.xlsx', h.current), /报表导出.*下载/)
  assert.equal(h.downloads.length, 0)
})
test('微信写文件失败不打开，打开失败明确提示', async () => {
  const h = harness('MP-WEIXIN', { write: req => req.fail({}) })
  await assert.rejects(h.export(query, '报表.xlsx', h.current), /报表导出.*保存/); assert.equal(h.opened.length, 0)
  const k = harness('MP-WEIXIN', { open: req => req.fail({ errMsg: 'raw open stack' }) })
  await assert.rejects(k.export(query, '报表.xlsx', k.current), /报表导出.*打开/)
  assert.equal(k.writes.length, 1); assert.deepEqual(k.deleted, [])
})
for (const change of ['离页', '撤权', '切换账号', '切换租户']) test(`微信打开等待期间${change}后打开失败，只清理本次文件`, async () => {
  let pending, notifyOpened, allowed = true
  const waiting = new Promise(resolve => { notifyOpened = resolve })
  const h = harness('MP-WEIXIN', { open(req) {
    if (h.opened.length === 1) req.success({})
    else { pending = req; notifyOpened() }
  } })
  await h.export(query, '历史报表.xlsx', h.current)
  const result = assert.rejects(h.export(query, '本次报表.xlsx', () => h.current() && allowed), /报表导出.*(取消|会话.*变化)/)
  await waiting
  if (change === '离页') h.cancel()
  if (change === '撤权') allowed = false
  if (change === '切换账号') h.session.saveSession({ accessToken: 'other', tenantId: '166' })
  if (change === '切换租户') h.session.saveSession({ accessToken: 'test-token', tenantId: '167' })
  pending.fail({ errMsg: 'raw open stack' })
  await result
  assert.equal(h.writes.length, 2)
  assert.deepEqual(h.deleted, [h.writes[1].filePath])
  assert.notEqual(h.writes[0].filePath, h.writes[1].filePath)
})

test('微信打开等待期间撤权后打开失败，清理失败保持中文错误', async () => {
  let pending, notifyOpened
  const waiting = new Promise(resolve => { notifyOpened = resolve })
  const h = harness('MP-WEIXIN', { unlinkFail: true, open(req) { pending = req; notifyOpened() } })
  const result = assert.rejects(h.export(query, '报表.xlsx', h.current), /报表导出.*清理失败/)
  await waiting
  h.cancel(); pending.fail({ errMsg: 'raw open stack' })
  await result
  assert.deepEqual(h.deleted, [h.writes[0].filePath])
})

test('微信写入期间撤权清理本次文件，不再打开', async () => {
  const h = harness('MP-WEIXIN', { write: req => { h.cancel(); req.success({}) } })
  await assert.rejects(h.export(query, '报表.xlsx', h.current), /报表导出.*(取消|页面|权限)/)
  assert.equal(h.opened.length, 0); assert.deepEqual(h.deleted, [h.writes[0].filePath])
})
test('微信撤销后清理失败显性化', async () => {
  const h = harness('MP-WEIXIN', { unlinkFail: true, write: req => { h.cancel(); req.success({}) } })
  await assert.rejects(h.export(query, '报表.xlsx', h.current), /报表导出.*清理/)
  assert.equal(h.opened.length, 0)
})
test('微信文件名仅保存到当前应用目录且固定xlsx', async () => {
  const h = harness('MP-WEIXIN')
  await h.export(query, '../../成本:结构.xls', h.current)
  assert.match(h.writes[0].filePath, /^\/private\/task-test\/report-\d+-\d+-[^/\\]+\.xlsx$/)
})
