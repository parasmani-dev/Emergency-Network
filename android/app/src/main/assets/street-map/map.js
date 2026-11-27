'use strict';
const map = L.map('map', {attributionControl:true, zoomControl:true, maxZoom:19});
map.attributionControl.setPrefix(false);
const tiles = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
  maxZoom:19, keepBuffer:0, updateWhenIdle:true,
  attribution:'© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap contributors</a>'
});
// Opening the street map is independent of having permission or a shared GPS fix.
map.fitWorld({animate:false});
tiles.addTo(map);
const pins = L.layerGroup().addTo(map);
const state = document.getElementById('state');
const center = document.getElementById('center');
let latest = [], following = true, tileError = false, hi = false;
function word(en, hindi) { return hi ? hindi : en; }
function message() {
  state.textContent = tileError ? word('Street tiles unavailable','सड़कें उपलब्ध नहीं') :
      !latest.length ? word('No shared locations yet','अभी कोई साझा स्थान नहीं') : '';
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
    const name = p.own ? word('You','आप') : (p.name || label);
    const detail = document.createElement('div');
    const heading = document.createElement('strong');
    heading.textContent = name;
    detail.append(heading, document.createElement('br'),
      p.lat.toFixed(5) + ', ' + p.lon.toFixed(5) + ' · ±' + Math.round(p.accuracy) + ' m');
    L.marker(point,{icon,title:name,alt:name}).bindPopup(detail).addTo(pins);
  }
  if (latest.length && following) fit();
  message();
};
