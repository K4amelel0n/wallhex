import { Router } from 'express';
import type { Request, Response } from 'express';
import { page } from '../html.ts';

const router = Router();

router.get('/', (req: Request, res: Response) => {
  res.send(page('wallhex-bench', '<ul><li><a href="/sqli">SQL injection</a></li><li><a href="/xss">Product search</a></li><li><a href="/cookies">Cookies</a></li><li><a href="/headers">Information</a></li><li><a href="/orders">My orders</a></li><li><a href="/account">My account</a></li><li><a href="/redirect">Continue shopping</a></li></ul>'));
});

export default router;
