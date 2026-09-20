export const normalizeAttachmentDeleteReason = (reason) => {
  const normalized = typeof reason === 'string' ? reason.trim() : ''
  if (!normalized) throw new Error('删除原因不能为空')
  if (Array.from(normalized).length > 500) throw new Error('删除原因不能超过 500 个字符')
  return normalized
}

export const createProjectAttachmentPayload = ({ objectCode, bizId, uploadedFile, remark }) => {
  if (!uploadedFile) throw new Error('请先上传文件')
  if (typeof uploadedFile.url !== 'string' || !uploadedFile.url.trim()) {
    throw new Error('上传文件缺少 URL')
  }
  if (typeof uploadedFile.name !== 'string' || !uploadedFile.name.trim()) {
    throw new Error('上传文件缺少文件名')
  }
  if (typeof uploadedFile.type !== 'string' || !uploadedFile.type.trim()) {
    throw new Error('上传文件缺少 MIME 类型')
  }
  if (!Number.isFinite(uploadedFile.size) || uploadedFile.size < 0) {
    throw new Error('上传文件大小不合法')
  }

  return {
    objectCode,
    bizId,
    fileName: uploadedFile.name,
    fileUrl: uploadedFile.url,
    fileType: uploadedFile.type,
    fileSize: uploadedFile.size,
    remark: typeof remark === 'string' && remark.trim() ? remark.trim() : undefined
  }
}

const isDialogCancel = (error) => {
  const action = typeof error === 'string' ? error : error?.action
  return action === 'cancel' || action === 'close'
}

export const deleteProjectAttachment = async ({ attachment, prompt, remove, afterDelete }) => {
  let promptResult
  try {
    promptResult = await prompt(
      `删除附件“${attachment.fileName}”将解除当前业务关联，请输入删除原因。`
    )
  } catch (error) {
    if (isDialogCancel(error)) return false
    throw error
  }

  const reason = normalizeAttachmentDeleteReason(promptResult?.value)
  const deleted = await remove(attachment.id, reason)
  if (deleted !== true) throw new Error('附件删除失败：后端未确认删除结果')
  await afterDelete()
  return true
}
