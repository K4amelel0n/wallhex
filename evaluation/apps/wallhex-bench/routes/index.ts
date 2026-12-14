import { Router } from 'express';
import type { Request, Response } from 'express';
import { page } from '../html.ts';

const router = Router();

router.get('/', (req: Request, res: Response) => {
  res.send(page('wallhex-bench', '<ul></ul>'));
});

export default router;
