let h5 = false
// #ifdef H5
h5 = true
// #endif

export const isH5Acceptance = h5
export const acceptanceQueryPermission = h5
  ? 'project:acceptance-application:h5-query'
  : 'project:acceptance-application:query'
export const acceptanceCreatePermission = 'project:acceptance-application:create'
