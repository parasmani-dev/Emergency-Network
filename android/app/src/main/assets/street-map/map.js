'use strict';
const map = L.map('map', {attributionControl:true, zoomControl:true, maxZoom:19});
map.attributionControl.setPrefix(false);
const tiles = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
  maxZoom:19, keepBuffer:0, updateWhenIdle:true,
  attribution:'© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap contributors</a>'
});
const pins = L.layerGroup().addTo(map);
const state = document.getElementById('state');
const center = document.getElementById('center');
let latest = [], following = true, tileError = false, hi = false;
function word(en, hindi) { return hi ? hindi : en; }
function message() {
  state.textContent = !latest.length ? word('Waiting for a location','स्थान की प्रतीक्षा') :
      tileError ? word('Street tiles unavailable · pins still update','सड़कें उपलब्ध नहीं · पिन अपडेट होते रहेंगे') : '';
  state.hidden = !state.textContent;
  center.hidden = !latest.length || following;
  center.textContent = word('Recenter','केंद्र पर लौटें');
}
function fit() {
  if (!latest.length) return;
  if (latest.length === 1) map.setView(latest[0], 17, {animate:false});
  else map.fitBounds(L.latLngBounds(latest), {padding:[35,35],maxZoom:18,animate:false});
}
center.onclick = () => { following = true; fit(); message(); };
map.on('dragstart', () => { following = false; message(); });
map.getContainer().addEventListener('touchstart', e => { if (e.touches.length > 1) { following = false; message(); } }, {passive:true});
map.getContainer().addEventListener('click', e => { if (e.target.closest('.leaflet-control-zoom')) { following = false; message(); } });
tiles.on('tileerror', () => { tileError = true; message(); });
tiles.on('tileload', () => { tileError = false; message(); });
window.updateMap = (items, hindi) => {
  hi = hindi; pins.clearLayers(); latest = [];
  for (const p of items) {
    const lng = latest.length ? latest[0][1] + ((p.lon - latest[0][1] + 540) % 360) - 180 : p.lon;
    const point = [p.lat, lng]; latest.push(point);
    const color = p.own ? '#375e76' : '#08665f';
    L.circle(point, {radius:p.accuracy, color, weight:1, fillOpacity:0.15}).addTo(pins);
    const label = p.own ? '●' : String(Number(p.label));
    const icon = L.divIcon({className:p.own?'pin own':'pin',html:label,iconSize:[24,24],iconAnchor:[12,12]});
    L.marker(point,{icon,title:p.own?word('You','आप'):label}).addTo(pins);
  }
  if (latest.length) {
    if (following || !map.hasLayer(tiles)) fit();
    if (!map.hasLayer(tiles)) tiles.addTo(map);
  } else { if (map.hasLayer(tiles)) map.removeLayer(tiles); following = true; }
  message();
};
