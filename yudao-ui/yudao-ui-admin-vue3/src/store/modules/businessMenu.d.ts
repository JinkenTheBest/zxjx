export declare const normalizeRootPath: (path?: string) => string
export declare const filterSystemChildren: (
  children?: AppCustomRouteRecordRaw[]
) => AppCustomRouteRecordRaw[]
export declare const filterProjectChildren: (
  children?: AppCustomRouteRecordRaw[]
) => AppCustomRouteRecordRaw[]
export declare const groupProjectChildren: (
  children?: AppCustomRouteRecordRaw[],
  parentId?: number | string
) => AppCustomRouteRecordRaw[]
export declare const filterBusinessMenus: (
  routes?: AppCustomRouteRecordRaw[],
  permissions?: Set<string>
) => AppCustomRouteRecordRaw[]
export declare const withWarehouseNavigation: (
  routes?: AppCustomRouteRecordRaw[],
  warehouses?: { id: string; name: string; status: number }[]
) => AppCustomRouteRecordRaw[]
export declare const filterBusinessMenuRecords: <T extends {
  id: number
  parentId: number
  name: string
  path?: string
  component?: string
}>(records?: T[], options?: { roleAssignment?: boolean; includeEmptyBusinessRoots?: boolean }) => T[]
export declare const groupBusinessPermissionMenuRecords: <T extends {
  id: number
  parentId: number
  name: string
  path?: string
  component?: string | null
  componentName?: string | null
  permission?: string
  type?: number
}>(records?: T[]) => T[]
export declare const filterBusinessMenuRecordsByQuery: <T extends {
  id: number
  parentId: number
  name: string
  status?: number
}>(records?: T[], query?: { name?: string; status?: number }) => T[]
export declare const mergeManagedMenuIds: (
  originalMenuIds?: number[],
  manageableMenuIds?: number[],
  selectedMenuIds?: number[]
) => number[]
