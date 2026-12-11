// Parses the shows page of shaketheroomband.com into structured shows.
//
// The site is hand-written HTML with no feed, so instead of depending on
// specific tags or class names we flatten the page to text and look for the
// pattern every listing follows:
//
//   OCT 23, 2026   WILLIAMSPORT, MD @RED MEN CLUB   8:00pm - 11:00pm
//
// This keeps working if the site's markup or styling changes, as long as the
// band keeps writing shows in roughly that format.

const MONTHS = {
  JAN: 1, FEB: 2, MAR: 3, APR: 4, MAY: 5, JUN: 6,
  JUL: 7, AUG: 8, SEP: 9, OCT: 10, NOV: 11, DEC: 12,
};

const DATE_RE =
  /\b(JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC)[A-Z]*\.?\s+(\d{1,2})(?:st|nd|rd|th)?,?\s+(\d{4})\b/gi;
const TIME_RE = /(\d{1,2})(?::(\d{2}))?\s*([ap])\.?m\.?/gi;

export const SITE_TIME_ZONE = 'America/New_York';

/** Turns HTML into plain text, one block element per line. */
export function htmlToText(html) {
  return html
    .replace(/<(script|style|noscript|head)[\s\S]*?<\/\1>/gi, ' ')
    .replace(/<!--[\s\S]*?-->/g, ' ')
    .replace(/<(br|\/p|\/div|\/li|\/h\d|\/tr|\/section|\/article)[^>]*>/gi, '\n')
    .replace(/<[^>]+>/g, ' ')
    .replace(/&nbsp;/gi, ' ')
    .replace(/&amp;/gi, '&')
    .replace(/&#39;|&apos;|&rsquo;|&#8217;/gi, "'")
    .replace(/&quot;|&ldquo;|&rdquo;/gi, '"')
    .replace(/&ndash;|&mdash;|&#8211;|&#8212;/gi, '-')
    .replace(/&[a-z]+;/gi, ' ')
    .replace(/[ \t\r\f\v]+/g, ' ');
}

function to24h(h, m, ap) {
  let hour = Number(h) % 12;
  if (ap.toLowerCase() === 'p') hour += 12;
  return `${String(hour).padStart(2, '0')}:${String(m ?? 0).padStart(2, '0')}`;
}

function titleCase(s) {
  return s
    .toLowerCase()
    .replace(/\b([a-z])/g, (c) => c.toUpperCase())
    .replace(/'S\b/g, "'s")
    .replace(/\b(Tbd)\b/g, 'TBD')
    .replace(/,\s*([a-z]{2})$/i, (_, st) => `, ${st.toUpperCase()}`);
}

function slug(s) {
  return s.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '');
}

/** UTC offset (e.g. "-05:00") of a time zone on a given local date/time. */
export function zoneOffset(dateStr, timeStr, timeZone = SITE_TIME_ZONE) {
  const guess = new Date(`${dateStr}T${timeStr}:00Z`);
  const parts = Object.fromEntries(
    new Intl.DateTimeFormat('en-US', {
      timeZone, hourCycle: 'h23',
      year: 'numeric', month: '2-digit', day: '2-digit',
      hour: '2-digit', minute: '2-digit',
    }).formatToParts(guess).map((p) => [p.type, p.value]),
  );
  const asLocal = Date.UTC(parts.year, parts.month - 1, parts.day, parts.hour, parts.minute);
  const minutes = Math.round((asLocal - guess.getTime()) / 60000);
  const sign = minutes <= 0 ? '-' : '+';
  const abs = Math.abs(minutes);
  return `${sign}${String(Math.floor(abs / 60)).padStart(2, '0')}:${String(abs % 60).padStart(2, '0')}`;
}

/** Returns every show found in the page, in page order, de-duplicated. */
export function parseShows(html) {
  const text = htmlToText(html);
  const dates = [...text.matchAll(DATE_RE)];
  const shows = [];
  const seen = new Set();

  dates.forEach((m, i) => {
    const month = MONTHS[m[1].slice(0, 3).toUpperCase()];
    const day = Number(m[2]);
    const year = Number(m[3]);
    const date = `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;

    // The listing is the text between this date and the next one.
    const end = i + 1 < dates.length ? dates[i + 1].index : m.index + m[0].length + 300;
    // Line breaks are kept so a listing can't run on into whatever follows it.
    const rest = text.slice(m.index + m[0].length, end)
      .split('\n').map((l) => l.trim()).filter(Boolean).join('\n')
      .replace(/^[,:\-|\s]+/, '');

    const at = rest.indexOf('@');
    if (at === -1) return; // A date that isn't a show listing (e.g. a copyright line).

    const location = rest.slice(0, at).replace(/\s+/g, ' ').replace(/[,\-|\s]+$/, '').trim();
    // The venue is on the "@" line; times are on that line or the next one.
    const afterLines = rest.slice(at + 1).split('\n');
    const venueLine = afterLines[0];
    const timeText = afterLines.slice(0, 2).join(' ');

    const times = [...timeText.matchAll(TIME_RE)];
    const timeInVenueLine = venueLine.search(TIME_RE);
    let venue = timeInVenueLine >= 0 ? venueLine.slice(0, timeInVenueLine) : venueLine;
    // "@TBD time TBD", "@VENUE MORE INFO" and similar.
    venue = venue.split(/\b(?:time\b|more info\b|tickets?\b)/i)[0];
    venue = venue.replace(/[,\-|\s]+$/, '').replace(/\s+(TBD|N\/A)$/i, '').trim().slice(0, 80) || 'TBD';

    const startTime = times[0] ? to24h(times[0][1], times[0][2], times[0][3]) : null;
    const endTime = times[1] ? to24h(times[1][1], times[1][2], times[1][3]) : null;

    const id = `${date}-${slug(venue)}`;
    if (seen.has(id)) return;
    seen.add(id);

    const startsAt = startTime
      ? `${date}T${startTime}:00${zoneOffset(date, startTime)}`
      : `${date}T00:00:00${zoneOffset(date, '00:00')}`;

    shows.push({
      id,
      date,
      startTime,
      endTime,
      startsAt,
      timeZone: SITE_TIME_ZONE,
      venue: titleCase(venue),
      location: titleCase(location || 'TBD'),
      tbd: /\bTBD\b/i.test(venue) || !startTime,
    });
  });

  return shows;
}

/** Shows that haven't ended yet. A show counts until the end of its day. */
export function upcomingOnly(shows, now = new Date()) {
  return shows.filter((s) => {
    const endOfDay = new Date(`${s.date}T23:59:59${zoneOffset(s.date, '23:59')}`);
    // Late-night shows run past midnight; keep them until 6am the next day.
    return endOfDay.getTime() + 6 * 3600_000 >= now.getTime();
  });
}

/** Drops obvious placeholder entries the band uses while testing the site. */
export function withoutTestEntries(shows) {
  return shows.filter((s) => !/^test$/i.test(s.venue) && !/^nowhere\b/i.test(s.location));
}
