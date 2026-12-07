import { DEFAULT_SERVER_URL } from '../config.js';
import { appState } from '../core/store.js';
import { localDb } from './local-db.js';

let token = null;
let serverUrl = DEFAULT_SERVER_URL;

export const session = {
  async load() {
    token = await localDb.kvGet('session.token');
    serverUrl = (await localDb.kvGet('server_url')) ?? DEFAULT_SERVER_URL;
    appState.set({ user: token ? await localDb.kvGet('session.user') : null });
  },

  token: () => token,
  user: () => appState.get().user,
  serverUrl: () => serverUrl,

  async signIn(auth) {
    token = auth.token;
    await localDb.kvSet('session.token', auth.token);
    await this.setUser(auth.user);
  },

  async setUser(user) {
    await localDb.kvSet('session.user', user);
    appState.set({ user });
  },

  async signOut() {
    token = null;
    await localDb.kvRemove('session.token');
    await localDb.kvRemove('session.user');
    appState.set({ user: null, unread: 0 });
  },

  async setServerUrl(url) {
    serverUrl = (url || '').trim().replace(/\/+$/, '');
    await localDb.kvSet('server_url', serverUrl);
  },
};
