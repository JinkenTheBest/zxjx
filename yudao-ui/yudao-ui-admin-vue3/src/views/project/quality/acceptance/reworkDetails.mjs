export const clearReworkDetailsWhenQualified = (formData) => {
  if (Number(formData.unqualifiedQty) > 0) return false
  formData.reworkReason = ''
  formData.reworkRequirement = ''
  return true
}
