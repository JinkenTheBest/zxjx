import { createLatestRequest } from '../foundation/latestRequest.mjs'

export const runPermittedAction = async ({
  checkPermission,
  permission,
  onDenied,
  action
}) => {
  if (!checkPermission([permission])) {
    onDenied(permission)
    return false
  }
  await action()
  return true
}

export const createReportQueryRunner = () => {
  const runLatestRequest = createLatestRequest()

  return ({ request, requestData, onStart, onSuccess, onError, onFinish }) =>
    runLatestRequest({
      request,
      args: [requestData],
      onStart,
      onSuccess,
      onError,
      onFinish
    })
}

export const createReportExporter = () => {
  let exporting = false

  return async ({ request, requestData, fileName, download, onStart, onError, onFinish }) => {
    if (exporting) return false
    exporting = true
    try {
      onStart()
      const data = await request(requestData)
      download(data, fileName)
      return true
    } catch (error) {
      onError(error)
      return false
    } finally {
      exporting = false
      onFinish()
    }
  }
}
