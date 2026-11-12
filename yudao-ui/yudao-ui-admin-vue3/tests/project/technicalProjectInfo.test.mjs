import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import ts from 'typescript'
import { ref, computed } from 'vue'
const files = [new URL('../../src/views/project/technicalPrepare/TechnicalProjectInfo.vue', import.meta.url), new URL('../../../../mobile-h5/src/views/projectBusiness/components/TechnicalProjectInfo.vue', import.meta.url)]
for (const [i, file] of files.entries()) {
  test(`${i ? 'H5' : 'PC'} 五项回显、清空、切换竞态和失败重试`, async () => {
    const source = readFileSync(file, 'utf8').match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1].replace(/^import.*$/gm, '')
    const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
    const props = { projectId: '1' }, watchers = []
    const dto = id => ({ id, projectCode: `P${id}`, projectName: `项目${id}`, projectType: 'REPAIR', customerName: `客户${id}`, productQty: '12.5' })
    const api = { getProject: async id => dto(id) }
    const s = new Function('ref', 'computed', 'watch', 'onBeforeUnmount', 'defineProps', 'ProjectBaseApi', `${code}; return { project, fields, loading, error, load }`)(ref, computed, (_s, callback) => watchers.push(callback), () => {}, () => props, api)
    await s.load(); assert.deepEqual(s.fields.value.map(x => x.value), ['P1', '项目1', '维修项目', '客户1', '12.5'])
    let release; api.getProject = () => new Promise(resolve => { release = resolve }); const old = s.load()
    assert.equal(s.project.value, undefined)
    props.projectId = '2'; api.getProject = async id => dto(id); await s.load(); release(dto('1')); await old
    assert.equal(s.project.value.id, '2')
    props.projectId = ''; await s.load(); assert.equal(s.project.value, undefined)
    props.projectId = '3'; api.getProject = async () => { throw new Error('SQL stack') }; await s.load()
    assert.equal(s.error.value, '技术准备项目资料加载失败，请重试'); assert.equal(s.project.value, undefined)
    api.getProject = async id => dto(id); await s.load(); assert.equal(s.project.value.id, '3'); assert.equal(s.error.value, '')
  })
}
