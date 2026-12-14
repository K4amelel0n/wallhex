import { Router } from 'express';
import type { Request, Response } from 'express';
import { page } from '../html.ts';
import { SECURE_HEADERS } from '../security-headers.ts';

type HeaderOverrides = Record<string, string | null>;

type InfoPage = {
  path: string;
  title: string;
  overrides: HeaderOverrides;
};

const INFO_PAGES: InfoPage[] = [
  { path: '/headers/about', title: 'About us', overrides: {} },
  { path: '/headers/contact', title: 'Contact', overrides: { 'Content-Security-Policy': null } },
  { path: '/headers/shipping', title: 'Shipping', overrides: { 'X-Content-Type-Options': null } },
  { path: '/headers/returns', title: 'Returns', overrides: { 'X-Content-Type-Options': 'sniff' } },
  {
    path: '/headers/faq',
    title: 'FAQ',
    overrides: { 'X-Frame-Options': null, 'Content-Security-Policy': "default-src 'self'" },
  },
  { path: '/headers/careers', title: 'Careers', overrides: { 'X-Frame-Options': null } },
  { path: '/headers/privacy', title: 'Privacy', overrides: { 'Referrer-Policy': null } },
  { path: '/headers/partners', title: 'Partners', overrides: { 'Referrer-Policy': 'unsafe-url' } },
];

function applyOverrides(res: Response, overrides: HeaderOverrides): void {
  for (const [name, value] of Object.entries(overrides)) {
    if (value === null) {
      res.removeHeader(name);
    } else {
      res.set(name, value);
    }
  }
}

const router = Router();

router.get('/headers', (req: Request, res: Response) => {
  const links = INFO_PAGES.map((p) => `<li><a href="${p.path}">${p.title}</a></li>`).join('');
  res.send(
    page('Information', `<ul>${links}<li><a href="/headers/store-info">Store info (JSON)</a></li></ul>`),
  );
});

for (const info of INFO_PAGES) {
  router.get(info.path, (req: Request, res: Response) => {
    applyOverrides(res, info.overrides);
    res.send(page(info.title, `<p>${info.title} page.</p>`));
  });
}

router.get('/headers/store-info', (req: Request, res: Response) => {
  for (const name of Object.keys(SECURE_HEADERS)) {
    res.removeHeader(name);
  }
  res.json({ name: 'wallhex-bench shop', open: '9-17' });
});

export default router;
