import { aiSettingsRepo } from './repo/ai-repo.js';
import { paymentSettingsRepo } from './repo/order-repo.js';
import { shopSettingsRepo } from './repo/system-repo.js';

export * from './repo/auth-repo.js';
export * from './repo/menu-repo.js';
export * from './repo/shift-repo.js';
export { orderRepo } from './repo/order-repo.js';
export { notificationRepo } from './repo/system-repo.js';
export * from './repo/hr-repo.js';
export * from './repo/inventory-repo.js';
export { chatRepo, statsRepo } from './repo/ai-repo.js';

export const settingsRepo = { ...shopSettingsRepo, ...paymentSettingsRepo, ...aiSettingsRepo };
