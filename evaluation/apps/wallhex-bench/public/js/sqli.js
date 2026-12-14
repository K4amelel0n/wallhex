const result = document.getElementById('sqli-json-result');

async function search(path) {
  const response = await fetch(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ q: 'Apple' }),
  });
  result.textContent = `${response.status} ${await response.text()}`;
}

document.getElementById('sqli-json').addEventListener('click', () => search('/sqli/json'));
document.getElementById('sqli-json-safe').addEventListener('click', () => search('/sqli/json/safe'));
