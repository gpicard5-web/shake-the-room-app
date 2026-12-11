import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { parseShows, upcomingOnly, withoutTestEntries, zoneOffset } from '../src/parse.mjs';
import { newShowsMessage } from '../src/notify-text.mjs';

const fixture = (n) => readFileSync(new URL(`./fixtures/${n}`, import.meta.url), 'utf8');

test('parses the shows page', () => {
  const shows = parseShows(fixture('shows.html'));
  assert.equal(shows.length, 9, 'footer date is not a show');
  const renegade = shows.find((s) => s.venue === 'The Renegade');
  assert.deepEqual(
    { date: renegade.date, start: renegade.startTime, end: renegade.endTime, loc: renegade.location, at: renegade.startsAt },
    { date: '2026-12-18', start: '22:00', end: '01:30', loc: 'Arlington, VA', at: '2026-12-18T22:00:00-05:00' },
  );
  assert.equal(shows.find((s) => s.date === '2026-10-31').venue, "Fager's Island");
  assert.equal(shows.find((s) => s.date === '2026-11-20').startTime, '18:45');
  const nye = shows.find((s) => s.date === '2026-12-31');
  assert.equal(nye.venue, 'TBD');
  assert.equal(nye.tbd, true);
  assert.equal(nye.startTime, null);
});

test('daylight saving offsets', () => {
  assert.equal(zoneOffset('2026-10-23', '20:00'), '-04:00');
  assert.equal(zoneOffset('2026-12-18', '22:00'), '-05:00');
});

test('parses the homepage widget layout too', () => {
  const shows = parseShows(fixture('home.html'));
  assert.equal(shows.length, 2);
  assert.equal(shows[1].venue, 'Guinness Open Gate');
  assert.equal(shows[1].location, 'Halethorpe, MD');
  assert.equal(shows[0].endTime, '00:00');
});

test('drops test entries and past shows', () => {
  const shows = withoutTestEntries(parseShows(fixture('shows.html')));
  assert.ok(!shows.some((s) => s.venue === 'Test'));
  const upcoming = upcomingOnly(shows, new Date('2026-12-11T20:00:00Z'));
  assert.deepEqual(upcoming.map((s) => s.date), ['2026-12-18', '2026-12-19', '2026-12-31', '2027-06-05']);
  // A show that started at 10pm is still "upcoming" at 1am that night.
  assert.equal(upcomingOnly(shows, new Date('2026-12-19T06:00:00Z')).length, 4);
});

test('notification text', () => {
  const shows = parseShows(fixture('shows.html'));
  const one = newShowsMessage([shows.find((s) => s.venue === 'Caddies')]);
  assert.equal(one.body, 'Sat, Dec 19 at 10pm · Caddies, Bethesda, MD');
  const many = newShowsMessage(shows.slice(0, 5));
  assert.match(many.title, /^5 new/);
  assert.match(many.body, /\+2 more in the app$/);
});

test('cleans "N/A" off private events', () => {
  const s = parseShows(fixture('shows.html')).find((x) => x.date === '2027-06-05');
  assert.equal(s.venue, 'Private Event');
});
