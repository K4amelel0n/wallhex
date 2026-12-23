# wallhex-bench

Intentionally vulnerable web app with a known list of vulnerabilities (`ground-truth.yaml`), used to measure Wallhex precision and recall. Run it only locally; never expose it to a network.

The app is a small shop (products, users, orders); every vulnerability lives in a place a shop would have it.

Issue: #72. Architecture: decision 024.

## Run

With Docker, from the repository root:

```sh
docker compose -f evaluation/docker-compose.yml --profile bench up --build wallhex-bench
```

HTTP on http://localhost:5080, HTTPS (self-signed) on https://localhost:5443. The `bench-db` service (PostgreSQL) starts with it; the app waits for its healthcheck.

The database is created from `db/init.sql` only on the first start of the `bench-db` container. After changing the file, recreate it: `docker compose -f evaluation/docker-compose.yml --profile bench down -v`, then `up` again.

Accounts: `alice` / `alice-password`, `bob` / `bob-password`.

Without Docker (needs a PostgreSQL loaded with `db/init.sql` and the `PG*` environment variables):

```sh
npm install
npm run cert
npm start
```

HTTP on http://localhost:8080, HTTPS on https://localhost:8443.

## TypeScript

Node (22.18 or later) runs the `.ts` files directly with type stripping (https://nodejs.org/api/typescript.html); there is no build step. `npm run typecheck` runs `tsc` without emitting files. Only erasable syntax is allowed (no `enum`, no `namespace`), relative imports end with `.ts`, and type-only imports use `import type`. Browser scripts in `public/js/` stay plain JavaScript.

## Ground truth

`ground-truth.yaml` lists every tested point of the app, vulnerable or not. It is written by hand and changes together with the routes. Entries are ordered by category (the `id` prefix: `sqli-`, `xss-`, ...).

| Field | Values | Matches in `findings.json` |
|---|---|---|
| `id` | unique; the safe twin ends with `-safe` | - |
| `method` | `GET`, `POST`, ... | `location.method` |
| `path` | path as Wallhex normalizes it (digit-only segments become `{id}`) | `location.path` |
| `param` | parameter name; for a cookie entry the cookie name; left out for `ENDPOINT` entries | `location.name` |
| `location` | `QUERY`, `FORM`, `JSON`, `HEADER`, `COOKIE`, `PATH` (Wallhex `Location`), or `ENDPOINT` for a finding about the whole response | `location.parameterIn`; `ENDPOINT` matches `location.level: endpoint` |
| `scheme` | `http`, `https` or `any` (the same routes answer on both listeners) | the scheme of `request.uri` |
| `vulnType` | a Wallhex `VulnType` name | `type` |
| `vulnerable` | `true` or `false` | - |
| `techniques` | optional, SQLi only: the techniques that can detect it in this app, whatever Wallhex supports today (`error`, `boolean`, `time`) | the `evidence` text |

Cookie findings carry only the host and the cookie name (`location.level` is `cookie`), so `COOKIE` entries are matched by `param` (the cookie name) and `vulnType`; their `path` only says which page sets the cookie. Each cookie has one entry per cookie rule (`COOKIE_WITHOUT_HTTPONLY`, `COOKIE_WITHOUT_SAMESITE`, `COOKIE_WITHOUT_SECURE`), so a finding for a flag the cookie does have counts as an FP. `theme` (read by page JavaScript, so it cannot be HttpOnly) and `ad_partner` (`SameSite=None; Secure`, a valid cross-site setting) are not vulnerable: findings on them show that the rules do not tell sensitive from non-sensitive cookies.

Security headers entries (`location: ENDPOINT`) are matched by `method`, `path` and `vulnType`. `/headers/privacy` lacks only `Referrer-Policy`; `/headers/partners` sets `Referrer-Policy: unsafe-url`, a weak value. `/headers/careers` has no `X-Frame-Options` but has `frame-ancestors` in the CSP, so it is safe; `/headers/store-info` is JSON, which the rule does not check.

IDOR entries (`location: ENDPOINT`) are matched by `method`, `path` and `vulnType`. They need a login: `/orders` lists the orders of the logged-in user and calls the API with their ids. `/api/orders/{id}` checks only that someone is logged in; `/api/orders/{id}/safe` also checks the owner; `/api/products/{id}` is public by design and returns the same response without a session. Sessions are kept in memory, so restarting the container logs everyone out.

CORS entries (`location: ENDPOINT`) are matched by `method`, `path` and `vulnType`. `/account` (needs a login) calls each API with `fetch`. `/api/account` reflects any `Origin` with `Access-Control-Allow-Credentials: true` (`CORS_MISCONFIGURATION_WITH_CREDENTIALS`); `/api/account/preferences` reflects any `Origin` without credentials and `/api/catalog` sends `Access-Control-Allow-Origin: *` (both `CORS_MISCONFIGURATION`); `/api/account/wishlist` allows `https://shop.example` and `null` with credentials, so it is vulnerable only to the `null` origin. `/api/account/safe` allows only `https://shop.example` and `/api/account/addresses` sends no CORS headers; each safe endpoint has one entry per CORS type, so a finding of either type counts as an FP.

Open redirect entries (`location: QUERY`, param `to`) are linked from `/redirect`. `/redirect/back` redirects to any `to`; `/redirect/path` accepts any value that starts with `/`, so `//evil.example` gets through; `/redirect/partner` accepts any value that contains `https://partner.shop.example`, so `https://evil.example/?https://partner.shop.example/offers` gets through. `/redirect/path/safe` accepts only same-site paths (starts with `/`, not `//`, no `\`) and `/redirect/partner/safe` only the exact partner URL; a rejected target gets `400`.

A finding matched to an entry with `vulnerable: true` is a TP, with `vulnerable: false` an FP. A vulnerable entry without a finding is an FN. A finding that matches no entry is an FP and is listed separately as "not in manifest".

## Layout

- `server.ts`: Express app, session, HTTP and HTTPS listeners
- `security-headers.ts`: security headers sent on every response by default
- `db.ts`: PostgreSQL pool (connection from `PG*` environment variables)
- `session.ts`: logged-in user in the session, new session id at login
- `html.ts`: `page()` and `escapeHtml()`
- `db/init.sql`: schema, seed data and the `bench_app` role (SELECT only)
- `public/`: static files; page scripts go to `public/js/`, because the CSP (`default-src 'self'`) blocks inline scripts
- `services/`: database queries per table (`products.ts`, `orders.ts`, `users.ts`); the vulnerable query and its safe twin sit next to each other
- `routes/`: one router per category; each route picks a service function and decides what the response reveals
