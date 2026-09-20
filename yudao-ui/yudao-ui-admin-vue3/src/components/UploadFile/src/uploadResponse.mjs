/**
 * @param {unknown} response
 * @returns {string | undefined}
 */
export const getUploadResponseData = (response) => {
  if (typeof response !== 'object' || response === null || !('data' in response)) return undefined
  return typeof response.data === 'string' ? response.data : undefined
}
