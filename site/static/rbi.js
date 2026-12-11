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
