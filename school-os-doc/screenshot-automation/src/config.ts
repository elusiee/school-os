export const config = {
  frontendBaseUrl: process.env.FRONTEND_BASE_URL || 'http://localhost:5173',
  testSchoolSlug: process.env.TEST_SCHOOL_SLUG || 'greenfield-academy',
  testUsername: process.env.TEST_USERNAME || '',
  testPassword: process.env.TEST_PASSWORD || '',
  testBranch: process.env.TEST_BRANCH || '',
  testRole: process.env.TEST_ROLE || '',
  authStorageStatePath: process.env.AUTH_STORAGE_STATE || './.auth/storage-state.json',
};
