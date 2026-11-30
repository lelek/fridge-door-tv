'use strict';

const PHOTO_FOLDER = 'photos/';
const PLACEHOLDER_PHOTOS = ['placeholder/dusk.svg', 'placeholder/lake.svg'];
const ALBUM_NAME = 'Album Kuchnia';

const PHOTO_SECONDS = 10;

const WEATHER_NOW = { icon: 'partly', temperature: 3, description: 'Przejaśnienia', feelsLike: -1 };

const FORECAST = [
  { icon: 'partly', max: 4, min: -1, rain: 20 },
  { icon: 'rain', max: 6, min: 2, rain: 70 },
  { icon: 'snow', max: 1, min: -4, rain: 40 },
];

const AGENDA = [
  {
    day: 'Dziś',
    events: [
      { time: '16:30', title: 'Basen – dzieci', note: 'za 2 godz.' },
      { time: '19:00', title: 'Kolacja u Ani' },
    ],
  },
  {
    day: 'Jutro',
    events: [
      { time: '07:00', title: 'Wywóz śmieci – segregowane' },
      { time: 'cały dzień', title: 'Urodziny babci' },
    ],
  },
];

const HEADLINES = [
  { title: 'Nowa linia tramwajowa zacznie kursować od połowy grudnia', source: 'Serwis miejski', age: '25 min temu' },
  { title: 'W środę pierwszy śnieg, drogowcy w gotowości', source: 'Serwis pogodowy', age: '1 godz. temu' },
  { title: 'Jarmark świąteczny na rynku rusza w piątek', source: 'Kultura lokalna', age: '3 godz. temu' },
];
