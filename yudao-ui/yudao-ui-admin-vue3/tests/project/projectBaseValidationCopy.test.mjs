import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import path from 'node:path'
import test from 'node:test'
import { fileURLToPath } from 'node:url'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')

test('项目表单必填校验使用中文提示', async () => {
  const source = await readFile(path.join(root, 'src/views/project/base/index.vue'), 'utf8')
  assert.match(source, /:rules="createFormRules"/)
  for (const message of ['请输入项目名称', '请选择项目类型', '请选择客户', '请输入产品数量']) {
    assert.match(source, new RegExp(message))
  }
  assert.doesNotMatch(source, /projectName is required/)
})
