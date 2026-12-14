CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE users (
  id       SERIAL PRIMARY KEY,
  username TEXT NOT NULL UNIQUE,
  password TEXT NOT NULL
);

CREATE TABLE products (
  id       SERIAL PRIMARY KEY,
  name     TEXT NOT NULL,
  category TEXT NOT NULL,
  price    NUMERIC(8, 2) NOT NULL
);

CREATE TABLE orders (
  id         SERIAL PRIMARY KEY,
  owner_id   INTEGER NOT NULL REFERENCES users (id),
  product_id INTEGER NOT NULL REFERENCES products (id),
  quantity   INTEGER NOT NULL
);

INSERT INTO users (username, password) VALUES
  ('alice', crypt('alice-password', gen_salt('bf'))),
  ('bob',   crypt('bob-password',   gen_salt('bf')));

INSERT INTO products (name, category, price) VALUES
  ('Apple',     'fruit',     1.20),
  ('Banana',    'fruit',     0.80),
  ('Cherry',    'fruit',     4.50),
  ('Carrot',    'vegetable', 0.60),
  ('Potato',    'vegetable', 0.40),
  ('Hammer',    'tools',     15.00),
  ('Screwdriver','tools',    7.90);

INSERT INTO orders (owner_id, product_id, quantity) VALUES
  ((SELECT id FROM users WHERE username = 'alice'), (SELECT id FROM products WHERE name = 'Apple'),  3),
  ((SELECT id FROM users WHERE username = 'alice'), (SELECT id FROM products WHERE name = 'Hammer'), 1),
  ((SELECT id FROM users WHERE username = 'bob'),   (SELECT id FROM products WHERE name = 'Carrot'), 5),
  ((SELECT id FROM users WHERE username = 'bob'),   (SELECT id FROM products WHERE name = 'Cherry'), 2);

CREATE ROLE bench_app LOGIN PASSWORD 'bench_app';
GRANT CONNECT ON DATABASE bench TO bench_app;
GRANT USAGE ON SCHEMA public TO bench_app;
GRANT SELECT ON ALL TABLES IN SCHEMA public TO bench_app;
GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA public TO bench_app;
