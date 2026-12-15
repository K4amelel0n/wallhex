import { randomBytes } from "node:crypto";
import { Router } from "express";
import type { Request, Response } from "express";
import { escapeHtml, page } from "../html.ts";
import { searchByNameSafe } from "../services/products.ts";
import type { Product } from "../services/products.ts";

type Reflect = (query: string) => string;
type Render = (query: string) => string;
type Quote = '"' | "'";

const router = Router();

const INDEX = `
<h2>Product search</h2>
<form method="get" action="/xss/reflected/text">
  <input type="text" name="q" value="Apple">
  <button>Search</button>
</form>
<form method="get" action="/xss/reflected/text/safe">
  <input type="text" name="q" value="Apple">
  <button>Search (safe)</button>
</form>

<h2>Product search with search box</h2>
<form method="get" action="/xss/reflected/attribute">
  <input type="text" name="q" value="Apple">
  <button>Search</button>
</form>
<form method="get" action="/xss/reflected/attribute/safe">
  <input type="text" name="q" value="Apple">
  <button>Search (safe)</button>
</form>

<h2>Product search with single-quoted search box</h2>
<form method="get" action="/xss/reflected/attribute-single">
  <input type="text" name="q" value="Apple">
  <button>Search</button>
</form>
<form method="get" action="/xss/reflected/attribute-single/safe">
  <input type="text" name="q" value="Apple">
  <button>Search (safe)</button>
</form>

<h2>Product search with partial encoding</h2>
<form method="get" action="/xss/reflected/partial">
  <input type="text" name="q" value="Apple">
  <button>Search</button>
</form>
<form method="get" action="/xss/reflected/partial/safe">
  <input type="text" name="q" value="Apple">
  <button>Search (safe)</button>
</form>

<h2>Product search with analytics</h2>
<form method="get" action="/xss/reflected/script">
  <input type="text" name="q" value="Apple">
  <button>Search</button>
</form>
<form method="get" action="/xss/reflected/script/safe">
  <input type="text" name="q" value="Apple">
  <button>Search (safe)</button>
</form>

<h2>Search API</h2>
<form method="get" action="/xss/reflected/json">
  <input type="text" name="q" value="Apple">
  <button>Search (JSON)</button>
</form>

<h2>Plain text search</h2>
<form method="get" action="/xss/reflected/plain">
  <input type="text" name="q" value="Apple">
  <button>Search (plain text)</button>
</form>
`;

function text(value: unknown): string {
  return typeof value === "string" ? value : "";
}

function productList(products: Product[]): string {
  if (products.length === 0) {
    return "<p>No products found.</p>";
  }
  const items = products
    .map((p) => `<li>${escapeHtml(p.name)} (${escapeHtml(p.category)}): ${escapeHtml(p.price)}</li>`)
    .join("");
  return `<ul>${items}</ul>`;
}

function raw(query: string): string {
  return query;
}

function encodeAngleBrackets(query: string): string {
  return query.replace(/</g, "&lt;").replace(/>/g, "&gt;");
}

function jsString(query: string): string {
  return JSON.stringify(query).slice(1, -1).replace(/</g, "\\u003c");
}

function resultsFor(reflect: Reflect): Render {
  return (query) => `<p>Results for: ${reflect(query)}</p>`;
}

function searchBox(action: string, reflect: Reflect, quote: Quote = '"'): Render {
  return (query) => `<form method="get" action="${action}">
  <input type="text" name="q" value=${quote}${reflect(query)}${quote}>
  <button>Search</button>
</form>`;
}

function searchResults(render: Render) {
  return async (req: Request, res: Response) => {
    const query = text(req.query.q);
    const products = await searchByNameSafe(query);
    res.send(page("Search results", `${render(query)}${productList(products)}`));
  };
}

function searchResultsWithAnalytics(reflect: Reflect) {
  return async (req: Request, res: Response) => {
    const query = text(req.query.q);
    const products = await searchByNameSafe(query);
    const nonce = randomBytes(16).toString("base64");
    res.set(
      "Content-Security-Policy",
      `default-src 'self'; script-src 'self' 'nonce-${nonce}'; frame-ancestors 'none'`,
    );
    const analytics = `<script nonce="${nonce}">
  var searchTerm = "${reflect(query)}";
  console.log("search tracked:", searchTerm);
</script>`;
    res.send(page("Search results", `${productList(products)}${analytics}`));
  };
}

async function searchApi(req: Request, res: Response) {
  const query = text(req.query.q);
  const products = await searchByNameSafe(query);
  res.json({ query, results: products });
}

async function plainTextSearch(req: Request, res: Response) {
  const query = text(req.query.q);
  const products = await searchByNameSafe(query);
  const lines = products.map((p) => `${p.name} (${p.category}): ${p.price}`);
  res.type("text/plain").send([`Results for: ${query}`, ...lines].join("\n"));
}

router.get("/xss", (req: Request, res: Response) => {
  res.send(page("Shop", INDEX));
});

router.get("/xss/reflected/text", searchResults(resultsFor(raw)));
router.get("/xss/reflected/text/safe", searchResults(resultsFor(escapeHtml)));

router.get("/xss/reflected/attribute", searchResults(searchBox("/xss/reflected/attribute", raw)));
router.get("/xss/reflected/attribute/safe", searchResults(searchBox("/xss/reflected/attribute/safe", escapeHtml)));

router.get("/xss/reflected/attribute-single", searchResults(searchBox("/xss/reflected/attribute-single", raw, "'")));
router.get(
  "/xss/reflected/attribute-single/safe",
  searchResults(searchBox("/xss/reflected/attribute-single/safe", escapeHtml, "'")),
);

router.get("/xss/reflected/partial", searchResults(searchBox("/xss/reflected/partial", encodeAngleBrackets)));
router.get("/xss/reflected/partial/safe", searchResults(searchBox("/xss/reflected/partial/safe", escapeHtml)));

router.get("/xss/reflected/script", searchResultsWithAnalytics(raw));
router.get("/xss/reflected/script/safe", searchResultsWithAnalytics(jsString));

router.get("/xss/reflected/json", searchApi);
router.get("/xss/reflected/plain", plainTextSearch);

export default router;
