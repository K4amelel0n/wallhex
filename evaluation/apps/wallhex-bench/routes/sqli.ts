import { Router } from 'express';
import type { Request, Response } from 'express';
import pg from 'pg';
import { escapeHtml, page } from '../html.ts';
import {
  findByIdSafe,
  findByIdUnsafe,
  searchByNameSafe,
  searchByNameUnsafe,
} from '../services/products.ts';
import type { Product } from '../services/products.ts';

type Search = (name: string) => Promise<Product[]>;
type FindById = (id: string) => Promise<Product | undefined>;

const router = Router();

const INDEX = `
<h2>Product search</h2>
<form method="get" action="/sqli/error">
  <input type="text" name="name" value="Apple">
  <button>Search</button>
</form>
<form method="get" action="/sqli/error/safe">
  <input type="text" name="name" value="Apple">
  <button>Search (safe)</button>
</form>

<h2>Product page</h2>
<a href="/sqli/boolean?id=1">Apple</a>
<a href="/sqli/boolean/safe?id=1">Apple (safe)</a>

<h2>Availability</h2>
<form method="post" action="/sqli/blind">
  <input type="text" name="name" value="Apple">
  <button>Check availability</button>
</form>
<form method="post" action="/sqli/blind/safe">
  <input type="text" name="name" value="Apple">
  <button>Check availability (safe)</button>
</form>

<h2>Search API</h2>
<button id="sqli-json">Search API</button>
<button id="sqli-json-safe">Search API (safe)</button>
<pre id="sqli-json-result"></pre>
<script src="/js/sqli.js"></script>
`;

function text(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

function productList(products: Product[]): string {
  if (products.length === 0) {
    return '<p>No products found.</p>';
  }
  const items = products
    .map((p) => `<li>${escapeHtml(p.name)} (${escapeHtml(p.category)}): ${escapeHtml(p.price)}</li>`)
    .join('');
  return `<ul>${items}</ul>`;
}

function searchShowingErrors(search: Search) {
  return async (req: Request, res: Response) => {
    try {
      const products = await search(text(req.query.name));
      res.send(page('Search results', productList(products)));
    } catch (err) {
      if (!(err instanceof pg.DatabaseError)) {
        throw err;
      }
      res.status(500).send(page('Database error', `<pre>${escapeHtml(err.message)}</pre>`));
    }
  };
}

function productPageHidingErrors(findById: FindById) {
  return async (req: Request, res: Response) => {
    let product: Product | undefined;
    try {
      product = await findById(text(req.query.id));
    } catch {
      product = undefined;
    }
    if (product === undefined) {
      res.status(404).send(page('Product not found', '<p>There is no such product.</p>'));
      return;
    }
    res.send(
      page(
        product.name,
        `<p>Category: ${escapeHtml(product.category)}</p><p>Price: ${escapeHtml(product.price)}</p>`,
      ),
    );
  };
}

function availabilityRevealingNothing(search: Search) {
  return async (req: Request, res: Response) => {
    try {
      await search(text(req.body?.name));
    } catch {
    }
    res.send(page('Availability', '<p>Thank you, we will email you about availability.</p>'));
  };
}

function searchApiShowingErrors(search: Search) {
  return async (req: Request, res: Response) => {
    try {
      res.json(await search(text(req.body?.q)));
    } catch (err) {
      if (!(err instanceof pg.DatabaseError)) {
        throw err;
      }
      res.status(500).json({ error: err.message });
    }
  };
}

router.get('/sqli', (req: Request, res: Response) => {
  res.send(page('Shop', INDEX));
});

router.get('/sqli/error', searchShowingErrors(searchByNameUnsafe));
router.get('/sqli/error/safe', searchShowingErrors(searchByNameSafe));

router.get('/sqli/boolean', productPageHidingErrors(findByIdUnsafe));
router.get('/sqli/boolean/safe', productPageHidingErrors(findByIdSafe));

router.post('/sqli/blind', availabilityRevealingNothing(searchByNameUnsafe));
router.post('/sqli/blind/safe', availabilityRevealingNothing(searchByNameSafe));

router.post('/sqli/json', searchApiShowingErrors(searchByNameUnsafe));
router.post('/sqli/json/safe', searchApiShowingErrors(searchByNameSafe));

export default router;
