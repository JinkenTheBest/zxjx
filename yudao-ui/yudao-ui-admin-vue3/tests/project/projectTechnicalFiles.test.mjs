import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import ts from 'typescript'
import { ref, computed } from 'vue'
const files = [new URL('../../src/views/project/shared/ProjectTechnicalFiles.vue', import.meta.url), new URL('../../../../mobile-h5/src/views/projectBusiness/components/ProjectTechnicalFiles.vue', import.meta.url)]
for (const [i, file] of files.entries()) {
  test(`${i ? 'H5' : 'PC'} 技术附件刷新、空/失败、项目切换隔离`, async () => {
    const source = readFileSync(file, 'utf8').match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1].replace(/^import.*$/gm, '')
    const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
    const props = { projectId: '1' }
    const dto = (id, v) => ({ id: '10', projectId: id, drawingFiles: [{ name: v, url: `https://example.test/${v}` }] })
    const api = { getLatestByProject: async id => dto(id, 'V1') }, request = { get: async () => [] }
    const s = new Function('ref', 'computed', 'watch', 'onBeforeUnmount', 'defineProps', 'ProjectTechnicalPrepareApi', 'getTechnicalDrawings', 'request', `${code}; return { prepare, files, loading, error, load }`)(ref, computed, () => {}, () => {}, () => props, api, value => value.drawingFiles, request)
    await s.load(); assert.equal(s.files.value[0].name, 'V1')
    api.getLatestByProject = async id => dto(id, 'V2'); await s.load(); assert.equal(s.files.value[0].name, 'V2')
    let release; api.getLatestByProject = () => new Promise(resolve => { release = resolve }); const old = s.load()
    props.projectId = '2'; api.getLatestByProject = async id => dto(id, 'B'); await s.load(); release(dto('1', 'A')); await old
    assert.equal(s.prepare.value.projectId, '2'); assert.equal(s.files.value[0].name, 'B')
    api.getLatestByProject = async () => null; await s.load(); assert.equal(s.prepare.value, undefined); assert.equal(s.error.value, '')
    api.getLatestByProject = async id => dto(id, 'V3'); request.get = async () => { throw new Error('SQL stack') }; await s.load()
    assert.equal(s.prepare.value, undefined); assert.deepEqual(s.files.value, []); assert.equal(s.error.value, '项目技术资料加载失败，请重试')
  })
}
