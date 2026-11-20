export interface DiscoveredRoute {
  path: string;
  module: string;
  navigationCategory: string;
  parentMenu: string;
  authRequired: boolean;
  branchContextRequired: boolean;
  status: 'captured' | 'pending' | 'blocked';
  failureReason?: string;
}

export const discoveredRoutes: DiscoveredRoute[] = [
  { path: '/greenfield-academy/login', module: 'auth', navigationCategory: 'general', parentMenu: 'Auth', authRequired: false, branchContextRequired: false, status: 'captured' },
  { path: '/greenfield-academy', module: 'dashboard', navigationCategory: 'general', parentMenu: 'Dashboard', authRequired: true, branchContextRequired: false, status: 'captured' },
];
