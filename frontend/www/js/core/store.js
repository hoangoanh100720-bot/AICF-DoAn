export function createStore(initial) {
  let state = { ...initial };
  const listeners = new Set();
  return {
    get: () => state,
    set(patch) {
      state = { ...state, ...patch };
      listeners.forEach((fn) => fn(state));
    },
    subscribe(fn) {
      listeners.add(fn);
      return () => listeners.delete(fn);
    },
  };
}

export const appState = createStore({
  user: null,
  cartCount: 0,
  unread: 0,
  shop: null,
  online: navigator.onLine,
});

window.addEventListener('online', () => appState.set({ online: true }));
window.addEventListener('offline', () => appState.set({ online: false }));
