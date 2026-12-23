import { Router } from 'express';
import type { Request, Response } from 'express';
import { page } from '../html.ts';

type Check = (target: string) => boolean;

const PARTNER = 'https://partner.shop.example';
const PARTNER_OFFERS = `${PARTNER}/offers`;
const PARTNER_TARGETS = [PARTNER_OFFERS];

const router = Router();

function redirectTo(check: Check) {
  return (req: Request, res: Response) => {
    const target = typeof req.query.to === 'string' ? req.query.to : '';
    if (!check(target)) {
      res.status(400).send(page('Invalid redirect', '<p>This redirect target is not allowed.</p>'));
      return;
    }
    res.redirect(target);
  };
}

const anyTarget: Check = () => true;
const startsWithSlash: Check = (target) => target.startsWith('/');
const containsPartner: Check = (target) => target.includes(PARTNER);
const sameSitePath: Check = (target) =>
  target.startsWith('/') && !target.startsWith('//') && !target.includes('\\');
const partnerAllowList: Check = (target) => PARTNER_TARGETS.includes(target);

router.get('/redirect', (req: Request, res: Response) => {
  res.send(
    page(
      'Continue shopping',
      `<ul>
<li><a href="/redirect/back?to=/orders">Back to my orders</a></li>
<li><a href="/redirect/path?to=/orders">Back to my orders (path check)</a></li>
<li><a href="/redirect/path/safe?to=/orders">Back to my orders (safe)</a></li>
<li><a href="/redirect/partner?to=${PARTNER_OFFERS}">Partner offers</a></li>
<li><a href="/redirect/partner/safe?to=${PARTNER_OFFERS}">Partner offers (safe)</a></li>
</ul>`,
    ),
  );
});

router.get('/redirect/back', redirectTo(anyTarget));
router.get('/redirect/path', redirectTo(startsWithSlash));
router.get('/redirect/path/safe', redirectTo(sameSitePath));
router.get('/redirect/partner', redirectTo(containsPartner));
router.get('/redirect/partner/safe', redirectTo(partnerAllowList));

export default router;
