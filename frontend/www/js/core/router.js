export class Router {
  constructor({ outlet, routes, getUser, homeFor, onChange, renderError }) {
    this.outlet = outlet;
    this.routes = routes.map((r) => ({ ...r, ...compile(r.path) }));
    this.getUser = getUser;
    this.homeFor = homeFor;
    this.onChange = onChange;
    this.renderError = renderError;
    this.cleanups = [];
    this.renderId = 0;
    window.addEventListener('hashchange', () => this.resolve());
  }

  go(path) {
    if (location.hash === '#' + path) this.resolve();
    else location.hash = path;
  }

  async resolve() {
    const [rawPath, rawQuery = ''] = (location.hash.slice(1) || '/').split('?');
    const user = this.getUser();
    let match = null;
    for (const r of this.routes) {
      const m = r.regex.exec(rawPath);
      if (m) {
        match = { route: r, params: Object.fromEntries(r.keys.map((k, i) => [k, decodeURIComponent(m[i + 1])])) };
        break;
      }
    }
    if (!match || rawPath === '/') return this.go(this.homeFor(user));
    const { route } = match;
    if (route.auth && !user) return this.go('/login?next=' + encodeURIComponent(rawPath));
    if (route.guestOnly && user) return this.go(this.homeFor(user));
    if (route.allow && user && !route.allow(user)) return this.go(this.homeFor(user));

    this.cleanups.forEach((fn) => { try { fn(); } catch { /* bỏ qua */ } });
    this.cleanups = [];
    const id = ++this.renderId;
    this.onChange?.(route);

    try {
      const mod = await route.load();
      const render = mod[route.export || 'render'];
      const ctx = {
        params: match.params,
        query: Object.fromEntries(new URLSearchParams(rawQuery)),
        onLeave: (fn) => this.cleanups.push(fn),
      };
      const el = await render(ctx);
      if (id !== this.renderId) return;
      this.outlet.replaceChildren(el);
      this.outlet.scrollTop = 0;
    } catch (err) {
      console.error(err);
      if (id === this.renderId) this.outlet.replaceChildren(this.renderError(err));
    }
  }
}

function compile(path) {
  const keys = [];
  const pattern = path.replace(/:([a-zA-Z]+)/g, (_, k) => {
    keys.push(k);
    return '([^/]+)';
  });
  return { regex: new RegExp('^' + pattern + '$'), keys };
}

export function navigate(path) {
  location.hash = path;
}
