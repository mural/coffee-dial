import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, existsSync } from 'node:fs';

const resources = new URL('../../shared/src/wasmJsMain/resources/', import.meta.url);
const read = name => readFileSync(new URL(name, resources), 'utf8');

test('public assistant pages ship with the web app', () => {
  const privacy = read('privacidad.html');
  const connect = read('mcp.html');
  const pages = read('pages.css');
  assert.equal(existsSync(new URL('icon.png', resources)), true);
  assert.match(privacy, /Privacidad/);
  assert.match(privacy, /auth-coffee\.muralooo\.win\/mcp/);
  assert.match(privacy, /30 días/);
  assert.match(privacy, /no publica un email de soporte/);
  assert.match(connect, /https:\/\/auth-coffee\.muralooo\.win\/mcp/);
  assert.match(connect, /Claude y Cursor/);
  assert.match(connect, /pegala al crear el servidor/);
  assert.match(pages, /--accent: #704a32/);
  assert.equal(privacy.includes('mailto:'), false);
  assert.equal(connect.includes('mailto:'), false);
});
