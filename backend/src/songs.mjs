// Parses the website's songlist (songs.html) into structured songs.
//
// Regular songs sit in the "main-songs" block with data-cat filters
// (2000, 1990, 1980, 1970, country). Songs after the "additional-songs"
// block are played only occasionally and are grouped under era headings.

const decode = (s) => s
  .replace(/<[^>]+>/g, '')
  .replace(/&amp;/g, '&')
  .replace(/&#39;|&apos;|&rsquo;|&#8217;/g, '’')
  .replace(/&quot;/g, '"')
  .replace(/&nbsp;/g, ' ')
  .replace(/\s+/g, ' ')
  .trim();

export function parseSongs(html) {
  const addAt = html.search(/class="additional-songs"/);
  const songs = [];
  const seen = new Set();
  const re = /<h4[^>]*>([\s\S]*?)<\/h4>|<span class="song"(?:\s+data-cat="([^"]*)")?\s*>([\s\S]*?)<\/span>/g;
  let era = null;
  for (const m of html.matchAll(re)) {
    if (m[1] !== undefined) { era = decode(m[1]).replace(/\s*\(cont\.?\)\s*$/i, ''); continue; }
    const display = decode(m[3]);
    if (!display) continue;
    const additional = addAt >= 0 && m.index > addAt;
    const [artist, ...rest] = display.split(' - ');
    const categories = additional
      ? ['additional']
      : (m[2] || '').split(/\s+/).filter((c) => c && c !== 'none');
    const key = `${display.toLowerCase()}|${additional}`;
    if (seen.has(key)) continue;
    seen.add(key);
    songs.push({
      artist: rest.length ? artist.trim() : '',
      title: rest.length ? rest.join(' - ').trim() : display,
      display,
      categories,
      ...(additional && era ? { era } : {}),
    });
  }
  return songs;
}

export const SONG_FILTERS = [
  { id: 'all', label: 'All' },
  { id: '2000', label: '2000-Pres' },
  { id: '1990', label: "1990's" },
  { id: '1980', label: "1980's" },
  { id: '1970', label: "60's-70's" },
  { id: 'country', label: 'Country' },
  { id: 'additional', label: 'Additional' },
];
