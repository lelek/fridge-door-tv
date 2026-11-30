'use strict';

const VISIBLE_HEADLINES = 2;

const $ = id => document.getElementById(id);
const stage = $('stage');

const ICONS = {
  sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M5.3 18.7l1.4-1.4M17.3 6.7l1.4-1.4"/>',
  partly: '<path d="M8.5 4.2v1.3M3.6 9h1.3M5 5.5l.9.9M12 5.5l-.9.9"/><path d="M5.6 11.4a3.6 3.6 0 0 1 6.6-2.6"/><path d="M8.5 19.5h8.2a3.6 3.6 0 0 0 .4-7.2 5 5 0 0 0-9.6 1.4 2.9 2.9 0 0 0 1 5.8z"/>',
  cloud: '<path d="M7 18.5h10a4 4 0 0 0 .4-8 5.5 5.5 0 0 0-10.6 1.6A3.2 3.2 0 0 0 7 18.5z"/>',
  rain: '<path d="M7 15h10a4 4 0 0 0 .4-8 5.5 5.5 0 0 0-10.6 1.6A3.2 3.2 0 0 0 7 15z"/><path d="M8.5 18l-1 2.5M12.5 18l-1 2.5M16.5 18l-1 2.5"/>',
  drop: '<path d="M12 3.5s-5.5 6.2-5.5 10a5.5 5.5 0 0 0 11 0c0-3.8-5.5-10-5.5-10z"/>',
  snow: '<path d="M7 15h10a4 4 0 0 0 .4-8 5.5 5.5 0 0 0-10.6 1.6A3.2 3.2 0 0 0 7 15z"/><path d="M8 19h.01M12 18.5h.01M16 19h.01M10 21.5h.01M14 21.5h.01"/>',
};

const icon = name =>
  `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">${ICONS[name]}</svg>`;

const escapeHtml = text => text.replace(/[&<>"']/g, ch => `&#${ch.charCodeAt(0)};`);

function dayLabel(offset) {
  if (offset === 0) return 'Dziś';
  if (offset === 1) return 'Jutro';
  const day = new Date();
  day.setDate(day.getDate() + offset);
  return day.toLocaleDateString('pl-PL', { weekday: 'long' });
}

function renderClock() {
  const now = new Date();
  $('clock').textContent = now.toLocaleTimeString('pl-PL', { hour: '2-digit', minute: '2-digit' });
  $('date').textContent = now.toLocaleDateString('pl-PL', { weekday: 'long', day: 'numeric', month: 'long' });
}

function renderWeather() {
  $('now-icon').innerHTML = icon(WEATHER_NOW.icon);
  $('now-temp').textContent = `${WEATHER_NOW.temperature}°`;
  $('now-desc').textContent = WEATHER_NOW.description;
  $('now-feels').textContent = `Odczuwalna ${WEATHER_NOW.feelsLike}°`;
  $('forecast').innerHTML = FORECAST.map((day, offset) => `
    <div class="day">
      <span class="label">${dayLabel(offset)}</span>
      <span class="icon">${icon(day.icon)}</span>
      <span class="day-temps">${day.max}° <span class="low">/ ${day.min}°</span></span>
      <span class="day-rain">${icon('drop')}${day.rain}%</span>
    </div>`).join('');
}

function renderAgenda() {
  $('agenda').innerHTML = AGENDA.map(day => `
    <div class="agenda-day">
      <h3 class="label">${escapeHtml(day.day)}</h3>
      ${day.events.map(event => `
        <div class="event">
          <span class="event-time">${escapeHtml(event.time)}</span>
          <span class="event-title">${escapeHtml(event.title)}</span>
          ${event.note ? `<span class="event-note">${escapeHtml(event.note)}</span>` : '<span></span>'}
        </div>`).join('')}
    </div>`).join('');
}

function fitAgendaToCard() {
  const card = document.querySelector('.agenda');
  const days = [...card.querySelectorAll('.agenda-day')];
  days.forEach(day => { day.hidden = false; day.querySelectorAll('.event').forEach(event => { event.hidden = false; }); });
  const limit = card.getBoundingClientRect().bottom - parseFloat(getComputedStyle(card).paddingBottom);
  for (const event of card.querySelectorAll('.event')) {
    event.hidden = event.getBoundingClientRect().bottom > limit;
  }
  days.forEach(day => { day.hidden = !day.querySelector('.event:not([hidden])'); });
}

function renderHeadlines() {
  $('headlines').innerHTML = HEADLINES.slice(0, VISIBLE_HEADLINES).map(item => `
    <li>
      <div class="headline-title">${escapeHtml(item.title)}</div>
      <div class="headline-meta">${escapeHtml(item.source)} · ${escapeHtml(item.age)}</div>
    </li>`).join('');
}

function loadImage(src) {
  return new Promise((resolve, reject) => {
    const image = new Image();
    image.onload = () => resolve(image);
    image.onerror = reject;
    image.src = src;
  });
}

async function findOwnPhotos() {
  try {
    const listing = await (await fetch(PHOTO_FOLDER)).text();
    const names = [...listing.matchAll(/href="([^"?]+\.(?:jpe?g|png|webp))"/gi)].map(match => match[1]);
    return names.map(name => PHOTO_FOLDER + name);
  } catch (e) {
    return [];
  }
}

async function loadPhotos() {
  const ownSources = await findOwnPhotos();
  const isOwn = ownSources.length > 0;
  const sources = isOwn ? ownSources : PLACEHOLDER_PHOTOS;
  const images = await Promise.all(sources.map(loadImage));
  return images.map((image, index) => ({
    image,
    isOwn,
    caption: `${ALBUM_NAME} · ${index + 1} / ${images.length}`,
  }));
}

function rgbToHsl(r, g, b) {
  r /= 255; g /= 255; b /= 255;
  const max = Math.max(r, g, b), min = Math.min(r, g, b);
  const lightness = (max + min) / 2;
  if (max === min) return [0, 0, lightness];
  const delta = max - min;
  const saturation = lightness > .5 ? delta / (2 - max - min) : delta / (max + min);
  const hue = max === r ? (g - b) / delta + (g < b ? 6 : 0) : max === g ? (b - r) / delta + 2 : (r - g) / delta + 4;
  return [hue * 60, saturation, lightness];
}

function samplePixels(image) {
  const canvas = document.createElement('canvas');
  canvas.width = 48;
  canvas.height = 27;
  const context = canvas.getContext('2d', { willReadFrequently: true });
  context.drawImage(image, 0, 0, canvas.width, canvas.height);
  return context.getImageData(0, 0, canvas.width, canvas.height).data;
}

function circularMeanHue(weightedHues) {
  let x = 0, y = 0;
  for (const [hue, weight] of weightedHues) {
    x += Math.cos(hue * Math.PI / 180) * weight;
    y += Math.sin(hue * Math.PI / 180) * weight;
  }
  return (Math.atan2(y, x) * 180 / Math.PI + 360) % 360;
}

function extractPalette(image) {
  const pixels = samplePixels(image);
  const all = [], buckets = Array.from({ length: 12 }, () => ({ score: 0, hues: [], saturation: 0 }));
  for (let i = 0; i < pixels.length; i += 4) {
    const [hue, saturation, lightness] = rgbToHsl(pixels[i], pixels[i + 1], pixels[i + 2]);
    all.push([hue, saturation]);
    const vividness = saturation * (1 - Math.abs(lightness - .55) * 1.8);
    if (vividness <= 0) continue;
    const bucket = buckets[Math.floor(hue / 30) % 12];
    bucket.score += vividness;
    bucket.hues.push([hue, vividness]);
    bucket.saturation += saturation * vividness;
  }
  const strongest = buckets.reduce((best, bucket) => (bucket.score > best.score ? bucket : best));
  const baseHue = circularMeanHue(all);
  const baseSaturation = all.reduce((sum, [, s]) => sum + s, 0) / all.length;
  const accentHue = strongest.score ? circularMeanHue(strongest.hues) : baseHue;
  const accentSaturation = strongest.score ? strongest.saturation / strongest.score : baseSaturation;
  return { baseHue, baseSaturation, accentHue, accentSaturation };
}

const clamp = (value, min, max) => Math.min(max, Math.max(min, value));
const hsl = (hue, saturation, lightness) =>
  `hsl(${hue.toFixed(0)} ${(saturation * 100).toFixed(0)}% ${(lightness * 100).toFixed(0)}%)`;

function applyPalette({ baseHue, baseSaturation, accentHue, accentSaturation }) {
  const tintSaturation = clamp(baseSaturation, .12, .42);
  stage.style.setProperty('--tint', hsl(baseHue, tintSaturation, .17));
  stage.style.setProperty('--tint-deep', hsl(baseHue, tintSaturation, .08));
  stage.style.setProperty('--accent', hsl(accentHue, clamp(accentSaturation, .5, .85), .72));
}

function startSlideshow(photos) {
  const layers = [...stage.querySelectorAll('.photo')];
  let index = 0;
  const show = () => {
    const photo = photos[index % photos.length];
    const layer = layers[index % 2];
    layer.style.backgroundImage = `url("${photo.image.src}")`;
    layer.classList.remove('is-visible');
    void layer.offsetWidth;
    layer.classList.add('is-visible');
    layers[(index + 1) % 2].classList.remove('is-visible');
    $('photo-caption').textContent = photo.caption;
    applyPalette(photo.palette);
    index++;
  };
  show();
  setInterval(show, PHOTO_SECONDS * 1000);
}

function reportPhotoSource(photos) {
  $('photo-status').textContent = photos[0].isOwn
    ? `Photos: ${photos.length} of your own`
    : 'Photos: placeholders – put images in design/mockups/photos/';
}

function setUpToolbar() {
  const layoutButtons = [...document.querySelectorAll('[data-layout]')];
  const chooseLayout = layout => {
    stage.classList.toggle('layout-full', layout === 'full');
    stage.classList.toggle('layout-split', layout === 'split');
    layoutButtons.forEach(button => button.setAttribute('aria-pressed', String(button.dataset.layout === layout)));
    fitAgendaToCard();
  };
  layoutButtons.forEach(button => button.addEventListener('click', () => chooseLayout(button.dataset.layout)));
  document.addEventListener('keydown', event => {
    if (event.key === '1') chooseLayout('full');
    if (event.key === '2') chooseLayout('split');
  });
  $('blur-toggle').addEventListener('change', event => stage.classList.toggle('no-blur', !event.target.checked));
}

async function start() {
  setUpToolbar();
  renderClock();
  setInterval(renderClock, 1000);
  renderWeather();
  renderAgenda();
  renderHeadlines();
  await document.fonts.ready;
  fitAgendaToCard();
  window.addEventListener('resize', fitAgendaToCard);
  const photos = await loadPhotos();
  photos.forEach(photo => { photo.palette = extractPalette(photo.image); });
  reportPhotoSource(photos);
  startSlideshow(photos);
}

start();
