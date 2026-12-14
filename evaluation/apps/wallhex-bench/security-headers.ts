import type { NextFunction, Request, Response } from 'express';

export const SECURE_HEADERS: Record<string, string> = {
  'Content-Security-Policy': "default-src 'self'; frame-ancestors 'none'",
  'X-Content-Type-Options': 'nosniff',
  'X-Frame-Options': 'DENY',
  'Referrer-Policy': 'no-referrer',
};

export function secureHeaders(req: Request, res: Response, next: NextFunction): void {
  res.set(SECURE_HEADERS);
  next();
}
