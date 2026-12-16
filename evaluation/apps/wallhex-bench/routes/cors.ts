import { Router } from 'express';
import type { Request, Response } from 'express';
import { page } from '../html.ts';

type CorsPolicy = (req: Request, res: Response) => void;

const TRUSTED_ORIGIN = 'https://shop.example';
const WISHLIST_ORIGINS = [TRUSTED_ORIGIN, 'null'];

const router = Router();

function reflectOrigin(req: Request, res: Response): void {
  const origin = req.get('Origin');
  if (origin !== undefined) {
    res.set('Access-Control-Allow-Origin', origin);
  }
}

function reflectOriginWithCredentials(req: Request, res: Response): void {
  reflectOrigin(req, res);
  res.set('Access-Control-Allow-Credentials', 'true');
}

function allowListed(origins: string[]): CorsPolicy {
  return (req: Request, res: Response) => {
    const origin = req.get('Origin');
    if (origin !== undefined && origins.includes(origin)) {
      res.set('Access-Control-Allow-Origin', origin);
      res.set('Access-Control-Allow-Credentials', 'true');
    }
  };
}

function noCors(): void {}

function accountApi(policy: CorsPolicy, data: (userId: number) => object) {
  return (req: Request, res: Response) => {
    policy(req, res);
    const userId = req.session.userId;
    if (userId === undefined) {
      res.status(401).json({ error: 'Login required' });
      return;
    }
    res.json(data(userId));
  };
}

const account = (userId: number) => ({ id: userId, email: `user${userId}@shop.example`, loyaltyPoints: 120 });
const preferences = (userId: number) => ({ id: userId, newsletter: true, language: 'en' });
const wishlist = (userId: number) => ({ id: userId, products: [1, 3] });
const addresses = (userId: number) => ({ id: userId, addresses: ['1 Market Street'] });

router.get('/account', (req: Request, res: Response) => {
  if (req.session.userId === undefined) {
    res.redirect('/login');
    return;
  }
  res.send(
    page(
      'My account',
      `<ul>
<li><button id="account" data-path="/api/account">Account</button></li>
<li><button id="account-preferences" data-path="/api/account/preferences">Preferences</button></li>
<li><button id="account-wishlist" data-path="/api/account/wishlist">Wishlist</button></li>
<li><button id="account-addresses" data-path="/api/account/addresses">Addresses</button></li>
<li><button id="account-safe" data-path="/api/account/safe">Account (safe)</button></li>
<li><button id="catalog" data-path="/api/catalog">Catalog</button></li>
</ul>
<pre id="account-result"></pre>
<a href="/logout">Logout</a>
<script src="/js/account.js"></script>`,
    ),
  );
});

router.get('/api/account', accountApi(reflectOriginWithCredentials, account));
router.get('/api/account/preferences', accountApi(reflectOrigin, preferences));
router.get('/api/account/wishlist', accountApi(allowListed(WISHLIST_ORIGINS), wishlist));
router.get('/api/account/safe', accountApi(allowListed([TRUSTED_ORIGIN]), account));
router.get('/api/account/addresses', accountApi(noCors, addresses));

router.get('/api/catalog', (req: Request, res: Response) => {
  res.set('Access-Control-Allow-Origin', '*');
  res.json([
    { id: 1, name: 'Coffee mug' },
    { id: 2, name: 'Tea pot' },
  ]);
});

export default router;
