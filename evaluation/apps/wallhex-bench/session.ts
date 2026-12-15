import type { Request } from 'express';

declare module 'express-session' {
  interface SessionData {
    userId: number;
  }
}

export function startSession(req: Request, userId: number): Promise<void> {
  return new Promise((resolve, reject) => {
    req.session.regenerate((err) => {
      if (err) {
        reject(err);
        return;
      }
      req.session.userId = userId;
      resolve();
    });
  });
}
