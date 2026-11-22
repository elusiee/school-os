import path from 'path';

export const config = {
  frontendBaseUrl: process.env.FRONTEND_BASE_URL || 'http://localhost:5173',
  testSchoolSlug: process.env.TEST_SCHOOL_SLUG || 'greenfield-academy',
  testUsername: process.env.TEST_USERNAME || '',
  testPassword: process.env.TEST_PASSWORD || '',
  parentUsername: process.env.PARENT_USERNAME || '',
  parentPassword: process.env.PARENT_PASSWORD || '',
  chromePath:
    process.env.CHROME_PATH ||
    'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
  docsScreenshotsDir: path.resolve(__dirname, '../../assets/screenshots'),
  authStorageStatePath: path.resolve(__dirname, '../.auth/storage-state.json'),
  desktopViewport: { width: 1440, height: 900 },
  mobileViewport: { width: 390, height: 844 },
};

export function schoolUrl(pathname = ''): string {
  const suffix = pathname && !pathname.startsWith('/') ? `/${pathname}` : pathname;
  return `${config.frontendBaseUrl}/${config.testSchoolSlug}${suffix}`;
}
