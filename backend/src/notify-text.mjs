// Builds the wording of "new show" push notifications.

const fmtDate = (iso) =>
  new Date(`${iso}T12:00:00Z`).toLocaleDateString('en-US', {
    weekday: 'short', month: 'short', day: 'numeric', timeZone: 'UTC',
  });

function fmtTime(hhmm) {
  if (!hhmm) return '';
  const [h, m] = hhmm.split(':').map(Number);
  const ap = h >= 12 ? 'pm' : 'am';
  const h12 = h % 12 || 12;
  return m ? `${h12}:${String(m).padStart(2, '0')}${ap}` : `${h12}${ap}`;
}

export function describeShow(s) {
  const where = s.venue === 'TBD' ? s.location : `${s.venue}, ${s.location}`;
  const time = s.startTime ? ` at ${fmtTime(s.startTime)}` : '';
  return `${fmtDate(s.date)}${time} · ${where}`;
}

/** One notification for the batch of newly added shows. */
export function newShowsMessage(newShows) {
  if (newShows.length === 1) {
    return { title: 'New Shake The Room show!', body: describeShow(newShows[0]) };
  }
  const list = newShows.slice(0, 3).map(describeShow).join('\n');
  const more = newShows.length > 3 ? `\n+${newShows.length - 3} more in the app` : '';
  return { title: `${newShows.length} new Shake The Room shows!`, body: list + more };
}
