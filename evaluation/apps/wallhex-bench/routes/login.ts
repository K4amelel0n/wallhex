import { Router } from 'express';
import type { Request, Response } from 'express';
import { page } from '../html.ts';
import { findByCredentials } from '../services/users.ts';
import { startSession } from '../session.ts';

const router = Router();

const FORM = `
<form method="post" action="/login">
  <input type="text" name="username">
  <input type="password" name="password">
  <button type="submit">Login</button>
</form>
`;

function text(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

router.get('/login', (req: Request, res: Response) => {
  res.send(page('Login', FORM));
});

router.post('/login', async (req: Request, res: Response) => {
  const user = await findByCredentials(text(req.body?.username), text(req.body?.password));
  if (user === undefined) {
    res.status(401).send(page('Login', `<p>Wrong username or password.</p>${FORM}`));
    return;
  }
  await startSession(req, user.id);
  res.redirect('/orders');
});

router.get('/logout', (req: Request, res: Response) => {
  req.session.destroy(() => res.redirect('/'));
});

export default router;
