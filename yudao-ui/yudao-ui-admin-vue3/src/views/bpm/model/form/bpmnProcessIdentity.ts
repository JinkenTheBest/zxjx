const BPMN_NAMESPACE = 'http://www.omg.org/spec/BPMN/20100524/MODEL'
const BPMN_DIAGRAM_NAMESPACE = 'http://www.omg.org/spec/BPMN/20100524/DI'

/** 复制时只改主流程和指向它的图形、协作引用，保留任务与扩展的原始内容。 */
export const synchronizeBpmnProcessIdentity = (
  xml: string,
  key: string,
  name: string,
  sourceKey?: string
): string => {
  const document = new DOMParser().parseFromString(xml, 'application/xml')
  const definitions = document.documentElement
  if (definitions.namespaceURI !== BPMN_NAMESPACE || definitions.localName !== 'definitions') {
    throw new Error('保存流程图失败：无法解析 BPMN 文件')
  }

  const processes = Array.from(definitions.children).filter(
    (element) => element.namespaceURI === BPMN_NAMESPACE && element.localName === 'process'
  )
  const matchedProcess = processes.find((element) => element.getAttribute('id') === (sourceKey ?? key))
  const process = matchedProcess ?? (sourceKey && processes.length === 1 ? processes[0] : undefined)
  const previousKey = process?.getAttribute('id')
  if (!process || !previousKey) {
    throw new Error('保存流程图失败：找不到与基本信息对应的流程')
  }
  if (previousKey === key && process.getAttribute('name') === name) {
    return xml
  }

  if (previousKey !== key) {
    const existingIds = Array.from(document.querySelectorAll('[id]'))
    if (existingIds.some((element) => element.getAttribute('id') === key)) {
      throw new Error('保存流程图失败：流程标识与图中已有节点标识重复')
    }
    const targetNamespace = definitions.getAttribute('targetNamespace')
    const replaceReference = (element: Element, attribute: string) => {
      const reference = element.getAttribute(attribute)
      if (reference === previousKey) {
        element.setAttribute(attribute, key)
      } else if (reference?.endsWith(`:${previousKey}`)) {
        const prefix = reference.slice(0, -(previousKey.length + 1))
        if (targetNamespace && element.lookupNamespaceURI(prefix) === targetNamespace) {
          element.setAttribute(attribute, `${prefix}:${key}`)
        }
      }
    }
    Array.from(definitions.getElementsByTagNameNS(BPMN_DIAGRAM_NAMESPACE, 'BPMNPlane')).forEach((plane) =>
      replaceReference(plane, 'bpmnElement')
    )
    Array.from(definitions.getElementsByTagNameNS(BPMN_NAMESPACE, 'participant')).forEach((participant) =>
      replaceReference(participant, 'processRef')
    )
    process.setAttribute('id', key)
  }
  process.setAttribute('name', name)
  return new XMLSerializer().serializeToString(document)
}
