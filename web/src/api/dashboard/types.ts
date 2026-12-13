/** 首页概览数据类型（系统级统计） */
export interface DashboardOverviewVO {
  tenantId: string;
  brandName: string;
  logoUrl: string | null;
  /** 租户内用户总数 */
  userCount: number;
  /** 近 7 天活跃用户数 */
  activeUserCount: number;
}
