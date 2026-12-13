#!/usr/bin/env node
// Checks the band website for shows, updates feed/shows.json, and sends a
// push notification for any show that wasn't there on the last check.
//
//   node backend/src/check.mjs            fetch the live site
//   node backend/src/check.mjs --file x   read a saved HTML file instead
//   --dry-run                             don't send notifications
//
// Environment:
//   SHOWS_URL                  defaults to https://www.shaketheroomband.com/shows.html
//   FIREBASE_SERVICE_ACCOUNT   service account JSON; without it, no pushes are sent
//   FEED_DIR                   defaults to ./feed

import { readFile, writeFile, mkdir } from 'node:fs/promises';
import path from 'node:path';
import { parseShows, upcomingOnly, withoutTestEntries } from './parse.mjs';
import { newShowsMessage } from './notify-text.mjs';
import { sendTopicNotification } from './fcm.mjs';
import { parseSongs, SONG_FILTERS } from './songs.mjs';

const args = process.argv.slice(2);
const dryRun = args.includes('--dry-run');
const fileArg = args.includes('--file') ? args[args.indexOf('--file') + 1] : null;

const SHOWS_URL = process.env.SHOWS_URL || 'https://www.shaketheroomband.com/shows.html';
const FEED_DIR = process.env.FEED_DIR || 'feed';
const FEED_FILE = path.join(FEED_DIR, 'shows.json');
const TOPIC = 'new-shows';
const SONGS_URL = process.env.SONGS_URL || 'https://www.shaketheroomband.com/songs.html';
const SONGS_FILE = path.join(FEED_DIR, 'songs.json');

/** Refreshes feed/songs.json from the website's songlist. Never fails the run. */
async function updateSongs() {
  if (fileArg) return;
  try {
    const res = await fetch(SONGS_URL, { headers: { 'user-agent': 'ShakeTheRoomApp-ShowChecker/1.0' } });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const songs = parseSongs(await res.text());
    if (songs.length < 10) throw new Error(`only ${songs.length} songs found`);
    let old = null;
    try { old = JSON.parse(await readFile(SONGS_FILE, 'utf8')); } catch {}
    if (JSON.stringify(old?.songs) === JSON.stringify(songs)) {
      return console.log(`Songlist: ${songs.length} songs, unchanged.`);
    }
    await mkdir(FEED_DIR, { recursive: true });
    await writeFile(SONGS_FILE, JSON.stringify({
      source: SONGS_URL, updatedAt: new Date().toISOString(), filters: SONG_FILTERS, songs,
    }, null, 2) + '\n');
    console.log(`Songlist: ${songs.length} songs, updated.`);
  } catch (err) {
    console.log(`Songlist not updated: ${err.message}`);
  }
}

async function loadHtml() {
  if (fileArg) return readFile(fileArg, 'utf8');
  const res = await fetch(SHOWS_URL, {
    headers: { 'user-agent': 'ShakeTheRoomApp-ShowChecker/1.0' },
  });
  if (!res.ok) throw new Error(`Couldn't load ${SHOWS_URL}: HTTP ${res.status}`);
  return res.text();
}

async function loadPrevious() {
  try {
    return JSON.parse(await readFile(FEED_FILE, 'utf8'));
  } catch {
    return null;
  }
}

async function main() {
  await updateSongs();
  const html = await loadHtml();
  const all = withoutTestEntries(parseShows(html));
  const shows = upcomingOnly(all);

  // A page with zero shows is more likely a broken fetch or a redesign than a
  // band with no gigs, so don't wipe the feed (or notify) based on it.
  if (all.length === 0) {
    throw new Error('Found no shows on the page. The site layout may have changed; feed left as is.');
  }

  const previous = await loadPrevious();
  const knownIds = new Set(previous?.knownIds ?? previous?.shows?.map((s) => s.id) ?? []);
  const newShows = previous ? shows.filter((s) => !knownIds.has(s.id)) : [];

  // Remember every id ever seen (trimmed to a year back) so a show that is
  // removed and re-added, or edited back and forth, doesn't re-notify.
  const cutoff = new Date(Date.now() - 365 * 86400_000).toISOString().slice(0, 10);
  const allIds = [...new Set([...knownIds, ...shows.map((s) => s.id)])]
    .filter((id) => id.slice(0, 10) >= cutoff)
    .sort();

  const feed = {
    source: SHOWS_URL,
    updatedAt: new Date().toISOString(),
    shows,
    knownIds: allIds,
  };

  const changed = JSON.stringify(previous?.shows) !== JSON.stringify(shows)
    || JSON.stringify(previous?.knownIds) !== JSON.stringify(allIds);

  if (changed) {
    await mkdir(FEED_DIR, { recursive: true });
    await writeFile(FEED_FILE, JSON.stringify(feed, null, 2) + '\n');
  }

  console.log(`${shows.length} upcoming shows; ${newShows.length} new; feed ${changed ? 'updated' : 'unchanged'}.`);
  if (!previous) console.log('First run: saved the current shows without notifying anyone.');

  if (newShows.length === 0) return;
  const message = newShowsMessage(newShows);
  console.log(`Notification:\n  ${message.title}\n  ${message.body.replace(/\n/g, '\n  ')}`);

  if (dryRun) return console.log('Dry run: not sent.');
  if (!process.env.FIREBASE_SERVICE_ACCOUNT) {
    return console.log('FIREBASE_SERVICE_ACCOUNT is not set: not sent.');
  }
  await sendTopicNotification({
    serviceAccount: JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT),
    topic: TOPIC,
    ...message,
    data: { showIds: newShows.map((s) => s.id).join(',') },
  });
  console.log('Sent.');
}

main().catch((err) => {
  console.error(err.message);
  process.exit(1);
});
