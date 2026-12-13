export interface TenantVO extends BaseEntity {
  id: number | string;
  tenantId: number | string;
  username: string;
  contactUserName: string;
  contactPhone: string;
  companyName: string;
  licenseNumber: string;
  address: string;
  domain: string;
  intro: string;
  remark: string;
  packageId: string | number;
  expireTime: string;
  accountCount: number;
  status: string;
  /** 租户短代码（URL 用） */
  tenantCode?: string;
  /** 登录方式：PASSWORD_ONLY / SSO_ONLY / BOTH */
  loginMode?: string;
  /** 品牌 LOGO */
  logoUrl?: string;
  /** 品牌名 */
  brandName?: string;
}

export interface TenantQuery extends PageQuery {
  tenantId: string | number;

  contactUserName: string;

  contactPhone: string;

  companyName: string;
}

export interface TenantForm {
  id: number | string | undefined;
  tenantId: number | string | undefined;
  username: string;
  password: string;
  contactUserName: string;
  contactPhone: string;
  companyName: string;
  licenseNumber: string;
  domain: string;
  address: string;
  intro: string;
  remark: string;
  packageId: string | number;
  expireTime: string;
  accountCount: number;
  status: string;
  /** 租户短代码 */
  tenantCode?: string;
  /** 登录方式 */
  loginMode?: string;
  /** 品牌 LOGO */
  logoUrl?: string;
  /** 品牌名 */
  brandName?: string;
}

export interface TenantBrandVO {
  tenantId?: string;
  tenantCode?: string;
  brandName?: string;
  logoUrl?: string;
  loginMode?: 'PASSWORD_ONLY' | 'SSO_ONLY' | 'BOTH';
  ssoPlatforms?: string[];
}
