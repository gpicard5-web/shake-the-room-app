import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { parseSongs } from '../src/songs.mjs';

const html = readFileSync(new URL('./fixtures/songs.html', import.meta.url), 'utf8');

test('parses the songlist', () => {
  const songs = parseSongs(html);
  const main = songs.filter((s) => !s.categories.includes('additional'));
  const extra = songs.filter((s) => s.categories.includes('additional'));
  assert.equal(main.length, 84);
  assert.equal(extra.length, 117);
  const acdc = songs.find((s) => s.display === 'AC/DC - Highway To Hell');
  assert.deepEqual([acdc.artist, acdc.title, acdc.categories], ['AC/DC', 'Highway To Hell', ['1970']]);
  assert.ok(songs.find((s) => s.display === 'Miranda Lambert - Gunpowder & Lead'));
  const cure = songs.find((s) => s.display === 'The Cure - Just Like Heaven');
  assert.equal(cure.era, "1980's");
});
