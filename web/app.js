'use strict';
const $ = s => document.querySelector(s), $$ = s => [...document.querySelectorAll(s)];
const assetImages = window.ASSET_IMAGES || {};

// Embedded backend endpoint: Cloudflare Worker proxy (/api/survey) or Apps Script Web App (/exec)
const DEFAULT_CLOUDFLARE_URL = 'https://neltech-electric-pole-survey.neltech2021.workers.dev/api/survey';
const DEFAULT_APPS_SCRIPT_URL = '';
const SURVEY_TYPE = 'electric_pole';
const STORAGE = 'neltech-pole-surveys-v1';
const STORAGE_ENDPOINT = 'neltech-electric-pole-endpoint-v1';
const STORAGE_GIFT = 'neltech-electric-pole-gift-v1';
const STORAGE_SURVEYOR = 'neltech-electric-pole-surveyor-v1';
const STORAGE_ECPO_NUM = 'neltech-ecpo-seq-v1';
const SPREADSHEET_BASE_URL = 'https://docs.google.com/spreadsheets/d/189tQcG8aax78dRjsFhjVzHftUkYSn0N5wgCc4UVKMsU/edit';

const districts = ['Ariyalur','Chengalpattu','Chennai','Coimbatore','Cuddalore','Dharmapuri','Dindigul','Erode','Kallakurichi','Kancheepuram','Kanniyakumari','Karur','Krishnagiri','Madurai','Mayiladuthurai','Nagapattinam','Namakkal','Nilgiris','Perambalur','Pudukkottai','Ramanathapuram','Ranipet','Salem','Sivaganga','Tenkasi','Thanjavur','Theni','Thoothukudi','Tiruchirappalli','Tirunelveli','Tirupathur','Tiruppur','Tiruvallur','Tiruvannamalai','Tiruvarur','Vellore','Viluppuram','Virudhunagar'];
districts.forEach(d => { const o = document.createElement('option'); o.value = o.textContent = d; $('#district').append(o); });

const steps = [
  ['Basic details', 'அடிப்படை விவரங்கள்', 'மின்கம்பம் அமைந்துள்ள பகுதியின் விவரங்கள்.'],
  ['GPS location', 'GPS இடம்', 'Location capture அல்லது manual entry.'],
  ['Pole type', 'கம்பத்தின் வகை', 'படங்களின் உதவியுடன் கம்பத்தை வகைப்படுத்தவும்.'],
  ['Condition', 'கம்பத்தின் நிலை', 'பாதுகாப்பான தூரத்திலிருந்து கண்ணால் ஆய்வு செய்யவும்.'],
  ['Photos & notes', 'புகைப்படங்கள் மற்றும் குறிப்புகள்', 'விருப்பத்திற்கேற்ப photo evidence மற்றும் குறிப்புகளைச் சேர்க்கவும்.'],
  ['Review', 'Survey சரிபார்ப்பு', 'எந்தக் கேள்வியும் கட்டாயமில்லை.']
];
const poleTypes = [['concrete','Concrete Pole','கான்கிரீட் கம்பம்'],['steel','Steel Pole','எஃகு கம்பம்'],['lattice','Lattice Pole','குறுக்கு கட்டமைப்புக் கம்பம்'],['wood','Wooden Pole','மரக்கம்பம்']];
const conditions = [['good','Good Condition','நல்ல நிலை'],['crack','Cracked / Damaged','விரிசல் / சேதம்'],['tilted','Tilted Pole','சாய்ந்த கம்பம்'],['critical','Critical Condition','அவசர ஆய்வு தேவை']];
const purposes = [['distribution','⚡ மின்விநியோகம்'],['street','💡 தெருவிளக்கு'],['transformer','Transformer support'],['telecom','Telecom / Internet'],['unused','பயன்பாட்டில் இல்லை'],['unknown','தெரியவில்லை']];
const questions = [
  ['streetLight','தெருவிளக்கு உள்ளதா?','Street light present'],
  ['lightWorking','தெருவிளக்கு வேலை செய்கிறதா?','Street light working'],
  ['cracks','கம்பத்தில் விரிசல் உள்ளதா?','Visible cracks'],
  ['rust','துருப்பிடித்துள்ளதா?','Visible rust'],
  ['tilt','கம்பம் சாய்ந்துள்ளதா?','Pole leaning'],
  ['branches','மரக்கிளைகள் இடையூறு செய்கிறதா?','Tree branch obstruction'],
  ['baseDamage','அடிப்பகுதி சேதமடைந்துள்ளதா?','Base damage'],
  ['replace','கம்பத்தை மாற்ற வேண்டுமா?','Replacement assessment']
];
const photos = [['full','முழு கம்பம்','Full pole'],['number','கம்ப எண்','Pole number'],['base','அடிப்பகுதி','Base condition'],['damage','சேதப் பகுதி','Damage']];
const fieldGroups = [
  ['Basic details', [['surveyor','Surveyor'],['district','District'],['localBody','Local body'],['taluk','Taluk'],['ward','Ward'],['street','Street'],['area','Area'],['village','Village'],['pincode','Pincode'],['landmark','Landmark'],['poleId','Pole Name / ID'],['noPoleId','No ID marked'],['poleNumberPresent','ID present']]],
  ['GPS location', [['lat','Latitude'],['lng','Longitude'],['accuracy','GPS accuracy'],['locationSource','Source']]],
  ['Pole type & purpose', [['poleType','Pole type'],['purpose','Purpose'],['height','Height (m)'],['installation','Installation date']]],
  ['Condition', [['condition','Current condition'], ...questions.map(q => [q[0], q[2]]), ['lastInspection','Last inspection'],['maintenance','Maintenance']]],
  ['Photos & notes', [...photos.map(p => ['photo_' + p[0], p[2]]), ['notes','Notes']]]
];
const keys = fieldGroups.flatMap(g => g[1].map(x => x[0]));

let state = {}, step = 0, record = null, lastSaved = null, toastTimer, isSubmitting = false;

function isAppsScriptEnv() {
  return typeof google !== 'undefined' && google.script && google.script.run;
}

function getEndpointUrl() {
  const custom = (localStorage.getItem(STORAGE_ENDPOINT) || '').trim();
  if (custom) return custom;
  if (DEFAULT_APPS_SCRIPT_URL) return DEFAULT_APPS_SCRIPT_URL;
  if (location.protocol.startsWith('http') && !location.hostname.endsWith('github.io') && location.hostname !== 'localhost' && location.hostname !== '127.0.0.1') {
    return '/api/survey';
  }
  return DEFAULT_CLOUDFLARE_URL;
}

function readRecords() {
  try { return JSON.parse(localStorage.getItem(STORAGE) || '[]'); } catch { return []; }
}

function writeRecordsSafe(records) {
  try {
    localStorage.setItem(STORAGE, JSON.stringify(records));
    return true;
  } catch {
    // Strip heavy base64 data only from already-synced records if localStorage quota is tight
    const trimmed = records.map(r => {
      if (!r.synced) return r;
      const cleanAnswers = { ...r.answers };
      photos.forEach(([k]) => {
        const p = cleanAnswers['photo_' + k];
        if (p && p.driveUrl) {
          cleanAnswers['photo_' + k] = { driveUrl: p.driveUrl, driveFileId: p.driveFileId, capturedAt: p.capturedAt, lat: p.lat, lng: p.lng, uploaded: true };
        }
      });
      return { ...r, answers: cleanAnswers };
    });
    try {
      localStorage.setItem(STORAGE, JSON.stringify(trimmed));
      return true;
    } catch {
      return false;
    }
  }
}

function saveRecord(status, extra = {}) {
  const now = new Date().toISOString();
  const id = record?.id || 'EP-' + Date.now().toString(36).toUpperCase() + '-' + Math.random().toString(36).slice(2, 5).toUpperCase();
  const rec = {
    id,
    surveyType: SURVEY_TYPE,
    createdAt: record?.createdAt || now,
    updatedAt: now,
    status,
    synced: extra.synced ?? (record?.synced || false),
    rowNumber: extra.rowNumber ?? record?.rowNumber ?? null,
    folderUrl: extra.folderUrl ?? record?.folderUrl ?? '',
    sheetRowUrl: extra.sheetRowUrl ?? record?.sheetRowUrl ?? '',
    qrData: extra.qrData ?? record?.qrData ?? '',
    answers: JSON.parse(JSON.stringify(state)),
    step,
    schemaVersion: 2
  };
  const records = readRecords().filter(r => r.id !== id);
  records.unshift(rec);
  const ok = writeRecordsSafe(records);
  record = rec;
  lastSaved = rec;
  updateRecordBadge();
  if (!ok) toast('Local storage full. Export JSON or check Google Sheet.');
  return rec;
}

function updateRecordBadge() {
  if (!record) {
    $('#recordLabel').textContent = 'New survey';
    return;
  }
  const syncLabel = record.synced ? ' · Synced' : (record.status === 'submitted' ? ' · Pending Sync' : '');
  $('#recordLabel').textContent = record.id + ' · ' + record.status + syncLabel;
}

function updateSyncBadge() {
  const badge = $('#syncBadge');
  if (isAppsScriptEnv()) {
    badge.className = 'pill';
    badge.innerHTML = '<span class="dot"></span> Apps Script Direct';
    return;
  }
  const pendingCount = readRecords().filter(r => r.status === 'submitted' && !r.synced).length;
  if (pendingCount > 0) {
    badge.className = 'pill warn';
    badge.innerHTML = '<span class="dot"></span> ' + pendingCount + ' Pending Sync';
  } else {
    badge.className = 'pill';
    badge.innerHTML = '<span class="dot"></span> Sheet + Drive Ready';
  }
}

function toast(msg) {
  $('#toast').textContent = msg;
  $('#toast').classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => $('#toast').classList.remove('show'), 3800);
}

function setValue(key, value) {
  if (value === '' || value === false || value == null || Array.isArray(value) && !value.length) delete state[key];
  else state[key] = value;
  if (key === 'surveyor') {
    if (value) localStorage.setItem(STORAGE_SURVEYOR, String(value).trim());
    else localStorage.removeItem(STORAGE_SURVEYOR);
    renderGiftWalletButton();
  }
  renderState();
}

function getActiveSurveyor() {
  return (state.surveyor || localStorage.getItem(STORAGE_SURVEYOR) || 'Surveyor').trim() || 'Surveyor';
}

function readGiftStore() {
  try { return JSON.parse(localStorage.getItem(STORAGE_GIFT) || '{}'); } catch { return {}; }
}

function writeGiftStore(store) {
  try { localStorage.setItem(STORAGE_GIFT, JSON.stringify(store)); } catch {}
}

function getLocalGiftSummary(surveyor) {
  const store = readGiftStore();
  const s = store[surveyor] || { totalEarned: 0, totalRedeemed: 0, balance: 0, recent: [] };
  return { ...s, canOrder: (s.balance || 0) >= 100 };
}

function updateLocalGiftCache(surveyor, patch) {
  const store = readGiftStore();
  store[surveyor] = {
    totalEarned: Number(patch.totalEarned || 0),
    totalRedeemed: Number(patch.totalRedeemed || 0),
    balance: Number(patch.balance || 0),
    recent: Array.isArray(patch.recent) ? patch.recent : (store[surveyor]?.recent || [])
  };
  writeGiftStore(store);
  renderGiftWalletButton();
}

function renderGiftWalletButton() {
  const s = getLocalGiftSummary(getActiveSurveyor());
  const btn = $('#giftWalletBtn');
  if (btn) btn.textContent = '🎁 ₹' + Number(s.balance || 0).toFixed(2);
}

function toggle(key, value, multi = false) {
  if (multi) {
    const a = Array.isArray(state[key]) ? state[key] : [];
    setValue(key, a.includes(value) ? a.filter(x => x !== value) : value === 'unknown' ? ['unknown'] : [...a.filter(x => x !== 'unknown'), value]);
  } else {
    setValue(key, state[key] === value ? '' : value);
  }
}

function makeChip(parent, key, value, label, multi = false) {
  const b = document.createElement('button');
  b.type = 'button';
  b.className = 'chip';
  b.dataset.key = key;
  b.dataset.value = value;
  b.dataset.multi = multi ? 'true' : 'false';
  b.setAttribute('aria-pressed', 'false');
  b.textContent = label;
  b.addEventListener('click', () => toggle(key, value, multi));
  parent.append(b);
}

function makeQuestion(parent, key, title, subtitle, options = [['yes','ஆம்'],['no','இல்லை'],['unknown','தெரியவில்லை'],['na','பொருந்தாது']]) {
  const wrapper = parent.classList.contains('qrow') ? parent : document.createElement('div');
  wrapper.className = 'qrow';
  const label = document.createElement('div');
  label.className = 'label';
  label.textContent = title;
  const small = document.createElement('small');
  small.textContent = subtitle;
  label.append(small);
  wrapper.append(label);
  const chips = document.createElement('div');
  chips.className = 'chips';
  options.forEach(o => makeChip(chips, key, o[0], o[1]));
  wrapper.append(chips);
  if (wrapper !== parent) parent.append(wrapper);
}

function makeCard(parent, key, item) {
  const [val, en, ta] = item, b = document.createElement('button');
  b.type = 'button';
  b.className = 'choice';
  b.dataset.key = key;
  b.dataset.value = val;
  b.setAttribute('aria-pressed', 'false');
  const img = document.createElement('img');
  img.className = 'choice-img';
  img.alt = en;
  if (assetImages[val]) {
    img.src = assetImages[val];
    b.append(img);
  } else {
    const placeholder = document.createElement('div');
    placeholder.className = 'choice-img';
    placeholder.style.cssText = 'display:grid;place-items:center;font-size:42px;background:linear-gradient(150deg,#e2eee9,#eff4ed)';
    placeholder.textContent = key === 'condition' ? (val === 'good' ? '✓' : '⚠') : '⚡';
    b.append(placeholder);
  }
  const text = document.createElement('div');
  text.className = 'choice-txt';
  const wrapper = document.createElement('div'), strong = document.createElement('strong'), small = document.createElement('small'), radio = document.createElement('span');
  strong.textContent = en;
  small.textContent = ta;
  wrapper.append(strong, small);
  radio.className = 'radio';
  radio.textContent = '✓';
  radio.setAttribute('aria-hidden', 'true');
  text.append(wrapper, radio);
  b.append(text);
  b.onclick = () => toggle(key, val);
  parent.append(b);
}

poleTypes.forEach(t => makeCard($('#poleChoices'), 'poleType', t));
poleTypes.forEach(t => makeCard($('#quickPoleChoices'), 'poleType', t));
conditions.forEach(c => makeCard($('#conditionChoices'), 'condition', c));
[['other','வேறு வகை'],['unknown','தெரியவில்லை']].forEach(x => makeChip($('#otherType'), 'poleType', ...x));
[['unknown','தெரியவில்லை'],['na','பொருந்தாது']].forEach(x => makeChip($('#otherCondition'), 'condition', ...x));
purposes.forEach(x => makeChip($('#purposeChoices'), 'purpose', ...x, true));
makeQuestion($('#poleNumberQuestion'), 'poleNumberPresent', 'அடையாள எண் உள்ளதா?', 'Pole number present');
questions.forEach(q => makeQuestion($('#questions'), q[0], q[1], q[2], q[0] === 'replace' ? [['yes','ஆம்'],['no','இல்லை'],['expert','Expert review'],['unknown','தெரியவில்லை'],['na','பொருந்தாது']] : undefined));

photos.forEach(([key, ta, en]) => {
  const div = document.createElement('div');
  div.className = 'photo';
  div.dataset.photo = key;
  div.innerHTML = '<img alt=""><span aria-hidden="true">▣</span><label for="photo_' + key + '">' + ta + '</label><small>' + en + ' · Tap to add</small><input type="file" accept="image/*" capture="environment" id="photo_' + key + '"><button class="remove" type="button">Remove photo</button>';
  $('#photos').append(div);
  div.querySelector('input').addEventListener('change', async e => {
    const f = e.target.files[0];
    if (!f) return;
    try {
      const img = await createImageBitmap(f), canvas = document.createElement('canvas'), scale = Math.min(1, 900 / Math.max(img.width, img.height));
      canvas.width = Math.max(1, Math.round(img.width * scale));
      canvas.height = Math.max(1, Math.round(img.height * scale));
      canvas.getContext('2d').drawImage(img, 0, 0, canvas.width, canvas.height);
      const data = canvas.toDataURL('image/jpeg', .72);
      img.close();
      setValue('photo_' + key, { data, capturedAt: new Date().toISOString(), lat: state.lat || null, lng: state.lng || null, uploaded: false });
      toast('Photo added');
    } catch {
      toast('Unable to open this image. Try a JPG or PNG.');
    } finally {
      e.target.value = '';
    }
  });
  div.querySelector('.remove').onclick = () => setValue('photo_' + key, null);
});

$$('[data-field]').forEach(el => {
  el.addEventListener('input', () => {
    const val = el.type === 'checkbox' ? el.checked : el.value;
    if (el.dataset.field === 'noPoleId' && val) { delete state.poleId; state.poleNumberPresent = 'no'; }
    if (el.dataset.field === 'poleId' && val) { delete state.noPoleId; state.poleNumberPresent = 'yes'; }
    if (['lat', 'lng'].includes(el.dataset.field)) { state.locationSource = 'Manual'; delete state.accuracy; }
    setValue(el.dataset.field, val);
  });
});
$$('[data-clear]').forEach(b => b.onclick = () => setValue(b.dataset.clear, ''));

function renderNav() {
  const nav = $('#nav');
  nav.replaceChildren();
  steps.forEach((s, i) => {
    const b = document.createElement('button');
    b.className = 'step' + (i === step ? ' active' : '');
    if (i === step) b.setAttribute('aria-current', 'step');
    b.setAttribute('aria-label', s[0]);
    b.innerHTML = '<span class="num">' + (i + 1) + '</span><span class="nav-text">' + s[0] + '<small>' + s[1] + '</small></span>';
    b.onclick = () => showStep(i);
    nav.append(b);
  });
}

function hasAnswer(k) {
  return state[k] !== undefined && state[k] !== null && state[k] !== '' && (!Array.isArray(state[k]) || state[k].length > 0);
}

function renderState() {
  const n = keys.filter(hasAnswer).length, p = Math.round(100 * n / keys.length);
  $$('.answerCount').forEach(e => e.textContent = n + ' / ' + keys.length + ' answered');
  $$('.pct').forEach(e => e.textContent = p + '%');
  $$('.progressBar').forEach(e => e.style.width = p + '%');
  $$('[data-field]').forEach(el => {
    const v = state[el.dataset.field];
    if (el.type === 'checkbox') el.checked = !!v;
    else if (el !== document.activeElement && el.value !== (v || '')) el.value = v || '';
  });
  $$('[data-key]').forEach(b => {
    const val = state[b.dataset.key];
    b.setAttribute('aria-pressed', Array.isArray(val) ? val.includes(b.dataset.value) : val === b.dataset.value);
  });
  $$('[data-photo]').forEach(div => {
    const v = state['photo_' + div.dataset.photo];
    div.classList.toggle('has-image', !!v);
    if (v && v.data) div.querySelector('img').src = v.data;
    else div.querySelector('img').removeAttribute('src');
  });
  $('#criticalWarning').style.display = state.condition === 'critical' ? 'block' : 'none';
  renderLocationSummary();
  if (step === 5) renderSummary();
}

function valText(k) {
  const v = state[k];
  if (!hasAnswer(k)) return 'Not answered';
  if (k.startsWith('photo_')) return v.driveUrl ? 'Uploaded to Drive' : 'Photo attached';
  if (v === true) return 'ஆம்';
  const lookup = Object.fromEntries([...poleTypes, ...conditions, ...purposes].map(a => [a[0], a[1]]));
  Object.assign(lookup, { yes: 'ஆம்', no: 'இல்லை', unknown: 'தெரியவில்லை', na: 'பொருந்தாது', expert: 'Expert review' });
  if (Array.isArray(v)) return v.map(x => lookup[x] || x).join(', ');
  return lookup[v] || String(v);
}

function renderSummary() {
  const summary = $('#summary');
  summary.replaceChildren();
  fieldGroups.forEach((g, i) => {
    const box = document.createElement('div');
    box.className = 'summary-section';
    const title = document.createElement('div');
    title.className = 'summary-title';
    title.textContent = g[0];
    const edit = document.createElement('button');
    edit.className = 'edit';
    edit.textContent = 'Edit';
    edit.onclick = () => showStep(i);
    title.append(edit);
    const body = document.createElement('div');
    body.className = 'summary-body';
    g[1].forEach(([k, name]) => {
      const item = document.createElement('div');
      item.className = 'item';
      const a = document.createElement('span'), b = document.createElement('strong');
      a.textContent = name;
      b.textContent = valText(k);
      if (!hasAnswer(k)) b.className = 'empty';
      item.append(a, b);
      body.append(item);
    });
    box.append(title, body);
    summary.append(box);
  });
}

function showStep(i, scroll = true) {
  step = Math.min(5, Math.max(0, i));
  $('#success').style.display = 'none';
  $('#formArea').classList.remove('hide');
  $('#footer').classList.remove('hide');
  $$('.section').forEach(s => s.classList.toggle('active', Number(s.dataset.step) === step));
  $('#pageTitle').textContent = steps[step][1];
  $('#pageDesc').textContent = steps[step][2];
  $('#mobileStep').textContent = 'Section ' + (step + 1) + ' of ' + steps.length;
  $('#prevBtn').disabled = step === 0;
  $('#nextBtn').textContent = step === 5 ? (isSubmitting ? 'Saving…' : 'Submit survey') : 'Next →';
  $('#skipBtn').textContent = step === 5 ? 'Review' : 'Skip →';
  $('#skipBtn').disabled = step === 5;
  renderNav();
  renderState();
  updateSyncBadge();
  if (scroll) window.scrollTo({ top: 0, behavior: 'smooth' });
}

async function sendToBackend(payload) {
  if (isAppsScriptEnv()) {
    return new Promise((resolve, reject) => {
      google.script.run
        .withSuccessHandler(res => {
          if (res && res.ok) resolve(res);
          else reject(new Error((res && res.error) || 'Apps Script returned an error'));
        })
        .withFailureHandler(err => reject(new Error(err && err.message ? err.message : String(err))))
        .saveSurvey(payload);
    });
  }
  const url = getEndpointUrl();
  if (!url) throw new Error('Apps Script URL not configured');
  const res = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'text/plain;charset=utf-8' },
    body: JSON.stringify(payload)
  });
  const text = await res.text();
  let json;
  try { json = JSON.parse(text); } catch { throw new Error('Invalid server response: ' + text.slice(0, 120)); }
  if (!res.ok || !json.ok) throw new Error(json.error || ('HTTP ' + res.status));
  return json;
}

function applyBackendResult(rec, res) {
  if (res.poleId && !state.noPoleId) {
    state.poleId = res.poleId;
    bumpLocalEcpo(res.poleId);
  } else if (state.poleId) {
    bumpLocalEcpo(state.poleId);
  }
  photos.forEach(([k]) => {
    const photoObj = state['photo_' + k];
    if (photoObj && res.photoUrls && res.photoUrls[k]) {
      photoObj.driveUrl = res.photoUrls[k];
      photoObj.driveFileId = res.photoFileIds ? res.photoFileIds[k] : photoObj.driveFileId;
      photoObj.uploaded = true;
    }
  });
  return saveRecord('submitted', {
    synced: true,
    rowNumber: res.rowNumber,
    folderUrl: res.folderUrl || '',
    sheetRowUrl: res.sheetRowUrl || '',
    qrData: res.qrData || ''
  });
}

async function submit() {
  if (isSubmitting) return;
  isSubmitting = true;
  $('#submitReview').disabled = true;
  $('#submitReview').textContent = 'Saving to Google Sheet…';
  $('#nextBtn').disabled = true;
  $('#nextBtn').textContent = 'Saving…';
  if ($('#quickSubmitBtn')) $('#quickSubmitBtn').disabled = true;

  if (!state.poleId && !state.noPoleId) {
    const next = await fetchNextPoleId();
    state.poleId = next.poleId;
    state.poleNumberPresent = state.poleNumberPresent || 'yes';
  }
  if (state.poleId) bumpLocalEcpo(state.poleId);

  const rec = saveRecord('submitted', { synced: false });
  const surveyor = getActiveSurveyor();
  const payload = {
    surveyType: SURVEY_TYPE,
    surveyor,
    id: rec.id,
    createdAt: rec.createdAt,
    updatedAt: rec.updatedAt,
    status: 'submitted',
    answers: rec.answers
  };

  try {
    const res = await sendToBackend(payload);
    const syncedRec = applyBackendResult(rec, res);
    if (res.giftBalance !== undefined) {
      const prev = getLocalGiftSummary(surveyor);
      const recent = [...(prev.recent || [])];
      if (res.giftAwarded > 0) {
        recent.unshift({ entryType: 'Gift', surveyId: rec.id, amount: res.giftAwarded, timestamp: new Date().toISOString() });
      }
      updateLocalGiftCache(surveyor, {
        totalEarned: res.totalEarned ?? prev.totalEarned,
        totalRedeemed: res.totalRedeemed ?? prev.totalRedeemed,
        balance: res.giftBalance,
        recent: recent.slice(0, 12)
      });
    }
    showSuccessScreen(syncedRec, true, null, res);
  } catch (err) {
    console.warn('Sync failed, kept offline:', err);
    showSuccessScreen(rec, false, err.message);
    toast('Saved locally (Pending Sync): ' + err.message);
  } finally {
    isSubmitting = false;
    $('#submitReview').disabled = false;
    $('#submitReview').textContent = 'Submit survey';
    $('#nextBtn').disabled = false;
    $('#nextBtn').textContent = step === 5 ? 'Submit survey' : 'Next →';
    if ($('#quickSubmitBtn')) $('#quickSubmitBtn').disabled = false;
    updateSyncBadge();
  }
}

function showSuccessScreen(rec, synced, errMsg, res = null) {
  $('#successId').textContent = rec.id;
  $('#successPoleBadge').textContent = rec.answers?.poleId || 'No Pole ID';
  const sheetUrl = (res && res.sheetRowUrl) || rec.sheetRowUrl || SPREADSHEET_BASE_URL;
  $('#openSheetLink').href = sheetUrl;
  const giftBadge = $('#successGiftBadge');
  if (synced) {
    $('#successTitle').textContent = 'Saved to Google Sheet & Drive';
    $('#successMsg').textContent = 'Electric Pole survey விவரங்கள் Google Spreadsheet-லும் புகைப்படங்கள் Google Drive-லும் சேமிக்கப்பட்டன.';
    if (rec.rowNumber) {
      $('#successRowBadge').textContent = 'Sheet Row #' + rec.rowNumber;
      $('#successRowBadge').classList.remove('hide');
    } else {
      $('#successRowBadge').classList.add('hide');
    }
    if (res && res.giftAwarded > 0) {
      giftBadge.textContent = '🎁 Gift +₹' + Number(res.giftAwarded).toFixed(2) + ' (Bal: ₹' + Number(res.giftBalance || 0).toFixed(2) + ')';
      giftBadge.classList.remove('hide');
    } else if (res && res.giftBalance !== undefined) {
      giftBadge.textContent = '🎁 Gift Bal: ₹' + Number(res.giftBalance || 0).toFixed(2);
      giftBadge.classList.remove('hide');
    } else {
      giftBadge.classList.add('hide');
    }
    if (rec.folderUrl) {
      $('#openDriveFolder').href = rec.folderUrl;
      $('#openDriveFolder').classList.remove('hide');
    } else {
      $('#openDriveFolder').classList.add('hide');
    }
  } else {
    $('#successTitle').textContent = 'Saved locally (Pending Sync)';
    $('#successMsg').textContent = 'இப்போது இணைப்பு கிடைக்கவில்லை (' + (errMsg || 'Offline') + '). சாதனத்தில் சேமிக்கப்பட்டது; Sync செய்யும்போது Sheet Row QR & Gift ₹0.20–₹1.00 கிடைக்கும்.';
    $('#successRowBadge').classList.add('hide');
    giftBadge.classList.add('hide');
    $('#openDriveFolder').classList.add('hide');
  }
  renderSuccessQr(rec, res);
  $('#formArea').classList.add('hide');
  $('#footer').classList.add('hide');
  $('#success').style.display = 'block';
  window.scrollTo({ top: 0, behavior: 'smooth' });
}

$('#prevBtn').onclick = () => showStep(step - 1);
$('#skipBtn').onclick = () => showStep(step + 1);
$('#nextBtn').onclick = () => step === 5 ? submit() : showStep(step + 1);
$('#draftBtn').onclick = () => { if (saveRecord('draft')) toast('Draft saved on this device'); };
$('#submitReview').onclick = submit;

function exportJSON(rec) {
  const data = rec || { id: record?.id || null, surveyType: SURVEY_TYPE, updatedAt: new Date().toISOString(), status: 'draft', answers: { ...state }, schemaVersion: 2 };
  const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
  const url = URL.createObjectURL(blob), a = document.createElement('a');
  a.href = url;
  a.download = (data.id || 'electric-pole-survey') + '.json';
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  toast('JSON export prepared');
}
$('#exportDraft').onclick = () => exportJSON();
$('#exportSaved').onclick = () => exportJSON(lastSaved);
$('#editSaved').onclick = () => showStep(0);
$('#newSurvey').onclick = async () => {
  const keepSurveyor = state.surveyor || localStorage.getItem(STORAGE_SURVEYOR) || '';
  const next = await fetchNextPoleId();
  state = keepSurveyor ? { surveyor: keepSurveyor, poleId: next.poleId, poleNumberPresent: 'yes' } : { poleId: next.poleId, poleNumberPresent: 'yes' };
  record = null;
  lastSaved = null;
  updateNextPolePreview(next.poleId);
  updateRecordBadge();
  $('#gpsStatus').textContent = 'GPS கிடைக்காவிட்டாலும் தொடரலாம்.';
  if ($('#quickSurveyStatus')) $('#quickSurveyStatus').textContent = 'Click to auto-capture GPS, fill Street / Area / Village / Pincode / District & increment Pole ID';
  if ($('#quickGpsInline')) $('#quickGpsInline').textContent = '';
  resetNearbyBanner();
  document.activeElement?.blur();
  showStep(0);
};

function parseEcpoNumber(val) {
  const m = String(val || '').trim().match(/^ecpo-(\d+)$/i);
  return m ? Number(m[1]) : 0;
}

function getLocalMaxEcpo() {
  let maxNum = Number(localStorage.getItem(STORAGE_ECPO_NUM) || 0);
  readRecords().forEach(r => {
    const n = parseEcpoNumber(r?.answers?.poleId);
    if (n > maxNum) maxNum = n;
  });
  return maxNum;
}

function bumpLocalEcpo(poleId) {
  const n = parseEcpoNumber(poleId);
  if (n > Number(localStorage.getItem(STORAGE_ECPO_NUM) || 0)) {
    localStorage.setItem(STORAGE_ECPO_NUM, String(n));
  }
}

async function fetchNextPoleId() {
  let nextNum = getLocalMaxEcpo() + 1;
  try {
    if (isAppsScriptEnv()) {
      const r = await new Promise((resolve, reject) => {
        google.script.run.withSuccessHandler(resolve).withFailureHandler(reject).getNextPoleNumber();
      });
      if (r && r.nextNumber) nextNum = Math.max(nextNum, Number(r.nextNumber));
    } else {
      const base = getEndpointUrl();
      const url = base.includes('/api/survey') ? base.replace('/api/survey', '/api/next-pole') : (base + (base.includes('?') ? '&' : '?') + 'action=nextPoleNumber');
      const r = await fetch(url);
      const j = await r.json();
      if (r.ok && j.ok && j.nextNumber) nextNum = Math.max(nextNum, Number(j.nextNumber));
    }
  } catch {}
  return { number: nextNum, poleId: 'ecpo-' + nextNum };
}

function updateNextPolePreview(customCode) {
  const el = $('#nextPolePreview');
  if (el) el.textContent = customCode || ('ecpo-' + (getLocalMaxEcpo() + 1));
}

function matchDistrictName(rawDistrict) {
  const clean = String(rawDistrict || '').replace(/\s+district$/i, '').trim();
  if (!clean) return '';
  const found = districts.find(d => d.toLowerCase() === clean.toLowerCase() || clean.toLowerCase().includes(d.toLowerCase()));
  if (found) return found;
  // Ensure custom district/city is selectable if not in TN 38 list
  const sel = $('#district');
  if (sel && ![...sel.options].some(o => o.value === clean)) {
    const o = document.createElement('option');
    o.value = o.textContent = clean;
    sel.append(o);
  }
  return clean;
}

async function reverseGeocodeAndFill(lat, lng) {
  const url = 'https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=' + encodeURIComponent(lat) + '&lon=' + encodeURIComponent(lng) + '&addressdetails=1';
  const res = await fetch(url, { headers: { 'Accept': 'application/json' } });
  if (!res.ok) throw new Error('Geocoder HTTP ' + res.status);
  const data = await res.json();
  const addr = data.address || {};
  const street = addr.road || addr.pedestrian || addr.residential || addr.hamlet || addr.suburb || '';
  const area = addr.neighbourhood || addr.suburb || addr.quarter || addr.city_district || '';
  const village = addr.village || addr.town || addr.city || addr.municipality || addr.county || '';
  const pincode = addr.postcode || '';
  const district = matchDistrictName(addr.state_district || addr.county || addr.city || '');
  if (street) state.street = street;
  if (area) state.area = area;
  if (village) state.village = village;
  if (pincode) state.pincode = pincode;
  if (district) state.district = district;
  renderState();
  return { street, area, village, pincode, district };
}

function haversineMeters(lat1, lng1, lat2, lng2) {
  const R = 6371000;
  const toRad = d => (d * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1), dLng = toRad(lng2 - lng1);
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) ** 2;
  return 2 * R * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

function renderLocationSummary() {
  const locEl = $('#nearbyLocSummary');
  const addrEl = $('#nearbyAddrSummary');
  if (locEl) {
    if (hasAnswer('lat') && hasAnswer('lng')) {
      const accTxt = state.accuracy ? (' · ±' + state.accuracy + 'm') : '';
      locEl.textContent = '📍 GPS: ' + state.lat + ', ' + state.lng + accTxt + (state.locationSource ? (' (' + state.locationSource + ')') : '');
    } else {
      locEl.textContent = '📍 GPS: Not captured yet';
    }
  }
  if (addrEl) {
    const parts = [state.street, state.area, state.village, state.pincode, state.district].filter(Boolean);
    addrEl.textContent = '🏠 Address: ' + (parts.length ? parts.join(', ') : 'Capture Quick Survey / GPS or type fields');
  }
}

function resetNearbyBanner() {
  const b = $('#nearbyStatusBanner');
  const list = $('#nearbyMatchesList');
  if (b) {
    b.className = 'safety info';
    b.style.display = 'block';
    b.textContent = 'Capture GPS or enter coordinates to check if another pole was already surveyed within 10 meters.';
  }
  if (list) list.replaceChildren();
  renderLocationSummary();
}

function renderNearbyCheckResult(res) {
  const b = $('#nearbyStatusBanner');
  const list = $('#nearbyMatchesList');
  if (!b || !list) return;
  list.replaceChildren();
  const matches = res.matches || [];
  const totalTxt = 'Total surveys: ' + (res.totalSurveys ?? readRecords().length) + (res.offlineOnly ? ' (Offline local check)' : ' (Sheet + Local)');
  if (matches.length > 0) {
    b.className = 'safety critical';
    b.style.display = 'block';
    b.textContent = '⚠ Already Surveyed within 10m! Found ' + matches.length + ' existing pole survey(s) near this location. ' + totalTxt;
    matches.forEach(m => {
      const row = document.createElement('div');
      row.className = 'history-entry';
      row.style.marginBottom = '0';
      const left = document.createElement('div');
      const title = document.createElement('strong');
      title.textContent = (m.poleId || m.surveyId || 'Pole') + ' • ' + m.distanceMeters + 'm away';
      const meta = document.createElement('small');
      const addr = [m.street, m.area, m.village, m.pincode, m.district].filter(Boolean).join(', ');
      meta.textContent = 'Surveyor: ' + (m.surveyor || 'Surveyor') + (m.poleType ? (' · ' + m.poleType) : '') + (addr ? (' · ' + addr) : '') + (m.updatedAt ? (' · ' + new Date(m.updatedAt).toLocaleString()) : '');
      left.append(title, meta);
      row.append(left);
      if (m.sheetRowUrl) {
        const a = document.createElement('a');
        a.className = 'btn secondary';
        a.style.minHeight = '36px';
        a.style.padding = '6px 10px';
        a.style.fontSize = '11px';
        a.href = m.sheetRowUrl;
        a.target = '_blank';
        a.rel = 'noopener noreferrer';
        a.textContent = '↗ Sheet #' + (m.rowNumber || '');
        row.append(a);
      }
      list.append(row);
    });
  } else {
    b.className = 'safety info';
    b.style.display = 'block';
    b.textContent = '✅ Clear — No existing pole survey found within 10 meters. ' + totalTxt;
  }
}

async function checkNearbyPoles(latArg, lngArg, radiusMeters = 10) {
  const lat = Number(latArg ?? state.lat);
  const lng = Number(lngArg ?? state.lng);
  if (!Number.isFinite(lat) || !Number.isFinite(lng) || Math.abs(lat) > 90 || Math.abs(lng) > 180) {
    toast('Capture GPS or enter valid Latitude/Longitude first.');
    return null;
  }
  renderLocationSummary();
  const b = $('#nearbyStatusBanner');
  if (b) {
    b.className = 'safety info';
    b.style.display = 'block';
    b.textContent = '🔍 Checking existing pole surveys within ' + radiusMeters + 'm…';
  }

  const localRecs = readRecords();
  const excludeId = record?.id || '';
  const localMatches = [];
  localRecs.forEach(r => {
    if (!r || !r.answers || (excludeId && r.id === excludeId)) return;
    const rLat = Number(r.answers.lat), rLng = Number(r.answers.lng);
    if (!Number.isFinite(rLat) || !Number.isFinite(rLng)) return;
    const d = haversineMeters(lat, lng, rLat, rLng);
    if (d <= radiusMeters) {
      localMatches.push({
        surveyId: r.id,
        poleId: r.answers.poleId || '',
        surveyor: r.answers.surveyor || 'Surveyor',
        distanceMeters: Math.round(d * 10) / 10,
        poleType: r.answers.poleType || '',
        condition: r.answers.condition || '',
        street: r.answers.street || '',
        area: r.answers.area || '',
        village: r.answers.village || '',
        pincode: r.answers.pincode || '',
        district: r.answers.district || '',
        updatedAt: r.updatedAt || '',
        rowNumber: r.rowNumber || null,
        sheetRowUrl: r.sheetRowUrl || ''
      });
    }
  });

  let remote = null;
  try {
    if (isAppsScriptEnv()) {
      remote = await new Promise((resolve, reject) => {
        google.script.run.withSuccessHandler(resolve).withFailureHandler(reject).getNearbyPoles(lat, lng, radiusMeters, excludeId);
      });
    } else {
      const base = getEndpointUrl();
      const q = 'lat=' + encodeURIComponent(lat) + '&lng=' + encodeURIComponent(lng) + '&radius=' + encodeURIComponent(radiusMeters) + '&excludeId=' + encodeURIComponent(excludeId);
      const url = base.includes('/api/survey') ? base.replace('/api/survey', '/api/nearby-poles?' + q) : (base + (base.includes('?') ? '&' : '?') + 'action=nearbyPoles&' + q);
      const res = await fetch(url);
      remote = await res.json();
      if (!res.ok || !remote.ok) remote = null;
    }
  } catch { remote = null; }

  const byId = new Map();
  (remote?.matches || []).forEach(m => byId.set(m.surveyId || (m.poleId + ':' + m.rowNumber), m));
  localMatches.forEach(m => { if (!byId.has(m.surveyId)) byId.set(m.surveyId, m); });
  const merged = [...byId.values()].sort((a, b) => a.distanceMeters - b.distanceMeters);
  const result = {
    totalSurveys: remote ? remote.totalSurveys : localRecs.length,
    offlineOnly: !remote,
    matches: merged
  };
  renderNearbyCheckResult(result);
  if (merged.length > 0) {
    toast('⚠ Pole already surveyed ' + merged[0].distanceMeters + 'm away (' + (merged[0].poleId || merged[0].surveyId) + ')');
  }
  return result;
}

function captureGpsCoords() {
  return new Promise((resolve, reject) => {
    if (!navigator.geolocation) return reject(new Error('GPS unavailable on this browser/device'));
    navigator.geolocation.getCurrentPosition(pos => {
      const c = pos.coords;
      resolve({
        lat: c.latitude.toFixed(6),
        lng: c.longitude.toFixed(6),
        accuracy: c.accuracy.toFixed(1)
      });
    }, () => reject(new Error('GPS permission denied or location unavailable')), {
      enableHighAccuracy: true, timeout: 12000, maximumAge: 0
    });
  });
}

async function runQuickSurvey() {
  const statusEl = $('#quickSurveyStatus');
  const inlineEl = $('#quickGpsInline');
  showStep(0);
  if (statusEl) statusEl.textContent = 'Capturing current location & generating ecpo-N…';
  if (inlineEl) inlineEl.textContent = 'Locating…';

  // Ensure poleId is assigned ecpo-1, ecpo-2, ecpo-3...
  if (!state.poleId || /^ecpo-\d+$/i.test(state.poleId)) {
    const next = await fetchNextPoleId();
    state.poleId = next.poleId;
    delete state.noPoleId;
    state.poleNumberPresent = 'yes';
    updateNextPolePreview(next.poleId);
  }
  renderState();

  try {
    const gps = await captureGpsCoords();
    Object.assign(state, { lat: gps.lat, lng: gps.lng, accuracy: gps.accuracy, locationSource: 'GPS' });
    $('#gpsStatus').textContent = 'GPS captured · Accuracy ±' + gps.accuracy + ' m';
    renderState();
    if (statusEl) statusEl.textContent = 'GPS saved (' + gps.lat + ', ' + gps.lng + '). Detecting Street, Area, Village, Pincode, District…';

    try {
      const addr = await reverseGeocodeAndFill(gps.lat, gps.lng);
      const summary = [addr.street, addr.area, addr.village, addr.pincode, addr.district].filter(Boolean).join(', ');
      if (statusEl) statusEl.textContent = 'Auto-filled (' + state.poleId + '): ' + (summary || 'Coordinates saved') + ' — Edit any field below.';
      if (inlineEl) inlineEl.textContent = '✓ ' + state.poleId + ' · GPS & Address ready';
      toast('Quick Survey ready: ' + state.poleId + ' + Location auto-filled!');
    } catch {
      if (statusEl) statusEl.textContent = 'GPS saved (' + gps.lat + ', ' + gps.lng + '). Address lookup offline — enter fields manually.';
      if (inlineEl) inlineEl.textContent = '✓ GPS saved (' + state.poleId + ')';
      toast('GPS & ' + state.poleId + ' saved!');
    }
    checkNearbyPoles(gps.lat, gps.lng);
  } catch (err) {
    if (statusEl) statusEl.textContent = err.message + '. Auto Pole ID ' + state.poleId + ' assigned; enter fields manually.';
    if (inlineEl) inlineEl.textContent = 'Pole ID: ' + state.poleId;
    toast(err.message);
  }
}

$('#quickSurveyBtn').onclick = runQuickSurvey;
$('#quickSurveyCardBtn').onclick = runQuickSurvey;
$('#quickSubmitBtn').onclick = submit;
if ($('#checkNearbyBtn')) $('#checkNearbyBtn').onclick = () => checkNearbyPoles();
if ($('#gpsCheckNearbyBtn')) $('#gpsCheckNearbyBtn').onclick = () => checkNearbyPoles();

function buildFallbackQrText(rec) {
  const a = rec.answers || {};
  return [
    'NELTECH ELECTRIC POLE',
    'Pole: ' + (a.poleId || rec.id),
    'Survey ID: ' + rec.id,
    'Sheet Row: #' + (rec.rowNumber || 'Pending'),
    'Type: ' + (a.poleType || '-'),
    'Condition: ' + (a.condition || '-'),
    'Street: ' + (a.street || '-'),
    'Area: ' + (a.area || '-'),
    'Village: ' + (a.village || '-'),
    'Pincode: ' + (a.pincode || '-'),
    'District: ' + (a.district || '-'),
    'GPS: ' + ((a.lat && a.lng) ? (a.lat + ',' + a.lng) : '-'),
    'Surveyor: ' + (a.surveyor || getActiveSurveyor()),
    'Sheet: ' + (rec.sheetRowUrl || SPREADSHEET_BASE_URL)
  ].join('\n');
}

function renderSuccessQr(rec, res = null) {
  const qrText = (res && res.qrData) || rec.qrData || buildFallbackQrText(rec);
  const canvas = $('#successQrCanvas');
  if (typeof renderQrCanvas === 'function' && canvas) {
    renderQrCanvas(canvas, qrText, 220);
  }
  $('#successQrText').textContent = qrText;
  $('#successQrBox').dataset.qrText = qrText;
  $('#successQrBox').dataset.poleName = rec.answers?.poleId || rec.id;
}

$('#downloadQrBtn').onclick = () => {
  const canvas = $('#successQrCanvas');
  if (!canvas) return;
  const a = document.createElement('a');
  a.href = canvas.toDataURL('image/png');
  a.download = ($('#successQrBox').dataset.poleName || 'electric-pole') + '-qr.png';
  a.click();
  toast('QR PNG downloaded');
};

$('#copyQrBtn').onclick = async () => {
  const text = $('#successQrBox').dataset.qrText || '';
  if (!text) return;
  try {
    await navigator.clipboard.writeText(text);
    toast('QR details copied');
  } catch {
    toast('Select text in box to copy');
  }
};

$('#gpsBtn').onclick = () => {
  if (!navigator.geolocation) { $('#gpsStatus').textContent = 'GPS unavailable. Enter coordinates manually or skip.'; return; }
  $('#gpsBtn').disabled = true;
  $('#gpsStatus').textContent = 'Waiting for GPS permission / position…';
  navigator.geolocation.getCurrentPosition(async pos => {
    const c = pos.coords;
    const lat = c.latitude.toFixed(6), lng = c.longitude.toFixed(6);
    Object.assign(state, { lat, lng, accuracy: c.accuracy.toFixed(1), locationSource: 'GPS' });
    $('#gpsBtn').disabled = false;
    $('#gpsStatus').textContent = 'GPS captured · Accuracy ±' + c.accuracy.toFixed(1) + ' m';
    renderState();
    try {
      await reverseGeocodeAndFill(lat, lng);
      toast('GPS & Address fields auto-filled!');
    } catch {}
    checkNearbyPoles(lat, lng);
  }, () => {
    $('#gpsBtn').disabled = false;
    $('#gpsStatus').textContent = 'GPS unavailable or permission denied. Manual entry and Skip are available.';
  }, { enableHighAccuracy: true, timeout: 12000, maximumAge: 0 });
};
$('#clearGPS').onclick = () => { ['lat','lng','accuracy','locationSource'].forEach(k => delete state[k]); $('#gpsStatus').textContent = 'Location cleared'; resetNearbyBanner(); renderState(); };
$('#mapBtn').onclick = () => {
  const lat = Number(state.lat), lng = Number(state.lng);
  if (!hasAnswer('lat') || !hasAnswer('lng') || !Number.isFinite(lat) || !Number.isFinite(lng) || Math.abs(lat) > 90 || Math.abs(lng) > 180) {
    toast('Valid coordinates needed only to open map. Survey can still be submitted.');
    return;
  }
  window.open('https://www.openstreetmap.org/?mlat=' + lat + '&mlon=' + lng + '#map=19/' + lat + '/' + lng, '_blank', 'noopener,noreferrer');
};

$('#voiceBtn').onclick = () => {
  const R = window.SpeechRecognition || window.webkitSpeechRecognition;
  if (!R) { $('#voiceStatus').textContent = 'Voice recognition not supported here. Type notes or skip.'; return; }
  try {
    const r = new R();
    r.lang = 'ta-IN';
    r.onresult = e => { setValue('notes', ((state.notes || '') + ' ' + e.results[0][0].transcript).trim()); $('#voiceStatus').textContent = 'Voice note added'; };
    r.onerror = () => $('#voiceStatus').textContent = 'Voice input unavailable. Type or skip.';
    r.onend = () => $('#voiceBtn').disabled = false;
    $('#voiceBtn').disabled = true;
    $('#voiceStatus').textContent = 'Listening…';
    r.start();
  } catch {
    $('#voiceBtn').disabled = false;
    $('#voiceStatus').textContent = 'Voice input unavailable.';
  }
};

async function syncPendingRecords() {
  const records = readRecords();
  const pending = records.filter(r => r.status === 'submitted' && !r.synced);
  if (!pending.length) { toast('All submitted surveys are already synced.'); return; }
  $('#syncPendingBtn').disabled = true;
  $('#syncPendingBtn').textContent = 'Syncing…';
  let syncedCount = 0;
  for (const r of pending) {
    try {
      const res = await sendToBackend({ surveyType: SURVEY_TYPE, id: r.id, createdAt: r.createdAt, updatedAt: r.updatedAt, status: r.status, answers: r.answers });
      r.synced = true;
      r.rowNumber = res.rowNumber;
      r.folderUrl = res.folderUrl || '';
      r.sheetRowUrl = res.sheetRowUrl || '';
      r.qrData = res.qrData || '';
      if (res.poleId && !r.answers.noPoleId) {
        r.answers.poleId = res.poleId;
        bumpLocalEcpo(res.poleId);
      }
      photos.forEach(([k]) => {
        if (r.answers['photo_' + k] && res.photoUrls && res.photoUrls[k]) {
          r.answers['photo_' + k].driveUrl = res.photoUrls[k];
          r.answers['photo_' + k].driveFileId = res.photoFileIds ? res.photoFileIds[k] : r.answers['photo_' + k].driveFileId;
          r.answers['photo_' + k].uploaded = true;
        }
      });
      syncedCount++;
    } catch (err) {
      toast('Sync stopped: ' + err.message);
      break;
    }
  }
  writeRecordsSafe(records);
  $('#syncPendingBtn').disabled = false;
  $('#syncPendingBtn').textContent = '↻ Sync pending';
  updateSyncBadge();
  openHistory();
  if (syncedCount > 0) toast(syncedCount + ' survey(s) synced to Google Sheet');
}

function openHistory() {
  const list = $('#historyList');
  list.replaceChildren();
  const records = readRecords();
  const hasPending = records.some(r => r.status === 'submitted' && !r.synced);
  $('#syncPendingBtn').classList.toggle('hide', !hasPending);
  if (!records.length) list.textContent = 'No saved surveys yet.';
  records.forEach(rec => {
    const row = document.createElement('div');
    row.className = 'history-entry';
    const label = document.createElement('div'), strong = document.createElement('strong'), small = document.createElement('small');
    strong.textContent = rec.answers.poleId || rec.id;
    const badge = document.createElement('span');
    badge.className = 'badge' + (rec.status === 'submitted' && !rec.synced ? ' pending' : '');
    badge.textContent = rec.synced ? ('Synced' + (rec.rowNumber ? ' #' + rec.rowNumber : '')) : (rec.status === 'submitted' ? 'Pending Sync' : 'Draft');
    badge.style.marginLeft = '8px';
    strong.append(badge);
    small.textContent = new Date(rec.updatedAt).toLocaleString();
    label.append(strong, small);
    const b = document.createElement('button');
    b.className = 'btn secondary';
    b.textContent = 'Open';
    b.onclick = () => {
      if (Object.keys(state).length && JSON.stringify(state) !== JSON.stringify(record?.answers || {}) && !confirm('Discard current unsaved changes and open saved record?')) return;
      record = rec;
      state = { ...rec.answers };
      updateRecordBadge();
      $('#historyDialog').classList.remove('open');
      showStep(rec.step || 0);
      toast('Saved survey opened');
    };
    const qrBtn = document.createElement('button');
    qrBtn.className = 'btn soft';
    qrBtn.textContent = 'QR';
    qrBtn.onclick = () => {
      $('#historyDialog').classList.remove('open');
      showSuccessScreen(rec, !!rec.synced, rec.synced ? null : 'Pending Sync');
    };
    row.append(label, qrBtn, b);
    list.append(row);
  });
  $('#historyDialog').classList.add('open');
  $('#closeHistory').focus();
}

$('#historyBtn').onclick = openHistory;
$('#syncPendingBtn').onclick = syncPendingRecords;
$('#closeHistory').onclick = () => { $('#historyDialog').classList.remove('open'); $('#historyBtn').focus(); };
$('#historyDialog').onclick = e => { if (e.target === $('#historyDialog')) $('#closeHistory').click(); };

$('#syncConfigBtn').onclick = () => {
  $('#appsScriptUrlInput').value = localStorage.getItem(STORAGE_ENDPOINT) || DEFAULT_APPS_SCRIPT_URL || DEFAULT_CLOUDFLARE_URL;
  $('#syncTestStatus').textContent = isAppsScriptEnv() ? 'Running inside Google Apps Script directly.' : 'Current endpoint: ' + getEndpointUrl();
  $('#syncDialog').classList.add('open');
};
$('#closeSyncDialog').onclick = () => $('#syncDialog').classList.remove('open');
$('#syncDialog').onclick = e => { if (e.target === $('#syncDialog')) $('#closeSyncDialog').click(); };
$('#saveSyncUrlBtn').onclick = () => {
  const val = $('#appsScriptUrlInput').value.trim();
  if (val) localStorage.setItem(STORAGE_ENDPOINT, val);
  else localStorage.removeItem(STORAGE_ENDPOINT);
  $('#syncTestStatus').textContent = 'Saved: ' + getEndpointUrl();
  toast('Endpoint URL saved');
};
$('#resetSyncUrlBtn').onclick = () => {
  localStorage.removeItem(STORAGE_ENDPOINT);
  $('#appsScriptUrlInput').value = DEFAULT_CLOUDFLARE_URL;
  $('#syncTestStatus').textContent = 'Reset to default: ' + getEndpointUrl();
};
$('#testSyncUrlBtn').onclick = async () => {
  const url = ($('#appsScriptUrlInput').value.trim() || getEndpointUrl());
  $('#syncTestStatus').textContent = 'Testing…';
  try {
    const testUrl = url.includes('/api/survey') ? url.replace('/api/survey', '/api/health') : (url + (url.includes('?') ? '&' : '?') + 'action=ping');
    const r = await fetch(testUrl);
    const t = await r.text();
    $('#syncTestStatus').textContent = r.ok ? 'Connected: ' + t.slice(0, 140) : ('HTTP ' + r.status + ': ' + t.slice(0, 140));
  } catch (e) {
    $('#syncTestStatus').textContent = 'Connection error: ' + e.message;
  }
};

document.addEventListener('keydown', e => {
  if (e.key === 'Escape') {
    if ($('#historyDialog').classList.contains('open')) $('#closeHistory').click();
    if ($('#syncDialog').classList.contains('open')) $('#closeSyncDialog').click();
    if ($('#giftDialog').classList.contains('open')) $('#closeGiftDialog').click();
  }
});

async function fetchGiftSummaryFromBackend() {
  const surveyor = getActiveSurveyor();
  if (isAppsScriptEnv()) {
    return new Promise((resolve, reject) => {
      google.script.run
        .withSuccessHandler(res => res && res.ok ? resolve(res) : reject(new Error(res?.error || 'Failed')))
        .withFailureHandler(err => reject(new Error(err?.message || String(err))))
        .getGiftSummary(surveyor);
    });
  }
  const base = getEndpointUrl();
  const giftUrl = base.includes('/api/survey')
    ? base.replace('/api/survey', '/api/gift?surveyor=' + encodeURIComponent(surveyor))
    : (base + (base.includes('?') ? '&' : '?') + 'action=giftSummary&surveyor=' + encodeURIComponent(surveyor));
  const res = await fetch(giftUrl);
  const json = await res.json();
  if (!res.ok || !json.ok) throw new Error(json.error || 'Failed to load Gift wallet');
  return json;
}

function renderGiftDialog(summary) {
  const surveyor = getActiveSurveyor();
  const bal = Number(summary.balance || 0);
  const earned = Number(summary.totalEarned || 0);
  const pct = Math.min(100, Math.round((bal / 100) * 100));
  $('#giftSurveyorLabel').textContent = surveyor;
  $('#giftBalanceAmount').textContent = '₹' + bal.toFixed(2);
  $('#giftProgressBar').style.width = pct + '%';
  $('#giftProgressText').textContent = '₹' + bal.toFixed(2) + ' / ₹100.00';
  $('#giftEarnedText').textContent = 'Total Earned: ₹' + earned.toFixed(2);
  const unlocked = bal >= 100;
  $('#placeOrderBtn').disabled = !unlocked;
  $('#orderLockMsg').textContent = unlocked
    ? '✓ ₹100+ Unlocked! Place order on Amazon/Flipkart and save the order link.'
    : 'Need ₹' + Math.max(0, 100 - bal).toFixed(2) + ' more to unlock Amazon / Flipkart order.';

  const list = $('#giftHistoryList');
  list.replaceChildren();
  const recent = summary.recent || [];
  if (!recent.length) {
    list.innerHTML = '<div class="muted">No Gift rewards yet. Submit an Electric Pole survey to earn ₹0.20 – ₹1.00!</div>';
  } else {
    recent.forEach(item => {
      const row = document.createElement('div');
      row.className = 'history-entry';
      const left = document.createElement('div');
      const strong = document.createElement('strong');
      const amt = Number(item.amount || 0);
      strong.textContent = (amt >= 0 ? '+₹' + amt.toFixed(2) + ' Gift' : '-₹' + Math.abs(amt).toFixed(2) + ' ' + (item.platform || 'Order'));
      const small = document.createElement('small');
      small.textContent = (item.surveyId || item.entryType || '') + (item.timestamp ? ' · ' + new Date(item.timestamp).toLocaleString() : '');
      left.append(strong, small);
      row.append(left);
      if (item.orderLink) {
        const a = document.createElement('a');
        a.className = 'btn secondary';
        a.href = item.orderLink;
        a.target = '_blank';
        a.rel = 'noopener noreferrer';
        a.textContent = '↗ Order';
        row.append(a);
      }
      list.append(row);
    });
  }
}

async function openGiftDialog() {
  const surveyor = getActiveSurveyor();
  renderGiftDialog(getLocalGiftSummary(surveyor));
  $('#giftDialog').classList.add('open');
  try {
    const remote = await fetchGiftSummaryFromBackend();
    updateLocalGiftCache(surveyor, remote);
    renderGiftDialog(remote);
  } catch {}
}

$('#giftWalletBtn').onclick = openGiftDialog;
$('#openGiftFromSuccess').onclick = openGiftDialog;
$('#closeGiftDialog').onclick = () => $('#giftDialog').classList.remove('open');
$('#giftDialog').onclick = e => { if (e.target === $('#giftDialog')) $('#closeGiftDialog').click(); };
$('#refreshGiftBtn').onclick = async () => {
  const surveyor = getActiveSurveyor();
  try {
    const remote = await fetchGiftSummaryFromBackend();
    updateLocalGiftCache(surveyor, remote);
    renderGiftDialog(remote);
    toast('Gift balance refreshed');
  } catch (e) {
    toast('Refresh failed: ' + e.message);
  }
};

$('#placeOrderBtn').onclick = async () => {
  const surveyor = getActiveSurveyor();
  const platform = $('#orderPlatform').value;
  const amount = Number($('#orderAmount').value || 100);
  const orderLink = $('#orderLink').value.trim();
  const notes = $('#orderNotes').value.trim();
  if (!/^https?:\/\/.+/i.test(orderLink)) {
    toast('Valid Amazon/Flipkart URL (https://...) required');
    return;
  }
  $('#placeOrderBtn').disabled = true;
  $('#placeOrderBtn').textContent = 'Saving…';
  try {
    let res;
    if (isAppsScriptEnv()) {
      res = await new Promise((resolve, reject) => {
        google.script.run
          .withSuccessHandler(r => r && r.ok ? resolve(r) : reject(new Error(r?.error || 'Failed')))
          .withFailureHandler(err => reject(new Error(err?.message || String(err))))
          .placeGiftOrder({ surveyor, platform, amount, orderLink, notes });
      });
    } else {
      const base = getEndpointUrl();
      const orderUrl = base.includes('/api/survey') ? base.replace('/api/survey', '/api/gift/order') : base;
      const r = await fetch(orderUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'text/plain;charset=utf-8' },
        body: JSON.stringify({ action: 'placeGiftOrder', surveyor, platform, amount, orderLink, notes })
      });
      res = await r.json();
      if (!r.ok || !res.ok) throw new Error(res.error || 'Failed to save order');
    }
    updateLocalGiftCache(surveyor, res);
    renderGiftDialog(res);
    $('#orderLink').value = '';
    $('#orderNotes').value = '';
    toast(platform + ' order link saved in Google Sheet!');
  } catch (err) {
    toast('Order save error: ' + err.message);
  } finally {
    $('#placeOrderBtn').textContent = 'Save Order Link to Sheet';
    renderGiftDialog(getLocalGiftSummary(surveyor));
  }
};

if (!state.surveyor && localStorage.getItem(STORAGE_SURVEYOR)) {
  state.surveyor = localStorage.getItem(STORAGE_SURVEYOR);
}
if (!state.poleId && !state.noPoleId) {
  state.poleId = 'ecpo-' + (getLocalMaxEcpo() + 1);
  state.poleNumberPresent = 'yes';
}
updateNextPolePreview(state.poleId);
renderGiftWalletButton();
showStep(0, false);
fetchNextPoleId().then(next => {
  if (!record && (!state.poleId || /^ecpo-\d+$/i.test(state.poleId))) {
    state.poleId = next.poleId;
    updateNextPolePreview(next.poleId);
    renderState();
  }
}).catch(() => {});
