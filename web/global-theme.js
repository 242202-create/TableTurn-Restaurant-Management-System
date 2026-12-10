(function () {
  const key = 'tt_theme';
  function readTheme() {
    try { const theme = localStorage.getItem(key); return theme === 'dark' || theme === 'black' ? 'dark' : 'white'; }
    catch (_) { return 'white'; }
  }
  function apply(theme, persist) {
    theme = theme === 'dark' ? 'dark' : 'white';
    document.documentElement.dataset.theme = theme;
    if (document.body) document.body.dataset.theme = theme;
    if (persist) {
      try { localStorage.setItem(key, theme); } catch (_) {}
    }
    document.querySelectorAll('.global-theme-switch button').forEach(button => {
      const selected = button.dataset.theme === theme;
      button.classList.toggle('on', selected);
      button.setAttribute('aria-pressed', selected ? 'true' : 'false');
    });
    window.dispatchEvent(new CustomEvent('tableturn-theme-change', {detail: theme}));
  }
  apply(readTheme(), false);

  function setup() {
    apply(readTheme(), false);
    if (document.querySelector('.global-theme-switch')) return;
    const box = document.createElement('div');
    box.className = 'global-theme-switch';
    box.setAttribute('role', 'group');
    box.setAttribute('aria-label', 'Website theme');
    box.innerHTML =
      '<button type="button" data-theme="white" aria-label="Use white theme">☀️ <span>White</span></button>' +
      '<button type="button" data-theme="dark" aria-label="Use black theme">🌙 <span>Black</span></button>';
    box.querySelectorAll('button').forEach(button => button.addEventListener('click', () => {
      apply(button.dataset.theme, true);
    }));
    document.body.appendChild(box);
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', setup);
  else setup();
  window.addEventListener('storage', event => { if (event.key === key) apply(readTheme(), false); });
})();
