'use strict';

const LOCALES = { pl: 'pl-PL', en: 'en-US' };

const STRINGS = {
  pl: {
    today: 'Dziś',
    tomorrow: 'Jutro',
    calendar: 'Kalendarz',
    news: 'Wiadomości',
    feelsLike: 'Odczuwalna',
    nothingPlanned: 'Nic w planach',
    allDay: 'cały dzień',
    now: 'teraz',
    settings: 'Ustawienia',
    settingsHint: 'Naciśnij OK, aby otworzyć ustawienia',
    menuHint: '▲▼ wybierz · ◀▶ zmień · WSTECZ zapisuje i zamyka',
    layout: 'Układ',
    layoutFull: 'Pełne zdjęcie',
    layoutSplit: 'Pół na pół',
    layoutNone: 'Bez zdjęcia',
    language: 'Język',
    temperature: 'Temperatura',
    clock: 'Zegar',
    clock24: '24-godzinny',
    clock12: '12-godzinny',
    photoInterval: 'Zmiana zdjęcia co',
    nightMode: 'Tryb nocny',
    nightFrom: 'Noc od',
    nightUntil: 'Noc do',
    brightnessDay: 'Jasność w dzień',
    brightnessNight: 'Jasność w nocy',
    googlePhotos: 'Google Photos',
    open: 'Otwórz',
    on: 'Włączony',
    off: 'Wyłączony',
    seconds: 's',
    minutes: 'min',
  },
  en: {
    today: 'Today',
    tomorrow: 'Tomorrow',
    calendar: 'Calendar',
    news: 'News',
    feelsLike: 'Feels like',
    nothingPlanned: 'Nothing planned',
    allDay: 'all day',
    now: 'now',
    settings: 'Settings',
    settingsHint: 'Press OK for settings',
    menuHint: '▲▼ choose · ◀▶ change · BACK saves and closes',
    layout: 'Layout',
    layoutFull: 'Full photo',
    layoutSplit: 'Split',
    layoutNone: 'No photo',
    language: 'Language',
    temperature: 'Temperature',
    clock: 'Clock',
    clock24: '24-hour',
    clock12: '12-hour',
    photoInterval: 'Change photo every',
    nightMode: 'Night mode',
    nightFrom: 'Night from',
    nightUntil: 'Night until',
    brightnessDay: 'Day brightness',
    brightnessNight: 'Night brightness',
    googlePhotos: 'Google Photos',
    open: 'Open',
    on: 'On',
    off: 'Off',
    seconds: 's',
    minutes: 'min',
  },
};

const WEATHER_DESCRIPTIONS = {
  pl: {
    clear: 'Bezchmurnie', mostlyClear: 'Przeważnie słonecznie', partlyCloudy: 'Przejaśnienia', overcast: 'Pochmurno',
    fog: 'Mgła', drizzle: 'Mżawka', freezingDrizzle: 'Marznąca mżawka', rain: 'Deszcz', heavyRain: 'Ulewa',
    freezingRain: 'Marznący deszcz', snow: 'Śnieg', heavySnow: 'Intensywny śnieg', showers: 'Przelotne opady',
    snowShowers: 'Przelotny śnieg', thunderstorm: 'Burza',
  },
  en: {
    clear: 'Clear', mostlyClear: 'Mostly clear', partlyCloudy: 'Partly cloudy', overcast: 'Overcast',
    fog: 'Fog', drizzle: 'Drizzle', freezingDrizzle: 'Freezing drizzle', rain: 'Rain', heavyRain: 'Heavy rain',
    freezingRain: 'Freezing rain', snow: 'Snow', heavySnow: 'Heavy snow', showers: 'Showers',
    snowShowers: 'Snow showers', thunderstorm: 'Thunderstorm',
  },
};

const WMO_KEYS = {
  0: 'clear', 1: 'mostlyClear', 2: 'partlyCloudy', 3: 'overcast', 45: 'fog', 48: 'fog',
  51: 'drizzle', 53: 'drizzle', 55: 'drizzle', 56: 'freezingDrizzle', 57: 'freezingDrizzle',
  61: 'rain', 63: 'rain', 65: 'heavyRain', 66: 'freezingRain', 67: 'freezingRain',
  71: 'snow', 73: 'snow', 75: 'heavySnow', 77: 'snow', 80: 'showers', 81: 'showers', 82: 'showers',
  85: 'snowShowers', 86: 'snowShowers', 95: 'thunderstorm', 96: 'thunderstorm', 99: 'thunderstorm',
};

function translator(language) {
  const strings = STRINGS[language] || STRINGS.pl;
  const weather = WEATHER_DESCRIPTIONS[language] || WEATHER_DESCRIPTIONS.pl;
  return {
    locale: LOCALES[language] || LOCALES.pl,
    text: key => strings[key],
    weather: code => weather[WMO_KEYS[code]] || '',
  };
}
