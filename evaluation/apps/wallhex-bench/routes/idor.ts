import { Router } from 'express';
import type { Request, Response } from 'express';
import { escapeHtml, page } from '../html.ts';
import { findByOwner, findOrderSafe, findOrderUnsafe } from '../services/orders.ts';
import type { Order } from '../services/orders.ts';
import { findByIdSafe } from '../services/products.ts';

type FindOrder = (id: number, ownerId: number) => Promise<Order | undefined>;

const router = Router();

function parseId(value: unknown): number | undefined {
  return typeof value === 'string' && /^\d{1,9}$/.test(value) ? Number(value) : undefined;
}

function orderRow(order: Order): string {
  return `<li>${escapeHtml(order.product)} x ${order.quantity}
<button id="order-${order.id}" data-path="/api/orders/${order.id}">Details</button>
<button id="order-${order.id}-safe" data-path="/api/orders/${order.id}/safe">Details (safe)</button>
<button id="order-${order.id}-product" data-path="/api/products/${order.productId}">Product</button>
</li>`;
}

function orderApi(findOrder: FindOrder) {
  return async (req: Request, res: Response) => {
    const userId = req.session.userId;
    if (userId === undefined) {
      res.status(401).json({ error: 'Login required' });
      return;
    }
    const id = parseId(req.params.id);
    const order = id === undefined ? undefined : await findOrder(id, userId);
    if (order === undefined) {
      res.status(404).json({ error: 'Order not found' });
      return;
    }
    res.json(order);
  };
}

router.get('/orders', async (req: Request, res: Response) => {
  const userId = req.session.userId;
  if (userId === undefined) {
    res.redirect('/login');
    return;
  }
  const orders = await findByOwner(userId);
  res.send(
    page(
      'My orders',
      `<ul>${orders.map(orderRow).join('')}</ul>
<pre id="order-result"></pre>
<a href="/logout">Logout</a>
<script src="/js/orders.js"></script>`,
    ),
  );
});

router.get('/api/orders/:id', orderApi(findOrderUnsafe));
router.get('/api/orders/:id/safe', orderApi(findOrderSafe));

router.get('/api/products/:id', async (req: Request, res: Response) => {
  const id = parseId(req.params.id);
  const product = id === undefined ? undefined : await findByIdSafe(String(id));
  if (product === undefined) {
    res.status(404).json({ error: 'Product not found' });
    return;
  }
  res.json(product);
});

export default router;
