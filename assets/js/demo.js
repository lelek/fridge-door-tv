'use strict';

const DEMO_CITY = 'Warszawa';

const DEMO_PHOTOS = [
  {
    url: 'demo/dusk.svg',
    analysis: { faces: 0, portrait: false },
    palette: { tint: 'hsl(320 30% 17%)', tintDeep: 'hsl(320 30% 8%)', accent: 'hsl(28 85% 72%)' },
  },
  {
    url: 'demo/lake.svg',
    analysis: { faces: 1, focusX: 0.3, focusY: 0.6, portrait: false },
    palette: { tint: 'hsl(170 30% 17%)', tintDeep: 'hsl(170 30% 8%)', accent: 'hsl(176 60% 72%)' },
  },
];

function demoWeather() {
  const day = offset => {
    const date = new Date();
    date.setDate(date.getDate() + offset);
    return date.toISOString().slice(0, 10);
  };
  return {
    current: { temperature_2m: 3.2, apparent_temperature: -1.4, weather_code: 2, is_day: 1 },
    daily: {
      time: [day(0), day(1), day(2)],
      weather_code: [2, 63, 73],
      temperature_2m_max: [4.4, 6.1, 1.2],
      temperature_2m_min: [-1.2, 2.3, -3.8],
      precipitation_probability_max: [20, 70, 40],
      sunrise: [`${day(0)}T07:21`, `${day(1)}T07:22`, `${day(2)}T07:24`],
      sunset: [`${day(0)}T15:34`, `${day(1)}T15:33`, `${day(2)}T15:33`],
    },
  };
}

function demoIcs() {
  const pad = n => String(n).padStart(2, '0');
  const stamp = date => `${date.getFullYear()}${pad(date.getMonth() + 1)}${pad(date.getDate())}T${pad(date.getHours())}${pad(date.getMinutes())}00`;
  const base = new Date();
  base.setMinutes(base.getMinutes() < 30 ? 30 : 60, 0, 0);
  const event = (minutes, length, title, id) => {
    const start = new Date(base.getTime() + minutes * 60000);
    const end = new Date(start.getTime() + length * 60000);
    return `BEGIN:VEVENT\nUID:demo-${id}\nDTSTART:${stamp(start)}\nDTEND:${stamp(end)}\nSUMMARY:${title}\nEND:VEVENT`;
  };
  const tomorrow = new Date();
  tomorrow.setDate(tomorrow.getDate() + 1);
  const tomorrowDate = stamp(tomorrow).slice(0, 8);
  return ['BEGIN:VCALENDAR',
    event(-60, 30, 'Spacer z psem', 1),
    event(90, 60, 'Basen – dzieci', 2),
    event(240, 120, 'Kolacja u Ani', 3),
    `BEGIN:VEVENT\nUID:demo-4\nDTSTART;VALUE=DATE:${tomorrowDate}\nSUMMARY:Urodziny babci\nEND:VEVENT`,
    'END:VCALENDAR'].join('\n');
}

function demoHeadlines() {
  const ago = minutes => new Date(Date.now() - minutes * 60000);
  return [
    { title: 'Nowa linia tramwajowa zacznie kursować od połowy grudnia', source: 'Serwis miejski', date: ago(25) },
    { title: 'W środę pierwszy śnieg, drogowcy w gotowości', source: 'Serwis pogodowy', date: ago(70) },
    { title: 'Jarmark świąteczny na rynku rusza w piątek', source: 'Kultura lokalna', date: ago(190) },
  ];
}
