import { pool } from '../db.ts';

export type User = {
  id: number;
  username: string;
};

export async function findByCredentials(
  username: string,
  password: string,
): Promise<User | undefined> {
  const result = await pool.query<User>(
    'SELECT id, username FROM users WHERE username = $1 AND password = crypt($2, password)',
    [username, password],
  );
  return result.rows[0];
}
