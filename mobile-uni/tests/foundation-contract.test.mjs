import assert from 'node:assert/strict'
import { readFileSync, existsSync } from 'node:fs'
import { join } from 'node:path'
import test from 'node:test'

const root = join(import.meta.dirname, '..')

const read = (path) => {
  const absolutePath = join(root, path)
  assert.equal(existsSync(absolutePath), true, `缺少文件：${path}`)
  return readFileSync(absolutePath, 'utf8')
}

const readJson = (path) => JSON.parse(read(path))

test('只提供 H5 与微信小程序开发构建入口', () => {
  const pkg = readJson('package.json')
  assert.equal(pkg.scripts['dev:h5'], 'uni')
  assert.equal(pkg.scripts['dev:mp-weixin'], 'uni -p mp-weixin')
  assert.equal(pkg.scripts['build:h5'], 'uni build')
  assert.equal(pkg.scripts['build:mp-weixin'], 'uni build -p mp-weixin')
  assert.equal(Object.keys(pkg.scripts).some((name) => name.includes('app')), false)
  assert.ok(pkg.dependencies['@dcloudio/uni-h5'])
  assert.ok(pkg.dependencies['@dcloudio/uni-mp-weixin'])
  assert.equal(pkg.dependencies['@dcloudio/uni-app-plus'], undefined)
})

test('H5 固定 5175 且直连 48080，不配置代理', () => {
  const vite = read('vite.config.ts')
  const env = read('.env.development')
  assert.match(vite, /port:\s*5175/)
  assert.match(vite, /strictPort:\s*true/)
  assert.doesNotMatch(vite, /proxy\s*:/)
  assert.match(env, /VITE_API_BASE_URL=http:\/\/127\.0\.0\.1:48080\/admin-api/)
})

test('清单只声明 H5 与微信小程序配置', () => {
  const manifest = readJson('src/manifest.json')
  assert.equal(manifest.vueVersion, '3')
  assert.ok(manifest.h5)
  assert.ok(manifest['mp-weixin'])
  assert.equal(manifest['app-plus'], undefined)
})

test('跨端公共能力按职责拆分', () => {
  const required = [
    'src/platform/storage.ts',
    'src/platform/session.ts',
    'src/platform/permissions.ts',
    'src/platform/navigation.ts',
    'src/platform/request.ts',
    'src/platform/files.ts'
  ]
  required.forEach(read)
})

test('公共能力不直接依赖浏览器专属 API', () => {
  const files = [
    'src/platform/storage.ts',
    'src/platform/session.ts',
    'src/platform/permissions.ts',
    'src/platform/navigation.ts',
    'src/platform/request.ts',
    'src/platform/files.ts'
  ]
  const source = files.map(read).join('\n')
  assert.doesNotMatch(source, /\bwindow\b/)
  assert.doesNotMatch(source, /\blocalStorage\b/)
  assert.doesNotMatch(source, /\bFormData\b/)
  assert.doesNotMatch(source, /\bFile\b/)
  assert.match(source, /uni\.request/)
  assert.match(source, /uni\.uploadFile/)
})

test('视觉基线包含全部关键状态和减少动效策略', () => {
  const page = read('src/pages/foundation/index.vue')
  const styles = read('src/styles/theme.scss')
  for (const label of ['加载中', '暂无数据', '加载失败', '暂无权限', '提交中']) {
    assert.match(page, new RegExp(label))
  }
  assert.match(styles, /--zx-color-canvas:\s*#f6f5f1/i)
  assert.match(styles, /prefers-reduced-motion/)
})

