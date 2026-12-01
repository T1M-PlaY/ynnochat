import { HttpError, parseJsonBody } from './util.js';

const MAX_BODY = 64 * 1024;

function compile(path) {
  const keys = [];
  const pattern = path
    .split('/')
    .map((part) => {
      if (part.startsWith(':')) {
        keys.push(part.slice(1));
        return '([^/]+)';
      }
      return part.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    })
    .join('/');
  return { regex: new RegExp(`^${pattern}/?$`), keys };
}

async function readBody(req) {
  const chunks = [];
  let size = 0;
  for await (const chunk of req) {
    size += chunk.length;
    if (size > MAX_BODY) throw new HttpError(413, 'body_too_large', 'Слишком большой запрос');
    chunks.push(chunk);
  }
  if (!chunks.length) return {};
  return parseJsonBody(Buffer.concat(chunks).toString('utf8'));
}

export function createRouter() {
  const routes = [];

  function add(method, path, handler, options = {}) {
    const { regex, keys } = compile(path);
    routes.push({
      method,
      regex,
      keys,
      handler,
      auth: options.auth !== false,
      raw: options.raw === true,
    });
  }

  return {
    get: (path, handler, options) => add('GET', path, handler, options),
    post: (path, handler, options) => add('POST', path, handler, options),
    put: (path, handler, options) => add('PUT', path, handler, options),
    patch: (path, handler, options) => add('PATCH', path, handler, options),
    delete: (path, handler, options) => add('DELETE', path, handler, options),

    async handle(req, res, url, context) {
      const path = url.pathname;
      for (const route of routes) {
        if (route.method !== req.method) continue;
        const match = route.regex.exec(path);
        if (!match) continue;

        const params = {};
        route.keys.forEach((key, index) => {
          params[key] = decodeURIComponent(match[index + 1]);
        });

        const query = Object.fromEntries(url.searchParams.entries());
        let body = {};
        if (!route.raw && ['POST', 'PATCH', 'PUT', 'DELETE'].includes(req.method)) {
          body = await readBody(req);
        }

        let auth = null;
        if (route.auth) {
          auth = context.authenticate(req);
          if (!auth) throw new HttpError(401, 'unauthorized', 'Требуется авторизация');
        }

        const result = await route.handler({
          req, res, params, query, body,
          user: auth?.user ?? null,
          tokenHash: auth?.tokenHash ?? null,
          context,
        });

        if (result === undefined) return true;
        res.writeHead(result.status ?? 200, { 'Content-Type': 'application/json; charset=utf-8' });
        res.end(JSON.stringify(result.body));
        return true;
      }
      return false;
    },
  };
}
