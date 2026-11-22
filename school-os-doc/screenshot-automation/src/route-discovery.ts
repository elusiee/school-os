import { SCENARIOS } from './scenarios';

export interface DiscoveredRoute {
  id: string;
  path: string;
  module: string;
  parentMenu: string;
  authRequired: boolean;
  branchContextRequired: boolean;
  status: 'captured' | 'pending';
}

export const discoveredRoutes: DiscoveredRoute[] = SCENARIOS.map((s) => ({
  id: s.id,
  path: s.route,
  module: s.module,
  parentMenu: s.title,
  authRequired: true,
  branchContextRequired: true,
  status: s.pending ? 'pending' : 'captured',
}));

if (require.main === module) {
  console.log(JSON.stringify({ total: discoveredRoutes.length, routes: discoveredRoutes }, null, 2));
}
