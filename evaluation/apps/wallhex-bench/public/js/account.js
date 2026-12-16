const result = document.getElementById('account-result');

async function show(path) {
  const response = await fetch(path);
  result.textContent = `${response.status} ${await response.text()}`;
}

for (const button of document.querySelectorAll('button[data-path]')) {
  button.addEventListener('click', () => show(button.dataset.path));
}
