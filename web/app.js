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
  LANG: 'neltech_lang_v2',
  GPS_INTERVAL: 'epo_gps_interval_v1',
  LAST_LOC: 'epo_last_loc_v1',
  DISCLAIMER_OK: 'epo_disclaimer_ok_v1',
  PENDING_SPINS: 'epo_pending_spins_v1',
  AUTO_SYNC: 'epo_auto_sync_v1',
  NEXT_POLE: 'epo_next_pole_v1'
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
let nextPoleSerial = localStorage.getItem(KEYS.NEXT_POLE) || 'ecpo-1';
let autoSyncEnabled = localStorage.getItem(KEYS.AUTO_SYNC) !== 'false';
let dashboardData = readJson(KEYS.DASH_CACHE, null);
let adminData = null;
let currentAppConfig = { published: true, unpublishMsg: '', latestVersionCode: 2, latestVersionName: '2.1.0', updateApkUrl: '', updateNotes: '' };
let mapMarkers = readJson(KEYS.MAP_CACHE, []);
let leafletMap = null, leafletLayer = null, adminMap = null, adminLayer = null;
let toastTimer = null;
let gpsIntervalSec = Number(localStorage.getItem(KEYS.GPS_INTERVAL) || 5);
let gpsAutoTimer = null;
let focusedPoleOnMap = null;
let pendingSpinSurveyIds = readJson(KEYS.PENDING_SPINS, []);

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
      '/check-account': 'checkAccount',
      '/extract-product': 'extractProduct',
      '/next-pole': 'nextPoleNumber',
      '/nearby-poles': 'nearbyPoles',
      '/map-poles': 'mapPoles',
      '/dashboard': 'surveyorDashboard',
      '/notifications': 'notifications',
      '/chat': 'chatMessages',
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
    const err = new Error(j.error || 'App paused by Admin');
    err.payload = j;
    throw err;
  }
  if (!r.ok || !j.ok) {
    const err = new Error(j.error || 'Request failed');
    err.payload = j;
    throw err;
  }
  return j;
}

async function apiPost(path, body = {}) {
  if (isAppsScript()) {
    const actionMap = {
      '/login': 'loginSurveyor',
      '/profile': 'updateProfile',
      '/gift/spin': 'spinGiftReward',
      '/admin/login': 'loginAdmin',
      '/admin/logout': 'logoutAdmin',
      '/admin/remove-device': 'adminRemoveDevice',
      '/admin/toggle-surveyor': 'adminToggleSurveyor',
      '/chat/send': 'sendChatMessage',
      '/chat/read': 'markChatRead',
      '/gift/order': 'placeGiftOrder',
      '/gift/cancel': 'cancelGiftOrder',
      '/notifications/read': 'markNotificationsRead',
      '/admin/salary': 'adminUpdateSalary',
      '/admin/order': 'adminUpdateGiftOrder',
      '/admin/notify': 'adminSendNotification',
      '/admin/app-config': 'adminUpdateAppConfig',
      '/admin/poll-emails': 'adminPollEmails',
      '/survey/delete': 'deleteSurvey',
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

const STR = {
  en: {
    appTitle: 'EPO SURVEY',
    appSub: 'Field Survey & Rewards',
    langBadge: '🌐 EN',
    logout: 'Logout',
    loginHeading: 'Surveyor Login',
    loginSub: 'Enter your phone email, name, or mobile to start',
    roleSurveyor: '👷 Surveyor',
    roleAdmin: '🛡 Admin',
    lblLoginEmail: 'Phone Email (Optional)',
    lblLoginName: 'Full Name',
    lblLoginPhone: 'Mobile Number',
    lblLoginPin: '4-Digit PIN',
    lblAdminPin: 'Admin Login',
    lblAdminIdentifier: 'Admin Phone or Email',
    lblAdminPassword: 'Admin Password',
    enquiryBtn: 'Enquiry',
    enquiriesBtn: 'Enquiries',
    devicesBtn: 'Devices',
    blockBtn: '🚫 Block',
    unblockBtn: '✓ Unblock',
    blockedTag: 'BLOCKED',
    blockedAccountMsg: '🚫 Your account has been blocked by Admin.',
    chatPlaceholder: 'Type message to Admin…',
    chatAdminPlaceholder: 'Type reply to Surveyor…',
    sendBtn: 'Send',
    noMessagesYet: 'No enquiry messages yet. Send a message below.',
    noThreadsYet: 'No surveyor enquiries yet.',
    adminDevicesTitle: 'Active Admin Devices',
    removeDeviceBtn: 'Remove',
    continueBtn: 'Continue →',
    pausedHeading: 'App Paused by Admin',
    retryBtn: '↻ Check Again',
    adminLoginBtn: '🛡 Admin Login',
    legendPole: '🟢 Pole',
    legendPending: '🟡 Pending',
    legendMe: '🔵 Me',
    accStepsBtn: '📊 Accuracy & Steps',
    getLocBtn: '📍 Get Current Location',
    refreshLocBtn: '📍 Refresh Current Location',
    retryLocBtn: '📍 Retry Current Location',
    gettingGps: '⏳ Getting fast GPS…',
    addrLabel: 'Detected Address',
    tapLocHint: 'Tap "Get Current Location" above',
    selectPoleLabel: 'Select Electric Pole Type',
    submitPoleBtn: '✓ Submit Survey',
    savingBtn: '⏳ Saving…',
    navSurvey: '⚡ Survey',
    navDash: '💰 Dashboard',
    admNavOverview: '📊 Overview',
    admNavOrders: '🎁 Gift Orders',
    sheetClose: 'Close',
    rewardsOverviewHeading: 'SURVEY & GIFT OVERVIEW',
    refreshBtn: '↻ Refresh',
    lblTodayGiftStat: 'Today Gift',
    lblLifetimeGiftStat: 'Lifetime Gift',
    lblPendingSpinStat: 'Spin Rewards Ready',
    lblPoleCounts: 'Total / Today Poles',
    spinBtn: 'Spin & Win',
    historyBtn: '📜 Survey History',
    notifsBtn: 'Notifications',
    giftWalletHeading: 'GIFT WALLET & ORDERS',
    lblGiftAvail: 'Available Gift',
    lblGiftResSpent: 'Reserved / Spent',
    amazon: '🛒 Amazon',
    flipkart: '🛍 Flipkart',
    meesho: '🎁 Meesho',
    reqGiftBtn: '🎁 Request Gift Order',
    myGiftsBtn: 'My Gifts',
    admOverviewHeading: '🛡 ADMIN OVERVIEW',
    lblAdmPoles: 'Total / Today Poles',
    lblAdmSurveyors: 'Surveyors',
    lblAdmBonusPool: 'Total Gift Rewards',
    lblAdmOrders: 'Gift Requests',
    admSendNotifBtn: '📣 Notify Surveyors',
    admAppControlBtn: '⚙ Publish & APK Update',
    admSurveyorsHeading: 'Surveyors & Gift Rewards',
    admOrdersHeading: '🎁 GIFT ORDERS & TRACKING',
    disclaimerTitle: 'Important Disclaimer',
    disclaimerBody: 'Gifts are not awarded immediately. Eligible gift winners will be selected after validating your survey details and based on qualifying survey points.',
    disclaimerBtn: 'I Understand — Continue →',
    viewOnMapBtn: '🗺 View on Map',
    spinTitle: '🎡 Spin & Win Gift (₹0 – ₹1)',
    spinStartBtn: '🎡 Spin Now!',
    bonusBtn: '🎁 Gift Bonus',
    admPollGmailBtn: '✉ Sync Gmail',
    todayPrefix: 'Today',
    giftPrefix: 'Gift',
    serialPrefix: 'Serial',
    pendingSyncTap: 'Pending — Tap Sync',
    locVerified: '✅ Location Verified — Ready to select pole type & submit',
    alreadySurveyed: '🚫 Already Surveyed!',
    awaySuffix: 'm away. Re-survey not allowed.',
    extractingProduct: '⏳ Extracting product name & price…',
    reqGiftModalTitle: '🎁 Request Gift Order',
    availBalLabel: 'Available Gift Balance',
    platformLabel: 'Platform',
    productUrlLabel: 'Paste Gift Product Link',
    productNameLabel: 'Product Name',
    productPriceLabel: 'Product Price (INR)',
    recNameLabel: 'Receiver Name',
    recMobileLabel: '10-Digit Mobile',
    delAddrLabel: 'Delivery Address (Home / Not Pole Location)',
    delPinLabel: '6-Digit Pincode',
    submitOrderBtn: 'Submit Order Request →',
    orderSentToast: '✓ Gift Order Request sent to Admin!',
    noOrdersYet: 'No gift orders yet.',
    noSurveysYet: 'No surveys yet.',
    noNotifsYet: 'No notifications yet.',
    installApk: 'Install APK',
    liveTag: 'LIVE',
    pausedTag: 'PAUSED',
    fullViewBtn: '⛶ Full View',
    minimizeBtn: '✕ Minimize',
    welcomeHeading: 'Welcome!',
    welcomeLine1: 'Record electric poles.',
    welcomeLine2: 'Earn gift rewards.',
    whoAreYouLabel: 'Who are you?',
    roleSurveyorOnly: 'Surveyor',
    roleAdminOnly: 'Admin',
    yourMobileLabel: 'Your Mobile Number',
    orWord: 'OR',
    googleBtnTxt: 'Continue with Google',
    pinStepTitle: 'Your Secret PIN',
    newUserTitle: 'New Registration',
    pinPlaceholderLabel: '4-Digit PIN',
    signInBtn: 'Sign In',
    registerSignInBtn: 'Register & Sign In',
    changeMobileBtn: 'Change mobile number',
    voiceGuideBtn: '🔊 Voice Guide',
    needHelpBtn: '🎧 Need help?',
    helpBodyHtml: '<div class="list-item">1. Pick Surveyor or Admin.<br>2. Enter your 10-digit mobile number and tap Continue.<br>3. Existing users enter 4-digit PIN; new users enter Full Name + PIN, or sign in with Google.</div>',
    voiceMobile: 'Please enter your 10 digit mobile number and tap Continue.',
    voicePin: 'Please enter your 4 digit PIN to sign in.',
    voiceReg: 'New user. Please enter your full name and set a 4 digit PIN.',
    profileBtn: 'Profile',
    profileAddressBtn: 'Profile & Address',
    profileTitle: 'My Profile & Delivery Address',
    saveProfileBtn: 'Save Profile & Address',
    profileSavedMsg: 'Profile & delivery address saved!',
    splashTag: 'EPO SURVEY · Electric Pole Field App'
  },
  ta: {
    appTitle: 'EPO SURVEY',
    appSub: 'கள கணக்கெடுப்பு & பரிசுகள்',
    langBadge: '🌐 தமிழ்',
    logout: 'வெளியேறு',
    loginHeading: 'உள்நுழைவு',
    loginSub: 'மின்னஞ்சல், பெயர் அல்லது கைபேசி எண்ணை உள்ளிடவும்',
    roleSurveyor: '👷 கணக்கெடுப்பாளர்',
    roleAdmin: '🛡 நிர்வாகி',
    lblLoginEmail: 'போன் மின்னஞ்சல் (விருப்பம்)',
    lblLoginName: 'முழு பெயர்',
    lblLoginPhone: 'கைபேசி எண்',
    lblLoginPin: '4-இலக்க பின் எண்',
    lblAdminPin: 'நிர்வாகி உள்நுழைவு',
    lblAdminIdentifier: 'கைபேசி எண் அல்லது மின்னஞ்சல்',
    lblAdminPassword: 'நிர்வாகி கடவுச்சொல்',
    enquiryBtn: 'விசாரணை',
    enquiriesBtn: 'விசாரணைகள்',
    devicesBtn: 'சாதனங்கள்',
    blockBtn: '🚫 முடக்கு',
    unblockBtn: '✓ இயக்கு',
    blockedTag: 'முடக்கப்பட்டது',
    blockedAccountMsg: '🚫 உங்கள் கணக்கை நிர்வாகி முடக்கியுள்ளார்.',
    chatPlaceholder: 'நிர்வாகிக்கு செய்தி அனுப்பவும்…',
    chatAdminPlaceholder: 'கணக்கெடுப்பாளருக்கு பதில் அனுப்பவும்…',
    sendBtn: 'அனுப்பு',
    noMessagesYet: 'இதுவரை செய்திகள் இல்லை. கீழே செய்தி அனுப்பவும்.',
    noThreadsYet: 'இதுவரை விசாரணைகள் இல்லை.',
    adminDevicesTitle: 'உள்நுழைந்த நிர்வாகி சாதனங்கள்',
    removeDeviceBtn: 'நீக்கு',
    continueBtn: 'தொடரவும் →',
    pausedHeading: 'நிர்வாகியால் செயலி நிறுத்தப்பட்டுள்ளது',
    retryBtn: '↻ மீண்டும் சரிபார்',
    adminLoginBtn: '🛡 நிர்வாகி உள்நுழைவு',
    legendPole: '🟢 கம்பம்',
    legendPending: '🟡 நிலுவை',
    legendMe: '🔵 நான்',
    accStepsBtn: '📊 துல்லியம் & நடை',
    getLocBtn: '📍 தற்போதைய இடம் எடு',
    refreshLocBtn: '📍 இடத்தை புதுப்பி',
    retryLocBtn: '📍 மீண்டும் இடம் எடு',
    gettingGps: '⏳ வேகமாக இடம் தேடுகிறது…',
    addrLabel: 'கண்டறியப்பட்ட முகவரி',
    tapLocHint: 'மேலே உள்ள "தற்போதைய இடம் எடு" பொத்தானைத் தட்டவும்',
    selectPoleLabel: 'மின்கம்ப வகையைத் தேர்வு செய்யவும்',
    submitPoleBtn: '✓ கணக்கெடுப்பைச் சேமி',
    savingBtn: '⏳ சேமிக்கிறது…',
    navSurvey: '⚡ கணக்கெடுப்பு',
    navDash: '💰 முகப்பு',
    admNavOverview: '📊 மேலோட்டம்',
    admNavOrders: '🎁 ஆர்டர்கள்',
    sheetClose: 'மூடு',
    rewardsOverviewHeading: 'கணக்கெடுப்பு & பரிசு விவரம்',
    refreshBtn: '↻ புதுப்பி',
    lblTodayGiftStat: 'இன்றைய பரிசு',
    lblLifetimeGiftStat: 'மொத்த பரிசு வருமானம்',
    lblPendingSpinStat: 'சுழல் சக்கர வாய்ப்பு',
    lblPoleCounts: 'மொத்தம் / இன்று',
    spinBtn: 'சுழற்றி வெல்லுங்கள்',
    historyBtn: '📜 கணக்கெடுப்பு வரலாறு',
    notifsBtn: 'அறிவிப்புகள்',
    giftWalletHeading: 'பரிசுப் பணம் & ஆர்டர்கள்',
    lblGiftAvail: 'கிடைக்கும் பரிசுத் தொகை',
    lblGiftResSpent: 'முன்பதிவு / செலவு',
    amazon: '🛒 அமேசான்',
    flipkart: '🛍 பிளிப்கார்ட்',
    meesho: '🎁 மீஷோ',
    reqGiftBtn: '🎁 பரிசு ஆர்டர் கோரிக்கை',
    myGiftsBtn: 'என் பரிசுகள்',
    admOverviewHeading: '🛡 நிர்வாகி மேலோட்டம்',
    lblAdmPoles: 'மொத்தம் / இன்று',
    lblAdmSurveyors: 'கணக்கெடுப்பாளர்கள்',
    lblAdmBonusPool: 'மொத்த பரிசு இருப்பு',
    lblAdmOrders: 'பரிசு கோரிக்கைகள்',
    admSendNotifBtn: '📣 அறிவிப்பு அனுப்பு',
    admAppControlBtn: '⚙ வெளியீடு & பதிப்பு',
    admSurveyorsHeading: 'கணக்கெடுப்பாளர்கள் & பரிசுகள்',
    admOrdersHeading: '🎁 பரிசு ஆர்டர்கள் & கண்காணிப்பு',
    disclaimerTitle: 'முக்கிய அறிவிப்பு',
    disclaimerBody: 'பரிசு உடனே வராது. உங்களுடைய சர்வே விவரங்கள் சரிபார்க்கப்பட்டு (Validate), தகுதியான சர்வே புள்ளிகள் அடிப்படையில் பரிசு வாங்குவதற்கு தகுதியான நபர் தேர்ந்தெடுக்கப்படுவார்கள்.',
    disclaimerBtn: 'புரிந்துகொண்டேன் — தொடரவும் →',
    viewOnMapBtn: '🗺 வரைபடத்தில் பார்',
    spinTitle: '🎡 பரிசு சக்கரம் (₹0 – ₹1)',
    spinStartBtn: '🎡 சுழற்று!',
    bonusBtn: '🎁 பரிசு போனஸ்',
    admPollGmailBtn: '✉ மின்னஞ்சல் இணை',
    todayPrefix: 'இன்று',
    giftPrefix: 'பரிசு',
    serialPrefix: 'வ.எண்',
    pendingSyncTap: 'நிலுவை — இணைக்க தட்டவும்',
    locVerified: '✅ இடம் உறுதிசெய்யப்பட்டது — கம்ப வகையைத் தேர்ந்தெடுத்து சேமிக்கவும்',
    alreadySurveyed: '🚫 ஏற்கனவே கணக்கெடுக்கப்பட்டது!',
    awaySuffix: ' மீ தூரத்தில் உள்ளது. மீண்டும் எடுக்க முடியாது.',
    extractingProduct: '⏳ பொருளின் பெயர் மற்றும் விலை எடுக்கப்படுகிறது…',
    reqGiftModalTitle: '🎁 பரிசு ஆர்டர் கோரிக்கை',
    availBalLabel: 'கிடைக்கும் பரிசு இருப்பு',
    platformLabel: 'தளம்',
    productUrlLabel: 'பரிசு இணைய இணைப்பை ஒட்டவும்',
    productNameLabel: 'பொருளின் பெயர்',
    productPriceLabel: 'பொருளின் விலை (₹)',
    recNameLabel: 'பெறுநர் பெயர்',
    recMobileLabel: '10-இலக்க கைபேசி எண்',
    delAddrLabel: 'டெலிவரி முகவரி (மின்கம்ப இடம் அல்ல)',
    delPinLabel: '6-இலக்க அஞ்சல் குறியீடு',
    submitOrderBtn: 'ஆர்டர் கோரிக்கை அனுப்பு →',
    orderSentToast: '✓ பரிசு ஆர்டர் கோரிக்கை நிர்வாகிக்கு அனுப்பப்பட்டது!',
    noOrdersYet: 'பரிசு ஆர்டர்கள் இல்லை.',
    noSurveysYet: 'இதுவரை கம்பங்கள் கணக்கெடுக்கப்படவில்லை.',
    noNotifsYet: 'அறிவிப்புகள் இல்லை.',
    installApk: 'நிறுவுக',
    liveTag: 'செயலில்',
    pausedTag: 'நிறுத்தம்',
    fullViewBtn: '⛶ முழு திரை',
    minimizeBtn: '✕ சுருக்கு',
    welcomeHeading: 'வணக்கம்!',
    welcomeLine1: 'மின்கம்பத்தை பதிவு செய்யுங்கள்.',
    welcomeLine2: 'பரிசுகளைப் பெறுங்கள்.',
    whoAreYouLabel: 'நீங்கள் யார்?',
    roleSurveyorOnly: 'கணக்கெடுப்பாளர்',
    roleAdminOnly: 'நிர்வாகி',
    yourMobileLabel: 'உங்கள் கைபேசி எண்',
    orWord: 'அல்லது',
    googleBtnTxt: 'Google மூலம் நுழைய',
    pinStepTitle: 'உங்கள் ரகசிய எண்',
    newUserTitle: 'புதிய பதிவு',
    pinPlaceholderLabel: '4 இலக்க PIN எண்',
    signInBtn: 'உள்ளே செல்லவும்',
    registerSignInBtn: 'பதிவு செய்து நுழையவும்',
    changeMobileBtn: 'கைபேசி எண்ணை மாற்ற',
    voiceGuideBtn: '🔊 குரல் உதவி',
    needHelpBtn: '🎧 உதவி வேண்டுமா?',
    helpBodyHtml: '<div class="list-item">1. கணக்கெடுப்பாளர் அல்லது நிர்வாகி என்பதைத் தேர்ந்தெடுக்கவும்.<br>2. உங்கள் 10 இலக்க கைபேசி எண்ணை உள்ளிட்டு தொடரவும் என்பதைத் தட்டவும்.<br>3. பழைய பயனர் 4 இலக்க PIN கொடுக்கவும்; புதிய பயனர் பெயர் மற்றும் PIN கொடுக்கவும்.</div>',
    voiceMobile: 'உங்கள் 10 இலக்க கைபேசி எண்ணை உள்ளிடுங்கள்.',
    voicePin: 'உங்கள் 4 இலக்க ரகசிய PIN எண்ணை உள்ளிடுங்கள்.',
    voiceReg: 'புதிய பயனர். உங்கள் முழு பெயர் மற்றும் 4 இலக்க PIN எண்ணை உள்ளிடுங்கள்.',
    profileBtn: 'சுயவிவரம்',
    profileAddressBtn: 'சுயவிவரம் & முகவரி',
    profileTitle: 'என் சுயவிவரம் & டெலிவரி முகவரி',
    saveProfileBtn: 'சுயவிவரம் & முகவரியை சேமி',
    profileSavedMsg: 'சுயவிவரம் & டெலிவரி முகவரி சேமிக்கப்பட்டது!',
    splashTag: 'EPO SURVEY · மின் கம்ப கள கணக்கெடுப்பு'
  }
};
function tr(k) { return (STR[lang] || STR.en)[k] || STR.en[k] || k; }
function trStage(st) {
  if (lang !== 'ta') return String(st || '').replace(/_/g, ' ');
  const m = {
    REQUEST_RECEIVED: 'கோரிக்கை பெறப்பட்டது',
    APPROVED: 'ஏற்கப்பட்டது',
    ORDER_PLACED: 'ஆர்டர் செய்யப்பட்டது',
    SHIPPED: 'அனுப்பப்பட்டது',
    OUT_FOR_DELIVERY: 'டெலிவரிக்கு புறப்பட்டது',
    DELIVERED: 'வழங்கப்பட்டது',
    REJECTED: 'நிராகரிக்கப்பட்டது',
    CANCELLED: 'ரத்து செய்யப்பட்டது'
  };
  return m[String(st || '').toUpperCase()] || st;
}
function trPlatform(p) {
  if (lang !== 'ta') return p;
  if (/flipkart/i.test(p)) return 'பிளிப்கார்ட்';
  if (/meesho/i.test(p)) return 'மீஷோ';
  return 'அமேசான்';
}

function speakGuidance(txt) {
  try {
    if (!window.speechSynthesis || !txt) return;
    window.speechSynthesis.cancel();
    const u = new SpeechSynthesisUtterance(txt);
    u.lang = lang === 'ta' ? 'ta-IN' : 'en-IN';
    u.rate = 0.92;
    window.speechSynthesis.speak(u);
  } catch {}
}

function applyLanguage() {
  document.documentElement.lang = lang === 'ta' ? 'ta' : 'en';
  $('#appTitle').textContent = tr('appTitle');
  $('#appSub').textContent = tr('appSub');
  $('#langToggleBtn').textContent = tr('langBadge');
  $('#logoutBtn').textContent = tr('logout');
  $('#welcomeHeading').textContent = tr('welcomeHeading');
  $('#welcomeSub').innerHTML = tr('welcomeLine1') + '<br>' + tr('welcomeLine2');
  $('#voiceGuideBtn').textContent = tr('voiceGuideBtn');
  $('#lblYourMobile').textContent = tr('yourMobileLabel');
  $('#mobileContinueBtn').textContent = tr('continueBtn');
  $('#orDivider').textContent = tr('orWord');
  $('#googleBtnTxt').textContent = tr('googleBtnTxt');
  $('#stepPinTitle').textContent = isNewWebRegistration ? tr('newUserTitle') : tr('pinStepTitle');
  $('#lblLoginName').textContent = tr('lblLoginName');
  $('#lblLoginPin').textContent = tr('pinPlaceholderLabel');
  $('#loginSubmitBtn').textContent = isNewWebRegistration ? tr('registerSignInBtn') : tr('signInBtn');
  $('#changeMobileBtn').textContent = tr('changeMobileBtn');
  $('#disclaimerTitle').textContent = tr('disclaimerTitle');
  $('#disclaimerBody').textContent = tr('disclaimerBody');
  $('#acceptDisclaimerBtn').textContent = tr('disclaimerBtn');
  $('#enquiryTopTxt').textContent = tr('enquiryBtn');
  $('#profileTopTxt').textContent = tr('profileBtn');
  $('#lblDashProfileBtn').textContent = tr('profileAddressBtn');
  $('#splashSubText').textContent = tr('splashTag');
  if (ASSET_IMAGES.appIcon) {
    const f = $('#faviconLink');
    if (f) f.href = ASSET_IMAGES.appIcon;
    const t = $('#topBrandIcon');
    if (t) t.src = ASSET_IMAGES.appIcon;
  }
  if (ASSET_IMAGES.splash) {
    const sp = $('#splashImg');
    if (sp && !sp.src) sp.src = ASSET_IMAGES.splash;
  }
  const bannerSrc = lang === 'ta' ? (ASSET_IMAGES.bannerTa || ASSET_IMAGES.bannerEn) : (ASSET_IMAGES.bannerEn || ASSET_IMAGES.bannerTa);
  if (bannerSrc) {
    const sb = $('#srvBottomBannerImg');
    if (sb) sb.src = bannerSrc;
    const db = $('#dashBottomBannerImg');
    if (db) db.src = bannerSrc;
  }
  $('#lblEnquiryBtn').textContent = tr('enquiryBtn');
  $('#lblAdmEnquiriesBtn').textContent = tr('enquiriesBtn');
  $('#lblAdmDevicesBtn').textContent = tr('devicesBtn');
  $('#blockedBannerText').textContent = tr('blockedAccountMsg');
  $('#blockedEnquiryBtn').textContent = '💬 ' + tr('enquiryBtn');
  $('#loginHelpBtn').textContent = tr('needHelpBtn');
  $('#pausedHeading').textContent = tr('pausedHeading');
  $('#retryAppStatusBtn').textContent = tr('retryBtn');
  $('#switchAdminFromPausedBtn').textContent = tr('adminLoginBtn');
  $('#legendPole').textContent = tr('legendPole');
  $('#legendPending').textContent = tr('legendPending');
  $('#legendMe').textContent = tr('legendMe');
  $('#openLocDetailsBtn').textContent = tr('accStepsBtn');
  $('#getLocBtn').textContent = currentLoc ? tr('refreshLocBtn') : tr('getLocBtn');
  $('#addrLabel').textContent = tr('addrLabel');
  if (!currentLoc) $('#detectedAddrText').textContent = tr('tapLocHint');
  $('#selectPoleLabel').textContent = tr('selectPoleLabel');
  $('#submitPoleBtn').textContent = tr('submitPoleBtn');
  $('#navSurveyBtn').textContent = tr('navSurvey');
  $('#navDashBtn').textContent = tr('navDash');
  $('#admNavOverviewBtn').textContent = tr('admNavOverview');
  $('#admNavOrdersBtn').textContent = tr('admNavOrders');
  $('#sheetCloseBtn').textContent = tr('sheetClose');
  $('#rewardsOverviewHeading').textContent = tr('rewardsOverviewHeading');
  $('#refreshDashBtn').textContent = tr('refreshBtn');
  $('#lblTodayGiftStat').textContent = tr('lblTodayGiftStat');
  $('#lblLifetimeGiftStat').textContent = tr('lblLifetimeGiftStat');
  $('#lblPendingSpinStat').textContent = tr('lblPendingSpinStat');
  $('#lblPoleCounts').textContent = tr('lblPoleCounts');
  $('#lblSpinBtn').textContent = tr('spinBtn');
  $('#openHistorySheetBtn').textContent = tr('historyBtn');
  $('#lblNotifsBtn').textContent = tr('notifsBtn');
  $('#giftWalletHeading').textContent = tr('giftWalletHeading');
  $('#lblGiftAvail').textContent = tr('lblGiftAvail');
  $('#lblGiftResSpent').textContent = tr('lblGiftResSpent');
  $('#shopAmazonBtn').textContent = tr('amazon');
  $('#shopFlipkartBtn').textContent = tr('flipkart');
  $('#shopMeeshoBtn').textContent = tr('meesho');
  $('#openGiftReqBtn').textContent = tr('reqGiftBtn');
  $('#lblMyGiftsBtn').textContent = tr('myGiftsBtn');
  $('#admOverviewHeading').textContent = tr('admOverviewHeading');
  $('#adminRefreshBtn').textContent = tr('refreshBtn');
  $('#lblAdmPoles').textContent = tr('lblAdmPoles');
  $('#lblAdmSurveyors').textContent = tr('lblAdmSurveyors');
  $('#lblAdmBonusPool').textContent = tr('lblAdmBonusPool');
  $('#lblAdmOrders').textContent = tr('lblAdmOrders');
  $('#admSendNotifBtn').textContent = tr('admSendNotifBtn');
  $('#admAppControlBtn').textContent = tr('admAppControlBtn');
  $('#admSurveyorsHeading').textContent = tr('admSurveyorsHeading');
  $('#admOrdersHeading').textContent = tr('admOrdersHeading');
  $('#admPollGmailBtn').textContent = tr('admPollGmailBtn');
  $('#webUpdateLink').textContent = tr('installApk');
  $('#poleSerialPill').textContent = tr('serialPrefix') + ': ' + nextPoleSerial;
  renderAutoSyncButton();
  updateMapFsButtons();
  renderOfflinePill();
  renderPoleGrid();
  if (dashboardData) renderSurveyorDashboard();
  if (adminData) renderAdminOverview();
}

$('#langToggleBtn').onclick = () => {
  lang = lang === 'ta' ? 'en' : 'ta';
  localStorage.setItem(KEYS.LANG, lang);
  applyLanguage();
};

/* ==================== UNIFIED PROGRESSIVE LOGIN FLOW ==================== */

let webLoginStep = 0; // 0 = Mobile Input, 1 = Password/PIN Verify, 2 = New Registration
let isNewWebRegistration = false;
let isAdminAccountMatch = false;
let webExistingNameHint = '';

function renderWebLoginState() {
  $('#srvStepMobile').classList.toggle('hide', webLoginStep !== 0);
  $('#srvStepPin').classList.toggle('hide', webLoginStep === 0);
  isNewWebRegistration = webLoginStep === 2;
  $('#regNameField').classList.toggle('hide', !isNewWebRegistration);
  $('#stepPinIcon').textContent = isAdminAccountMatch ? '🛡' : (isNewWebRegistration ? '📝' : '🔒');
  $('#stepPinTitle').textContent = isAdminAccountMatch ? tr('lblAdminPin') : (isNewWebRegistration ? tr('newUserTitle') : tr('pinStepTitle'));
  const cleanP = ($('#loginPhone').value || '').replace(/\D+/g, '').slice(-10);
  $('#stepPinSub').textContent = '+91 ' + cleanP + (!isNewWebRegistration && webExistingNameHint ? ' · ' + webExistingNameHint : '');
  $('#loginSubmitBtn').textContent = isNewWebRegistration ? tr('registerSignInBtn') : tr('signInBtn');
}

$('#togglePinVisBtn').onclick = () => {
  const el = $('#loginPin');
  const show = el.type === 'password';
  el.type = show ? 'text' : 'password';
  $('#togglePinVisBtn').textContent = show ? '🙈' : '👁';
};

$('#loginPhone').addEventListener('input', () => {
  const digits = ($('#loginPhone').value || '').replace(/\D+/g, '').slice(0, 10);
  $('#loginPhone').value = digits;
  $('#mobileContinueBtn').disabled = digits.length < 10;
});

$('#mobileContinueBtn').onclick = async () => {
  const phone = ($('#loginPhone').value || '').replace(/\D+/g, '').slice(-10);
  if (phone.length < 10) return toast(tr('voiceMobile'));
  const btn = $('#mobileContinueBtn');
  btn.disabled = true;
  try {
    let lookup = { exists: true, isAdmin: false, name: '', active: true };
    try {
      lookup = await apiGet('/check-account', { phone });
    } catch (e) {
      if (navigator.onLine && /paused|deactivated/i.test(e.message)) throw e;
    }
    if (!lookup.active) return toast(lang === 'ta' ? 'நிர்வாகியால் கணக்கு முடக்கப்பட்டுள்ளது' : 'Account deactivated by Admin');
    isAdminAccountMatch = Boolean(lookup.isAdmin);
    webExistingNameHint = lookup.name || '';
    webLoginStep = lookup.exists ? 1 : 2;
    renderWebLoginState();
    speakGuidance(isNewWebRegistration ? tr('voiceReg') : tr('voicePin'));
  } catch (err) {
    toast(err.message);
  } finally {
    btn.disabled = ($('#loginPhone').value || '').length < 10;
  }
};

$('#changeMobileBtn').onclick = () => {
  webLoginStep = 0;
  isAdminAccountMatch = false;
  $('#loginPin').value = '';
  $('#loginPin').type = 'password';
  $('#togglePinVisBtn').textContent = '👁';
  $('#loginName').value = '';
  renderWebLoginState();
};

$('#voiceGuideBtn').onclick = () => {
  const msg = (webLoginStep === 1 ? tr('voicePin') : (webLoginStep === 2 ? tr('voiceReg') : tr('voiceMobile')));
  speakGuidance(msg);
};

$('#loginHelpBtn').onclick = () => {
  speakGuidance(lang === 'ta' ? 'உங்கள் 10 இலக்க கைபேசி எண்ணை உள்ளிட்டு தொடரவும்.' : 'Enter your 10 digit mobile number and tap Continue.');
  openSheet(tr('needHelpBtn'), tr('helpBodyHtml'));
};

$('#googleLoginBtn').onclick = () => {
  openSheet(tr('googleBtnTxt'),
    '<div class="field"><label>Google Email</label><input class="input" id="modalGoogleEmail" type="email" autocomplete="email" placeholder="name@gmail.com"></div>' +
    '<div class="field hide" id="modalGooglePwWrap"><label>' + tr('pinPlaceholderLabel') + '</label><div class="pw-wrap"><input class="input" id="modalGooglePw" type="password"><button class="pw-eye" id="modalTogglePw" type="button">👁</button></div></div>' +
    '<button class="big-btn" id="modalGoogleGoBtn" type="button">' + tr('continueBtn') + '</button>'
  );
  $('#modalTogglePw').onclick = () => {
    const pw = $('#modalGooglePw');
    const show = pw.type === 'password';
    pw.type = show ? 'text' : 'password';
    $('#modalTogglePw').textContent = show ? '🙈' : '👁';
  };
  $('#modalGoogleGoBtn').onclick = async () => {
    const email = ($('#modalGoogleEmail').value || '').trim().toLowerCase();
    if (!email || !email.includes('@')) return toast(lang === 'ta' ? 'சரியான மின்னஞ்சலை உள்ளிடவும்' : 'Enter a valid email');
    const name = email.split('@')[0];
    const dev = getWebDeviceTelemetry();
    try {
      const lookup = await apiGet('/check-account', { email }).catch(() => ({ isAdmin: false }));
      const pw = ($('#modalGooglePw').value || '').trim();
      if (lookup.isAdmin && !pw) {
        $('#modalGooglePwWrap').classList.remove('hide');
        return toast(lang === 'ta' ? 'நிர்வாகி கடவுச்சொல்லை உள்ளிடவும்' : 'Enter Admin Password');
      }
      const res = await apiPost('/login', { name, email, phone: '', pin: pw, password: pw, ...dev });
      if (res.unpublished) { closeSheet(); return; }
      if (!res.ok) throw new Error(res.error || 'Login failed');
      if (res.role === 'ADMIN') {
        session = { role: 'ADMIN', name: res.name || 'Admin', adminPin: pw, identifier: email, deviceId: res.deviceId || dev.deviceId };
      } else {
        session = { role: 'SURVEYOR', surveyorId: res.surveyorId || '', name: res.name || name, email: res.email || email, phone: res.phone || '' };
      }
      writeJson(KEYS.SESSION, session);
      closeSheet();
      bootSession();
    } catch (err) {
      toast(err.message);
    }
  };
};

$('#loginSubmitBtn').onclick = async () => {
  const btn = $('#loginSubmitBtn');
  btn.disabled = true;
  try {
    const phone = ($('#loginPhone').value || '').replace(/\D+/g, '').slice(-10);
    const pin = $('#loginPin').value.trim();
    const rawName = $('#loginName').value.trim();
    const name = rawName || webExistingNameHint;
    if (!isAdminAccountMatch && isNewWebRegistration && !rawName) return toast(tr('lblLoginName'));
    if (pin.length < 4) return toast(tr('pinPlaceholderLabel'));
    const dev = getWebDeviceTelemetry();
    let res;
    try {
      res = await apiPost('/login', { name, email: '', phone, identifier: phone, pin, password: pin, ...dev });
      if (res.unpublished) return;
      if (!res.ok) throw new Error(res.error || 'Login failed');
    } catch (e) {
      if (navigator.onLine && /PIN|password|device|deactivated|blocked|paused|register|Admin/i.test(e.message)) throw e;
      res = { role: 'SURVEYOR', surveyorId: '', name: name || ('Surveyor ' + phone.slice(-4)), phone };
    }
    if (res.role === 'ADMIN') {
      session = {
        role: 'ADMIN',
        name: res.name || 'Admin',
        adminPin: pin,
        identifier: phone,
        deviceId: res.deviceId || dev.deviceId
      };
    } else {
      session = { role: 'SURVEYOR', surveyorId: res.surveyorId || '', name: res.name || name, email: res.email || '', phone: res.phone || phone };
    }
    writeJson(KEYS.SESSION, session);
    webLoginStep = 0;
    isAdminAccountMatch = false;
    bootSession();
  } catch (err) {
    toast(err.message);
  } finally {
    btn.disabled = false;
  }
};

$('#logoutBtn').onclick = async () => {
  const prev = session;
  session = null;
  localStorage.removeItem(KEYS.SESSION);
  if (prev && prev.role === 'ADMIN' && prev.deviceId) {
    await apiPost('/admin/logout', { deviceId: prev.deviceId }).catch(() => {});
  }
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
    $('#enquiryTopBtn').classList.add('hide');
    $('#profileTopBtn').classList.add('hide');
    $('#logoutBtn').classList.add('hide');
    checkAppStatus(false);
    return;
  }
  $('#loginView').classList.add('hide');
  $('#logoutBtn').classList.remove('hide');
  $('#enquiryTopBtn').classList.remove('hide');
  $('#profileTopBtn').classList.toggle('hide', session.role === 'ADMIN');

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
    renderAutoSyncButton();
    if (autoSyncEnabled && navigator.onLine) syncOfflineQueue(true);
    refreshNextPole();
    loadSurveyorDashboard(true);
    refreshMapMarkers();
    captureWebLocation(false);
    startAutoGpsTimer();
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

function updateMapFsButtons() {
  const srvFs = $('#srvMapCard')?.classList.contains('map-card-fs');
  const admFs = $('#admMapCard')?.classList.contains('map-card-fs');
  if ($('#toggleSrvMapFsBtn')) $('#toggleSrvMapFsBtn').textContent = srvFs ? tr('minimizeBtn') : tr('fullViewBtn');
  if ($('#toggleAdmMapFsBtn')) $('#toggleAdmMapFsBtn').textContent = admFs ? tr('minimizeBtn') : tr('fullViewBtn');
}

function toggleMapFullscreen(cardId, mapInstance) {
  const card = $(cardId);
  if (!card) return;
  card.classList.toggle('map-card-fs');
  updateMapFsButtons();
  if (mapInstance) setTimeout(() => mapInstance.invalidateSize(), 120);
}
$('#toggleSrvMapFsBtn').onclick = () => toggleMapFullscreen('#srvMapCard', leafletMap);
$('#toggleAdmMapFsBtn').onclick = () => toggleMapFullscreen('#admMapCard', adminMap);
document.addEventListener('keydown', e => {
  if (e.key !== 'Escape') return;
  if ($('#srvMapCard')?.classList.contains('map-card-fs')) toggleMapFullscreen('#srvMapCard', leafletMap);
  if ($('#admMapCard')?.classList.contains('map-card-fs')) toggleMapFullscreen('#admMapCard', adminMap);
});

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

  if (focusedPoleOnMap) {
    const fMarker = L.marker([focusedPoleOnMap.lat, focusedPoleOnMap.lng], { icon: makePoleIcon('pending') })
      .bindPopup('📍 ' + focusedPoleOnMap.poleId + ' · ' + (focusedPoleOnMap.address || ''))
      .addTo(leafletLayer);
    leafletMap.setView([focusedPoleOnMap.lat, focusedPoleOnMap.lng], 19);
    setTimeout(() => fMarker.openPopup(), 120);
  } else if (currentLoc) {
    L.marker([currentLoc.lat, currentLoc.lng], { icon: makePoleIcon('me') })
      .bindPopup('My Location (±' + currentLoc.accuracy + 'm)')
      .addTo(leafletLayer);
    leafletMap.setView([currentLoc.lat, currentLoc.lng], 18);
  }
}

$('#backToMyLocBtn').onclick = () => {
  focusedPoleOnMap = null;
  $('#focusedPoleBar').classList.add('hide');
  renderMapMarkers();
  captureWebLocation(false);
};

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
    img.alt = lang === 'ta' ? pt.ta : pt.en;
    const txt = document.createElement('div');
    txt.className = 'pole-txt';
    const strong = document.createElement('strong');
    strong.textContent = lang === 'ta' ? pt.ta : pt.en;
    txt.append(strong);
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
    banner.textContent = tr('alreadySurveyed') + ' (' + (nearest.poleId || '') + ' · ' + nearest.distanceMeters + tr('awaySuffix') + ')';
  } else {
    banner.classList.add('ok');
    banner.textContent = tr('locVerified');
  }
  updateSubmitButtonState();
}

function captureWebLocation(isAuto = false) {
  if (!navigator.geolocation) {
    if (!isAuto) toast(lang === 'ta' ? 'இந்த சாதனத்தில் இருப்பிடம் கிடைக்கவில்லை' : 'GPS unavailable on this device');
    return;
  }
  const btn = $('#getLocBtn');
  if (!isAuto) {
    btn.disabled = true;
    btn.textContent = tr('gettingGps');
  }
  navigator.geolocation.getCurrentPosition(async pos => {
    const c = pos.coords;
    const lat = Number(c.latitude.toFixed(6));
    const lng = Number(c.longitude.toFixed(6));
    const acc = Number(c.accuracy.toFixed(1));

    const moved = !currentLoc || haversineMeters(currentLoc.lat, currentLoc.lng, lat, lng) > 4;
    currentLoc = {
      lat, lng, accuracy: acc,
      parts: currentLoc?.parts || {},
      formatted: currentLoc?.formatted || (lat + ', ' + lng),
      capturedAt: new Date().toISOString()
    };
    writeJson(KEYS.LAST_LOC, currentLoc);
    $('#accBadge').textContent = '±' + acc + 'm';
    if (!currentLoc.parts?.street) $('#detectedAddrText').textContent = lat + ', ' + lng + '…';
    btn.disabled = false;
    btn.textContent = tr('refreshLocBtn');
    renderMapMarkers();
    updateSubmitButtonState();

    if (moved || !isAuto) {
      const [geo] = await Promise.all([
        reverseGeocodeFast(lat, lng),
        checkDuplicateNearby(lat, lng),
        isAuto ? Promise.resolve() : refreshMapMarkers()
      ]);
      if (currentLoc && currentLoc.lat === lat && currentLoc.lng === lng) {
        currentLoc.parts = geo.parts;
        currentLoc.formatted = geo.formatted || (lat + ', ' + lng);
        $('#detectedAddrText').textContent = currentLoc.formatted;
        writeJson(KEYS.LAST_LOC, currentLoc);
      }
    }
  }, () => {
    btn.disabled = false;
    if (!isAuto) {
      btn.textContent = tr('retryLocBtn');
      toast(lang === 'ta' ? 'இருப்பிடத்தை இயக்கவும் மற்றும் அனுமதி வழங்கவும்.' : 'Location unavailable. Turn ON GPS & allow permission.');
    }
  }, { enableHighAccuracy: true, timeout: 7000, maximumAge: 4000 });
}

function startAutoGpsTimer() {
  clearInterval(gpsAutoTimer);
  const sel = $('#gpsIntervalSelect');
  if (sel) sel.value = String(gpsIntervalSec);
  gpsAutoTimer = setInterval(() => {
    if (session && session.role === 'SURVEYOR' && !$('#surveyorApp').classList.contains('hide') && !$('#srvPage1').classList.contains('hide')) {
      captureWebLocation(true);
    }
  }, Math.max(5, gpsIntervalSec) * 1000);
}

if ($('#gpsIntervalSelect')) {
  $('#gpsIntervalSelect').onchange = () => {
    gpsIntervalSec = Number($('#gpsIntervalSelect').value || 5);
    localStorage.setItem(KEYS.GPS_INTERVAL, String(gpsIntervalSec));
    startAutoGpsTimer();
    toast((lang === 'ta' ? 'இருப்பிட புதுப்பிப்பு: ' : 'Auto GPS interval: ') + gpsIntervalSec + 's');
  };
}

$('#getLocBtn').onclick = () => captureWebLocation(false);

$('#openLocDetailsBtn').onclick = () => {
  const ta = lang === 'ta';
  const html = currentLoc
    ? '<div class="list-item"><strong>' + (ta ? 'அட்சரேகை' : 'Latitude') + ':</strong> ' + currentLoc.lat +
      '<br><strong>' + (ta ? 'தீர்க்கரேகை' : 'Longitude') + ':</strong> ' + currentLoc.lng +
      '<br><strong>' + (ta ? 'துல்லியம்' : 'GPS Accuracy') + ':</strong> ±' + currentLoc.accuracy +
      '<br><strong>' + (ta ? 'நடைகள்' : 'Steps') + ':</strong> ' + stepCounter +
      '<br><strong>' + tr('addrLabel') + ':</strong> ' + (currentLoc.formatted || '-') + '</div>'
    : '<p>' + tr('tapLocHint') + '</p>';
  openSheet(tr('accStepsBtn'), html);
};

/* ==================== SUBMIT SURVEY (OFFLINE-FIRST) ==================== */

async function refreshNextPole() {
  try {
    const res = await apiGet('/next-pole');
    if (res.ok && res.nextPoleId) {
      nextPoleSerial = res.nextPoleId;
      $('#poleSerialPill').textContent = tr('serialPrefix') + ': ' + nextPoleSerial;
    }
  } catch {}
}

function incrementLocalPoleSerial(code) {
  const m = String(code || 'ecpo-1').match(/^(.*?)(\d+)$/);
  return m ? (m[1] + (Number(m[2]) + 1)) : 'ecpo-2';
}

function renderAutoSyncButton() {
  const btn = $('#autoSyncToggleBtn');
  if (!btn) return;
  if (autoSyncEnabled) {
    btn.textContent = lang === 'ta' ? '🔄 Auto Sync: ஆன்' : '🔄 Auto Sync: ON';
    btn.className = 'btn-sm primary';
  } else {
    btn.textContent = lang === 'ta' ? '📴 ஆஃப்லைன் (Sync ஆஃப்)' : '📴 Offline-First (Sync OFF)';
    btn.className = 'btn-sm warn';
  }
}

$('#autoSyncToggleBtn').onclick = () => {
  autoSyncEnabled = !autoSyncEnabled;
  localStorage.setItem(KEYS.AUTO_SYNC, autoSyncEnabled ? 'true' : 'false');
  renderAutoSyncButton();
  if (autoSyncEnabled && navigator.onLine && readJson(KEYS.OFFLINE_QUEUE, []).length > 0) {
    syncOfflineQueue(false);
  }
};

function saveWebSurveyOfflineFirst(payload) {
  const queue = readJson(KEYS.OFFLINE_QUEUE, []);
  queue.push({
    ...payload,
    lat: currentLoc.lat,
    lng: currentLoc.lng,
    poleType: selectedPoleType,
    localPoleId: nextPoleSerial,
    address: currentLoc.formatted
  });
  writeJson(KEYS.OFFLINE_QUEUE, queue);
  nextPoleSerial = incrementLocalPoleSerial(nextPoleSerial);
  localStorage.setItem(KEYS.NEXT_POLE, nextPoleSerial);
  $('#poleSerialPill').textContent = tr('serialPrefix') + ': ' + nextPoleSerial;
  lastSubmittedSteps = stepCounter;
  renderOfflinePill();
  renderMapMarkers();
  resetAfterSubmit();
  toast(autoSyncEnabled
    ? (lang === 'ta' ? 'ஆஃப்லைனில் சேமிக்கப்பட்டது — இணையம் வந்ததும் இணையும்!' : 'Saved Offline — Will auto-sync when online!')
    : (lang === 'ta' ? 'போனில் சேமிக்கப்பட்டது (Auto-Sync ஆஃப்) — தேவையானபோது Sync செய்யவும்!' : 'Saved on Device (Auto-Sync OFF) — Tap Sync when ready!'));
}

$('#submitPoleBtn').onclick = async () => {
  if (!currentLoc || !selectedPoleType || isDuplicateBlocked) return;
  const btn = $('#submitPoleBtn');
  btn.disabled = true;
  btn.textContent = tr('savingBtn');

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

  if (!autoSyncEnabled || !navigator.onLine) {
    saveWebSurveyOfflineFirst(payload);
    btn.textContent = tr('submitPoleBtn');
    updateSubmitButtonState();
    return;
  }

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
      localStorage.setItem(KEYS.NEXT_POLE, nextPoleSerial);
      $('#poleSerialPill').textContent = tr('serialPrefix') + ': ' + nextPoleSerial;
    }
    const savedId = res.id || surveyId;
    pendingSpinSurveyIds = [...pendingSpinSurveyIds, savedId];
    writeJson(KEYS.PENDING_SPINS, pendingSpinSurveyIds);
    toast('✓ ' + (res.poleId || 'Pole') + (lang === 'ta' ? ' சேமிக்கப்பட்டது! பரிசு சக்கரத்தை சுழற்றுங்கள்!' : ' Saved! Spin Wheel for Gift Reward!'));
    resetAfterSubmit();
    await Promise.all([loadSurveyorDashboard(true), refreshMapMarkers()]);
    if (res.spinAvailable !== false && !dashboardData?.spinStatus?.spinUsedToday) {
      openSpinWheelModal(savedId);
    }
  } catch {
    saveWebSurveyOfflineFirst(payload);
  } finally {
    btn.textContent = tr('submitPoleBtn');
    updateSubmitButtonState();
  }
};

function resetAfterSubmit() {
  selectedPoleType = '';
  currentLoc = null;
  isDuplicateBlocked = false;
  $('#detectedAddrText').textContent = tr('tapLocHint');
  $('#accBadge').textContent = '';
  $('#dupStatusBanner').classList.add('hide');
  renderPoleGrid();
  updateSubmitButtonState();
}

function renderOfflinePill() {
  const queue = readJson(KEYS.OFFLINE_QUEUE, []);
  const pill = $('#offlineSyncPill');
  if (queue.length > 0) {
    pill.textContent = '⏳ ' + queue.length + ' ' + tr('pendingSyncTap');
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
window.addEventListener('online', () => {
  if (autoSyncEnabled) syncOfflineQueue(false);
});

/* ==================== DASHBOARD, SALARY, GIFT ORDERS & HISTORY ==================== */

async function loadSurveyorDashboard(silent = false) {
  if (!session || session.role !== 'SURVEYOR') return;
  try {
    const res = await apiGet('/dashboard', { surveyorId: session.surveyorId || '', surveyor: session.name });
    if (res.ok) {
      dashboardData = res;
      $('#blockedBanner').classList.add('hide');
      if (res.surveyor?.surveyorId && !session.surveyorId) {
        session.surveyorId = res.surveyor.surveyorId;
        writeJson(KEYS.SESSION, session);
      }
      if (res.deliveryBook && (res.deliveryBook.deliveryAddress || res.deliveryBook.receiverMobile || res.deliveryBook.deliveryPincode)) {
        writeJson(KEYS.DELIVERY_ADDR, res.deliveryBook);
      }
      writeJson(KEYS.DASH_CACHE, res);
    }
  } catch (e) {
    if (e.payload && e.payload.blocked) {
      $('#blockedBanner').classList.remove('hide');
      const unreadChat = e.payload.unreadChatCount || 0;
      $('#chatInlineCount').textContent = unreadChat;
      if (unreadChat > 0) {
        $('#chatTopBadge').textContent = unreadChat;
        $('#chatTopBadge').classList.remove('hide');
      } else {
        $('#chatTopBadge').classList.add('hide');
      }
      toast(e.message);
      return;
    }
    if (!silent) toast('Offline — showing cached dashboard');
  }
  renderSurveyorDashboard();
}

function renderSurveyorDashboard() {
  const d = dashboardData;
  if (!d) return;
  $('#blockedBanner').classList.toggle('hide', !(d.surveyor && d.surveyor.active === false));
  if (d.appConfig) {
    currentAppConfig = d.appConfig;
    renderWebUpdateBanner(d.appConfig);
  }
  $('#dashSurveyorTitle').textContent = session.name + (session.surveyorId ? ' (' + session.surveyorId + ')' : '') + (session.email ? ' · ' + session.email : '');
  $('#todayStatsPill').textContent = tr('todayPrefix') + ': ' + (d.stats?.todayPoles || 0) + ' | ' + tr('giftPrefix') + ': ₹' + Number(d.stats?.todayGift || 0).toFixed(2);

  const w = d.giftSummary || {};
  $('#dashPoleCounts').textContent = (d.stats?.totalPoles || 0) + ' / ' + (d.stats?.todayPoles || 0);
  $('#dashTodayGift').textContent = '₹' + Number(d.stats?.todayGift || 0).toFixed(2);
  $('#dashLifetimeGift').textContent = '₹' + Number(w.lifetimeEarned || 0).toFixed(2);
  const spinUsedToday = Boolean(d.spinStatus && d.spinStatus.spinUsedToday);
  $('#dashSpinsCount').textContent = spinUsedToday ? (lang === 'ta' ? 'இன்று முடிந்தது' : '0 (Done)') : '1';
  const spinBtnEl = $('#openSpinWheelBtn');
  if (spinBtnEl) {
    spinBtnEl.disabled = spinUsedToday;
    spinBtnEl.style.opacity = spinUsedToday ? '0.55' : '1';
    $('#lblSpinBtn').textContent = spinUsedToday
      ? (lang === 'ta' ? 'இன்று சுழற்றப்பட்டது ✓' : 'Spun Today ✓')
      : (lang === 'ta' ? 'சுழற்றி வெல்லு' : 'Spin & Win');
  }
  $('#giftAvail').textContent = '₹' + Number(w.availableBalance || 0).toFixed(2);
  $('#giftResSpent').textContent = '₹' + Number(w.reservedAmount || 0).toFixed(2) + ' / ₹' + Number(w.spentAmount || 0).toFixed(2);

  $('#myOrdersCount').textContent = (d.orders || []).length;
  const unread = d.unreadNotifications || 0;
  $('#notifBadge').textContent = unread;
  $('#notifInlineCount').textContent = unread;
  const unreadChat = d.unreadChatCount || 0;
  $('#chatInlineCount').textContent = unreadChat;
  $('#chatTopBadge').textContent = unreadChat;
  $('#chatTopBadge').classList.toggle('hide', unreadChat <= 0);
}

$('#refreshDashBtn').onclick = () => loadSurveyorDashboard(false);
$('#openSpinWheelBtn').onclick = () => {
  if (dashboardData?.spinStatus?.spinUsedToday) {
    toast(lang === 'ta' ? 'ஒரு நாளைக்கு ஒரு முறை மட்டுமே Spin & Win பயன்படுத்த முடியும்!' : 'Spin & Win can only be used once per day!');
    return;
  }
  openSpinWheelModal(pendingSpinSurveyIds[0] || '');
};

function openSpinWheelModal(targetSurveyId = '') {
  if (dashboardData?.spinStatus?.spinUsedToday) {
    toast(lang === 'ta' ? 'ஒரு நாளைக்கு ஒரு முறை மட்டுமே Spin & Win பயன்படுத்த முடியும்!' : 'Spin & Win can only be used once per day!');
    return;
  }
  const segments = [0.00, 0.25, 0.50, 0.15, 1.00, 0.35, 0.75, 0.10];
  const colors = ['#9CA3AF', '#206B49', '#E9BD5D', '#2D7E58', '#154730', '#40916C', '#D49F38', '#52B788'];
  openSheet(tr('spinTitle'),
    '<div class="spin-stage"><div class="spin-pointer"></div><canvas id="spinWheelCanvas" width="270" height="270"></canvas></div>' +
    '<div id="spinResultMsg" style="text-align:center;font-weight:800;font-size:15px;color:var(--primary);min-height:24px;margin-bottom:10px"></div>' +
    '<button class="big-btn" id="spinGoBtn" type="button">' + tr('spinStartBtn') + '</button>'
  );

  const canvas = $('#spinWheelCanvas');
  const ctx = canvas.getContext('2d');
  let angle = 0;

  function drawWheel(rot) {
    const cx = 135, cy = 135, r = 128;
    const arc = (Math.PI * 2) / segments.length;
    ctx.clearRect(0, 0, 270, 270);
    for (let i = 0; i < segments.length; i++) {
      const a0 = rot + i * arc;
      ctx.beginPath();
      ctx.moveTo(cx, cy);
      ctx.arc(cx, cy, r, a0, a0 + arc);
      ctx.fillStyle = colors[i];
      ctx.fill();
      ctx.strokeStyle = '#FFFFFF';
      ctx.lineWidth = 2;
      ctx.stroke();

      ctx.save();
      ctx.translate(cx, cy);
      ctx.rotate(a0 + arc / 2);
      ctx.fillStyle = '#FFFFFF';
      ctx.font = 'bold 14px Roboto,sans-serif';
      ctx.textAlign = 'right';
      ctx.fillText('₹' + segments[i].toFixed(2), r - 14, 5);
      ctx.restore();
    }
    ctx.beginPath();
    ctx.arc(cx, cy, 24, 0, Math.PI * 2);
    ctx.fillStyle = '#FFFFFF';
    ctx.fill();
  }
  drawWheel(0);

  $('#spinGoBtn').onclick = () => {
    const btn = $('#spinGoBtn');
    btn.disabled = true;
    const winIdx = Math.floor(Math.random() * segments.length);
    const arc = (Math.PI * 2) / segments.length;
    // Top pointer is at -Math.PI/2
    const targetRot = -Math.PI / 2 - (winIdx + 0.5) * arc + Math.PI * 2 * 6;
    const startRot = angle;
    const startTs = performance.now();
    const dur = 3200;

    function tick(now) {
      const p = Math.min(1, (now - startTs) / dur);
      const ease = 1 - Math.pow(1 - p, 3);
      angle = startRot + (targetRot - startRot) * ease;
      drawWheel(angle);
      if (p < 1) {
        requestAnimationFrame(tick);
      } else {
        const won = segments[winIdx];
        apiPost('/gift/spin', {
          surveyorId: session.surveyorId || '',
          surveyor: session.name,
          surveyId: targetSurveyId || undefined,
          rewardInr: won
        }).then(r => {
          if (!r || !r.ok) {
            const msg = (r && r.error) || (lang === 'ta' ? 'ஒரு நாளைக்கு ஒரு முறை மட்டுமே Spin & Win!' : 'Spin & Win is allowed only once per day!');
            $('#spinResultMsg').textContent = msg;
            toast(msg);
            loadSurveyorDashboard(true);
            return;
          }
          if (targetSurveyId) {
            pendingSpinSurveyIds = pendingSpinSurveyIds.filter(x => x !== targetSurveyId);
            writeJson(KEYS.PENDING_SPINS, pendingSpinSurveyIds);
          }
          const finalWon = r.spinAwarded !== undefined ? Number(r.spinAwarded) : won;
          $('#spinResultMsg').textContent = (lang === 'ta' ? '🎉 பரிசு கிடைத்தது: ₹' : '🎉 You won: ₹') + finalWon.toFixed(2);
          loadSurveyorDashboard(true);
        }).catch(() => {
          $('#spinResultMsg').textContent = '₹' + won.toFixed(2);
        });
      }
    }
    requestAnimationFrame(tick);
  };
}

$('#openHistorySheetBtn').onclick = () => {
  const offline = readJson(KEYS.OFFLINE_QUEUE, []).map(q => ({
    poleId: q.localPoleId || tr('legendPending'),
    poleType: q.poleType,
    address: q.address,
    lat: q.lat,
    lng: q.lng,
    giftInr: 0,
    pending: true,
    createdAt: q.createdAt
  }));
  const remote = dashboardData?.history || [];
  const all = [...offline, ...remote];
  const html = all.length
    ? all.map((h, idx) => {
      const ptObj = POLE_TYPES.find(p => p.key === h.poleType);
      const ptLabel = ptObj ? (lang === 'ta' ? ptObj.ta : ptObj.en) : (h.poleType || '-');
      const hasCoords = Number.isFinite(Number(h.lat)) && Number.isFinite(Number(h.lng)) && Number(h.lat) !== 0;
      const delLabel = lang === 'ta' ? '🗑 தவறானதை நீக்கு' : '🗑 Delete';
      return '<div class="list-item"><div class="row" style="justify-content:space-between"><strong>' + (h.poleId || '-') + ' · ' + ptLabel + '</strong>' +
      '<span class="chip-pill ' + (h.pending ? 'warn' : '') + '">' + (h.pending ? tr('legendPending') : '+₹' + Number(h.giftInr || 0).toFixed(2)) + '</span></div>' +
      '<div style="font-size:12px;color:var(--muted);margin-top:4px">' + (h.address || '-') + '<br>' + (h.createdAt ? new Date(h.createdAt).toLocaleString() : '') + '</div>' +
      '<div class="row" style="gap:8px;margin-top:8px">' +
      (hasCoords ? '<button class="btn-sm soft" data-viewidx="' + idx + '">' + tr('viewOnMapBtn') + '</button>' : '') +
      '<button class="btn-sm danger" data-delidx="' + idx + '">' + delLabel + '</button>' +
      '</div></div>';
    }).join('')
    : '<p>' + tr('noSurveysYet') + '</p>';
  openSheet(tr('historyBtn'), html);
  $('#sheetBody').querySelectorAll('[data-viewidx]').forEach(btn => {
    btn.onclick = () => {
      const item = all[Number(btn.getAttribute('data-viewidx'))];
      if (!item) return;
      focusedPoleOnMap = {
        poleId: item.poleId || 'Pole',
        lat: Number(item.lat),
        lng: Number(item.lng),
        address: item.address || ''
      };
      $('#focusedPoleText').textContent = '📍 ' + focusedPoleOnMap.poleId + ' · ' + (focusedPoleOnMap.address || (focusedPoleOnMap.lat + ', ' + focusedPoleOnMap.lng));
      $('#focusedPoleBar').classList.remove('hide');
      closeSheet();
      showSurveyorPage(1);
      renderMapMarkers();
    };
  });
  $('#sheetBody').querySelectorAll('[data-delidx]').forEach(btn => {
    btn.onclick = async () => {
      const item = all[Number(btn.getAttribute('data-delidx'))];
      if (!item) return;
      const msg = lang === 'ta'
        ? (item.poleId + ' தவறான கணக்கெடுப்பை நீக்கவா?')
        : ('Delete false survey ' + (item.poleId || '') + '?');
      if (!confirm(msg)) return;
      if (item.pending) {
        const q = readJson(KEYS.OFFLINE_QUEUE, []).filter(qItem => qItem.localPoleId !== item.poleId || qItem.createdAt !== item.createdAt);
        writeJson(KEYS.OFFLINE_QUEUE, q);
        toast(lang === 'ta' ? 'ஆஃப்லைன் பதிவு நீக்கப்பட்டது' : 'Pending survey deleted');
        closeSheet();
        renderSurveyorDashboard();
        renderMapMarkers();
        return;
      }
      btn.disabled = true;
      try {
        const out = await apiPost('/survey', {
          surveyType: 'electric_pole',
          action: 'deleteSurvey',
          surveyId: item.surveyId || '',
          poleId: item.poleId || '',
          surveyorId: session?.surveyorId || '',
          surveyor: session?.name || ''
        });
        if (!out.ok) throw new Error(out.error || 'Delete failed');
        toast(lang === 'ta' ? (item.poleId + ' நீக்கப்பட்டது') : (item.poleId + ' deleted'));
        closeSheet();
        await Promise.all([refreshSurveyorDashboard(), refreshNextPole(), refreshMapMarkers()]);
      } catch (e) {
        toast(e.message || 'Delete failed');
        btn.disabled = false;
      }
    };
  });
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
    : '<p>' + tr('noNotifsYet') + '</p>';
  openSheet('🔔 ' + tr('notifsBtn'), html);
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
    '<div class="chip-pill" style="margin-bottom:12px">' + tr('availBalLabel') + ': ₹' + avail.toFixed(2) + '</div>' +
    '<div class="field"><label>' + tr('platformLabel') + '</label><select id="reqPlatform"><option value="Amazon">' + trPlatform('Amazon') + '</option><option value="Flipkart">' + trPlatform('Flipkart') + '</option><option value="Meesho">' + trPlatform('Meesho') + '</option></select></div>' +
    '<div class="field"><label>' + tr('productUrlLabel') + '</label><input class="input" id="reqUrl" placeholder="https://..."></div>' +
    '<div id="extractStatus" class="hide" style="font-size:12px;color:var(--primary);font-weight:700;margin:-4px 0 8px"></div>' +
    '<div class="field"><label>' + tr('productNameLabel') + '</label><input class="input" id="reqName"></div>' +
    '<div class="field"><label>' + tr('productPriceLabel') + '</label><input class="input" id="reqPrice" type="number" step="0.01"></div>' +
    '<div class="field"><label>' + tr('recNameLabel') + '</label><input class="input" id="reqRecName" value="' + (savedAddr.receiverName || session.name) + '"></div>' +
    '<div class="field"><label>' + tr('recMobileLabel') + '</label><input class="input" id="reqMobile" inputmode="numeric" maxlength="10" value="' + (savedAddr.receiverMobile || session.phone || '') + '"></div>' +
    '<div class="field"><label>' + tr('delAddrLabel') + '</label><textarea class="input" id="reqAddr" rows="2">' + (savedAddr.deliveryAddress || '') + '</textarea></div>' +
    '<div class="field"><label>' + tr('delPinLabel') + '</label><input class="input" id="reqPin" inputmode="numeric" maxlength="6" value="' + (savedAddr.deliveryPincode || '') + '"></div>' +
    '<button class="big-btn" id="submitGiftReqBtn" type="button">' + tr('submitOrderBtn') + '</button>';
  openSheet(tr('reqGiftModalTitle'), body);

  let extractTimer = null;
  let lastExtracted = '';
  let lastAutoName = '';
  let lastAutoPrice = '';
  async function runGiftUrlExtract() {
    const raw = ($('#reqUrl').value || '').trim();
    if (!/https?:\/\//i.test(raw) || raw === lastExtracted) return;
    lastExtracted = raw;
    const platEl = $('#reqPlatform');
    if (/flipkart|fkrt/i.test(raw)) platEl.value = 'Flipkart';
    else if (/meesho/i.test(raw)) platEl.value = 'Meesho';
    else platEl.value = 'Amazon';

    const st = $('#extractStatus');
    st.textContent = tr('extractingProduct');
    st.classList.remove('hide');
    try {
      const info = await apiGet('/extract-product', { url: raw });
      if (info && info.ok) {
        if (info.platform) platEl.value = info.platform;
        if (info.resolvedUrl && info.resolvedUrl !== raw) {
          lastExtracted = info.resolvedUrl;
          $('#reqUrl').value = info.resolvedUrl;
        }
        const nameEl = $('#reqName');
        if (info.productName && (!nameEl.value.trim() || nameEl.value.trim() === lastAutoName)) {
          nameEl.value = info.productName;
          lastAutoName = info.productName;
        }
        const priceEl = $('#reqPrice');
        if (info.price && Number(info.price) > 0 && (!priceEl.value.trim() || priceEl.value.trim() === lastAutoPrice)) {
          const pStr = String(Number(info.price));
          priceEl.value = pStr;
          lastAutoPrice = pStr;
        }
      }
    } catch {}
    st.classList.add('hide');
  }
  $('#reqUrl').addEventListener('input', () => {
    clearTimeout(extractTimer);
    extractTimer = setTimeout(runGiftUrlExtract, 380);
  });
  $('#reqUrl').addEventListener('paste', () => {
    clearTimeout(extractTimer);
    extractTimer = setTimeout(runGiftUrlExtract, 150);
  });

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
      toast(tr('orderSentToast'));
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
        '<span class="step-tag ' + (idx < stageIdx ? 'done' : (idx === stageIdx ? 'active' : '')) + '">' + trStage(st) + '</span>'
      ).join('');
      const otpHtml = o.deliveryOtpAvailable
        ? '<div class="otp-box">🔐 OTP: ' + o.deliveryOtp + '</div>'
        : '';
      const canCancel = o.orderStatus === 'REQUEST_RECEIVED' || o.orderStatus === 'APPROVED';
      return '<div class="list-item">' +
        '<div class="row" style="justify-content:space-between"><strong>' + trPlatform(o.platform) + ' · ' + o.productName + '</strong><strong>₹' + Number(o.reservedAmount || 0).toFixed(2) + '</strong></div>' +
        '<div class="stepper">' + stepper + '</div>' +
        '<div style="font-size:12px;color:var(--muted)"><b>' + trStage(o.orderStatus) + '</b>' +
        (o.externalOrderId ? '<br>#' + o.externalOrderId : '') +
        (o.expectedDelivery ? '<br>' + o.expectedDelivery : '') +
        '<br>' + o.receiverName + ', ' + o.deliveryAddress + ' - ' + o.deliveryPincode + '</div>' +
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
  const totalGifts = (adminData.surveyors || []).reduce((acc, s) => acc + Number(s.giftBalance || 0), 0);
  $('#admBonusStat').textContent = '₹' + totalGifts.toFixed(2);
  $('#admOrdersStat').textContent = t.pendingGiftOrders || 0;
  const admDevs = adminData.adminDevices || [];
  $('#admDevCount').textContent = admDevs.length + '/' + (adminData.maxAdminDevices || 3);
  const admUnreadChat = adminData.unreadChatCount || 0;
  $('#admChatBadge').textContent = admUnreadChat;
  $('#chatTopBadge').textContent = admUnreadChat;
  $('#chatTopBadge').classList.toggle('hide', admUnreadChat <= 0);
  if (adminData.appConfig) {
    currentAppConfig = adminData.appConfig;
    const badge = $('#admPublishBadge');
    badge.textContent = currentAppConfig.published ? tr('liveTag') + ' ' + (currentAppConfig.latestVersionName || '2.2.0') : tr('pausedTag');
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
    const isBlocked = s.active === false;
    row.innerHTML = '<div class="row" style="justify-content:space-between"><strong>' + s.name + ' (' + s.poleCount + ' poles)' +
      (isBlocked ? ' <span class="chip-pill err" style="padding:2px 8px;font-size:10px">' + tr('blockedTag') + '</span>' : '') +
      '</strong><span>Gift: ₹' + Number(s.giftBalance || 0).toFixed(2) + '</span></div>' +
      (devLine ? '<div style="font-size:11px;color:var(--primary);margin-top:2px">📱 ' + devLine + '</div>' : '');

    const btnRow = document.createElement('div');
    btnRow.className = 'row';
    btnRow.style.marginTop = '8px';

    const editBtn = document.createElement('button');
    editBtn.className = 'btn-sm soft';
    editBtn.textContent = tr('bonusBtn');
    editBtn.onclick = () => openAdminSalaryModal(s);

    const toggleBtn = document.createElement('button');
    toggleBtn.className = 'btn-sm';
    toggleBtn.style.borderColor = isBlocked ? 'var(--primary)' : '#F2BFBA';
    toggleBtn.style.color = isBlocked ? 'var(--primary)' : 'var(--err)';
    toggleBtn.textContent = isBlocked ? tr('unblockBtn') : tr('blockBtn');
    toggleBtn.onclick = async () => {
      toggleBtn.disabled = true;
      try {
        const res = await apiPost('/admin/toggle-surveyor', {
          adminPin: session.adminPin,
          surveyorId: s.surveyorId,
          surveyorName: s.name,
          active: isBlocked
        });
        if (!res.ok) throw new Error(res.error || 'Failed');
        adminData = res;
        renderAdminOverview();
        toast(isBlocked ? 'Surveyor unblocked' : 'Surveyor blocked');
      } catch (e) { toast(e.message); }
    };

    const chatBtn = document.createElement('button');
    chatBtn.className = 'btn-sm primary';
    chatBtn.textContent = '💬 ' + tr('enquiryBtn');
    chatBtn.onclick = () => openEnquiryChatSheet(s.surveyorId, s.name);

    btnRow.append(editBtn, toggleBtn, chatBtn);
    row.append(btnRow);
    list.append(row);
  });
}

function openAdminSalaryModal(s) {
  openSheet('Gift Bonus Reward — ' + s.name,
    '<div class="field"><label>Reward Budget (₹)</label><input class="input" id="admSalMonthly" type="number" value="' + s.monthlySalary + '"></div>' +
    '<div class="field"><label>Released Bonus (₹)</label><input class="input" id="admSalPaid" type="number" value="' + s.paidSalary + '"></div>' +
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
      toast('Gift reward updated & Surveyor notified!');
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

let chatPollTimer = null;

function openAdminDevicesSheet() {
  const devs = adminData?.adminDevices || [];
  const maxD = adminData?.maxAdminDevices || 3;
  const html = '<div style="font-size:13px;color:var(--muted);margin-bottom:10px">' + devs.length + ' / ' + maxD + ' active slots used</div>' +
    (devs.length
      ? devs.map(d => '<div class="list-item"><div class="row" style="justify-content:space-between"><strong>📱 ' + (d.deviceModel || 'Device') + (d.deviceId === session?.deviceId ? ' (This)' : '') + '</strong>' +
        '<button class="btn-sm" data-remdev="' + d.deviceId + '">' + tr('removeDeviceBtn') + '</button></div>' +
        '<div style="font-size:11px;color:var(--muted);margin-top:4px">' + (d.identifier || '') + ' · ' + (d.deviceOs || '') + '<br>' + (d.lastSeenAt ? new Date(d.lastSeenAt).toLocaleString() : '') + '</div></div>').join('')
      : '<p>No active devices logged in.</p>');
  openSheet(tr('adminDevicesTitle'), html);
  $('#sheetBody').querySelectorAll('[data-remdev]').forEach(btn => {
    btn.onclick = async () => {
      try {
        const res = await apiPost('/admin/remove-device', {
          adminPin: session.adminPin,
          targetDeviceId: btn.getAttribute('data-remdev')
        });
        if (!res.ok) throw new Error(res.error || 'Failed');
        adminData.adminDevices = res.adminDevices || [];
        renderAdminOverview();
        openAdminDevicesSheet();
        toast('Device removed');
      } catch (e) { toast(e.message); }
    };
  });
}

function openAdminEnquiryInbox() {
  const threads = adminData?.chatThreads || [];
  const html = threads.length
    ? threads.map(t => '<div class="list-item" style="cursor:pointer" data-thid="' + (t.surveyorId || '') + '" data-thname="' + (t.surveyorName || '') + '">' +
        '<div class="row" style="justify-content:space-between"><strong>' + (t.surveyorName || 'Surveyor') + '</strong>' +
        (t.unreadCount > 0 ? '<span class="chip-pill err">' + t.unreadCount + '</span>' : '') + '</div>' +
        '<div style="font-size:12px;color:var(--muted);margin-top:4px">' + (t.lastSenderRole === 'ADMIN' ? 'You: ' : '') + (t.lastMessage || '') + '</div></div>').join('')
    : '<p>' + tr('noThreadsYet') + '</p>';
  openSheet('💬 ' + tr('enquiriesBtn'), html);
  $('#sheetBody').querySelectorAll('[data-thname]').forEach(el => {
    el.onclick = () => openEnquiryChatSheet(el.getAttribute('data-thid'), el.getAttribute('data-thname'));
  });
}

async function openEnquiryChatSheet(targetSurveyorId, targetSurveyorName) {
  const isAdm = session?.role === 'ADMIN';
  const sId = isAdm ? (targetSurveyorId || '') : (session?.surveyorId || '');
  const sName = isAdm ? (targetSurveyorName || 'Surveyor') : (session?.name || 'Surveyor');
  const title = isAdm ? ('💬 ' + sName) : ('💬 ' + tr('enquiryBtn'));
  openSheet(title,
    '<div class="chat-thread" id="chatThreadBox">Loading…</div>' +
    '<div class="chat-composer"><input class="input" id="chatMsgInput" placeholder="' + (isAdm ? tr('chatAdminPlaceholder') : tr('chatPlaceholder')) + '">' +
    '<button class="btn-sm primary" id="chatSendBtn" type="button" style="min-height:48px">' + tr('sendBtn') + '</button></div>'
  );

  const renderMsgs = (msgs) => {
    const box = $('#chatThreadBox');
    if (!box) return;
    if (!msgs || !msgs.length) {
      box.innerHTML = '<div style="text-align:center;color:var(--muted);padding:20px 8px">' + tr('noMessagesYet') + '</div>';
      return;
    }
    box.innerHTML = msgs.map(m => {
      const mine = (isAdm && m.senderRole === 'ADMIN') || (!isAdm && m.senderRole === 'SURVEYOR');
      return '<div class="chat-msg ' + (mine ? 'chat-me' : 'chat-them') + '">' +
        '<div>' + String(m.message || '').replace(/</g, '&lt;') + '</div>' +
        '<span class="chat-meta">' + (m.senderName || m.senderRole) + ' · ' + (m.createdAt ? new Date(m.createdAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : '') + '</span></div>';
    }).join('');
    box.scrollTop = box.scrollHeight;
  };

  const refreshThread = async () => {
    if (!$('#chatThreadBox')) {
      clearInterval(chatPollTimer);
      return;
    }
    try {
      const res = await apiGet('/chat', {
        role: isAdm ? 'ADMIN' : 'SURVEYOR',
        adminPin: isAdm ? session.adminPin : '',
        surveyorId: sId,
        surveyor: sName
      });
      renderMsgs(res.messages || []);
      await apiPost('/chat/read', {
        role: isAdm ? 'ADMIN' : 'SURVEYOR',
        adminPin: isAdm ? session.adminPin : '',
        surveyorId: sId,
        surveyorName: sName
      }).catch(() => {});
    } catch {}
  };

  await refreshThread();
  clearInterval(chatPollTimer);
  chatPollTimer = setInterval(refreshThread, 6000);

  $('#chatSendBtn').onclick = async () => {
    const input = $('#chatMsgInput');
    const txt = (input.value || '').trim();
    if (!txt) return;
    $('#chatSendBtn').disabled = true;
    try {
      const res = await apiPost('/chat/send', {
        senderRole: isAdm ? 'ADMIN' : 'SURVEYOR',
        adminPin: isAdm ? session.adminPin : '',
        surveyorId: sId,
        surveyorName: sName,
        senderName: isAdm ? (session.name || 'NelTech Admin') : sName,
        message: txt
      });
      if (!res.ok) throw new Error(res.error || 'Send failed');
      input.value = '';
      renderMsgs(res.messages || []);
    } catch (e) { toast(e.message); }
    finally { $('#chatSendBtn').disabled = false; }
  };
}

$('#openEnquirySheetBtn').onclick = () => openEnquiryChatSheet('', '');
$('#blockedEnquiryBtn').onclick = () => openEnquiryChatSheet('', '');
$('#admEnquiriesBtn').onclick = openAdminEnquiryInbox;
$('#admDevicesBtn').onclick = openAdminDevicesSheet;
$('#enquiryTopBtn').onclick = () => session?.role === 'ADMIN' ? openAdminEnquiryInbox() : openEnquiryChatSheet('', '');
$('#profileTopBtn').onclick = openProfileSheet;
$('#openProfileDashBtn').onclick = openProfileSheet;
$('#srvBottomBannerCard').onclick = () => showSurveyorPage(2);
$('#dashBottomBannerCard').onclick = () => $('#openGiftReqBtn').click();

function openProfileSheet() {
  if (!session || session.role !== 'SURVEYOR') return;
  const savedAddr = readJson(KEYS.DELIVERY_ADDR, {});
  const stats = dashboardData?.stats || {};
  const bal = Number(dashboardData?.giftSummary?.availableBalance || 0).toFixed(2);
  const body =
    '<div class="list-item">' +
      '<strong>👤 ' + session.name + (session.surveyorId ? ' (' + session.surveyorId + ')' : '') + '</strong>' +
      '<div style="font-size:12px;color:var(--muted);margin-top:4px">' +
        (session.phone ? '📞 +91 ' + session.phone + '<br>' : '') +
        (session.email ? '✉ ' + session.email + '<br>' : '') +
        '⚡ ' + tr('lblPoleCounts') + ': ' + (stats.totalPoles || 0) + ' / ' + (stats.todayPoles || 0) + ' · 🎁 ₹' + bal +
      '</div>' +
    '</div>' +
    '<div class="field"><label>' + tr('lblLoginName') + '</label><input class="input" id="profName" value="' + session.name + '"></div>' +
    '<div class="field"><label>' + tr('recNameLabel') + '</label><input class="input" id="profRecName" value="' + (savedAddr.receiverName || session.name) + '"></div>' +
    '<div class="field"><label>' + tr('recMobileLabel') + '</label><input class="input" id="profRecMobile" inputmode="numeric" maxlength="10" value="' + (savedAddr.receiverMobile || session.phone || '') + '"></div>' +
    '<div class="field"><label>' + tr('delAddrLabel') + '</label><textarea class="input" id="profDelAddr" rows="3">' + (savedAddr.deliveryAddress || '') + '</textarea></div>' +
    '<div class="field"><label>' + tr('delPinLabel') + '</label><input class="input" id="profDelPin" inputmode="numeric" maxlength="6" value="' + (savedAddr.deliveryPincode || '') + '"></div>' +
    '<button class="big-btn" id="saveProfBtn" type="button">' + tr('saveProfileBtn') + '</button>';
  openSheet('👤 ' + tr('profileTitle'), body);

  $('#saveProfBtn').onclick = async () => {
    const nextName = ($('#profName').value || '').trim() || session.name;
    const deliveryBook = {
      receiverName: ($('#profRecName').value || '').trim() || nextName,
      receiverMobile: ($('#profRecMobile').value || '').replace(/\D+/g, '').slice(-10),
      deliveryAddress: ($('#profDelAddr').value || '').trim(),
      deliveryPincode: ($('#profDelPin').value || '').replace(/\D+/g, '').slice(0, 6)
    };
    if (deliveryBook.receiverMobile.length < 10 || !deliveryBook.deliveryAddress || deliveryBook.deliveryPincode.length < 6) {
      return toast(lang === 'ta' ? '10 இலக்க எண், முகவரி & 6 இலக்க அஞ்சல் குறியீடு தேவை' : '10-digit mobile, address & 6-digit pincode required');
    }
    writeJson(KEYS.DELIVERY_ADDR, deliveryBook);
    session.name = nextName;
    writeJson(KEYS.SESSION, session);
    try {
      await apiPost('/profile', {
        surveyorId: session.surveyorId || '',
        currentName: session.name,
        name: nextName,
        ...deliveryBook
      });
    } catch {}
    renderSurveyorDashboard();
    closeSheet();
    toast(tr('profileSavedMsg'));
  };
}

$('#acceptDisclaimerBtn').onclick = () => {
  $('#disclaimerBackdrop').classList.remove('open');
  try { sessionStorage.setItem('epo_disclaimer_shown', '1'); } catch {}
};

setTimeout(() => {
  const sp = $('#webSplash');
  if (sp) sp.classList.add('done');
  setTimeout(() => {
    if (sp) sp.style.display = 'none';
    try {
      if (!sessionStorage.getItem('epo_disclaimer_shown')) {
        $('#disclaimerBackdrop').classList.add('open');
      }
    } catch { $('#disclaimerBackdrop').classList.add('open'); }
  }, 450);
}, 1150);

function openSheet(title, bodyHtml) {
  $('#sheetTitle').textContent = title;
  $('#sheetBody').innerHTML = bodyHtml;
  $('#sheetBackdrop').classList.add('open');
}
function closeSheet() {
  clearInterval(chatPollTimer);
  $('#sheetBackdrop').classList.remove('open');
}
$('#sheetCloseBtn').onclick = closeSheet;
$('#sheetBackdrop').onclick = e => { if (e.target === $('#sheetBackdrop')) closeSheet(); };

function checkQrUrlDistanceLanding() {
  try {
    const qp = new URLSearchParams(location.search || '');
    if (!qp.get('qr') && !qp.get('lat')) return;
    const pole = qp.get('pole') || 'Pole';
    const code = qp.get('code') || '';
    const qLat = parseFloat(qp.get('lat'));
    const qLng = parseFloat(qp.get('lng'));
    if (isNaN(qLat) || isNaN(qLng)) return;
    const title = '📏 ' + pole + (code ? ' · #' + code : '');
    openSheet(title,
      '<div id="qrWebDistBox" style="text-align:center;padding:12px;background:#eef8f2;border-radius:14px;margin-bottom:10px">' +
        '<div style="font-size:13px;color:#54675D">QR Location: ' + qLat.toFixed(6) + ', ' + qLng.toFixed(6) + '</div>' +
        '<div id="qrWebDistVal" style="font-size:24px;font-weight:800;color:#206B49;margin:8px 0">Measuring GPS distance...</div>' +
      '</div>' +
      '<button class="big-btn" id="qrWebRecalcBtn" type="button">📍 Measure Again</button>'
    );
    function measure() {
      const valEl = $('#qrWebDistVal');
      if (!navigator.geolocation) {
        if (valEl) valEl.textContent = 'GPS unavailable in browser';
        return;
      }
      navigator.geolocation.getCurrentPosition(pos => {
        const d = haversineMeters(qLat, qLng, pos.coords.latitude, pos.coords.longitude);
        const txt = d >= 1000 ? ((d / 1000).toFixed(2) + ' km away') : (d.toFixed(1) + ' m away');
        if (valEl) valEl.textContent = txt;
      }, () => {
        if (valEl) valEl.textContent = 'Allow GPS permission to see distance';
      }, { enableHighAccuracy: true, timeout: 10000, maximumAge: 0 });
    }
    const btn = $('#qrWebRecalcBtn');
    if (btn) btn.onclick = measure;
    measure();
  } catch {}
}

applyLanguage();
bootSession();
setTimeout(checkQrUrlDistanceLanding, 1400);
