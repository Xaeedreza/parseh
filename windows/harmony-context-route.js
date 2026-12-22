'use strict';

/**
 * Parseh HarmonyOS v4.1.1 — VPN-exit-location-aware Weather & Regional News route.
 * Zero external dependencies: uses Node built-in http/https (with optional CONNECT
 * tunnel through local Xray HTTP proxy when Xray is connected).
 */
const http = require('http');
const https = require('https');
const tls = require('tls');

function flagFromCC(cc) {
  const s = String(cc || '').toUpperCase().slice(0, 2);
  if (!/^[A-Z]{2}$/.test(s)) return '🌍';
  return String.fromCodePoint(0x1f1e6 + s.charCodeAt(0) - 65, 0x1f1e6 + s.charCodeAt(1) - 65);
}

function wmoToFa(code) {
  const c = Number(code);
  if (c === 0) return { label: 'آفتابی صاف', icon: '☀️' };
  if (c === 1 || c === 2) return { label: 'کمی ابری', icon: '⛅' };
  if (c === 3) return { label: 'ابری', icon: '☁️' };
  if (c === 45 || c === 48) return { label: 'مه‌آلود', icon: '🌫️' };
  if (c >= 51 && c <= 57) return { label: 'نم‌نم باران', icon: '🌦️' };
  if (c >= 61 && c <= 67) return { label: 'بارانی', icon: '🌧️' };
  if (c >= 71 && c <= 77) return { label: 'برفی', icon: '❄️' };
  if (c >= 80 && c <= 82) return { label: 'رگبار باران', icon: '🌧️' };
  if (c === 85 || c === 86) return { label: 'رگبار برف', icon: '🌨️' };
  if (c >= 95) return { label: 'رعدوبرق', icon: '⛈️' };
  return { label: 'ملایم', icon: '🌤️' };
}

function localeForCountry(cc) {
  const k = String(cc || '').toUpperCase();
  const map = {
    IR: ['fa', 'IR', 'IR:fa'],
    DE: ['de', 'DE', 'DE:de'],
    FR: ['fr', 'FR', 'FR:fr'],
    NL: ['nl', 'NL', 'NL:nl'],
    TR: ['tr', 'TR', 'TR:tr'],
    AE: ['en-AE', 'AE', 'AE:en'],
    GB: ['en-GB', 'GB', 'GB:en'],
    UK: ['en-GB', 'GB', 'GB:en'],
    US: ['en-US', 'US', 'US:en'],
    CA: ['en-CA', 'CA', 'CA:en'],
    SE: ['sv', 'SE', 'SE:sv'],
    FI: ['fi', 'FI', 'FI:fi'],
    JP: ['ja', 'JP', 'JP:ja'],
    SG: ['en-SG', 'SG', 'SG:en'],
    CH: ['de', 'CH', 'CH:de'],
  };
  return map[k] || ['en-GB', k || 'GB', `${k || 'GB'}:en`];
}

function decodeXml(str) {
  return String(str || '')
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, '$1')
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .trim();
}

function parseRssItems(xml, max = 5) {
  const items = [];
  const re = /<item>([\s\S]*?)<\/item>/gi;
  let m;
  while ((m = re.exec(xml)) !== null && items.length < max) {
    const block = m[1];
    const tMatch = block.match(/<title>([\s\S]*?)<\/title>/i);
    const lMatch = block.match(/<link>([\s\S]*?)<\/link>/i);
    const sMatch = block.match(/<source[^>]*>([\s\S]*?)<\/source>/i);
    const rawTitle = decodeXml(tMatch && tMatch[1]);
    if (!rawTitle) continue;
    const cut = rawTitle.lastIndexOf(' - ');
    items.push({
      title: cut > 0 ? rawTitle.slice(0, cut).trim() : rawTitle,
      source: decodeXml(sMatch && sMatch[1]) || (cut > 0 ? rawTitle.slice(cut + 3).trim() : ''),
      link: decodeXml(lMatch && lMatch[1]),
    });
  }
  return items;
}

function fetchDirect(targetUrl, timeoutMs = 6000) {
  return new Promise((resolve, reject) => {
    const u = new URL(targetUrl);
    const req = https.request(
      {
        hostname: u.hostname,
        port: u.port || 443,
        path: u.pathname + u.search,
        method: 'GET',
        headers: { 'User-Agent': 'Parseh/4.1.1' },
        timeout: timeoutMs,
      },
      (res) => {
        if (res.statusCode < 200 || res.statusCode >= 300) {
          res.resume();
          return reject(new Error('HTTP ' + res.statusCode));
        }
        let body = '';
        res.on('data', (c) => (body += c));
        res.on('end', () => resolve(body));
      }
    );
    req.on('timeout', () => { req.destroy(new Error('timeout')); });
    req.on('error', reject);
    req.end();
  });
}

function fetchViaHttpProxy(targetUrl, proxyPort, timeoutMs = 6500) {
  return new Promise((resolve, reject) => {
    const u = new URL(targetUrl);
    const connectReq = http.request({
      host: '127.0.0.1',
      port: proxyPort,
      method: 'CONNECT',
      path: `${u.hostname}:${u.port || 443}`,
      timeout: timeoutMs,
    });
    connectReq.on('connect', (res, socket) => {
      if (res.statusCode !== 200) {
        socket.destroy();
        return reject(new Error('CONNECT ' + res.statusCode));
      }
      const tlsSock = tls.connect({ socket, servername: u.hostname });
      const req = https.request(
        {
          createConnection: () => tlsSock,
          hostname: u.hostname,
          path: u.pathname + u.search,
          method: 'GET',
          headers: { 'User-Agent': 'Parseh/4.1.1' },
          timeout: timeoutMs,
        },
        (r) => {
          if (r.statusCode < 200 || r.statusCode >= 300) {
            r.resume();
            return reject(new Error('HTTP ' + r.statusCode));
          }
          let body = '';
          r.on('data', (c) => (body += c));
          r.on('end', () => resolve(body));
        }
      );
      req.on('timeout', () => { req.destroy(new Error('timeout')); });
      req.on('error', reject);
      req.end();
    });
    connectReq.on('timeout', () => { connectReq.destroy(new Error('proxy-timeout')); });
    connectReq.on('error', reject);
    connectReq.end();
  });
}

async function smartFetch(url, proxyPort) {
  if (proxyPort > 0) {
    try { return await fetchViaHttpProxy(url, proxyPort, 6500); } catch (_) { /* fall back direct */ }
  }
  return fetchDirect(url, 6000);
}

let cache = { at: 0, viaVpn: false, data: null };

async function buildHarmonyContext(xray) {
  const viaVpn = !!(xray && typeof xray.isRunning === 'function' && xray.isRunning());
  const proxyPort = viaVpn && xray.getPorts ? (xray.getPorts().http || 0) : 0;
  const now = Date.now();
  if (cache.data && cache.viaVpn === viaVpn && now - cache.at < 120_000) {
    return cache.data;
  }

  let geo = null;
  for (const url of ['https://ipwho.is/', 'https://ipapi.co/json/']) {
    try {
      const parsed = JSON.parse(await smartFetch(url, proxyPort));
      if (parsed && parsed.success !== false && (parsed.country_code || parsed.countryCode)) {
        geo = parsed;
        break;
      }
    } catch (_) { /* try next */ }
  }
  if (!geo) {
    return {
      ok: false,
      viaVpn,
      city: '',
      country: '',
      countryCode: '',
      flag: '🌍',
      tempC: null,
      conditionFa: 'موقعیت در دسترس نیست',
      conditionIcon: '⛅',
      windKmh: null,
      headlines: [],
    };
  }

  const cc = String(geo.country_code || geo.countryCode || '').toUpperCase();
  const country = String(geo.country || geo.country_name || cc);
  const city = String(geo.city || country);
  const lat = Number(geo.latitude);
  const lon = Number(geo.longitude);

  let tempC = null;
  let windKmh = null;
  let cond = { label: 'ملایم', icon: '🌤️' };
  if (Number.isFinite(lat) && Number.isFinite(lon)) {
    try {
      const wUrl = `https://api.open-meteo.com/v1/forecast?latitude=${lat}&longitude=${lon}&current=temperature_2m,weather_code,wind_speed_10m`;
      const w = JSON.parse(await smartFetch(wUrl, proxyPort));
      if (w && w.current) {
        if (Number.isFinite(Number(w.current.temperature_2m))) tempC = Math.round(Number(w.current.temperature_2m));
        if (Number.isFinite(Number(w.current.wind_speed_10m))) windKmh = Math.round(Number(w.current.wind_speed_10m));
        cond = wmoToFa(w.current.weather_code);
      }
    } catch (_) { /* weather optional */ }
  }

  const [hl, gl, ceid] = localeForCountry(cc);
  let headlines = [];
  try {
    const rss = await smartFetch(`https://news.google.com/rss?hl=${encodeURIComponent(hl)}&gl=${encodeURIComponent(gl)}&ceid=${encodeURIComponent(ceid)}`, proxyPort);
    headlines = parseRssItems(rss, 5);
  } catch (_) { /* news optional */ }

  const out = {
    ok: true,
    viaVpn,
    city,
    country,
    countryCode: cc,
    flag: flagFromCC(cc),
    tempC,
    conditionFa: cond.label,
    conditionIcon: cond.icon,
    windKmh,
    headlines,
    updatedAt: now,
  };
  cache = { at: now, viaVpn, data: out };
  return out;
}

module.exports = function mountHarmonyContextRoute(app, { xray }) {
  app.get('/api/harmony/context', async (req, res) => {
    try {
      if (req.query && req.query.force === '1') cache.at = 0;
      const data = await buildHarmonyContext(xray);
      res.json(data);
    } catch (e) {
      res.status(500).json({ ok: false, error: e.message });
    }
  });
};
module.exports.buildHarmonyContext = buildHarmonyContext;
