'use strict';
const $ = s => document.querySelector(s);
const ASSET_IMAGES = window.ASSET_IMAGES || {};

// Internal API endpoint only — never displayed or configurable in Surveyor UI
const API_BASE = (() => {
  if (typeof google !== 'undefined' && google.script && google.script.run) return 'APPS_SCRIPT';
  if (location.protocol.startsWith('http') && !location.hostname.endsWith('github.io') && location.hostname !== 'localhost' && location.hostname !== '127.0.0.1') {
    return '/api';
  }
  return 'https://neltech-electric-pole-survey.neltech2021.workers.dev/api';
})();

const KEYS = {
  SESSION: 'neltech_session_v2',
  OFFLINE_QUEUE: 'neltech_offline_queue_v2',
  DASH_CACHE: 'neltech_dash_cache_v2',
  MAP_CACHE: 'neltech_map_cache_v2',
  DELIVERY_ADDR: 'neltech_delivery_addr_v2',
  LANG: 'neltech_lang_v2'
};

const POLE_TYPES = [
  { key: 'concrete', en: 'Concrete Pole', ta: 'கான்கிரீட் கம்பம்' },
  { key: 'transformer', en: 'Transformer', ta: 'டிரான்ஸ்பார்மர் கம்பம்' },
  { key: 'wooden', en: 'Wooden Pole', ta: 'மரக்கம்பம்' },
  { key: 'streetlight', en: 'Street Light Pole', ta: 'தெருவிளக்கு கம்பம்' }
];

const ORDER_STAGES = ['REQUEST_RECEIVED', 'APPROVED', 'ORDER_PLACED', 'SHIPPED', 'OUT_FOR_DELIVERY', 'DELIVERED'];

let session = readJson(KEYS.SESSION, null);
let lang = localStorage.getItem(KEYS.LANG) || 'ta';
let currentLoc = null; // { lat, lng, accuracy, address, parts, capturedAt }
let selectedPoleType = '';
let isDuplicateBlocked = false;
let duplicateInfo = null;
let stepCounter = 0;
let lastAccelTime = 0;
let lastSubmittedSteps = 0;
let nextPoleSerial = 'ecpo-1';
let dashboardData = readJson(KEYS.DASH_CACHE, null);
let adminData = null;
let currentAppConfig = { published: true, unpublishMsg: '', latestVersionCode: 2, latestVersionName: '2.1.0', updateApkUrl: '', updateNotes: '' };
let mapMarkers = readJson(KEYS.MAP_CACHE, []);
let leafletMap = null, leafletLayer = null, adminMap = null, adminLayer = null;
let toastTimer = null;

function getWebDeviceTelemetry() {
  let devId = '';
  try {
    devId = localStorage.getItem('neltech_web_dev_id') || '';
    if (!devId) {
      devId = 'WEB-' + Math.random().toString(36).slice(2, 10).toUpperCase();
      localStorage.setItem('neltech_web_dev_id', devId);
    }
  } catch {}
  const ua = navigator.userAgent || '';
  const modelMatch = ua.match(/\(([^)]+)\)/);
  return {
    deviceModel: (navigator.userAgentData && navigator.userAgentData.model) || (modelMatch ? modelMatch[1].split(';').slice(0, 2).join(' ').trim() : 'Web Browser'),
    deviceOs: (navigator.userAgentData && navigator.userAgentData.platform) || navigator.platform || 'Web',
    appVersion: '2.1.0-web',
    deviceId: devId
  };
}

function readJson(k, fallback) {
  try { return JSON.parse(localStorage.getItem(k) || 'null') ?? fallback; } catch { return fallback; }
}
function writeJson(k, val) {
  try { localStorage.setItem(k, JSON.stringify(val)); } catch {}
}
function toast(msg) {
  const el = $('#toast');
  el.textContent = msg;
  el.classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.remove('show'), 3200);
}
function isAppsScript() { return API_BASE === 'APPS_SCRIPT'; }

function startStepSensor() {
  if (!window.DeviceMotionEvent) return;
  window.addEventListener('devicemotion', e => {
    const a = e.accelerationIncludingGravity || e.acceleration;
    if (!a) return;
    const mag = Math.sqrt((a.x || 0) ** 2 + (a.y || 0) ** 2 + (a.z || 0) ** 2);
    const now = Date.now();
    if (mag > 12.6 && now - lastAccelTime > 380) {
      stepCounter++;
      lastAccelTime = now;
    }
  });
}
startStepSensor();

async function apiGet(path, params = {}) {
  const q = new URLSearchParams(params).toString();
  if (isAppsScript()) {
    // Fallback direct call in standalone Apps Script
    const actionMap = {
      '/app-status': 'appStatus',
      '/next-pole': 'nextPoleNumber',
      '/nearby-poles': 'nearbyPoles',
      '/map-poles': 'mapPoles',
      '/dashboard': 'surveyorDashboard',
      '/notifications': 'notifications',
      '/admin/overview': 'adminOverview',
      '/admin/orders': 'adminGiftOrders'
    };
    const res = await fetch(location.href.split('?')[0] + '?action=' + actionMap[path] + (q ? '&' + q : ''));
    return res.json();
  }
  const r = await fetch(API_BASE + path + (q ? '?' + q : ''));
  const j = await r.json();
  if (j && j.unpublished) {
    handleUnpublishedState(j);
    throw new Error(j.error || 'App paused by Admin');
  }
  if (!r.ok || !j.ok) throw new Error(j.error || 'Request failed');
  return j;
}

async function apiPost(path, body = {}) {
  if (isAppsScript()) {
    const actionMap = {
      '/login': 'loginSurveyor',
      '/admin/login': 'loginAdmin',
      '/gift/order': 'placeGiftOrder',
      '/gift/cancel': 'cancelGiftOrder',
      '/notifications/read': 'markNotificationsRead',
      '/admin/salary': 'adminUpdateSalary',
      '/admin/order': 'adminUpdateGiftOrder',
      '/admin/notify': 'adminSendNotification',
      '/admin/app-config': 'adminUpdateAppConfig',
      '/admin/poll-emails': 'adminPollEmails',
      '/survey': ''
    };
    const payload = { ...body };
    if (actionMap[path]) payload.action = actionMap[path];
    const r = await fetch(location.href.split('?')[0], {
      method: 'POST',
      headers: { 'Content-Type': 'text/plain;charset=utf-8' },
      body: JSON.stringify(payload)
    });
    return r.json();
  }
  const r = await fetch(API_BASE + path, {
    method: 'POST',
    headers: { 'Content-Type': 'text/plain;charset=utf-8' },
    body: JSON.stringify(body)
  });
  const j = await r.json();
  if (j && j.unpublished) handleUnpublishedState(j);
  return j;
}

function haversineMeters(lat1, lng1, lat2, lng2) {
  const R = 6371000, rad = Math.PI / 180;
  const dLat = (lat2 - lat1) * rad, dLng = (lng2 - lng1) * rad;
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(lat1 * rad) * Math.cos(lat2 * rad) * Math.sin(dLng / 2) ** 2;
  return 2 * R * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

function applyLanguage() {
  const ta = lang === 'ta';
  $('#appSub').textContent = ta ? 'மின்கம்பம் கணக்கெடுப்பு' : 'Electric Pole Survey';
  $('#getLocBtn').textContent = ta ? '📍 இடம் எடு (Get Current Location)' : '📍 Get Current Location';
  $('#selectPoleLabel').textContent = ta ? 'கம்பத்தின் வகையைத் தேர்வு செய்யவும்' : 'Select Electric Pole Type';
  $('#submitPoleBtn').textContent = ta ? '✓ சேமி (Submit Survey)' : '✓ Submit Survey';
  renderPoleGrid();
}

$('#langToggleBtn').onclick = () => {
  lang = lang === 'ta' ? 'en' : 'ta';
  localStorage.setItem(KEYS.LANG, lang);
  applyLanguage();
};

/* ==================== LOGIN FLOW ==================== */

let loginRole = 'SURVEYOR';
$('#roleSurveyorBtn').onclick = () => {
  loginRole = 'SURVEYOR';
  $('#roleSurveyorBtn').classList.add('primary');
  $('#roleAdminBtn').classList.remove('primary');
  $('#surveyorLoginFields').classList.remove('hide');
  $('#adminLoginFields').classList.add('hide');
};
$('#roleAdminBtn').onclick = () => {
  loginRole = 'ADMIN';
  $('#roleAdminBtn').classList.add('primary');
  $('#roleSurveyorBtn').classList.remove('primary');
  $('#adminLoginFields').classList.remove('hide');
  $('#surveyorLoginFields').classList.add('hide');
};

$('#loginSubmitBtn').onclick = async () => {
  const btn = $('#loginSubmitBtn');
  btn.disabled = true;
  try {
    if (loginRole === 'ADMIN') {
      const adminPin = $('#adminPinInput').value.trim();
      if (!adminPin) return toast('Enter Admin PIN');
      const res = await apiPost('/admin/login', { adminPin });
      if (!res.ok) throw new Error(res.error || 'Invalid PIN');
      session = { role: 'ADMIN', name: 'Admin', adminPin };
      writeJson(KEYS.SESSION, session);
      bootSession();
    } else {
      const email = $('#loginEmail').value.trim().toLowerCase();
      const rawName = $('#loginName').value.trim();
      const name = rawName || (email ? email.split('@')[0] : '');
      const phone = $('#loginPhone').value.trim();
      const pin = $('#loginPin').value.trim();
      if (!name) return toast('Enter your name or email');
      const dev = getWebDeviceTelemetry();
      let res;
      try {
        res = await apiPost('/login', { name, email, phone, pin, ...dev });
        if (res.unpublished) return;
        if (!res.ok) throw new Error(res.error || 'Login failed');
      } catch (e) {
        if (navigator.onLine && /PIN|deactivated|paused/i.test(e.message)) throw e;
        res = { surveyorId: '', name, email, phone };
      }
      session = { role: 'SURVEYOR', surveyorId: res.surveyorId || '', name: res.name || name, email: res.email || email, phone: res.phone || phone };
      writeJson(KEYS.SESSION, session);
      bootSession();
    }
  } catch (err) {
    toast(err.message);
  } finally {
    btn.disabled = false;
  }
};

$('#logoutBtn').onclick = () => {
  session = null;
  localStorage.removeItem(KEYS.SESSION);
  location.reload();
};

function handleUnpublishedState(payload) {
  const cfg = payload?.appConfig || payload || {};
  currentAppConfig = { ...currentAppConfig, ...cfg, published: false };
  if (session && session.role === 'ADMIN') return;
  $('#unpublishedReasonText').textContent = payload?.error || cfg.unpublishMsg || 'App is paused by Admin. Please check back later.';
  $('#loginView').classList.add('hide');
  $('#surveyorApp').classList.add('hide');
  $('#surveyorBottomNav').classList.add('hide');
  $('#unpublishedView').classList.remove('hide');
}

$('#retryAppStatusBtn').onclick = () => checkAppStatus(true);
$('#switchAdminFromPausedBtn').onclick = () => {
  $('#unpublishedView').classList.add('hide');
  $('#loginView').classList.remove('hide');
  $('#roleAdminBtn').click();
};

async function checkAppStatus(showMsg = false) {
  try {
    const cfg = await apiGet('/app-status');
    currentAppConfig = cfg;
    if (!cfg.published && (!session || session.role !== 'ADMIN')) {
      handleUnpublishedState(cfg);
      return false;
    }
    $('#unpublishedView').classList.add('hide');
    if (showMsg && cfg.published) {
      toast('App is LIVE again!');
      bootSession();
    }
    renderWebUpdateBanner(cfg);
    return true;
  } catch {
    return true;
  }
}

function renderWebUpdateBanner(cfg) {
  const banner = $('#webUpdateBanner');
  if (!banner) return;
  if (cfg && cfg.updateApkUrl && session && session.role === 'SURVEYOR') {
    $('#webUpdateText').textContent = '🚀 Android APK v' + (cfg.latestVersionName || '2.1.0') + ' ready' + (cfg.updateNotes ? ' · ' + cfg.updateNotes : '');
    $('#webUpdateLink').href = cfg.updateApkUrl;
    banner.classList.remove('hide');
  } else {
    banner.classList.add('hide');
  }
}

function bootSession() {
  $('#unpublishedView').classList.add('hide');
  if (!session) {
    $('#loginView').classList.remove('hide');
    $('#surveyorApp').classList.add('hide');
    $('#adminApp').classList.add('hide');
    $('#surveyorBottomNav').classList.add('hide');
    $('#adminBottomNav').classList.add('hide');
    $('#notifTopBtn').classList.add('hide');
    $('#logoutBtn').classList.add('hide');
    checkAppStatus(false);
    return;
  }
  $('#loginView').classList.add('hide');
  $('#logoutBtn').classList.remove('hide');

  if (session.role === 'ADMIN') {
    $('#surveyorApp').classList.add('hide');
    $('#surveyorBottomNav').classList.add('hide');
    $('#adminApp').classList.remove('hide');
    $('#adminBottomNav').classList.remove('hide');
    $('#notifTopBtn').classList.add('hide');
    showAdminPage(1);
    initAdminMap();
    loadAdminOverview();
  } else {
    $('#adminApp').classList.add('hide');
    $('#adminBottomNav').classList.add('hide');
    $('#surveyorApp').classList.remove('hide');
    $('#surveyorBottomNav').classList.remove('hide');
    $('#notifTopBtn').classList.remove('hide');
    showSurveyorPage(1);
    initSurveyorMap();
    renderOfflinePill();
    checkAppStatus(false);
    syncOfflineQueue(true);
    refreshNextPole();
    loadSurveyorDashboard(true);
    refreshMapMarkers();
  }
}

/* ==================== 2-PAGE NAVIGATION ==================== */

function showSurveyorPage(p) {
  $('#srvPage1').classList.toggle('hide', p !== 1);
  $('#srvPage2').classList.toggle('hide', p !== 2);
  $('#navSurveyBtn').classList.toggle('active', p === 1);
  $('#navDashBtn').classList.toggle('active', p === 2);
  if (p === 1 && leafletMap) setTimeout(() => leafletMap.invalidateSize(), 120);
  if (p === 2) loadSurveyorDashboard(true);
}
$('#navSurveyBtn').onclick = () => showSurveyorPage(1);
$('#navDashBtn').onclick = () => showSurveyorPage(2);

function showAdminPage(p) {
  $('#admPage1').classList.toggle('hide', p !== 1);
  $('#admPage2').classList.toggle('hide', p !== 2);
  $('#admNavOverviewBtn').classList.toggle('active', p === 1);
  $('#admNavOrdersBtn').classList.toggle('active', p === 2);
  if (p === 1 && adminMap) setTimeout(() => adminMap.invalidateSize(), 120);
  if (p === 2) renderAdminOrders();
}
$('#admNavOverviewBtn').onclick = () => showAdminPage(1);
$('#admNavOrdersBtn').onclick = () => showAdminPage(2);

/* ==================== OPENSTREETMAP MARKERS ==================== */

function initSurveyorMap() {
  if (leafletMap || typeof L === 'undefined') return;
  leafletMap = L.map('osmMap', { zoomControl: false }).setView([11.1271, 78.6569], 7);
  L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    attribution: '© OpenStreetMap'
  }).addTo(leafletMap);
  leafletLayer = L.layerGroup().addTo(leafletMap);
  renderMapMarkers();
}

function initAdminMap() {
  if (adminMap || typeof L === 'undefined') return;
  adminMap = L.map('adminOsmMap', { zoomControl: false }).setView([11.1271, 78.6569], 7);
  L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    attribution: '© OpenStreetMap'
  }).addTo(adminMap);
  adminLayer = L.layerGroup().addTo(adminMap);
}

function makePoleIcon(cls) {
  return L.divIcon({
    className: '',
    html: '<div class="pole-pin ' + cls + '">⚡</div>',
    iconSize: [26, 26],
    iconAnchor: [13, 13]
  });
}

function renderMapMarkers() {
  if (!leafletLayer) return;
  leafletLayer.clearLayers();
  const offline = readJson(KEYS.OFFLINE_QUEUE, []);

  mapMarkers.forEach(m => {
    if (!Number.isFinite(Number(m.lat)) || !Number.isFinite(Number(m.lng))) return;
    L.marker([Number(m.lat), Number(m.lng)], { icon: makePoleIcon('') })
      .bindPopup((m.poleId || 'Pole') + ' · ' + (m.poleType || 'electric'))
      .addTo(leafletLayer);
  });

  offline.forEach(q => {
    if (!Number.isFinite(Number(q.lat)) || !Number.isFinite(Number(q.lng))) return;
    L.marker([Number(q.lat), Number(q.lng)], { icon: makePoleIcon('pending') })
      .bindPopup('Pending Sync · ' + (q.poleType || ''))
      .addTo(leafletLayer);
  });

  if (currentLoc) {
    L.marker([currentLoc.lat, currentLoc.lng], { icon: makePoleIcon('me') })
      .bindPopup('My Location (±' + currentLoc.accuracy + 'm)')
      .addTo(leafletLayer);
    leafletMap.setView([currentLoc.lat, currentLoc.lng], 18);
  }
}

async function refreshMapMarkers() {
  try {
    const params = {
      surveyorId: session?.surveyorId || '',
      surveyor: session?.name || ''
    };
    if (currentLoc) { params.lat = currentLoc.lat; params.lng = currentLoc.lng; }
    const res = await apiGet('/map-poles', params);
    if (res.ok && Array.isArray(res.markers)) {
      mapMarkers = res.markers;
      writeJson(KEYS.MAP_CACHE, mapMarkers);
      renderMapMarkers();
    }
  } catch {}
}

/* ==================== FAST LOCATION, ADDRESS & 10M DEDUP ==================== */

function renderPoleGrid() {
  const grid = $('#poleTypeGrid');
  grid.replaceChildren();
  POLE_TYPES.forEach(pt => {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'pole-card' + (selectedPoleType === pt.key ? ' selected' : '');
    const img = document.createElement('img');
    img.src = ASSET_IMAGES[pt.key] || '';
    img.alt = pt.en;
    const txt = document.createElement('div');
    txt.className = 'pole-txt';
    const strong = document.createElement('strong');
    strong.textContent = lang === 'ta' ? pt.ta : pt.en;
    const small = document.createElement('small');
    small.textContent = lang === 'ta' ? pt.en : pt.ta;
    txt.append(strong, small);
    btn.append(img, txt);
    btn.onclick = () => {
      selectedPoleType = pt.key;
      renderPoleGrid();
      updateSubmitButtonState();
    };
    grid.append(btn);
  });
}

function updateSubmitButtonState() {
  $('#submitPoleBtn').disabled = !currentLoc || !selectedPoleType || isDuplicateBlocked;
}

async function reverseGeocodeFast(lat, lng) {
  try {
    const r = await fetch('https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=' + lat + '&lon=' + lng + '&addressdetails=1', {
      headers: { Accept: 'application/json' }
    });
    const d = await r.json();
    const a = d.address || {};
    const parts = {
      street: a.road || a.pedestrian || a.residential || a.hamlet || '',
      area: a.neighbourhood || a.suburb || a.quarter || '',
      village: a.village || a.town || a.city || a.municipality || '',
      pincode: a.postcode || '',
      district: (a.state_district || a.county || '').replace(/\s+district$/i, '').trim()
    };
    return {
      parts,
      formatted: [parts.street, parts.area, parts.village, parts.pincode, parts.district].filter(Boolean).join(', ')
    };
  } catch {
    return { parts: {}, formatted: '' };
  }
}

async function checkDuplicateNearby(lat, lng) {
  isDuplicateBlocked = false;
  duplicateInfo = null;
  const banner = $('#dupStatusBanner');
  banner.classList.remove('hide', 'ok', 'blocked');

  // Check local offline queue + cached map poles first for instant response
  const localSources = [
    ...readJson(KEYS.OFFLINE_QUEUE, []).map(q => ({ poleId: q.localPoleId || 'Pending Pole', lat: q.lat, lng: q.lng })),
    ...mapMarkers
  ];
  let nearest = null;
  for (const m of localSources) {
    const mLat = Number(m.lat), mLng = Number(m.lng);
    if (!Number.isFinite(mLat) || !Number.isFinite(mLng)) continue;
    const d = haversineMeters(lat, lng, mLat, mLng);
    if (d <= 10 && (!nearest || d < nearest.distanceMeters)) {
      nearest = { poleId: m.poleId || 'Registered Pole', distanceMeters: Math.round(d * 10) / 10 };
    }
  }

  try {
    const remote = await apiGet('/nearby-poles', {
      lat, lng, radius: 10,
      surveyorId: session?.surveyorId || '',
      surveyor: session?.name || ''
    });
    if (remote.alreadySurveyedNearby && remote.matches?.length) {
      nearest = remote.matches[0];
    }
  } catch {}

  if (nearest) {
    isDuplicateBlocked = true;
    duplicateInfo = nearest;
    banner.classList.add('blocked');
    banner.textContent = '🚫 Already Surveyed! (' + (nearest.poleId || 'Pole') + ' · ' + nearest.distanceMeters + 'm away). Re-survey not allowed.';
  } else {
    banner.classList.add('ok');
    banner.textContent = '✅ Location Verified — Ready to select pole type & submit';
  }
  updateSubmitButtonState();
}

$('#getLocBtn').onclick = () => {
  if (!navigator.geolocation) return toast('GPS unavailable on this device');
  const btn = $('#getLocBtn');
  btn.disabled = true;
  btn.textContent = '⏳ Getting fast GPS…';
  navigator.geolocation.getCurrentPosition(async pos => {
    const c = pos.coords;
    const lat = Number(c.latitude.toFixed(6));
    const lng = Number(c.longitude.toFixed(6));
    const acc = Number(c.accuracy.toFixed(1));

    currentLoc = {
      lat, lng, accuracy: acc,
      parts: {}, formatted: lat + ', ' + lng,
      capturedAt: new Date().toISOString()
    };
    $('#accBadge').textContent = '±' + acc + 'm';
    $('#detectedAddrText').textContent = 'GPS ready (' + lat + ', ' + lng + ') — resolving address…';
    btn.disabled = false;
    btn.textContent = lang === 'ta' ? '📍 இடம் எடு (Refresh Location)' : '📍 Refresh Current Location';
    renderMapMarkers();
    updateSubmitButtonState();

    const [geo] = await Promise.all([
      reverseGeocodeFast(lat, lng),
      checkDuplicateNearby(lat, lng),
      refreshMapMarkers()
    ]);
    if (currentLoc && currentLoc.lat === lat && currentLoc.lng === lng) {
      currentLoc.parts = geo.parts;
      currentLoc.formatted = geo.formatted || (lat + ', ' + lng);
      $('#detectedAddrText').textContent = currentLoc.formatted;
    }
  }, () => {
    btn.disabled = false;
    btn.textContent = lang === 'ta' ? '📍 இடம் எடு (Retry GPS)' : '📍 Retry Current Location';
    toast('Location unavailable. Turn ON GPS & allow permission.');
  }, { enableHighAccuracy: true, timeout: 7000, maximumAge: 15000 });
};

$('#openLocDetailsBtn').onclick = () => {
  const html = currentLoc
    ? '<div class="list-item"><strong>Latitude:</strong> ' + currentLoc.lat +
      '<br><strong>Longitude:</strong> ' + currentLoc.lng +
      '<br><strong>GPS Accuracy:</strong> ±' + currentLoc.accuracy + ' m' +
      '<br><strong>Step Counter:</strong> ' + stepCounter + ' steps (Delta: ' + (stepCounter - lastSubmittedSteps) + ')' +
      '<br><strong>Address:</strong> ' + (currentLoc.formatted || '-') + '</div>'
    : '<p>Tap "Get Current Location" first to inspect GPS Accuracy, Lat/Lon, and Step Sensors.</p>';
  openSheet('📍 Location & Step Sensors', html);
};

/* ==================== SUBMIT SURVEY (OFFLINE-FIRST) ==================== */

async function refreshNextPole() {
  try {
    const res = await apiGet('/next-pole');
    if (res.ok && res.nextPoleId) {
      nextPoleSerial = res.nextPoleId;
      $('#poleSerialPill').textContent = 'Serial: ' + nextPoleSerial;
    }
  } catch {}
}

$('#submitPoleBtn').onclick = async () => {
  if (!currentLoc || !selectedPoleType || isDuplicateBlocked) return;
  const btn = $('#submitPoleBtn');
  btn.disabled = true;
  btn.textContent = '⏳ Saving…';

  const surveyId = 'EP-' + Date.now().toString(36).toUpperCase() + '-' + Math.random().toString(36).slice(2, 5).toUpperCase();
  const stepDelta = Math.max(0, stepCounter - lastSubmittedSteps);
  const dev = getWebDeviceTelemetry();
  const payload = {
    surveyType: 'electric_pole',
    id: surveyId,
    surveyorId: session.surveyorId || '',
    surveyor: session.name,
    email: session.email || '',
    ...dev,
    createdAt: new Date().toISOString(),
    answers: {
      surveyorId: session.surveyorId || '',
      surveyor: session.name,
      lat: currentLoc.lat,
      lng: currentLoc.lng,
      accuracy: String(currentLoc.accuracy),
      poleType: selectedPoleType,
      street: currentLoc.parts.street || '',
      area: currentLoc.parts.area || '',
      village: currentLoc.parts.village || '',
      pincode: currentLoc.parts.pincode || '',
      district: currentLoc.parts.district || '',
      stepCount: String(stepCounter),
      stepDelta: String(stepDelta),
      isMockLocation: false
    }
  };

  try {
    const res = await apiPost('/survey', payload);
    if (!res.ok) {
      if (res.duplicate) {
        isDuplicateBlocked = true;
        updateSubmitButtonState();
        toast('🚫 ' + (res.error || 'Duplicate pole nearby'));
        return;
      }
      throw new Error(res.error || 'Network error');
    }
    lastSubmittedSteps = stepCounter;
    if (res.nextPoleId) {
      nextPoleSerial = res.nextPoleId;
      $('#poleSerialPill').textContent = 'Serial: ' + nextPoleSerial;
    }
    toast('✓ ' + (res.poleId || 'Pole') + ' Saved! + ₹' + Number(res.giftAwarded || 0).toFixed(2) + ' Gift');
    resetAfterSubmit();
    await Promise.all([loadSurveyorDashboard(true), refreshMapMarkers()]);
  } catch {
    // Save cleanly in offline queue for background sync
    const queue = readJson(KEYS.OFFLINE_QUEUE, []);
    queue.push({
      ...payload,
      lat: currentLoc.lat,
      lng: currentLoc.lng,
      poleType: selectedPoleType,
      localPoleId: nextPoleSerial + ' (Pending)',
      address: currentLoc.formatted
    });
    writeJson(KEYS.OFFLINE_QUEUE, queue);
    lastSubmittedSteps = stepCounter;
    renderOfflinePill();
    renderMapMarkers();
    resetAfterSubmit();
    toast('Saved Offline — Will auto-sync when online!');
  } finally {
    btn.textContent = lang === 'ta' ? '✓ சேமி (Submit Survey)' : '✓ Submit Survey';
    updateSubmitButtonState();
  }
};

function resetAfterSubmit() {
  selectedPoleType = '';
  currentLoc = null;
  isDuplicateBlocked = false;
  $('#detectedAddrText').textContent = 'Tap "Get Current Location" for next pole';
  $('#accBadge').textContent = '';
  $('#dupStatusBanner').classList.add('hide');
  renderPoleGrid();
  updateSubmitButtonState();
}

function renderOfflinePill() {
  const queue = readJson(KEYS.OFFLINE_QUEUE, []);
  const pill = $('#offlineSyncPill');
  if (queue.length > 0) {
    pill.textContent = '⏳ ' + queue.length + ' Pending — Tap Sync';
    pill.classList.remove('hide');
  } else {
    pill.classList.add('hide');
  }
}

async function syncOfflineQueue(silent = false) {
  const queue = readJson(KEYS.OFFLINE_QUEUE, []);
  if (!queue.length) return;
  const remaining = [];
  let synced = 0;
  for (const item of queue) {
    try {
      const res = await apiPost('/survey', item);
      if (res.ok || res.duplicate) {
        if (res.ok) synced++;
      } else {
        remaining.push(item);
      }
    } catch {
      remaining.push(item);
    }
  }
  writeJson(KEYS.OFFLINE_QUEUE, remaining);
  renderOfflinePill();
  renderMapMarkers();
  if (!silent && synced > 0) toast('Synced ' + synced + ' offline survey(s)!');
  if (synced > 0) {
    loadSurveyorDashboard(true);
    refreshMapMarkers();
  }
}
$('#offlineSyncPill').onclick = () => syncOfflineQueue(false);
window.addEventListener('online', () => syncOfflineQueue(false));

/* ==================== DASHBOARD, SALARY, GIFT ORDERS & HISTORY ==================== */

async function loadSurveyorDashboard(silent = false) {
  if (!session || session.role !== 'SURVEYOR') return;
  try {
    const res = await apiGet('/dashboard', { surveyorId: session.surveyorId || '', surveyor: session.name });
    if (res.ok) {
      dashboardData = res;
      if (res.surveyor?.surveyorId && !session.surveyorId) {
        session.surveyorId = res.surveyor.surveyorId;
        writeJson(KEYS.SESSION, session);
      }
      writeJson(KEYS.DASH_CACHE, res);
    }
  } catch (e) {
    if (!silent) toast('Offline — showing cached dashboard');
  }
  renderSurveyorDashboard();
}

function renderSurveyorDashboard() {
  const d = dashboardData;
  if (!d) return;
  if (d.appConfig) {
    currentAppConfig = d.appConfig;
    renderWebUpdateBanner(d.appConfig);
  }
  $('#dashSurveyorTitle').textContent = session.name + (session.surveyorId ? ' (' + session.surveyorId + ')' : '') + (session.email ? ' · ' + session.email : '');
  $('#todayStatsPill').textContent = 'Today: ' + (d.stats?.todayPoles || 0) + ' | Gift: ₹' + Number(d.stats?.todayGift || 0).toFixed(2);

  $('#salMonthly').textContent = '₹' + Number(d.salary?.monthlySalary || 0).toFixed(0);
  $('#salPaid').textContent = '₹' + Number(d.salary?.paidSalary || 0).toFixed(0);
  $('#salPending').textContent = '₹' + Number(d.salary?.pendingSalary || 0).toFixed(0);
  $('#dashPoleCounts').textContent = (d.stats?.totalPoles || 0) + ' / ' + (d.stats?.todayPoles || 0);

  const w = d.giftSummary || {};
  $('#giftAvail').textContent = '₹' + Number(w.availableBalance || 0).toFixed(2);
  $('#giftResSpent').textContent = '₹' + Number(w.reservedAmount || 0).toFixed(2) + ' / ₹' + Number(w.spentAmount || 0).toFixed(2);

  $('#myOrdersCount').textContent = (d.orders || []).length;
  const unread = d.unreadNotifications || 0;
  $('#notifBadge').textContent = unread;
  $('#notifInlineCount').textContent = unread;
}

$('#refreshDashBtn').onclick = () => loadSurveyorDashboard(false);

$('#openSalarySheetBtn').onclick = () => {
  const s = dashboardData?.salary || {};
  openSheet('💰 Salary Details',
    '<div class="list-item"><strong>Monthly Salary:</strong> ₹' + Number(s.monthlySalary || 0).toFixed(2) +
    '<br><strong>Paid Amount:</strong> ₹' + Number(s.paidSalary || 0).toFixed(2) +
    '<br><strong>Pending Amount:</strong> ₹' + Number(s.pendingSalary || 0).toFixed(2) +
    '<br><strong>Last Paid:</strong> ' + (s.lastPaidAt ? new Date(s.lastPaidAt).toLocaleDateString() : '—') +
    '<br><strong>Admin Note:</strong> ' + (s.salaryNote || '—') + '</div>'
  );
};

$('#openHistorySheetBtn').onclick = () => {
  const offline = readJson(KEYS.OFFLINE_QUEUE, []).map(q => ({
    poleId: q.localPoleId || 'Pending',
    poleType: q.poleType,
    address: q.address,
    giftInr: 0,
    pending: true,
    createdAt: q.createdAt
  }));
  const remote = dashboardData?.history || [];
  const all = [...offline, ...remote];
  const html = all.length
    ? all.map(h =>
      '<div class="list-item"><div class="row" style="justify-content:space-between"><strong>' + (h.poleId || '-') + ' · ' + (h.poleType || '-') + '</strong>' +
      '<span class="chip-pill ' + (h.pending ? 'warn' : '') + '">' + (h.pending ? 'Pending Sync' : '+₹' + Number(h.giftInr || 0).toFixed(2)) + '</span></div>' +
      '<div style="font-size:12px;color:var(--muted);margin-top:4px">' + (h.address || '-') + '<br>' + (h.createdAt ? new Date(h.createdAt).toLocaleString() : '') + '</div></div>'
    ).join('')
    : '<p>No surveys yet.</p>';
  openSheet('📜 Survey History', html);
};

$('#openNotifSheetBtn').onclick = openNotificationsSheet;
$('#notifTopBtn').onclick = openNotificationsSheet;
async function openNotificationsSheet() {
  const list = dashboardData?.notifications || [];
  const html = list.length
    ? list.map(n =>
      '<div class="list-item"><strong>' + n.title + '</strong><div style="font-size:13px;margin-top:4px">' + n.message + '</div>' +
      '<small style="color:var(--muted)">' + (n.createdAt ? new Date(n.createdAt).toLocaleString() : '') + '</small></div>'
    ).join('')
    : '<p>No notifications yet.</p>';
  openSheet('🔔 Notifications', html);
  try {
    await apiPost('/notifications/read', { role: 'SURVEYOR', user: session.name });
    if (dashboardData) dashboardData.unreadNotifications = 0;
    renderSurveyorDashboard();
  } catch {}
}

$('#openGiftReqBtn').onclick = () => {
  const avail = Number(dashboardData?.giftSummary?.availableBalance || 0);
  const savedAddr = readJson(KEYS.DELIVERY_ADDR, {});
  const body =
    '<div class="chip-pill" style="margin-bottom:12px">Available Gift Balance: ₹' + avail.toFixed(2) + '</div>' +
    '<div class="field"><label>Platform</label><select id="reqPlatform"><option>Amazon</option><option>Flipkart</option><option>Meesho</option></select></div>' +
    '<div class="field"><label>Product Link (Amazon / Flipkart / Meesho)</label><input class="input" id="reqUrl" placeholder="https://www.amazon.in/..."></div>' +
    '<div class="field"><label>Product Name</label><input class="input" id="reqName" placeholder="Wireless Earphones"></div>' +
    '<div class="field"><label>Product Price (₹)</label><input class="input" id="reqPrice" type="number" step="0.01" placeholder="99"></div>' +
    '<div class="field"><label>Receiver Name</label><input class="input" id="reqRecName" value="' + (savedAddr.receiverName || session.name) + '"></div>' +
    '<div class="field"><label>10-Digit Mobile</label><input class="input" id="reqMobile" inputmode="numeric" maxlength="10" value="' + (savedAddr.receiverMobile || session.phone || '') + '"></div>' +
    '<div class="field"><label>Delivery Address (Home / Not Pole Location)</label><textarea class="input" id="reqAddr" rows="2">' + (savedAddr.deliveryAddress || '') + '</textarea></div>' +
    '<div class="field"><label>6-Digit Pincode</label><input class="input" id="reqPin" inputmode="numeric" maxlength="6" value="' + (savedAddr.deliveryPincode || '') + '"></div>' +
    '<button class="big-btn" id="submitGiftReqBtn" type="button">Submit Order Request →</button>';
  openSheet('🎁 Request Gift Order', body);

  $('#submitGiftReqBtn').onclick = async () => {
    const payload = {
      surveyorId: session.surveyorId || '',
      surveyor: session.name,
      platform: $('#reqPlatform').value,
      productUrl: $('#reqUrl').value.trim(),
      productName: $('#reqName').value.trim(),
      requestedPrice: Number($('#reqPrice').value || 0),
      deliveryFee: 0,
      receiverName: $('#reqRecName').value.trim(),
      receiverMobile: $('#reqMobile').value.trim(),
      deliveryAddress: $('#reqAddr').value.trim(),
      deliveryPincode: $('#reqPin').value.trim()
    };
    writeJson(KEYS.DELIVERY_ADDR, {
      receiverName: payload.receiverName,
      receiverMobile: payload.receiverMobile,
      deliveryAddress: payload.deliveryAddress,
      deliveryPincode: payload.deliveryPincode
    });
    $('#submitGiftReqBtn').disabled = true;
    try {
      const res = await apiPost('/gift/order', payload);
      if (!res.ok) throw new Error(res.error || 'Failed');
      closeSheet();
      toast('✓ Gift Order Request sent to Admin!');
      loadSurveyorDashboard(true);
    } catch (e) {
      toast(e.message);
      $('#submitGiftReqBtn').disabled = false;
    }
  };
};

$('#openMyOrdersBtn').onclick = () => {
  const orders = dashboardData?.orders || [];
  const html = orders.length
    ? orders.map(o => {
      const stageIdx = ORDER_STAGES.indexOf(o.orderStatus);
      const stepper = ORDER_STAGES.map((st, idx) =>
        '<span class="step-tag ' + (idx < stageIdx ? 'done' : (idx === stageIdx ? 'active' : '')) + '">' + st.replace(/_/g, ' ') + '</span>'
      ).join('');
      const otpHtml = o.deliveryOtpAvailable
        ? '<div class="otp-box">🔐 Delivery OTP: ' + o.deliveryOtp + '<br><small>Share only with delivery agent</small></div>'
        : '';
      const canCancel = o.orderStatus === 'REQUEST_RECEIVED' || o.orderStatus === 'APPROVED';
      return '<div class="list-item">' +
        '<div class="row" style="justify-content:space-between"><strong>' + o.platform + ' · ' + o.productName + '</strong><strong>₹' + Number(o.reservedAmount || 0).toFixed(2) + '</strong></div>' +
        '<div class="stepper">' + stepper + '</div>' +
        '<div style="font-size:12px;color:var(--muted)">Status: <b>' + o.orderStatus + '</b> · Source: ' + (o.statusSource || 'ADMIN') +
        (o.externalOrderId ? '<br>Order ID: ' + o.externalOrderId : '') +
        (o.expectedDelivery ? '<br>Expected: ' + o.expectedDelivery : '') +
        '<br>Delivery: ' + o.receiverName + ', ' + o.deliveryAddress + ' - ' + o.deliveryPincode + '</div>' +
        otpHtml +
        (o.trackingUrl ? '<div style="margin-top:8px"><a class="btn-sm" href="' + o.trackingUrl + '" target="_blank" rel="noopener noreferrer">↗ Track Shipment</a></div>' : '') +
        (canCancel ? '<div style="margin-top:8px"><button class="btn-sm" data-cancel-req="' + o.giftRequestId + '">Cancel Request</button></div>' : '') +
        '</div>';
    }).join('')
    : '<p>No gift orders yet.</p>';

  openSheet('📦 My Gift Orders', html);
  document.querySelectorAll('[data-cancel-req]').forEach(b => {
    b.onclick = async () => {
      try {
        const res = await apiPost('/gift/cancel', {
          giftRequestId: b.dataset.cancelReq,
          surveyorId: session.surveyorId || '',
          surveyor: session.name
        });
        if (!res.ok) throw new Error(res.error || 'Cancel failed');
        toast('Order cancelled & balance released');
        closeSheet();
        loadSurveyorDashboard(true);
      } catch (e) { toast(e.message); }
    };
  });
};

/* ==================== ADMIN PORTAL ==================== */

async function loadAdminOverview() {
  if (!session || session.role !== 'ADMIN') return;
  try {
    const res = await apiGet('/admin/overview', { adminPin: session.adminPin });
    if (res.ok) {
      adminData = res;
      renderAdminOverview();
    }
  } catch (e) { toast(e.message); }
}

function renderAdminOverview() {
  if (!adminData) return;
  const t = adminData.totals || {};
  $('#admPolesStat').textContent = (t.totalPoles || 0) + ' / ' + (t.todayPoles || 0);
  $('#admSurveyorsStat').textContent = t.totalSurveyors || 0;
  $('#admSalaryStat').textContent = '₹' + Number(t.pendingSalaryTotal || 0).toFixed(0);
  $('#admOrdersStat').textContent = t.pendingGiftOrders || 0;
  if (adminData.appConfig) {
    currentAppConfig = adminData.appConfig;
    const badge = $('#admPublishBadge');
    badge.textContent = currentAppConfig.published ? 'LIVE · v' + (currentAppConfig.latestVersionName || '2.1.0') : 'PAUSED';
    badge.className = 'chip-pill ' + (currentAppConfig.published ? '' : 'err');
  }

  if (adminLayer) {
    adminLayer.clearLayers();
    (adminData.recentPoles || []).forEach(p => {
      if (!Number.isFinite(Number(p.lat)) || !Number.isFinite(Number(p.lng))) return;
      L.marker([Number(p.lat), Number(p.lng)], { icon: makePoleIcon('') })
        .bindPopup((p.poleId || '') + ' (' + p.surveyor + ')')
        .addTo(adminLayer);
    });
  }

  const list = $('#adminSurveyorList');
  list.replaceChildren();
  (adminData.surveyors || []).forEach(s => {
    const row = document.createElement('div');
    row.className = 'list-item';
    const devLine = [s.email, s.deviceModel, s.deviceOs, s.appVersion ? ('v' + s.appVersion) : ''].filter(Boolean).join(' · ');
    row.innerHTML = '<div class="row" style="justify-content:space-between"><strong>' + s.name + ' (' + s.poleCount + ' poles)</strong><span>Gift: ₹' + Number(s.giftBalance || 0).toFixed(2) + '</span></div>' +
      (devLine ? '<div style="font-size:11px;color:var(--primary);margin-top:2px">📱 ' + devLine + '</div>' : '') +
      '<div style="font-size:12px;color:var(--muted);margin-top:2px">Monthly: ₹' + s.monthlySalary + ' | Paid: ₹' + s.paidSalary + ' | Pending: ₹' + s.pendingSalary + '</div>';
    const editBtn = document.createElement('button');
    editBtn.className = 'btn-sm soft';
    editBtn.style.marginTop = '8px';
    editBtn.textContent = '💰 Update Salary';
    editBtn.onclick = () => openAdminSalaryModal(s);
    row.append(editBtn);
    list.append(row);
  });
}

function openAdminSalaryModal(s) {
  openSheet('Update Salary — ' + s.name,
    '<div class="field"><label>Monthly Salary (₹)</label><input class="input" id="admSalMonthly" type="number" value="' + s.monthlySalary + '"></div>' +
    '<div class="field"><label>Paid Salary (₹)</label><input class="input" id="admSalPaid" type="number" value="' + s.paidSalary + '"></div>' +
    '<div class="field"><label>Note</label><input class="input" id="admSalNote" value="' + (s.salaryNote || '') + '"></div>' +
    '<button class="big-btn" id="admSalSaveBtn" type="button">Save & Notify Surveyor</button>'
  );
  $('#admSalSaveBtn').onclick = async () => {
    try {
      const res = await apiPost('/admin/salary', {
        adminPin: session.adminPin,
        surveyorId: s.surveyorId,
        surveyorName: s.name,
        monthlySalary: Number($('#admSalMonthly').value || 0),
        paidSalary: Number($('#admSalPaid').value || 0),
        salaryNote: $('#admSalNote').value.trim()
      });
      if (!res.ok) throw new Error(res.error || 'Failed');
      adminData = res;
      renderAdminOverview();
      closeSheet();
      toast('Salary updated & Surveyor notified!');
    } catch (e) { toast(e.message); }
  };
}

function renderAdminOrders() {
  const list = $('#adminOrdersList');
  const orders = adminData?.orders || [];
  list.replaceChildren();
  if (!orders.length) {
    list.innerHTML = '<p>No gift order requests yet.</p>';
    return;
  }
  orders.forEach(o => {
    const item = document.createElement('div');
    item.className = 'list-item';
    item.innerHTML = '<div class="row" style="justify-content:space-between"><strong>' + o.surveyorName + ' · ' + o.platform + '</strong><span class="chip-pill">' + o.orderStatus + '</span></div>' +
      '<div style="font-size:13px;margin-top:4px"><b>' + o.productName + '</b> (Reserved: ₹' + o.reservedAmount + ')</div>' +
      '<div style="font-size:12px;color:var(--muted)">Deliver: ' + o.receiverName + ', ' + o.receiverMobile + ', ' + o.deliveryAddress + ' - ' + o.deliveryPincode + '</div>';
    const actions = document.createElement('div');
    actions.className = 'row';
    actions.style.marginTop = '8px';
    const openLink = document.createElement('a');
    openLink.className = 'btn-sm';
    openLink.href = o.productUrl;
    openLink.target = '_blank';
    openLink.rel = 'noopener noreferrer';
    openLink.textContent = '↗ Open Link';
    const manageBtn = document.createElement('button');
    manageBtn.className = 'btn-sm primary';
    manageBtn.textContent = 'Manage Order';
    manageBtn.onclick = () => openAdminOrderManageModal(o);
    actions.append(openLink, manageBtn);
    item.append(actions);
    list.append(item);
  });
}

function openAdminOrderManageModal(o) {
  openSheet('Manage ' + o.giftRequestId,
    '<div class="field"><label>Order Status</label><select id="admOrdStatus">' +
    ['APPROVED', 'ORDER_PLACED', 'SHIPPED', 'OUT_FOR_DELIVERY', 'DELIVERED', 'REJECTED'].map(s => '<option ' + (o.orderStatus === s ? 'selected' : '') + '>' + s + '</option>').join('') +
    '</select></div>' +
    '<div class="field"><label>External Order ID</label><input class="input" id="admExtId" value="' + (o.externalOrderId || '') + '"></div>' +
    '<div class="field"><label>Actual Paid Amount (₹)</label><input class="input" id="admPaidAmt" type="number" value="' + (o.actualPaidAmount || o.reservedAmount) + '"></div>' +
    '<div class="field"><label>Expected Delivery</label><input class="input" id="admEta" value="' + (o.expectedDelivery || '') + '" placeholder="28 Dec 2026"></div>' +
    '<div class="field"><label>Tracking URL</label><input class="input" id="admTrackUrl" value="' + (o.trackingUrl || '') + '"></div>' +
    '<div class="field"><label>Delivery OTP (Optional)</label><input class="input" id="admOtp" value="' + (o.deliveryOtp || '') + '"></div>' +
    '<div class="field"><label>Remarks</label><input class="input" id="admRemarks" value="' + (o.adminRemarks || '') + '"></div>' +
    '<button class="big-btn" id="admOrdSaveBtn" type="button">Save & Notify Surveyor</button>'
  );
  $('#admOrdSaveBtn').onclick = async () => {
    try {
      const res = await apiPost('/admin/order', {
        adminPin: session.adminPin,
        giftRequestId: o.giftRequestId,
        orderStatus: $('#admOrdStatus').value,
        externalOrderId: $('#admExtId').value.trim(),
        actualPaidAmount: $('#admPaidAmt').value,
        expectedDelivery: $('#admEta').value.trim(),
        trackingUrl: $('#admTrackUrl').value.trim(),
        deliveryOtp: $('#admOtp').value.trim(),
        adminRemarks: $('#admRemarks').value.trim()
      });
      if (!res.ok) throw new Error(res.error || 'Failed');
      adminData.orders = res.orders;
      renderAdminOrders();
      closeSheet();
      toast('Order updated & Surveyor notified!');
    } catch (e) { toast(e.message); }
  };
}

$('#adminRefreshBtn').onclick = loadAdminOverview;
$('#admAppControlBtn').onclick = () => {
  const cfg = adminData?.appConfig || currentAppConfig || {};
  openSheet('⚙ App Publish & APK Update',
    '<div class="field"><label>App Status (Apps Script Env Control)</label>' +
    '<select id="admAppPublished">' +
    '<option value="true"' + (cfg.published !== false ? ' selected' : '') + '>🟢 Published (Surveyors Active)</option>' +
    '<option value="false"' + (cfg.published === false ? ' selected' : '') + '>⏸ Unpublished / Paused (Surveyors Blocked)</option>' +
    '</select></div>' +
    '<div class="field"><label>Pause Message (when Unpublished)</label><input class="input" id="admUnpublishMsg" value="' + (cfg.unpublishMsg || 'App is paused by Admin.') + '"></div>' +
    '<div class="field"><label>Latest APK Version Code (Integer, e.g. 3)</label><input class="input" id="admVerCode" type="number" value="' + (cfg.latestVersionCode || 2) + '"></div>' +
    '<div class="field"><label>Latest APK Version Name (e.g. 2.2.0)</label><input class="input" id="admVerName" value="' + (cfg.latestVersionName || '2.1.0') + '"></div>' +
    '<div class="field"><label>Google Drive Share Link or Direct APK URL</label><input class="input" id="admApkUrl" placeholder="https://drive.google.com/file/d/.../view" value="' + (cfg.updateApkUrl || '') + '"></div>' +
    '<div class="field"><label>Update Release Notes</label><input class="input" id="admApkNotes" placeholder="Bug fixes & faster GPS" value="' + (cfg.updateNotes || '') + '"></div>' +
    '<label class="row" style="font-size:13px;margin:8px 0"><input type="checkbox" id="admSendUpdNotif" checked style="width:auto"> 🔔 Push Click-to-Update Notification to Surveyors</label>' +
    '<button class="big-btn" id="admSaveAppCfgBtn" type="button">Save App Control Settings</button>'
  );
  $('#admSaveAppCfgBtn').onclick = async () => {
    try {
      const res = await apiPost('/admin/app-config', {
        adminPin: session.adminPin,
        published: $('#admAppPublished').value === 'true',
        unpublishMsg: $('#admUnpublishMsg').value.trim(),
        latestVersionCode: Number($('#admVerCode').value || 2),
        latestVersionName: $('#admVerName').value.trim(),
        updateApkUrl: $('#admApkUrl').value.trim(),
        updateNotes: $('#admApkNotes').value.trim(),
        sendUpdateNotification: $('#admSendUpdNotif').checked
      });
      if (!res.ok) throw new Error(res.error || 'Failed');
      adminData = res;
      renderAdminOverview();
      closeSheet();
      toast('App publish & update settings saved!');
    } catch (e) { toast(e.message); }
  };
};
$('#admPollGmailBtn').onclick = async () => {
  try {
    const res = await apiPost('/admin/poll-emails', { adminPin: session.adminPin });
    toast('Gmail scanned: ' + (res.ordersUpdated || 0) + ' order(s) updated');
    loadAdminOverview();
  } catch (e) { toast(e.message); }
};
$('#admSendNotifBtn').onclick = () => {
  openSheet('📣 Send Notification',
    '<div class="field"><label>Target (ALL or Surveyor Name)</label><input class="input" id="ntfTarget" value="ALL"></div>' +
    '<div class="field"><label>Title</label><input class="input" id="ntfTitle" value="NelTech Update"></div>' +
    '<div class="field"><label>Message</label><textarea class="input" id="ntfMsg" rows="3"></textarea></div>' +
    '<button class="big-btn" id="ntfSendBtn" type="button">Send Notification</button>'
  );
  $('#ntfSendBtn').onclick = async () => {
    try {
      const res = await apiPost('/admin/notify', {
        adminPin: session.adminPin,
        targetUser: $('#ntfTarget').value.trim(),
        title: $('#ntfTitle').value.trim(),
        message: $('#ntfMsg').value.trim()
      });
      if (!res.ok) throw new Error(res.error || 'Failed');
      closeSheet();
      toast('Notification sent!');
    } catch (e) { toast(e.message); }
  };
};

/* ==================== BOTTOM SHEET HELPERS ==================== */

function openSheet(title, bodyHtml) {
  $('#sheetTitle').textContent = title;
  $('#sheetBody').innerHTML = bodyHtml;
  $('#sheetBackdrop').classList.add('open');
}
function closeSheet() { $('#sheetBackdrop').classList.remove('open'); }
$('#sheetCloseBtn').onclick = closeSheet;
$('#sheetBackdrop').onclick = e => { if (e.target === $('#sheetBackdrop')) closeSheet(); };

applyLanguage();
bootSession();
