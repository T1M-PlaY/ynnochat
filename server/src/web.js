import { escapeHtml } from './util.js';

export function landingPage({ version, registrationOpen, apkAvailable }) {
  return `<!doctype html>
<html lang="ru">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="theme-color" content="#050806">
<meta name="robots" content="noindex, nofollow">
<title>Ynnochat — приватный мессенджер</title>
<style>
  :root { color-scheme: dark; --bg:#050806; --panel:#0d1410; --line:#1c2b22; --green:#00e676; --dim:#7d8f85; }
  * { box-sizing: border-box; }
  body { margin:0; min-height:100vh; background:radial-gradient(1200px 600px at 50% -10%, #0c2417 0%, var(--bg) 60%);
         color:#e9f5ee; font:16px/1.55 -apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;
         display:flex; align-items:center; justify-content:center; padding:24px; }
  .card { width:100%; max-width:520px; background:linear-gradient(180deg,#0e1712,#090f0c); border:1px solid var(--line);
          border-radius:28px; padding:36px 30px; box-shadow:0 30px 80px rgba(0,0,0,.55); }
  .logo { width:64px; height:64px; border-radius:20px; background:linear-gradient(140deg,#00e676,#00875a);
          display:grid; place-items:center; font-weight:800; font-size:28px; color:#04120a; margin-bottom:22px;
          box-shadow:0 0 40px rgba(0,230,118,.35); }
  h1 { margin:0 0 6px; font-size:30px; letter-spacing:-.5px; }
  .sub { color:var(--dim); margin:0 0 26px; }
  .status { display:flex; align-items:center; gap:10px; padding:14px 16px; border:1px solid var(--line);
            border-radius:16px; background:#0a120e; margin-bottom:16px; font-size:14px; }
  .dot { width:9px; height:9px; border-radius:50%; background:var(--green); box-shadow:0 0 12px var(--green); }
  .btn { display:flex; align-items:center; justify-content:center; gap:10px; width:100%; padding:16px 18px;
         border-radius:16px; background:var(--green); color:#04120a; font-weight:700; text-decoration:none;
         margin-top:10px; }
  .btn.ghost { background:transparent; border:1px solid var(--line); color:#cfe6d9; font-weight:600; }
  .rows { margin-top:24px; border-top:1px solid var(--line); padding-top:20px; display:grid; gap:12px; font-size:14px; }
  .row { display:flex; justify-content:space-between; gap:16px; color:var(--dim); }
  .row b { color:#dcefe4; font-weight:600; text-align:right; }
  code { color:var(--green); font-size:13px; }
  .foot { margin-top:24px; color:#5f7268; font-size:12px; text-align:center; }
</style>
</head>
<body>
  <main class="card">
    <div class="logo">Y</div>
    <h1>Ynnochat</h1>
    <p class="sub">Приватный мессенджер без телефона и почты. Только ID, @username и пароль.</p>

    <div class="status"><span class="dot"></span> Сервер работает · версия ${escapeHtml(version)}</div>
    <div class="status"><span class="dot" style="background:${registrationOpen ? '#00e676' : '#ffb020'};box-shadow:0 0 12px ${registrationOpen ? '#00e676' : '#ffb020'}"></span>
      ${registrationOpen ? 'Регистрация открыта' : 'Регистрация закрыта'}</div>

    ${apkAvailable
      ? '<a class="btn" href="/download/Ynnochat.apk">Скачать Ynnochat для Android</a>'
      : '<div class="btn ghost">APK пока не собран</div>'}

    <div class="rows">
      <div class="row"><span>Ваш ID</span><b>8 цифр, не меняется</b></div>
      <div class="row"><span>Вход</span><b>ID или @username + пароль</b></div>
      <div class="row"><span>Данные</span><b>без телефона и e-mail</b></div>
      <div class="row"><span>API</span><b><code>/api/v1</code></b></div>
      <div class="row"><span>WebSocket</span><b><code>/ws</code></b></div>
    </div>

    <p class="foot">Ynnochat · приватность по умолчанию</p>
  </main>
</body>
</html>`;
}
