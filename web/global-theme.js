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
      '<button type="button" data-theme="white" aria-label="Use white theme" title="Light theme">☀️<span>White</span></button>' +
      '<button type="button" data-theme="dark" aria-label="Use black theme" title="Dark theme">🌙<span>Black</span></button>';
    box.querySelectorAll('button').forEach(button => button.addEventListener('click', () => {
      apply(button.dataset.theme, true);
    }));
    mount(box);
    apply(readTheme(), false);
  }

  // The switch lives in the page header, in the same place on every page, next to the other header actions.
  function mount(box) {
    const top = document.querySelector('header.top');
    if (!top) { box.classList.add('floating'); document.body.appendChild(box); return; }
    let actions = top.querySelector('.top-actions');
    if (!actions) {
      const last = top.lastElementChild;
      if (last && last.tagName === 'DIV' && !last.classList.contains('brand-stack')) actions = last;
      else {
        actions = document.createElement('div');
        if (last && !last.classList.contains('brand-stack')) actions.appendChild(last);
        top.appendChild(actions);
      }
      actions.classList.add('top-actions');
    }
    actions.prepend(box);
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', setup);
  else setup();
  window.addEventListener('storage', event => { if (event.key === key) apply(readTheme(), false); });
})();
