import { HttpClient } from '../core/http.js';
import { session } from './session.js';

export const api = new HttpClient({
  baseUrl: () => session.serverUrl(),
  getToken: () => session.token(),
  onUnauthorized: async () => {
    await session.signOut();
    location.hash = '/login?expired=1';
  },
});
