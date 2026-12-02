'use strict';

const PHOTO_TEXT = {
  pl: {
    photosTitle: 'Zdjęcia', addPhotos: 'Dodaj zdjęcia', deleteAllPhotos: 'Usuń wszystkie',
    photosHint: 'Możesz wybrać zdjęcia z telefonu i ze Zdjęć Google. Zapisują się od razu, a kolejne możesz dokładać w trakcie wysyłania.',
    photoCount: (count, room) => `Zdjęcia na telewizorze: ${count}. ` + (room ? `Zmieści się jeszcze około ${room}.` : 'Nie ma miejsca na kolejne.'),
    uploading: (sent, total) => `Wysłano ${sent} z ${total}…`,
    timeLeft: minutes => (minutes < 1 ? 'Została niecała minuta.' : `Zostało około ${minutes} min.`),
    keepPageOpen: 'Nie zamykaj tej strony, dopóki trwa wysyłanie.',
    reconnecting: 'Nie ma połączenia z telewizorem. Ponawiam…',
    preparing: count => `Telewizor kończy przygotowywać zdjęcia, zostało: ${count}…`,
    uploaded: (added, skipped, failed) => `Dodane: ${added}` + (skipped ? `, już były: ${skipped}` : '') + (failed ? `, nie udało się: ${failed}` : ''),
    photosFull: 'Na telewizorze nie ma już miejsca na zdjęcia. Usuń część, żeby dodać nowe.',
    confirmDeleteOne: 'Usunąć to zdjęcie z telewizora?', confirmDeleteAll: 'Usunąć wszystkie zdjęcia z telewizora?',
  },
  en: {
    photosTitle: 'Photos', addPhotos: 'Add photos', deleteAllPhotos: 'Delete all',
    photosHint: 'Pick photos from the phone and from Google Photos. They are stored at once, and you can add more while they are being sent.',
    photoCount: (count, room) => `Photos on the TV: ${count}. ` + (room ? `About ${room} more will fit.` : 'There is no room for more.'),
    uploading: (sent, total) => `Sent ${sent} of ${total}…`,
    timeLeft: minutes => (minutes < 1 ? 'Less than a minute left.' : `About ${minutes} min left.`),
    keepPageOpen: 'Keep this page open while photos are being sent.',
    reconnecting: 'No connection to the TV. Trying again…',
    preparing: count => `The TV is finishing the photos, ${count} left…`,
    uploaded: (added, skipped, failed) => `Added: ${added}` + (skipped ? `, already there: ${skipped}` : '') + (failed ? `, failed: ${failed}` : ''),
    photosFull: 'There is no more room for photos on the TV. Delete some to add new ones.',
    confirmDeleteOne: 'Delete this photo from the TV?', confirmDeleteAll: 'Delete all photos from the TV?',
  },
};

const LANGUAGE = navigator.language.toLowerCase().startsWith('pl') ? 'pl' : 'en';
const SCREEN_WIDTH = 1920;
const SCREEN_HEIGHT = 1080;
const MAX_ORIGINAL_BYTES = 16 * 1024 * 1024;
const REQUEST_TIMEOUT_MS = 3 * 60 * 1000;
const RETRY_MS = 3000;
const PREPARING_CHECK_MS = 1500;
const MAX_ATTEMPTS = 5;

const $ = id => document.getElementById(id);
const pause = ms => new Promise(resolve => setTimeout(resolve, ms));

class Unreachable extends Error {}

class Refused extends Error {
  constructor(status) {
    super(`refused: ${status}`);
    this.status = status;
  }
}

function applyTexts(texts) {
  document.documentElement.lang = LANGUAGE;
  document.querySelectorAll('[data-text]').forEach(element => { element.textContent = texts[element.dataset.text]; });
}

async function tvRequest(method, path, headers, body) {
  const signal = AbortSignal.timeout ? AbortSignal.timeout(REQUEST_TIMEOUT_MS) : undefined;
  const response = await fetch(path, { method, headers, body, signal }).catch(() => { throw new Unreachable(); });
  if (response.status === 403 || response.status === 410) throw new Refused(response.status);
  return response;
}

const readJson = response => response.json().catch(() => { throw new Unreachable(); });

/** A stable name from the original file's bytes, so a photo sent twice is recognised. */
function photoName(bytes) {
  let h1 = 0xdeadbeef;
  let h2 = 0x41c6ce57;
  for (const byte of new Uint8Array(bytes)) {
    h1 = Math.imul(h1 ^ byte, 2654435761);
    h2 = Math.imul(h2 ^ byte, 1597334677);
  }
  h1 = Math.imul(h1 ^ (h1 >>> 16), 2246822507) ^ Math.imul(h2 ^ (h2 >>> 13), 3266489909);
  h2 = Math.imul(h2 ^ (h2 >>> 16), 2246822507) ^ Math.imul(h1 ^ (h1 >>> 13), 3266489909);
  const hex = value => (value >>> 0).toString(16).padStart(8, '0');
  return `${hex(h2)}${hex(h1)}.jpg`;
}

/** The TV shows photos cropped to fill the screen, so the shorter side must still cover it. */
async function fitToScreen(file) {
  const image = await createImageBitmap(file, { imageOrientation: 'from-image' });
  const scale = Math.min(1, Math.max(SCREEN_WIDTH / image.width, SCREEN_HEIGHT / image.height));
  const canvas = document.createElement('canvas');
  canvas.width = Math.round(image.width * scale);
  canvas.height = Math.round(image.height * scale);
  const context = canvas.getContext('2d');
  context.imageSmoothingQuality = 'high';
  context.drawImage(image, 0, 0, canvas.width, canvas.height);
  image.close();
  return new Promise((resolve, reject) =>
    canvas.toBlob(blob => (blob ? resolve(blob) : reject(new Error('encode'))), 'image/jpeg', 0.92));
}

/** The browser cannot decode every format (HEIC, for one); the TV can, so it gets the original then. */
async function scaledOrOriginal(file) {
  try {
    return await fitToScreen(file);
  } catch (e) {
    return file.size <= MAX_ORIGINAL_BYTES ? file : null;
  }
}

/**
 * The photo grid and the upload queue. headers() proves the right to use the TV, onRefused(error)
 * hears that it no longer does or that the TV is away, onBusy(busy) that sending starts or ends.
 */
function photoSection({ headers, canDelete, onRefused, onBusy = () => {} }) {
  const text = PHOTO_TEXT[LANGUAGE];
  let photosOnTv = { photos: [], room: 0 };
  let queue = [];
  let sending = false;
  let progress = null;

  const request = (method, path, body) => tvRequest(method, path, headers(), body);

  function showStatus(message, kind) {
    $('photo-status').textContent = message;
    $('photo-status').className = `status ${kind || ''}`;
  }

  async function fetchList() {
    photosOnTv = await readJson(await request('GET', '/api/photos'));
    return photosOnTv;
  }

  async function load() {
    await fetchList();
    $('photo-count').textContent = text.photoCount(photosOnTv.photos.length, photosOnTv.room);
    if (canDelete) $('delete-photos').hidden = photosOnTv.photos.length === 0;
    drawGrid();
  }

  const thumbnailObserver = new IntersectionObserver(entries => {
    for (const entry of entries.filter(entry => entry.isIntersecting)) {
      thumbnailObserver.unobserve(entry.target);
      showThumbnail(entry.target);
    }
  }, { rootMargin: '600px' });

  function drawGrid() {
    for (const image of $('photos').querySelectorAll('img[src]')) URL.revokeObjectURL(image.src);
    thumbnailObserver.disconnect();
    $('photos').innerHTML = '';
    for (const name of photosOnTv.photos) {
      const tile = thumbnailTile(name);
      $('photos').append(tile);
      thumbnailObserver.observe(tile);
    }
  }

  function thumbnailTile(name) {
    const tile = document.createElement('div');
    tile.className = 'thumb';
    tile.dataset.name = name;
    tile.append(document.createElement('img'));
    if (canDelete) tile.append(deleteButton(name));
    return tile;
  }

  function deleteButton(name) {
    const button = document.createElement('button');
    button.type = 'button';
    button.textContent = '✕';
    button.addEventListener('click', () => {
      if (confirm(text.confirmDeleteOne)) deletePhotos(`/api/photos/${name}`);
    });
    return button;
  }

  async function showThumbnail(tile) {
    try {
      const response = await request('GET', `/api/thumbnails/${tile.dataset.name}`);
      if (response.ok) tile.querySelector('img').src = URL.createObjectURL(await response.blob());
    } catch (e) {
      console.log(`thumbnail: ${e.message}`);
    }
  }

  async function deletePhotos(path) {
    try {
      await request('DELETE', path);
      await load();
    } catch (e) {
      onRefused(e);
    }
  }

  async function sendPhoto(file) {
    const name = photoName(await file.arrayBuffer());
    if (photosOnTv.photos.includes(name)) return 'skipped';
    const photo = await scaledOrOriginal(file);
    if (!photo) return 'failed';
    const response = await request('POST', `/api/photos?name=${name}`, photo);
    if (response.status === 409) return 'full';
    if (!response.ok) return 'failed';
    const { added } = await readJson(response);
    photosOnTv.photos.push(name);
    return added ? 'added' : 'skipped';
  }

  async function sendPersistently(file) {
    for (let attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
      try {
        return await sendPhoto(file);
      } catch (e) {
        if (e instanceof Refused) throw e;
        if (!(e instanceof Unreachable)) return 'failed';
        await untilReachable();
      }
    }
    return 'failed';
  }

  async function untilReachable() {
    for (;;) {
      showStatus(text.reconnecting, 'error');
      await pause(RETRY_MS);
      try {
        return await fetchList();
      } catch (e) {
        if (!(e instanceof Unreachable)) throw e;
      }
    }
  }

  function showProgress() {
    const sent = progress.added + progress.skipped + progress.failed;
    const total = sent + queue.length;
    showStatus(text.uploading(sent, total));
    $('upload-bar').style.width = `${(100 * sent) / total}%`;
    const left = sent ? ((Date.now() - progress.started) / sent) * queue.length : null;
    $('upload-detail').textContent = (left == null ? '' : text.timeLeft(Math.round(left / 60000)) + ' ') + text.keepPageOpen;
  }

  /** The first photo stays in the queue until its result is known, so the counter includes it. */
  async function sendQueue() {
    while (queue.length) {
      showProgress();
      const result = await sendPersistently(queue[0]);
      if (result === 'full') return false;
      queue.shift();
      progress[result]++;
    }
    return true;
  }

  /** The TV answers once a photo has arrived and scales it afterwards, while the next one is sent. */
  async function waitWhileTvPrepares() {
    $('upload-bar').style.width = '100%';
    $('upload-detail').textContent = '';
    while (!queue.length) {
      const { preparing } = await fetchList().catch(e => {
        if (e instanceof Unreachable) return untilReachable();
        throw e;
      });
      if (!preparing) return;
      showStatus(text.preparing(preparing));
      await pause(PREPARING_CHECK_MS);
    }
  }

  async function sendEverything() {
    while (queue.length) {
      if (!(await sendQueue())) return showStatus(text.photosFull, 'error');
      await waitWhileTvPrepares();
    }
    const { added, skipped, failed } = progress;
    showStatus(text.uploaded(added, skipped, failed), failed ? 'error' : 'ok');
  }

  async function run() {
    sending = true;
    progress = { added: 0, skipped: 0, failed: 0, started: Date.now() };
    $('upload-progress').hidden = false;
    onBusy(true);
    const problem = await sendEverything().catch(e => e);
    queue = [];
    sending = false;
    $('upload-progress').hidden = true;
    $('upload-detail').textContent = '';
    onBusy(false);
    if (problem) onRefused(problem);
    else await load().catch(onRefused);
  }

  function add(files) {
    queue.push(...files);
    if (sending) showProgress();
    else if (queue.length) run();
  }

  $('add-photos').addEventListener('click', () => $('photo-files').click());
  $('photo-files').addEventListener('change', event => {
    const files = [...event.target.files];
    event.target.value = '';
    add(files);
  });
  if (canDelete) $('delete-photos').addEventListener('click', () => {
    if (confirm(text.confirmDeleteAll)) deletePhotos('/api/photos');
  });
  window.addEventListener('beforeunload', event => { if (sending) event.preventDefault(); });

  return { load, showStatus, isSending: () => sending };
}
