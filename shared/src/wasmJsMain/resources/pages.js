/* Public pages follow the same language rules as the app shell. */
(() => {
  function storedLanguage() {
    try { return (localStorage.getItem('coffee_language') || '').toLowerCase(); } catch (e) { return ''; }
  }

  function queryLanguage() {
    try {
      const value = new URLSearchParams(location.search).get('lang');
      return value ? value.toLowerCase() : '';
    } catch (e) { return ''; }
  }

  // ?lang=en|es wins for a shared link. ENGLISH/en and SPANISH/es win next.
  // Anything else, including SYSTEM, follows the browser: English only when it starts with en.
  function pageEnglish() {
    const query = queryLanguage();
    if (query === 'en' || query === 'english') return true;
    if (query === 'es' || query === 'spanish') return false;
    const stored = storedLanguage();
    if (stored === 'english' || stored === 'en') return true;
    if (stored === 'spanish' || stored === 'es') return false;
    let nav = '';
    try { nav = (navigator.language || '').toLowerCase(); } catch (e) {}
    return nav.indexOf('en') === 0;
  }

  function applyPageLanguage() {
    if (typeof document === 'undefined') return pageEnglish();
    const english = pageEnglish();
    const lang = english ? 'en' : 'es';
    try { document.documentElement.lang = lang; } catch (e) {}
    try { document.documentElement.classList.add('i18n-ready'); } catch (e) {}
    const title = document.querySelector('title');
    if (title) {
      const next = title.getAttribute(english ? 'data-en' : 'data-es');
      if (next) title.textContent = next;
    }
    const switches = document.querySelectorAll('[data-set-lang]');
    for (const link of switches) {
      const active = link.getAttribute('data-set-lang') === lang;
      if (active) link.setAttribute('aria-current', 'true');
      else link.removeAttribute('aria-current');
    }
    return english;
  }

  function rememberLanguage(code) {
    try {
      localStorage.setItem('coffee_language', code === 'en' ? 'ENGLISH' : 'SPANISH');
    } catch (e) {}
  }

  globalThis.coffeeApplyPageLanguage = applyPageLanguage;
  globalThis.coffeePageEnglish = pageEnglish;

  if (typeof document === 'undefined') return;

  document.addEventListener('click', event => {
    const link = event.target && event.target.closest ? event.target.closest('[data-set-lang]') : null;
    if (!link) return;
    const code = link.getAttribute('data-set-lang');
    if (code !== 'en' && code !== 'es') return;
    rememberLanguage(code);
  });

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', applyPageLanguage);
  else applyPageLanguage();
})();
