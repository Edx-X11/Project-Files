// Install tabs and copy buttons. Works without this script too: the first command is always visible.
(() => {
  const tabs = document.querySelectorAll('.tabs [role="tab"]');
  const show = (tab) => {
    tabs.forEach((t) => {
      const on = t === tab;
      t.setAttribute('aria-selected', String(on));
      t.tabIndex = on ? 0 : -1;
      document.getElementById(t.getAttribute('aria-controls')).hidden = !on;
    });
    try { localStorage.setItem('rbi-os', tab.dataset.os); } catch { /* private mode */ }
  };
  tabs.forEach((t, i) => {
    t.addEventListener('click', () => show(t));
    t.addEventListener('keydown', (e) => {
      const d = e.key === 'ArrowRight' ? 1 : e.key === 'ArrowLeft' ? -1 : 0;
      if (!d) return;
      const next = tabs[(i + d + tabs.length) % tabs.length];
      next.focus();
      show(next);
    });
  });
  if (tabs.length) {
    let saved = null;
    try { saved = localStorage.getItem('rbi-os'); } catch { /* ignore */ }
    const guess = saved || (/Win/.test(navigator.platform) ? 'windows' : 'unix');
    show([...tabs].find((t) => t.dataset.os === guess) || tabs[0]);
  }

  document.querySelectorAll('.copy').forEach((b) => {
    b.addEventListener('click', async () => {
      const text = document.getElementById(b.dataset.copy).textContent.trim();
      try {
        await navigator.clipboard.writeText(text);
        b.textContent = 'Copied';
      } catch {
        b.textContent = 'Select it';
      }
      b.dataset.done = '';
      setTimeout(() => { b.textContent = 'Copy'; delete b.dataset.done; }, 1600);
    });
  });
})();

// ---------------------------------------------------------------- the theme button: E_DX Rose (dark) or Rose Dawn (light)
// Follows the browser's light/dark setting until the visitor picks; picking the same as the browser goes back to following it.
(function () {
  var root = document.documentElement, KEY = 'edx-theme';
  var media = window.matchMedia ? window.matchMedia('(prefers-color-scheme: light)') : null;
  function system() { return media && media.matches ? 'light' : 'dark'; }
  function current() { return root.dataset.theme || system(); }
  function paint() {
    var light = current() === 'light';
    document.querySelectorAll('.theme-toggle').forEach(function (b) {
      b.classList.toggle('is-light', light);
      b.setAttribute('aria-label', light ? 'Switch to the dark theme' : 'Switch to the light theme');
      b.title = light ? 'Rose Dawn (light). Switch to dark' : 'E_DX Rose (dark). Switch to light';
    });
  }
  document.querySelectorAll('.theme-toggle').forEach(function (b) {
    b.addEventListener('click', function () {
      var next = current() === 'light' ? 'dark' : 'light';
      try {
        if (next === system()) { delete root.dataset.theme; localStorage.removeItem(KEY); }
        else { root.dataset.theme = next; localStorage.setItem(KEY, next); }
      } catch (e) { root.dataset.theme = next; }
      paint();
    });
  });
  if (media && media.addEventListener) media.addEventListener('change', paint);
  paint();
})();
