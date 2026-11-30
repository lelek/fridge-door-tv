'use strict';

const WIN_TZ = { 'Central Standard Time': 'America/Chicago', 'Eastern Standard Time': 'America/New_York',
  'Mountain Standard Time': 'America/Denver', 'US Mountain Standard Time': 'America/Phoenix',
  'Pacific Standard Time': 'America/Los_Angeles', 'Alaskan Standard Time': 'America/Anchorage',
  'Hawaiian Standard Time': 'Pacific/Honolulu', 'GMT Standard Time': 'Europe/London',
  'W. Europe Standard Time': 'Europe/Berlin', 'Romance Standard Time': 'Europe/Paris',
  'Central Europe Standard Time': 'Europe/Budapest', 'China Standard Time': 'Asia/Shanghai',
  'Tokyo Standard Time': 'Asia/Tokyo', 'India Standard Time': 'Asia/Kolkata', 'Korea Standard Time': 'Asia/Seoul',
  'AUS Eastern Standard Time': 'Australia/Sydney', 'UTC': 'UTC', 'Coordinated Universal Time': 'UTC' };
const LOCAL_TZ = Intl.DateTimeFormat().resolvedOptions().timeZone;
function ianaTz(tzid) {
  if (!tzid) return null;
  tzid = tzid.replace(/^"|"$/g, '');
  if (WIN_TZ[tzid]) return WIN_TZ[tzid];
  try { new Intl.DateTimeFormat('en-US', { timeZone: tzid }); return tzid; } catch (e) { return null; }
}
const dtfCache = {};
function tzOffsetMs(utcMs, tz) {
  const f = dtfCache[tz] || (dtfCache[tz] = new Intl.DateTimeFormat('en-US', { timeZone: tz, hourCycle: 'h23',
    year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit' }));
  const p = {}; for (const x of f.formatToParts(new Date(utcMs))) p[x.type] = +x.value;
  return Date.UTC(p.year, p.month - 1, p.day, p.hour % 24, p.minute, p.second) - utcMs;
}
// Wall-clock fields in a zone -> Date.
function wallToDate(y, mo, d, h, mi, s, tz) {
  if (!tz) return new Date(y, mo, d, h, mi, s);
  const guess = Date.UTC(y, mo, d, h, mi, s);
  let t = guess - tzOffsetMs(guess, tz);
  t = guess - tzOffsetMs(t, tz);
  return new Date(t);
}
// Parse an ICS date value. Returns {date: Date, allDay, wall: {y,mo,d,h,mi,s}, tz}
function parseDt(prop) {
  if (!prop) return null;
  const v = prop.value.trim();
  const m = v.match(/^(\d{4})(\d{2})(\d{2})(?:T(\d{2})(\d{2})(\d{2})?(Z)?)?$/);
  if (!m) return null;
  const wall = { y: +m[1], mo: +m[2] - 1, d: +m[3], h: +(m[4] || 0), mi: +(m[5] || 0), s: +(m[6] || 0) };
  const allDay = !m[4];
  let tz = null;
  if (allDay) tz = null;
  else if (m[7]) tz = 'UTC';
  else tz = ianaTz(prop.params.TZID) || null;
  return { date: wallToDate(wall.y, wall.mo, wall.d, wall.h, wall.mi, wall.s, tz), allDay, wall, tz };
}
function parseIcs(text) {
  const lines = text.replace(/\r\n[ \t]/g, '').replace(/\n[ \t]/g, '').split(/\r?\n/);
  const events = []; let cur = null, depth = 0;
  for (const line of lines) {
    if (line === 'BEGIN:VEVENT') { cur = {}; depth = 0; continue; }
    if (!cur) continue;
    if (line.startsWith('BEGIN:')) { depth++; continue; }
    if (line.startsWith('END:') && depth > 0) { depth--; continue; }
    if (line === 'END:VEVENT') { events.push(cur); cur = null; continue; }
    if (depth) continue;  // skip VALARM etc.
    const i = line.search(/:/); if (i < 0) continue;
    const head = line.slice(0, i), value = line.slice(i + 1);
    const [name, ...ps] = head.split(';');
    const params = {}; for (const p of ps) { const j = p.indexOf('='); params[p.slice(0, j).toUpperCase()] = p.slice(j + 1); }
    const key = name.toUpperCase(), prop = { value, params };
    if (key === 'EXDATE') (cur.EXDATE = cur.EXDATE || []).push(...value.split(',').map(x => ({ value: x, params })));
    else cur[key] = prop;
  }
  return events;
}
const unescapeText = s => s.replace(/\\n/gi, ' ').replace(/\\([,;\\])/g, '$1');
const DAY = 86400000;
const dayNum = (y, mo, d) => Math.round(Date.UTC(y, mo, d) / DAY);  // days since epoch, zone-free
const WD = ['SU', 'MO', 'TU', 'WE', 'TH', 'FR', 'SA'];

// Does an RRULE starting on wall date `s` produce an occurrence on wall date `t`? (ignoring COUNT/UNTIL)
function ruleHits(r, s, t) {
  const sn = dayNum(s.y, s.mo, s.d), tn = dayNum(t.y, t.mo, t.d);
  if (tn < sn) return false;
  const iv = +(r.INTERVAL || 1);
  const twd = new Date(Date.UTC(t.y, t.mo, t.d)).getUTCDay();
  const byday = r.BYDAY ? r.BYDAY.split(',') : null;
  const bymd = r.BYMONTHDAY ? r.BYMONTHDAY.split(',').map(Number) : null;
  const bymo = r.BYMONTH ? r.BYMONTH.split(',').map(Number) : null;
  if (bymo && !bymo.includes(t.mo + 1)) return false;
  const daysInMonth = new Date(Date.UTC(t.y, t.mo + 1, 0)).getUTCDate();
  const dayMatches = () => {
    if (bymd) return bymd.some(n => n === t.d || (n < 0 && daysInMonth + n + 1 === t.d));
    if (byday) return byday.some(b => {
      const m = b.match(/^([+-]?\d+)?([A-Z]{2})$/); if (!m || WD.indexOf(m[2]) !== twd) return false;
      if (!m[1]) return true;
      const n = +m[1], nth = Math.floor((t.d - 1) / 7) + 1, fromEnd = Math.floor((daysInMonth - t.d) / 7) + 1;
      return n > 0 ? n === nth : -n === fromEnd;
    });
    return null;
  };
  switch (r.FREQ) {
    case 'DAILY': return (tn - sn) % iv === 0 && (!byday || byday.includes(WD[twd]));
    case 'WEEKLY': {
      const wkst = WD.indexOf(r.WKST || 'MO');
      const swd = new Date(Date.UTC(s.y, s.mo, s.d)).getUTCDay();
      const sw = sn - ((swd - wkst + 7) % 7), tw = tn - ((twd - wkst + 7) % 7);
      if (((tw - sw) / 7) % iv !== 0) return false;
      return byday ? byday.includes(WD[twd]) : twd === swd;
    }
    case 'MONTHLY': {
      if (((t.y - s.y) * 12 + t.mo - s.mo) % iv !== 0) return false;
      const dm = dayMatches(); return dm === null ? t.d === s.d : dm;
    }
    case 'YEARLY': {
      if ((t.y - s.y) % iv !== 0) return false;
      if (!bymo && t.mo !== s.mo) return false;
      const dm = dayMatches(); return dm === null ? t.d === s.d : dm;
    }
  }
  return false;
}
// Occurrences of an event that overlap local day [dStart, dStart+1d). Returns [{start,end,allDay,summary}]
function occurrencesOn(ev, dStart, overrides) {
  const st = parseDt(ev.DTSTART); if (!st) return [];
  const en = parseDt(ev.DTEND);
  let dur = en ? en.date - st.date : (st.allDay ? DAY : 0);
  if (ev.DURATION && !en) {
    const m = ev.DURATION.value.match(/P(?:(\d+)W)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?)?/);
    if (m) dur = (((+m[1] || 0) * 7 + (+m[2] || 0)) * 24 * 60 + (+m[3] || 0) * 60 + (+m[4] || 0)) * 60000;
  }
  const dEnd = new Date(dStart.getTime() + DAY);
  const summary = unescapeText(ev.SUMMARY ? ev.SUMMARY.value : '(No title)');
  const mk = start => {
    if (st.allDay) {
      // All-day dates are floating: compare as local calendar dates.
      const s = new Date(start.getFullYear(), start.getMonth(), start.getDate());
      return { start: s, end: new Date(s.getTime() + Math.max(dur, DAY)), allDay: true, summary };
    }
    return { start, end: new Date(start.getTime() + dur), allDay: false, summary };
  };
  const overlaps = o => o.start < dEnd && (o.end > dStart || (o.end - o.start === 0 && o.start >= dStart));
  if (!ev.RRULE) { const o = mk(st.date); return overlaps(o) ? [o] : []; }

  const r = {}; for (const kv of ev.RRULE.value.split(';')) { const [k, v] = kv.split('='); r[k] = v; }
  const until = r.UNTIL ? parseDt({ value: r.UNTIL, params: {} }) : null;
  const ex = new Set((ev.EXDATE || []).map(x => { const p = parseDt(x); return p ? dayNum(p.wall.y, p.wall.mo, p.wall.d) : null; }));
  const uid = ev.UID ? ev.UID.value : '';
  const out = [];
  // Check the target day and the day before (an occurrence starting yesterday may run into today).
  for (const back of [1, 0]) {
    const cand = new Date(dStart.getTime() - back * DAY + DAY / 2);
    // Express the candidate day in the event's zone.
    const tz = st.tz || LOCAL_TZ;
    const local = new Date(cand.getTime() + tzOffsetMs(cand.getTime(), tz));
    const t = { y: local.getUTCFullYear(), mo: local.getUTCMonth(), d: local.getUTCDate() };
    if (!ruleHits(r, st.wall, t)) continue;
    const tn = dayNum(t.y, t.mo, t.d);
    if (ex.has(tn) || overrides.has(uid + '|' + tn)) continue;
    const start = st.allDay ? new Date(t.y, t.mo, t.d) : wallToDate(t.y, t.mo, t.d, st.wall.h, st.wall.mi, st.wall.s, st.tz);
    if (until && start > until.date) continue;
    if (r.COUNT) {
      let n = 0; const sn = dayNum(st.wall.y, st.wall.mo, st.wall.d);
      for (let k = sn; k <= tn && n <= +r.COUNT; k++) {
        const dd = new Date(k * DAY);
        if (ruleHits(r, st.wall, { y: dd.getUTCFullYear(), mo: dd.getUTCMonth(), d: dd.getUTCDate() })) n++;
      }
      if (n > +r.COUNT) continue;
    }
    const o = mk(start); if (overlaps(o)) out.push(o);
  }
  return out;
}
function eventsForDay(allEvents, dStart) {
  const overrides = new Set();
  for (const ev of allEvents) if (ev['RECURRENCE-ID'] && ev.UID) {
    const p = parseDt(ev['RECURRENCE-ID']); if (p) overrides.add(ev.UID.value + '|' + dayNum(p.wall.y, p.wall.mo, p.wall.d));
  }
  const out = [];
  for (const ev of allEvents) {
    if (ev.STATUS && ev.STATUS.value === 'CANCELLED') continue;
    const evForDay = ev['RECURRENCE-ID'] ? Object.assign({}, ev, { RRULE: undefined }) : ev;
    out.push(...occurrencesOn(evForDay, dStart, overrides));
  }
  const seen = new Set();
  return out.filter(o => { const k = o.summary + o.start.getTime(); if (seen.has(k)) return false; seen.add(k); return true; })
    .sort((a, b) => (b.allDay - a.allDay) || (a.start - b.start));
}
