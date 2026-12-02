'use strict';

const DEFAULTS = {
  lat: null,
  lon: null,
  icsUrls: [],
  rssUrls: [],
  units: 'C',
  clock24: true,
  language: 'pl',
  layout: 'auto',
  photoSeconds: 60,
  photoAdding: false,
  night: true,
  nightScreen: 'off',
  nightFrom: '23:00',
  nightUntil: '06:00',
  brightnessDay: 100,
  brightnessDark: 60,
  brightnessNight: 30,
  forceNight: false,
  demo: false,
};

const VISIBLE_HEADLINES = 1;
const HEADLINES_PER_FEED = 10;
const HEADLINE_FADE_MS = 600;
const SOON_MINUTES = 180;
const LAYOUT_FADE_MS = 800;
const EVENING_HOUR = 20;
const AGENDA_DAYS = 7;
const NIGHTLY_RELOAD = { hour: 3, minute: 30 };
const DAYLIGHT_RAMP_MS = { beforeSunrise: 30 * 60000, afterSunrise: 60 * 60000, beforeSunset: 60 * 60000, afterSunset: 30 * 60000 };

const $ = id => document.getElementById(id);
const isAndroid = !!window.Android;

const store = {
  get(key) { try { return JSON.parse(localStorage.getItem(key)); } catch (e) { return null; } },
  set(key, value) { try { localStorage.setItem(key, JSON.stringify(value)); } catch (e) {} },
};

function readConfig(name) {
  if (!isAndroid) return name === 'settings' ? store.get('settings') || {} : {};
  try { return JSON.parse(Android.config(name)); } catch (e) { return {}; }
}

const CFG = Object.assign({}, DEFAULTS, readConfig('config.json'), readConfig('settings'), readConfig('debug.json'));
const DEMO = CFG.demo || !isAndroid;
const i18n = translator(CFG.language);
const t = i18n.text;

let nextRequestId = 1;
const pendingRequests = {};
window.__fetched = (id, ok, body) => {
  const request = pendingRequests[id];
  delete pendingRequests[id];
  if (request) ok ? request.resolve(body) : request.reject(new Error(body));
};

function callBridge(method, argument) {
  return new Promise((resolve, reject) => {
    const id = nextRequestId++;
    pendingRequests[id] = { resolve, reject };
    Android[method](id, argument);
  });
}

function get(url) {
  if (!isAndroid) return fetch(url).then(response => response.ok ? response.text() : Promise.reject(new Error(response.status)));
  return callBridge('fetch', url);
}

const escapeHtml = text => String(text).replace(/[&<>"']/g, ch => `&#${ch.charCodeAt(0)};`);

const CLOUD = 'M7 18h10a4 4 0 0 0 .5-7.97A6 6 0 0 0 6.1 11 3.5 3.5 0 0 0 7 18z';
const CLOUD_HIGH = 'M7 14h10a4 4 0 0 0 .5-7.97A6 6 0 0 0 6.1 7 3.5 3.5 0 0 0 7 14z';
const ICONS = {
  sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2.5v2.2M12 19.3v2.2M2.5 12h2.2M19.3 12h2.2M5.3 5.3l1.6 1.6M17.1 17.1l1.6 1.6M5.3 18.7l1.6-1.6M17.1 6.9l1.6-1.6"/>',
  moon: '<path d="M19.5 14.5A8 8 0 1 1 9.5 4.5a6.3 6.3 0 0 0 10 10z"/>',
  partSun: '<circle cx="8.5" cy="8" r="3"/><path d="M8.5 2.3v1.2M2.8 8H4M4.5 4l.9.9M12.5 4l-.9.9"/><path d="M9 20h8.5a3.5 3.5 0 0 0 .4-7A5 5 0 0 0 8.3 14 3 3 0 0 0 9 20z"/>',
  partMoon: '<path d="M12 6.8A4.4 4.4 0 1 1 6.6 2.6a3.4 3.4 0 0 0 5.4 4.2z"/><path d="M9 20h8.5a3.5 3.5 0 0 0 .4-7A5 5 0 0 0 8.3 14 3 3 0 0 0 9 20z"/>',
  cloud: `<path d="${CLOUD}"/>`,
  fog: '<path d="M4 9h16M6 13h12M4 17h16"/>',
  rain: `<path d="${CLOUD_HIGH}"/><path d="M9 17l-1 3M13 17l-1 3M17 17l-1 3"/>`,
  snow: `<path d="${CLOUD_HIGH}"/><path d="M9 18h.01M13 18h.01M17 18h.01M11 21h.01M15 21h.01" stroke-width="2.6"/>`,
  storm: `<path d="${CLOUD_HIGH}"/><path d="M13 14l-2.5 4h3L11 22"/>`,
  place: '<path d="M12 21s-6.5-6.2-6.5-11a6.5 6.5 0 0 1 13 0c0 4.8-6.5 11-6.5 11z"/><circle cx="12" cy="10" r="2.3"/>',
  sunrise: '<path d="M4 18h16M7 18a5 5 0 0 1 10 0"/><path d="M12 3v5M9.5 5.5L12 3l2.5 2.5"/>',
  sunset: '<path d="M4 18h16M7 18a5 5 0 0 1 10 0"/><path d="M12 8V3M9.5 5.5L12 8l2.5-2.5"/>',
  news: '<path d="M5 5h11v14H7a2 2 0 0 1-2-2V5zM16 9h3v8a2 2 0 0 1-2 2h-1M8 9h5M8 12h5M8 15h3"/>',
  drop: '<path d="M12 3.5s-5.5 6.2-5.5 10a5.5 5.5 0 0 0 11 0c0-3.8-5.5-10-5.5-10z"/>',
};

const icon = name =>
  `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">${ICONS[name]}</svg>`;

function iconForWeather(code, isDay) {
  if (code <= 1) return isDay ? 'sun' : 'moon';
  if (code === 2) return isDay ? 'partSun' : 'partMoon';
  if (code === 3) return 'cloud';
  if (code === 45 || code === 48) return 'fog';
  if (code >= 95) return 'storm';
  if ((code >= 71 && code <= 77) || code === 85 || code === 86) return 'snow';
  return 'rain';
}

const formatTime = date => date.toLocaleTimeString(i18n.locale, CFG.clock24
  ? { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }
  : { hour: 'numeric', minute: '2-digit' });

const inkCanvas = document.createElement('canvas').getContext('2d');

function inkMargins(element) {
  const style = getComputedStyle(element);
  inkCanvas.font = `${style.fontWeight} ${style.fontSize} ${style.fontFamily}`;
  inkCanvas.letterSpacing = style.letterSpacing;
  const metrics = inkCanvas.measureText(element.textContent);
  return { left: metrics.actualBoundingBoxLeft, right: metrics.actualBoundingBoxRight - metrics.width };
}

function alignInk(element) {
  const { left, right } = inkMargins(element);
  const alignment = getComputedStyle(element).textAlign;
  element.style.marginLeft = alignment === 'left' || alignment === 'start' ? `${left}px` : '';
  element.style.marginRight = alignment === 'right' ? `${right}px` : '';
}

function alignTimeInk() {
  alignInk($('clock'));
  alignInk($('date'));
}

function setText(element, text) {
  if (element.textContent === text) return;
  element.textContent = text;
  alignInk(element);
}

function renderClock() {
  const now = new Date();
  setText($('clock'), formatTime(now).replace(/\s?[AP]M$/, ''));
  setText($('date'), now.toLocaleDateString(i18n.locale, { weekday: 'long', day: 'numeric', month: 'long' }));
}

function dayLabel(offset) {
  if (offset === 0) return t('today');
  if (offset === 1) return t('tomorrow');
  const day = new Date();
  day.setDate(day.getDate() + offset);
  return day.toLocaleDateString(i18n.locale, { weekday: 'long' });
}

function weatherUrl() {
  return `https://api.open-meteo.com/v1/forecast?latitude=${CFG.lat}&longitude=${CFG.lon}` +
    '&current=temperature_2m,apparent_temperature,weather_code,is_day' +
    '&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset' +
    `&temperature_unit=${CFG.units === 'F' ? 'fahrenheit' : 'celsius'}&timezone=auto&forecast_days=3`;
}

let latestWeather = null;

function renderWeather(weather) {
  if (!weather || !weather.daily) return;
  latestWeather = weather;
  const now = weather.current, daily = weather.daily;
  $('now-icon').innerHTML = icon(iconForWeather(now.weather_code, now.is_day));
  $('now-temp').textContent = `${Math.round(now.temperature_2m)}°`;
  $('now-desc').textContent = i18n.weather(now.weather_code);
  $('now-feels').textContent = `${t('feelsLike')} ${Math.round(now.apparent_temperature)}°`;
  $('forecast').innerHTML = daily.time.slice(0, 3).map((_, offset) => `
    <div class="day">
      <span class="label">${escapeHtml(dayLabel(offset))}</span>
      <span class="icon">${icon(iconForWeather(daily.weather_code[offset], 1))}</span>
      <span class="day-temps">${Math.round(daily.temperature_2m_max[offset])}° <span class="low">/ ${Math.round(daily.temperature_2m_min[offset])}°</span></span>
      <span class="day-rain">${icon('drop')}${daily.precipitation_probability_max[offset] ?? 0}%</span>
    </div>`).join('');
  $('sky').innerHTML = skyLine(daily);
  $('weather-card').hidden = false;
  fitCards();
  applyNight();
}

function skyLine(daily) {
  const sunrise = new Date(daily.sunrise[0]), sunset = new Date(daily.sunset[0]);
  const moon = moonPhase(new Date());
  const city = DEMO ? DEMO_CITY : CFG.city;
  return (city ? `<span class="sky-item">${icon('place')}${escapeHtml(city)}</span>` : '') +
    `<span class="sky-item">${icon('sunrise')}${formatTime(sunrise)}</span>` +
    `<span class="sky-item">${icon('sunset')}${formatTime(sunset)}</span>` +
    `<span class="sky-item">${moonIcon(moon.fraction)}${escapeHtml(t(moon.name))}</span>`;
}

async function loadWeather() {
  if (DEMO) return renderWeather(demoWeather());
  if (CFG.lat == null) return;
  try {
    const weather = JSON.parse(await get(weatherUrl()));
    store.set('weather', weather);
    renderWeather(weather);
  } catch (e) {
    setTimeout(loadWeather, 60000);
  }
}

let calendarEvents = null;
const calendarEnabled = () => DEMO || CFG.icsUrls.length > 0;

function startOfDay(offset) {
  const now = new Date();
  return new Date(now.getFullYear(), now.getMonth(), now.getDate() + offset);
}

function relativeTime(date) {
  const minutes = Math.round((date - Date.now()) / 60000);
  const format = new Intl.RelativeTimeFormat(i18n.locale, { style: 'short' });
  return Math.abs(minutes) < 60 ? format.format(minutes, 'minute') : format.format(Math.round(minutes / 60), 'hour');
}

function eventNote(event, now, isNextUpcoming) {
  if (event.allDay) return '';
  if (event.start <= now) return t('now');
  if (isNextUpcoming && event.start - now <= SOON_MINUTES * 60000) return relativeTime(event.start);
  return '';
}

function agendaDayName(offset, day) {
  if (offset === 0) return t('today');
  if (offset === 1) return t('tomorrow');
  return day.toLocaleDateString(i18n.locale, { weekday: 'short' }).replace(/\.$/, '');
}

function agendaDays() {
  const now = new Date();
  const days = Array.from({ length: AGENDA_DAYS }, (_, offset) => {
    const day = startOfDay(offset);
    const events = eventsForDay(calendarEvents, day).filter(event => offset > 0 || event.allDay || event.end > now);
    const date = day.toLocaleDateString(i18n.locale, { day: '2-digit', month: '2-digit' });
    return { name: agendaDayName(offset, day), date, events };
  });
  if (now.getHours() >= EVENING_HOUR) days.unshift(days.splice(1, 1)[0]);
  return days.filter(day => day.events.length);
}

function renderEvent(event, note) {
  if (event.allDay) return `
    <div class="event is-all-day">
      <span class="event-title">${escapeHtml(event.summary)}</span>
      <span class="event-all-day">${escapeHtml(t('allDay'))}</span>
    </div>`;
  return `
    <div class="event">
      <span class="event-time">${escapeHtml(formatTime(event.start))}</span>
      <span class="event-title">${escapeHtml(event.summary)}</span>
      ${note ? `<span class="event-note">${escapeHtml(note)}</span>` : '<span></span>'}
    </div>`;
}

function renderAgenda() {
  $('agenda-card').hidden = !calendarEnabled();
  if (!calendarEvents) return;
  const now = new Date();
  const days = agendaDays();
  const nextUpcoming = days.flatMap(day => day.events).find(event => !event.allDay && event.start > now);
  $('agenda').innerHTML = days.length ? days.map(day => `
    <div class="agenda-day">
      <div class="agenda-day-name">${escapeHtml(day.name)}<small>${escapeHtml(day.date)}</small></div>
      <div class="agenda-events">
        ${day.events.map(event => renderEvent(event, eventNote(event, now, event === nextUpcoming))).join('')}
      </div>
    </div>`).join('') : `<div class="muted">${escapeHtml(t('nothingPlanned'))}</div>`;
  fitCards();
}

function contentBottom(card) {
  return card.getBoundingClientRect().bottom - parseFloat(getComputedStyle(card).paddingBottom);
}

function hideItemsBelow(items, limit) {
  items.forEach(item => { item.hidden = false; });
  items.forEach(item => { item.hidden = item.getBoundingClientRect().bottom > limit; });
}

function fitHeadlines() {
  const card = $('news-card');
  if (card.hidden) return;
  hideItemsBelow([...card.querySelectorAll('li')], contentBottom(card));
}

function fitAgenda() {
  const card = $('agenda-card');
  if (card.hidden) return;
  const days = [...card.querySelectorAll('.agenda-day')];
  days.forEach(day => { day.hidden = false; });
  hideItemsBelow([...card.querySelectorAll('.event')], contentBottom(card));
  days.forEach(day => { day.hidden = !day.querySelector('.event:not([hidden])'); });
}

function fitCards() {
  fitHeadlines();
  fitAgenda();
}

async function loadCalendar() {
  if (DEMO) {
    calendarEvents = parseIcs(demoIcs());
    return renderAgenda();
  }
  if (!CFG.icsUrls.length) return renderAgenda();
  const texts = await Promise.all(CFG.icsUrls.map(url => get(url.replace(/^webcal:/, 'https:')).catch(() => null)));
  const calendars = texts.filter(text => text && text.includes('BEGIN:VCALENDAR'));
  if (calendars.length) {
    calendarEvents = calendars.flatMap(parseIcs);
    store.set('ics', calendars);
  }
  renderAgenda();
}

const newsEnabled = () => DEMO || CFG.rssUrls.length > 0;

const sourceName = url => new URL(url).hostname.replace(/^www\./, '');

function parseFeed(xml, source) {
  const doc = new DOMParser().parseFromString(xml, 'text/xml');
  const textOf = (node, selector) => (node.querySelector(selector) || {}).textContent || '';
  return [...doc.querySelectorAll('item, entry')].map(item => ({
    title: textOf(item, 'title').trim(),
    source,
    date: new Date(textOf(item, 'pubDate') || textOf(item, 'updated') || textOf(item, 'published')),
  })).filter(item => item.title && !isNaN(item.date));
}

let headlineQueue = [];
let headlinePosition = 0;

function interleave(feeds) {
  const longest = Math.max(0, ...feeds.map(feed => feed.length));
  const queue = [];
  for (let i = 0; i < longest; i++) {
    for (const feed of feeds) if (feed[i]) queue.push(feed[i]);
  }
  return queue;
}

function visibleHeadlines() {
  const count = Math.min(VISIBLE_HEADLINES, headlineQueue.length);
  return Array.from({ length: count }, (_, i) => headlineQueue[(headlinePosition + i) % headlineQueue.length]);
}

function renderHeadlines() {
  $('headlines').innerHTML = visibleHeadlines().map(item => `
    <li class="headline">
      ${icon('news')}
      <div>
        <div class="headline-title">${escapeHtml(item.title)}</div>
        <div class="headline-meta">${escapeHtml(item.source)} · ${escapeHtml(relativeTime(item.date))}</div>
      </div>
    </li>`).join('');
  $('news-card').hidden = headlineQueue.length === 0;
  fitCards();
}

async function rotateHeadlines() {
  if (headlineQueue.length <= VISIBLE_HEADLINES) return;
  $('headlines').classList.add('is-changing');
  await wait(HEADLINE_FADE_MS);
  headlinePosition = (headlinePosition + VISIBLE_HEADLINES) % headlineQueue.length;
  renderHeadlines();
  $('headlines').classList.remove('is-changing');
}

async function loadNews() {
  if (DEMO) {
    headlineQueue = demoHeadlines();
    return renderHeadlines();
  }
  if (!newsEnabled()) return;
  const feeds = await Promise.all(CFG.rssUrls.map(url => get(url)
    .then(xml => parseFeed(xml, sourceName(url)).sort((a, b) => b.date - a.date).slice(0, HEADLINES_PER_FEED))
    .catch(() => [])));
  headlineQueue = interleave(feeds);
  headlinePosition = 0;
  renderHeadlines();
}

let photoList = [];
let photoPosition = -1;
const skippedPhotos = new Set();
let photoTimer = null;
let visibleLayer = 0;
let showingPhoto = false;
let upcomingPhoto = null;
let shownLayout = null;
let shownMirrored = null;

const wait = ms => new Promise(resolve => setTimeout(resolve, ms));

function shuffle(items) {
  for (let i = items.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [items[i], items[j]] = [items[j], items[i]];
  }
  return items;
}

function refreshPhotoList() {
  if (DEMO) photoList = DEMO_PHOTOS;
  else updatePhotoList(JSON.parse(Android.localPhotos()));
  refreshPhotolessLayout();
}

function updatePhotoList(urls) {
  const stored = new Set(urls);
  const listed = new Set(photoList.map(photo => photo.url));
  const removed = photoList.filter(photo => !stored.has(photo.url));
  const added = urls.filter(url => !listed.has(url) && !skippedPhotos.has(url));
  if (!removed.length && !added.length) return;
  removed.forEach(removePhoto);
  added.forEach(url => insertAfterShownPhoto({ url }));
  upcomingPhoto = null;
}

function insertAfterShownPhoto(photo) {
  const first = photoPosition + 1;
  const places = photoList.length - first + 1;
  photoList.splice(first + Math.floor(Math.random() * places), 0, photo);
}

function removePhoto(photo) {
  const index = photoList.indexOf(photo);
  if (index < 0) return;
  photoList = photoList.filter(candidate => candidate !== photo);
  if (index <= photoPosition) photoPosition--;
}

function reshuffleKeepingShownPhotoFirst() {
  const shown = photoList[photoPosition];
  photoList = [shown, ...shuffle(photoList.filter(photo => photo !== shown))];
  photoPosition = 0;
}

async function preparePhoto(photo) {
  if (DEMO) return Object.assign({ src: photo.url }, photo.analysis, photo.palette);
  return JSON.parse(await callBridge('preparePhoto', photo.url));
}

function loadImage(src) {
  return new Promise((resolve, reject) => {
    const image = new Image();
    image.onload = resolve;
    image.onerror = reject;
    image.src = src;
  });
}

function photoBeside(direction) {
  if (direction > 0 && photoPosition === photoList.length - 1) reshuffleKeepingShownPhotoFirst();
  const start = Math.max(photoPosition, direction > 0 ? -1 : 0);
  return photoList[(start + direction + photoList.length) % photoList.length];
}

async function preparePhotoBeside(direction) {
  while (photoList.length) {
    const photo = photoBeside(direction);
    try {
      const prepared = await preparePhoto(photo);
      if (prepared.skip) {
        console.log(`photo skipped (${prepared.reason}): ${photo.url}`);
        skippedPhotos.add(photo.url);
        removePhoto(photo);
        continue;
      }
      await loadImage(prepared.src);
      return { photo, prepared };
    } catch (e) {
      console.log('photo failed: ' + photo.url + ' ' + (e && e.message || e));
      removePhoto(photo);
      return null;
    }
  }
  return null;
}

function applyPalette({ tint, tintDeep, accent }) {
  document.body.style.setProperty('--tint', tint);
  document.body.style.setProperty('--tint-deep', tintDeep);
  document.body.style.setProperty('--accent', accent);
}

function crossfadeTo({ src, focusX = 0.5, focusY = 0.5 }, instant) {
  const layers = document.querySelectorAll('.photo');
  const next = layers[visibleLayer ^ 1];
  layers.forEach(layer => layer.classList.toggle('is-instant', instant));
  next.style.backgroundImage = `url("${src}")`;
  next.style.backgroundPosition = `${(focusX * 100).toFixed(1)}% ${(focusY * 100).toFixed(1)}%`;
  next.classList.remove('is-animated', 'is-visible');
  void next.offsetWidth;
  next.classList.add('is-animated', 'is-visible');
  layers[visibleLayer].classList.remove('is-visible');
  visibleLayer ^= 1;
}

function layoutFor(prepared) {
  if (CFG.layout !== 'auto') return CFG.layout;
  return prepared.faces > 0 || prepared.portrait ? 'split' : 'full';
}

const mirroredNow = () => Math.floor(Date.now() / 3600000) % 2 === 1;

function setLayout(layout, mirrored) {
  for (const name of ['full', 'split', 'none']) document.body.classList.toggle(`layout-${name}`, name === layout);
  document.body.classList.toggle('is-mirrored', mirrored);
  shownLayout = layout;
  shownMirrored = mirrored;
  alignTimeInk();
  fitCards();
}

async function presentPhoto({ photo, prepared }) {
  const layout = layoutFor(prepared), mirrored = mirroredNow();
  const switching = layout !== shownLayout || mirrored !== shownMirrored;
  if (switching) {
    document.body.classList.add('is-switching');
    await wait(LAYOUT_FADE_MS);
    setLayout(layout, mirrored);
  }
  crossfadeTo(prepared, switching);
  applyPalette(prepared);
  if (switching) document.body.classList.remove('is-switching');
}

const photosOnScreen = () => photoList.length > 0 && !isNight() && CFG.layout !== 'none';

async function showPhoto(direction) {
  if (!photosOnScreen() || showingPhoto) return;
  showingPhoto = true;
  try {
    const next = await (direction > 0 && upcomingPhoto || preparePhotoBeside(direction));
    upcomingPhoto = null;
    if (!next) {
      if (!document.querySelector('.photo.is-visible')) setTimeout(showNextPhoto, 15000);
      return;
    }
    photoPosition = photoList.indexOf(next.photo);
    await presentPhoto(next);
    upcomingPhoto = preparePhotoBeside(1);
  } finally {
    showingPhoto = false;
    restartPhotoTimer();
  }
}

const showNextPhoto = () => showPhoto(1);

function restartPhotoTimer() {
  clearInterval(photoTimer);
  photoTimer = setInterval(showNextPhoto, CFG.photoSeconds * 1000);
}

window.__turnPhoto = direction => {
  if (!photosOnScreen()) return false;
  showPhoto(direction);
  return true;
};

function refreshPhotolessLayout() {
  const photoless = CFG.layout === 'none' || !photoList.length;
  const shownPhotoless = document.body.classList.contains('layout-none');
  if (photoless && (!shownPhotoless || mirroredNow() !== shownMirrored)) setLayout('none', mirroredNow());
}

const minutesOf = time => {
  const [hours, minutes] = time.split(':').map(Number);
  return hours * 60 + minutes;
};

function isNight() {
  if (CFG.forceNight) return true;
  if (!CFG.night) return false;
  const now = new Date();
  const current = now.getHours() * 60 + now.getMinutes();
  const from = minutesOf(CFG.nightFrom), until = minutesOf(CFG.nightUntil);
  return from > until ? current >= from || current < until : current >= from && current < until;
}

function daylight(now) {
  if (!latestWeather || !latestWeather.daily.sunrise) return 1;
  const sunrise = new Date(latestWeather.daily.sunrise[0]).getTime();
  const sunset = new Date(latestWeather.daily.sunset[0]).getTime();
  const ramp = (from, to) => Math.min(1, Math.max(0, (now - from) / (to - from)));
  const rising = ramp(sunrise - DAYLIGHT_RAMP_MS.beforeSunrise, sunrise + DAYLIGHT_RAMP_MS.afterSunrise);
  const setting = 1 - ramp(sunset - DAYLIGHT_RAMP_MS.beforeSunset, sunset + DAYLIGHT_RAMP_MS.afterSunset);
  return Math.min(rising, setting);
}

function brightness(night) {
  if (night) return CFG.brightnessNight;
  return CFG.brightnessDark + (CFG.brightnessDay - CFG.brightnessDark) * daylight(Date.now());
}

function applyNight() {
  const night = isNight();
  const wasNight = document.body.classList.contains('night');
  document.body.classList.toggle('night', night);
  if (wasNight !== night) alignTimeInk();
  $('dimmer').style.opacity = 1 - brightness(night) / 100;
  if (isAndroid) Android.keepAwake(!night || CFG.nightScreen === 'clock');
  if (wasNight && !night) showNextPhoto();
}

const SYNODIC_MONTH_DAYS = 29.530588853;
const KNOWN_NEW_MOON = Date.UTC(2000, 0, 6, 18, 14);
const MOON_PHASES = ['moonNew', 'moonWaxingCrescent', 'moonFirstQuarter', 'moonWaxingGibbous',
  'moonFull', 'moonWaningGibbous', 'moonLastQuarter', 'moonWaningCrescent'];

function moonPhase(date) {
  const days = (date.getTime() - KNOWN_NEW_MOON) / 86400000;
  const fraction = ((days % SYNODIC_MONTH_DAYS) + SYNODIC_MONTH_DAYS) % SYNODIC_MONTH_DAYS / SYNODIC_MONTH_DAYS;
  return { fraction, name: MOON_PHASES[Math.round(fraction * 8) % 8] };
}

function moonIcon(fraction) {
  const waxing = fraction < 0.5;
  const curve = Math.cos(2 * Math.PI * fraction);
  const terminatorWidth = (8 * Math.abs(curve)).toFixed(2);
  const terminatorSweep = waxing === curve > 0 ? 0 : 1;
  const lit = `M12 4A8 8 0 0 ${waxing ? 1 : 0} 12 20A${terminatorWidth} 8 0 0 ${terminatorSweep} 12 4z`;
  return '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5">' +
    `<circle cx="12" cy="12" r="8"/><path d="${lit}" fill="currentColor" stroke="none"/></svg>`;
}

function scheduleNightlyReload() {
  const next = new Date();
  next.setHours(NIGHTLY_RELOAD.hour, NIGHTLY_RELOAD.minute, 0, 0);
  if (next <= new Date()) next.setDate(next.getDate() + 1);
  setTimeout(() => {
    if ($('menu').hidden) location.reload();
    else scheduleNightlyReload();
  }, next - Date.now());
}

function shiftUi() {
  const range = document.body.classList.contains('night') ? 4 : 0.6;
  const dx = (Math.random() * 2 - 1) * range, dy = (Math.random() * 2 - 1) * range * 0.8;
  $('ui').style.transform = `translate(${dx}vw, ${dy}vw)`;
}

const QUARTER_HOURS = Array.from({ length: 96 }, (_, i) => {
  const time = `${String(Math.floor(i / 4)).padStart(2, '0')}:${String(i % 4 * 15).padStart(2, '0')}`;
  return [time, time];
});
const percentOptions = values => values.map(value => [value, `${value}%`]);
const secondsOption = seconds => [seconds, seconds < 60 ? `${seconds} ${t('seconds')}` : `${seconds / 60} ${t('minutes')}`];

const MENU = [
  { key: 'layout', label: t('layout'), options: [['auto', t('layoutAuto')], ['split', t('layoutSplit')], ['full', t('layoutFull')], ['none', t('layoutNone')]] },
  { key: 'language', label: t('language'), options: [['pl', 'Polski'], ['en', 'English']] },
  { key: 'units', label: t('temperature'), options: [['C', '°C'], ['F', '°F']] },
  { key: 'clock24', label: t('clock'), options: [[true, t('clock24')], [false, t('clock12')]] },
  { key: 'photoSeconds', label: t('photoInterval'), options: [15, 30, 60, 120, 300].map(secondsOption), stops: true },
  { key: 'night', label: t('nightMode'), options: [[true, t('on')], [false, t('off')]] },
  { key: 'nightScreen', label: t('nightScreen'), options: [['off', t('nightScreenOff')], ['clock', t('nightScreenClock')]] },
  { key: 'nightFrom', label: t('nightFrom'), options: QUARTER_HOURS },
  { key: 'nightUntil', label: t('nightUntil'), options: QUARTER_HOURS },
  { key: 'brightnessDay', label: t('brightnessDay'), options: percentOptions([40, 50, 60, 70, 80, 90, 100]), stops: true },
  { key: 'brightnessDark', label: t('brightnessDark'), options: percentOptions([30, 40, 50, 60, 70, 80, 90, 100]), stops: true },
  { key: 'brightnessNight', label: t('brightnessNight'), options: percentOptions([10, 20, 30, 40, 50, 60]), stops: true },
  ...(isAndroid ? [
    { key: 'photoAdding', label: t('photoAdding'), options: [[true, t('photoAddingOn')], [false, t('photoAddingOff')]] },
    { label: t('connectPhone'), action: openPairing, value: t('open') },
    { label: t('disconnectPhones'), action: disconnectPhones, value: t('disconnect') },
    { label: t('configPage'), action: openConfigPage, value: t('open') },
  ] : []),
];

let selectedRow = 0;
let draft = null;

function rowValue(row) {
  if (row.action) return row.value;
  const option = row.options.find(([value]) => value === draft[row.key]) || row.options[0];
  return option[1];
}

function drawMenu() {
  $('menu-rows').innerHTML = MENU.map((row, i) => `
    <div class="menu-row${i === selectedRow ? ' is-selected' : ''}">
      <span>${escapeHtml(row.label)}</span><span class="menu-value">${escapeHtml(rowValue(row))}</span>
    </div>`).join('');
}

function openMenu() {
  draft = {};
  for (const row of MENU) if (row.key) draft[row.key] = CFG[row.key];
  selectedRow = 0;
  $('menu-title').textContent = t('settings');
  $('menu-hint').textContent = t('menuHint');
  drawMenu();
  $('menu').hidden = false;
  $('hint').hidden = true;
}

function changeSelectedValue(direction) {
  const row = MENU[selectedRow];
  if (row.action) return;
  const index = Math.max(0, row.options.findIndex(([value]) => value === draft[row.key]));
  const count = row.options.length;
  const next = row.stops ? Math.min(count - 1, Math.max(0, index + direction)) : (index + direction + count) % count;
  draft[row.key] = row.options[next][0];
  drawMenu();
}

function saveSettings(settings) {
  const json = JSON.stringify(Object.assign(readConfig('settings'), settings));
  if (isAndroid) Android.saveSettings(json);
  else store.set('settings', JSON.parse(json));
}

window.__back = () => {
  if (!$('config-page').hidden) {
    closeConfigPage();
    return true;
  }
  if ($('menu').hidden) return false;
  $('menu').hidden = true;
  if (MENU.some(row => row.key && draft[row.key] !== CFG[row.key])) {
    saveSettings(draft);
    location.reload();
  }
  return true;
};

function qrSvg(rows) {
  const quiet = 2, size = rows.length + quiet * 2;
  const modules = rows.flatMap((row, y) => [...row].map((bit, x) => bit === '1' ? `M${x + quiet} ${y + quiet}h1v1h-1z` : '')).join('');
  return `<svg viewBox="0 0 ${size} ${size}" shape-rendering="crispEdges"><path d="${modules}" fill="#000"/></svg>`;
}

function openConfigPage() {
  showPhonePage(JSON.parse(Android.startConfigPage()), t('configPage'), t('configScan'), t('configHint'));
}

function openPairing() {
  saveSettings({ photoAdding: true });
  CFG.photoAdding = true;
  showPhonePage(JSON.parse(Android.startPairing()), t('photoAdding'), t('pairingScan'), t('pairingHint'));
}

function disconnectPhones() {
  Android.disconnectPhones();
  MENU[selectedRow].value = t('disconnected');
}

function showPhonePage(page, title, scan, hint) {
  $('menu').hidden = true;
  $('config-title').textContent = title;
  $('config-scan').textContent = page.error ? page.error : scan;
  $('config-qr').innerHTML = page.qr ? qrSvg(page.qr) : '';
  $('config-url').textContent = page.url || '';
  $('config-code-label').textContent = page.code ? t('configCode') : '';
  $('config-code').textContent = page.code || '';
  $('config-hint').textContent = hint;
  $('config-page').hidden = false;
}

function closeConfigPage() {
  if (isAndroid) Android.stopConfigPage();
  $('config-page').hidden = true;
}

window.__configClosed = () => { $('config-page').hidden = true; };

window.__phonePaired = () => {
  window.__configClosed();
  MENU.find(row => row.action === disconnectPhones).value = t('disconnect');
  showHint(t('phonePaired'));
};

function showHint(message) {
  $('hint').textContent = message;
  $('hint').style.opacity = 1;
  $('hint').hidden = false;
  setTimeout(() => { $('hint').style.opacity = 0; }, 6000);
}

function handleMenuKey(event) {
  const key = event.key;
  if (key === 'ArrowUp') selectedRow = (selectedRow + MENU.length - 1) % MENU.length;
  else if (key === 'ArrowDown') selectedRow = (selectedRow + 1) % MENU.length;
  else if (key === 'ArrowLeft') changeSelectedValue(-1);
  else if (key === 'ArrowRight') changeSelectedValue(1);
  else if (key === 'Enter') MENU[selectedRow].action ? MENU[selectedRow].action() : changeSelectedValue(1);
  else if (key === 'Escape' || key === 'Backspace') window.__back();
  else return;
  event.preventDefault();
  if (!$('menu').hidden) drawMenu();
}

function setUpRemote() {
  document.addEventListener('keydown', event => {
    if (!$('config-page').hidden) {
      if (event.key === 'Escape' || event.key === 'Backspace') window.__back();
      return;
    }
    if (!$('menu').hidden) return handleMenuKey(event);
    if (event.key === 'ArrowLeft') window.__turnPhoto(-1);
    if (event.key === 'ArrowRight') window.__turnPhoto(1);
    if (event.key === 'Enter' || event.key === 'ContextMenu') {
      openMenu();
      event.preventDefault();
    }
  });
  if (location.hash === '#settings') return openMenu();
  showHint(t('settingsHint'));
}

function start() {
  document.documentElement.lang = CFG.language;
  setLayout(CFG.layout === 'auto' ? 'split' : CFG.layout, mirroredNow());
  applyNight();
  renderClock();
  document.fonts.ready.then(alignTimeInk);
  renderWeather(store.get('weather'));
  const cachedCalendars = store.get('ics');
  if (cachedCalendars) calendarEvents = cachedCalendars.flatMap(parseIcs);
  renderAgenda();
  if (!isAndroid || Android.interactive()) setUpRemote();

  refreshPhotoList();
  showNextPhoto();
  loadWeather();
  loadCalendar();
  loadNews();

  setInterval(renderClock, 1000);
  setInterval(() => { renderAgenda(); applyNight(); refreshPhotolessLayout(); }, 60 * 1000);
  restartPhotoTimer();
  setInterval(shiftUi, 5 * 60 * 1000);
  setInterval(refreshPhotoList, 10 * 60 * 1000);
  setInterval(loadWeather, 15 * 60 * 1000);
  setInterval(loadCalendar, 10 * 60 * 1000);
  setInterval(loadNews, 30 * 60 * 1000);
  setInterval(rotateHeadlines, 60 * 1000);
  window.addEventListener('resize', fitCards);
  scheduleNightlyReload();
}

start();
