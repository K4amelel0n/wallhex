import { Router } from 'express';
import type { Request, Response } from 'express';
import { page } from '../html.ts';

type ShopCookie = {
  path: string;
  title: string;
  setCookie: string;
  body?: string;
};

const SHOP_COOKIES: ShopCookie[] = [
  {
    path: '/cookies/cart',
    title: 'Cart',
    setCookie: 'cart_id=c7f3a1; Path=/; Secure; SameSite=Lax',
  },
  {
    path: '/cookies/wishlist',
    title: 'Wishlist',
    setCookie: 'wishlist_id=w19b04; Path=/; HttpOnly; Secure',
  },
  {
    path: '/cookies/checkout',
    title: 'Checkout',
    setCookie: 'checkout_token=t5e8d2; Path=/; HttpOnly; SameSite=Lax',
  },
  {
    path: '/cookies/currency',
    title: 'Currency',
    setCookie: 'currency_pref=EUR; Path=/; HttpOnly; Secure; SameSite=Relaxed',
  },
  {
    path: '/cookies/customer',
    title: 'Customer',
    setCookie: 'customer_ref=r42c9e; Path=/; HttpOnly; Secure; SameSite=Lax',
  },
  {
    path: '/cookies/last-visit',
    title: 'Last visit',
    setCookie: 'last_visit=; Path=/; Max-Age=0',
  },
  {
    path: '/cookies/theme',
    title: 'Theme',
    setCookie: 'theme=dark; Path=/; Secure; SameSite=Lax',
    body: '<p>Theme: <span id="theme"></span></p><script src="/js/theme.js"></script>',
  },
  {
    path: '/cookies/ad-partner',
    title: 'Ad partner',
    setCookie: 'ad_partner=p3; Path=/; HttpOnly; Secure; SameSite=None',
  },
];

const router = Router();

router.get('/cookies', (req: Request, res: Response) => {
  const links = SHOP_COOKIES.map((c) => `<li><a href="${c.path}">${c.title}</a></li>`).join('');
  res.send(page('Shop cookies', `<ul>${links}</ul>`));
});

for (const cookie of SHOP_COOKIES) {
  router.get(cookie.path, (req: Request, res: Response) => {
    res.append('Set-Cookie', cookie.setCookie);
    res.send(page(cookie.title, cookie.body ?? `<p>${cookie.title} page.</p>`));
  });
}

export default router;
