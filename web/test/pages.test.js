import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, existsSync } from 'node:fs';
import vm from 'node:vm';

const resources = new URL('../../shared/src/wasmJsMain/resources/', import.meta.url);
const read = name => readFileSync(new URL(name, resources), 'utf8');
const pagesJs = read('pages.js');

function languagePage({ stored = null, language = 'en-US', search = '' } = {}) {
  const values = new Map();
  if (stored != null) values.set('coffee_language', stored);
  const title = {
    textContent: 'Privacidad · Coffee Dial',
    getAttribute: name => (name === 'data-en' ? 'Privacy · Coffee Dial' : name === 'data-es' ? 'Privacidad · Coffee Dial' : null)
  };
  const switches = [
    { code: 'es', attrs: {}, getAttribute(name) { return name === 'data-set-lang' ? this.code : this.attrs[name] ?? null; }, setAttribute(name, value) { this.attrs[name] = value; }, removeAttribute(name) { delete this.attrs[name]; } },
    { code: 'en', attrs: {}, getAttribute(name) { return name === 'data-set-lang' ? this.code : this.attrs[name] ?? null; }, setAttribute(name, value) { this.attrs[name] = value; }, removeAttribute(name) { delete this.attrs[name]; } }
  ];
  const documentElement = {
    lang: 'es',
    classList: { add() { this.added = true; }, added: false }
  };
  const context = {
    localStorage: {
      getItem: key => values.get(key) ?? null,
      setItem: (key, value) => values.set(key, value)
    },
    navigator: { language },
    location: { search },
    URLSearchParams,
    document: {
      readyState: 'complete',
      documentElement,
      querySelector: sel => (sel === 'title' ? title : null),
      querySelectorAll: sel => (sel === '[data-set-lang]' ? switches : []),
      addEventListener() {}
    }
  };
  vm.runInNewContext(pagesJs, context);
  return { context, title, documentElement, switches, values };
}

test('public assistant pages ship with the web app', () => {
  const privacy = read('privacidad.html');
  const connect = read('mcp.html');
  const terms = read('terminos.html');
  const support = read('soporte.html');
  const pages = read('pages.css');
  assert.equal(existsSync(new URL('icon.png', resources)), true);
  assert.equal(existsSync(new URL('pages.js', resources)), true);
  assert.match(privacy, /Privacidad/);
  assert.match(privacy, /Privacy/);
  assert.match(privacy, /auth-coffee\.muralooo\.win\/mcp/);
  assert.match(privacy, /30 días/);
  assert.match(privacy, /30 days/);
  assert.match(privacy, /analítica de terceros/);
  assert.match(privacy, /third-party analytics/);
  assert.match(privacy, /shot_saved|shots guardados/);
  assert.match(privacy, /soporte@muralooo\.win/);
  assert.equal(privacy.includes('no publica un email de soporte'), false);
  assert.match(connect, /https:\/\/auth-coffee\.muralooo\.win\/mcp/);
  assert.match(connect, /Claude y Cursor/);
  assert.match(connect, /Claude and Cursor/);
  assert.match(connect, /pegala al crear el servidor/);
  assert.match(connect, /paste it when you create the server/);
  assert.match(connect, /Diario de espresso/);
  assert.match(connect, /Espresso diary/);
  assert.match(connect, /¿Qué cafés tengo en Coffee Dial\?/);
  assert.match(connect, /What coffees do I have in Coffee Dial\?/);
  assert.match(connect, /Mostrame las últimas cinco extracciones\./);
  assert.match(connect, /Show my last five espresso shots\./);
  assert.match(connect, /soporte@muralooo\.win/);
  assert.match(terms, /Términos/);
  assert.match(terms, /Terms/);
  assert.match(terms, /soporte@muralooo\.win/);
  assert.match(support, /soporte@muralooo\.win/);
  assert.match(support, /Soporte/);
  assert.match(support, /Support/);
  assert.match(pages, /--accent: #704a32/);
  assert.match(pages, /i18n-ready/);
  for (const html of [privacy, connect, terms, support]) {
    assert.match(html, /pages\.js/);
    assert.match(html, /icon\.png/);
    assert.match(html, /mailto:soporte@muralooo\.win/);
    assert.match(html, /data-lang="es"/);
    assert.match(html, /data-lang="en"/);
  }
  assert.equal('Diario de espresso'.length <= 30, true);
  assert.equal('Espresso diary'.length <= 30, true);
  assert.equal('What coffees do I have in Coffee Dial?'.length <= 128, true);
  assert.equal('Show my last five espresso shots.'.length <= 128, true);
  assert.equal('What recipe did I save for this coffee?'.length <= 128, true);
});

test('public pages follow the query, then the saved app language, then the browser', () => {
  const query = languagePage({ stored: 'SPANISH', language: 'es-AR', search: '?lang=en' });
  assert.equal(query.context.coffeePageEnglish(), true);
  assert.equal(query.documentElement.lang, 'en');
  assert.equal(query.title.textContent, 'Privacy · Coffee Dial');

  const english = languagePage({ stored: 'ENGLISH', language: 'es-AR' });
  assert.equal(english.documentElement.lang, 'en');
  assert.equal(english.title.textContent, 'Privacy · Coffee Dial');

  const spanish = languagePage({ stored: 'SPANISH', language: 'en-US' });
  assert.equal(spanish.documentElement.lang, 'es');
  assert.equal(spanish.title.textContent, 'Privacidad · Coffee Dial');

  const system = languagePage({ stored: 'SYSTEM', language: 'es-AR' });
  assert.equal(system.documentElement.lang, 'es');

  const browser = languagePage({ language: 'en-GB' });
  assert.equal(browser.documentElement.lang, 'en');

  const fallback = languagePage({ language: 'pt-BR' });
  assert.equal(fallback.documentElement.lang, 'es');
});
