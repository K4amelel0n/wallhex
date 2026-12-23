import fs from 'node:fs';
import http from 'node:http';
import https from 'node:https';
import express from 'express';
import session from 'express-session';
import { secureHeaders } from './security-headers.ts';
import index from './routes/index.ts';
import cookies from './routes/cookies.ts';
import cors from './routes/cors.ts';
import headers from './routes/headers.ts';
import idor from './routes/idor.ts';
import login from './routes/login.ts';
import redirect from './routes/redirect.ts';
import sqli from './routes/sqli.ts';
import xss from './routes/xss.ts';

const HTTP_PORT = Number(process.env.HTTP_PORT ?? 8080);
const HTTPS_PORT = Number(process.env.HTTPS_PORT ?? 8443);
const TLS_KEY = process.env.TLS_KEY ?? 'certs/key.pem';
const TLS_CERT = process.env.TLS_CERT ?? 'certs/cert.pem';
const SESSION_SECRET = process.env.SESSION_SECRET ?? 'wallhex-bench-local-only';

const app = express();
app.disable('x-powered-by');
app.use(secureHeaders);
app.use(express.urlencoded({ extended: false }));
app.use(express.json());
app.use(
  session({
    name: 'bench_session',
    secret: SESSION_SECRET,
    resave: false,
    saveUninitialized: false,
    cookie: { httpOnly: true, sameSite: 'lax', secure: 'auto' },
  }),
);

app.use(express.static('public'));
app.use(index);
app.use(sqli);
app.use(xss);
app.use(cookies);
app.use(headers);
app.use(login);
app.use(idor);
app.use(cors);
app.use(redirect);

const tls = { key: fs.readFileSync(TLS_KEY), cert: fs.readFileSync(TLS_CERT) };

http.createServer(app).listen(HTTP_PORT, () => {
  console.log(`wallhex-bench http on :${HTTP_PORT}`);
});
https.createServer(tls, app).listen(HTTPS_PORT, () => {
  console.log(`wallhex-bench https on :${HTTPS_PORT}`);
});
