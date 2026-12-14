import { pool } from '../db.ts';

export type Product = {
  id: number;
  name: string;
  category: string;
  price: string;
};

export async function searchByNameUnsafe(name: string): Promise<Product[]> {
  const result = await pool.query<Product>(
    `SELECT id, name, category, price FROM products WHERE name = '${name}'`,
  );
  return result.rows;
}

export async function searchByNameSafe(name: string): Promise<Product[]> {
  const result = await pool.query<Product>(
    'SELECT id, name, category, price FROM products WHERE name = $1',
    [name],
  );
  return result.rows;
}

export async function findByIdUnsafe(id: string): Promise<Product | undefined> {
  const result = await pool.query<Product>(
    `SELECT id, name, category, price FROM products WHERE id = ${id}`,
  );
  return result.rows[0];
}

export async function findByIdSafe(id: string): Promise<Product | undefined> {
  const result = await pool.query<Product>(
    'SELECT id, name, category, price FROM products WHERE id = $1',
    [id],
  );
  return result.rows[0];
}
