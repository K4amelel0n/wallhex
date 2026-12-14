const match = document.cookie.match(/(?:^|; )theme=([^;]*)/);
const theme = match ? match[1] : 'light';
document.body.dataset.theme = theme;
document.getElementById('theme').textContent = theme;
