// Light or dark, and the colour set. Loaded before the page is drawn, so the wrong colours never flash.
// Saved on this device only.
window.libraryTheme = (() => {
  const colors = ['paper', 'forest', 'ocean', 'rose', 'violet', 'slate'], modes = ['auto', 'light', 'dark'];
  const night = matchMedia('(prefers-color-scheme: dark)'), html = document.documentElement;
  let mode = 'auto', color = 'paper';
  try { const s = JSON.parse(localStorage.libraryTheme || '{}'); if (modes.includes(s.mode)) mode = s.mode; if (colors.includes(s.color)) color = s.color; } catch {}
  function apply() {
    html.dataset.mode = mode === 'auto' ? (night.matches ? 'dark' : 'light') : mode;
    html.dataset.color = color;
    const bar = document.querySelector('meta[name=theme-color]');
    if (bar && document.body) bar.content = getComputedStyle(document.body).backgroundColor;
  }
  night.addEventListener('change', apply);
  addEventListener('DOMContentLoaded', apply);
  apply();
  return { colors, modes, get mode() { return mode; }, get color() { return color; },
    set(next) { if (modes.includes(next.mode)) mode = next.mode; if (colors.includes(next.color)) color = next.color; try { localStorage.libraryTheme = JSON.stringify({ mode, color }); } catch {} apply(); } };
})();
