import { pool } from '../db.ts';

export type Order = {
  id: number;
  owner: string;
  productId: number;
  product: string;
  quantity: number;
};

const SELECT_ORDER = `
  SELECT o.id, u.username AS owner, p.id AS "productId", p.name AS product, o.quantity
  FROM orders o
  JOIN users u ON u.id = o.owner_id
  JOIN products p ON p.id = o.product_id`;

export async function findByOwner(ownerId: number): Promise<Order[]> {
  const result = await pool.query<Order>(`${SELECT_ORDER} WHERE o.owner_id = $1 ORDER BY o.id`, [
    ownerId,
  ]);
  return result.rows;
}

export async function findOrderUnsafe(id: number): Promise<Order | undefined> {
  const result = await pool.query<Order>(`${SELECT_ORDER} WHERE o.id = $1`, [id]);
  return result.rows[0];
}

export async function findOrderSafe(id: number, ownerId: number): Promise<Order | undefined> {
  const result = await pool.query<Order>(`${SELECT_ORDER} WHERE o.id = $1 AND o.owner_id = $2`, [
    id,
    ownerId,
  ]);
  return result.rows[0];
}
