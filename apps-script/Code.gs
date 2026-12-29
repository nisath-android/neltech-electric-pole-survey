/**
 * NelTech Electric Pole Survey — Unified Google Apps Script Backend
 *
 * Implements:
 * - Fast Survey registration (`ecpo-N` serial, strict 10m cross-surveyor duplicate block, step sensors)
 * - OpenStreetMap pole marker feed (privacy-safe for surveyors)
 * - Surveyor Salary & Account management (`Surveyors` tab)
 * - Gift Ledger (`Gift` tab) + Product Gift Order Requests (`Gift_Orders` tab) with Available/Reserved/Spent tracking
 * - Bidirectional Admin <-> Surveyor Notifications (`Notifications` tab)
 * - NelTech Smart Gift Tracking Engine (Gmail parser + Admin Android NotificationListenerService webhook)
 *
 * Privacy: Never expose Spreadsheet IDs, Drive links, or server URLs in surveyor-facing responses.
 */

const CONFIG = {
  SPREADSHEET_ID: '189tQcG8aax78dRjsFhjVzHftUkYSn0N5wgCc4UVKMsU',
  DRIVE_FOLDER_ID: '1kvyeYnT4z9Up2Kn2lD1tsz9N7JKA651v',
  SURVEY_SHEET: 'Electric Pole Surveys',
  SURVEYOR_SHEET: 'Surveyors',
  GIFT_SHEET: 'Gift',
  GIFT_ORDERS_SHEET: 'Gift_Orders',
  NOTIF_SHEET: 'Notifications',
  CHAT_SHEET: 'Enquiry Chat',
  SURVEY_TYPE: 'electric_pole',
  DUPLICATE_RADIUS_METERS: 10,
  GIFT_MIN_PAISA: 20,
  GIFT_MAX_PAISA: 100,
  DEFAULT_ADMIN_PIN: '2026'
};

// Keep core columns compatible with existing rows while adding sensor/surveyor telemetry cleanly
const SURVEY_HEADERS = [
  'Survey ID', 'Status', 'Surveyor', 'Gift (INR)', 'Created At', 'Updated At',
  'District', 'Local Body', 'Taluk', 'Ward', 'Street', 'Area', 'Village', 'Pincode', 'Landmark',
  'Pole ID', 'No Pole ID Marked', 'Pole Number Present',
  'Latitude', 'Longitude', 'GPS Accuracy (m)', 'Location Source', 'Map Link',
  'Pole Type', 'Purpose', 'Estimated Height (m)', 'Installation Date', 'Current Condition',
  'Street Light Present', 'Street Light Working', 'Visible Cracks', 'Visible Rust',
  'Pole Leaning', 'Tree Branch Obstruction', 'Base Damage', 'Replacement Assessment',
  'Last Inspection Date', 'Maintenance Status', 'Notes',
  'Drive Photo Folder', 'Photo: Full Pole', 'Photo: Pole Number', 'Photo: Base Condition', 'Photo: Damage',
  'QR Data', 'QR Code',
  'Surveyor ID', 'Step Count', 'Step Delta', 'Is Mock Location',
  'Email', 'Device Info'
];

const SURVEYOR_HEADERS = [
  'Surveyor ID', 'Name', 'Phone', 'PIN', 'Active',
  'Monthly Salary (INR)', 'Paid Salary (INR)', 'Pending Salary (INR)',
  'Salary Note', 'Last Paid At', 'Updated At',
  'Email', 'Device Model', 'Device OS', 'App Version', 'Device ID',
  'Delivery Receiver', 'Delivery Mobile', 'Delivery Address', 'Delivery Pincode'
];

const GIFT_HEADERS = [
  'Transaction ID', 'Timestamp', 'Surveyor ID', 'Surveyor',
  'Entry Type', 'Survey ID', 'Gift Request ID', 'Amount (INR)', 'Notes'
];

const GIFT_ORDER_HEADERS = [
  'Gift Request ID', 'Surveyor ID', 'Surveyor Name', 'Platform',
  'Product URL', 'Product Name', 'Requested Price (INR)', 'Delivery Fee (INR)',
  'Reserved Amount (INR)', 'Actual Paid Amount (INR)',
  'Receiver Name', 'Receiver Mobile', 'Delivery Address', 'Delivery Pincode',
  'Order Status', 'External Order ID', 'Tracking URL', 'Expected Delivery',
  'Delivery OTP', 'Status Source', 'Admin Remarks', 'Created At', 'Updated At'
];

const NOTIF_HEADERS = [
  'Notification ID', 'Target Role', 'Target User', 'Title',
  'Message', 'Event Type', 'Ref ID', 'Is Read', 'Created At'
];

const CHAT_HEADERS = [
  'Message ID', 'Thread ID', 'Surveyor ID', 'Surveyor Name', 'Sender Role',
  'Sender Name', 'Message', 'Is Read', 'Created At'
];

const POLE_TYPE_MAP = {
  concrete: 'Concrete Pole',
  transformer: 'Transformer Pole',
  wooden: 'Wooden Pole',
  wood: 'Wooden Pole',
  streetlight: 'Street Light Pole'
};

function doGet(e) {
  try {
    const p = (e && e.parameter) || {};
    const action = sanitizeText_(p.action);

    if (action === 'ping') {
      const cfg = getAppConfig_();
      return jsonResponse_({ ok: true, service: 'neltech-pole-survey', version: '2.1', appConfig: cfg });
    }
    if (action === 'appStatus') {
      return jsonResponse_(Object.assign({ ok: true }, getAppConfig_()));
    }
    if (action === 'nextPoleNumber') {
      const cfg = getAppConfig_();
      if (!cfg.published) return jsonResponse_({ ok: false, unpublished: true, error: cfg.unpublishMsg, appConfig: cfg });
      const sheet = getSurveySheet_();
      const next = peekNextPoleCode_(sheet);
      return jsonResponse_({ ok: true, nextPoleId: next.poleId, nextNumber: next.number });
    }
    if (action === 'nearbyPoles') {
      const cfg = getAppConfig_();
      if (!cfg.published) return jsonResponse_({ ok: false, unpublished: true, error: cfg.unpublishMsg, appConfig: cfg });
      const lat = Number(p.lat), lng = Number(p.lng);
      const radius = Math.max(1, Math.min(500, Number(p.radius || CONFIG.DUPLICATE_RADIUS_METERS)));
      if (!isValidCoord_(lat, lng)) return jsonResponse_({ ok: false, error: 'Valid lat & lng required.' });
      const sheet = getSurveySheet_();
      return jsonResponse_(findNearbyPolesPublic_(sheet, lat, lng, radius, sanitizeText_(p.surveyorId), sanitizeText_(p.surveyor)));
    }
    if (action === 'mapPoles') {
      const cfg = getAppConfig_();
      if (!cfg.published) return jsonResponse_({ ok: false, unpublished: true, error: cfg.unpublishMsg, appConfig: cfg });
      const sheet = getSurveySheet_();
      return jsonResponse_(getMapMarkers_(sheet, sanitizeText_(p.surveyorId), sanitizeText_(p.surveyor), Number(p.lat), Number(p.lng)));
    }
    if (action === 'surveyorDashboard') {
      return jsonResponse_(getSurveyorDashboard(sanitizeText_(p.surveyorId), sanitizeText_(p.surveyor)));
    }
    if (action === 'giftSummary') {
      const dash = getSurveyorDashboard(sanitizeText_(p.surveyorId), sanitizeText_(p.surveyor));
      return jsonResponse_(dash.giftSummary);
    }
    if (action === 'notifications') {
      return jsonResponse_(getNotifications_(sanitizeText_(p.role) || 'SURVEYOR', sanitizeText_(p.user)));
    }
    if (action === 'adminOverview') {
      assertAdminPin_(p.adminPin);
      return jsonResponse_(getAdminOverview_());
    }
    if (action === 'adminGiftOrders') {
      assertAdminPin_(p.adminPin);
      return jsonResponse_(getAdminGiftOrders_());
    }
    if (action === 'extractProduct') {
      return jsonResponse_(extractProductInfo_(p.url || p.text || ''));
    }
    if (action === 'checkAccount') {
      return jsonResponse_(checkSurveyorAccount_(p.phone, p.email));
    }
    if (action === 'chatMessages') {
      const role = sanitizeText_(p.role).toUpperCase() === 'ADMIN' ? 'ADMIN' : 'SURVEYOR';
      if (role === 'ADMIN') assertAdminPin_(p.adminPin);
      return jsonResponse_(getChatMessages_(role, sanitizeText_(p.surveyorId), sanitizeText_(p.surveyor)));
    }
    if (action === 'runMigration143') {
      return jsonResponse_(migrateSurveysToEmail_('nisathmylu@gmail.com', 'nisathmylu'));
    }

    return HtmlService.createHtmlOutputFromFile('Index')
      .setTitle('EPO SURVEY')
      .addMetaTag('viewport', 'width=device-width, initial-scale=1, viewport-fit=cover')
      .setXFrameOptionsMode(HtmlService.XFrameOptionsMode.ALLOWALL);
  } catch (err) {
    return jsonResponse_({ ok: false, error: err && err.message ? err.message : String(err) });
  }
}

function doPost(e) {
  try {
    const raw = (e && e.postData && e.postData.contents) ? e.postData.contents : '{}';
    const payload = JSON.parse(raw);
    const action = sanitizeText_(payload.action);

    if (action === 'loginSurveyor') return jsonResponse_(loginSurveyor_(payload));
    if (action === 'updateProfile') return jsonResponse_(updateSurveyorProfile_(payload));
    if (action === 'loginAdmin') return jsonResponse_(loginAdmin_(payload));
    if (action === 'logoutAdmin') return jsonResponse_(logoutAdmin_(payload));
    if (action === 'adminRemoveDevice') return jsonResponse_(adminRemoveDevice_(payload));
    if (action === 'adminToggleSurveyor') return jsonResponse_(adminToggleSurveyor_(payload));
    if (action === 'sendChatMessage') return jsonResponse_(sendChatMessage_(payload));
    if (action === 'markChatRead') return jsonResponse_(markChatRead_(payload));
    if (action === 'spinGiftReward') return jsonResponse_(spinGiftReward_(payload));
    if (action === 'placeGiftOrder' || action === 'requestGiftOrder') return jsonResponse_(submitGiftOrderRequest_(payload));
    if (action === 'cancelGiftOrder') return jsonResponse_(cancelGiftOrderRequest_(payload));
    if (action === 'markNotificationsRead') return jsonResponse_(markNotificationsRead_(payload));
    if (action === 'adminUpdateSalary') return jsonResponse_(adminUpdateSalary_(payload));
    if (action === 'adminUpdateGiftOrder') return jsonResponse_(adminUpdateGiftOrder_(payload));
    if (action === 'adminSendNotification') return jsonResponse_(adminSendNotification_(payload));
    if (action === 'adminUpdateAppConfig') return jsonResponse_(adminUpdateAppConfig_(payload));
    if (action === 'notificationEvent') return jsonResponse_(ingestNotificationEvent_(payload));
    if (action === 'adminPollEmails') {
      assertAdminPin_(payload.adminPin);
      return jsonResponse_(pollGiftOrderEmails());
    }
    if (action === 'uploadSurveyQr') {
      return jsonResponse_(uploadSurveyQrImage_(payload));
    }
    if (action === 'deleteSurvey') {
      return jsonResponse_(deleteSurvey_(payload));
    }

    return jsonResponse_(saveSurvey(payload));
  } catch (err) {
    return jsonResponse_({ ok: false, error: err && err.message ? err.message : String(err) });
  }
}

/* ==================== APP PUBLISH CONTROL & VERSION CONFIG ==================== */

function getAppConfig_() {
  const props = PropertiesService.getScriptProperties();
  const rawPub = props.getProperty('APP_PUBLISHED');
  const published = rawPub === null ? true : String(rawPub).toLowerCase() !== 'false';
  const unpublishMsg = sanitizeText_(props.getProperty('APP_UNPUBLISH_MSG')) || 'App is paused by Admin. Please check back later.';
  const latestVersionCode = Number(props.getProperty('LATEST_APP_VERSION_CODE') || 2) || 2;
  const latestVersionName = sanitizeText_(props.getProperty('LATEST_APP_VERSION_NAME')) || '2.1.0';
  const updateApkUrl = sanitizeText_(props.getProperty('UPDATE_APK_URL'));
  const updateNotes = sanitizeText_(props.getProperty('UPDATE_NOTES'));
  const updatedAt = sanitizeText_(props.getProperty('APP_CONFIG_UPDATED_AT'));
  return {
    published: published,
    unpublishMsg: unpublishMsg,
    latestVersionCode: latestVersionCode,
    latestVersionName: latestVersionName,
    updateApkUrl: updateApkUrl,
    updateNotes: updateNotes,
    updatedAt: updatedAt
  };
}

function adminUpdateAppConfig_(payload) {
  assertAdminPin_(payload.adminPin);
  const props = PropertiesService.getScriptProperties();
  const prev = getAppConfig_();
  const published = payload.published !== undefined ? Boolean(payload.published) : prev.published;
  const unpublishMsg = payload.unpublishMsg !== undefined
    ? (sanitizeText_(payload.unpublishMsg) || 'App is paused by Admin. Please check back later.')
    : prev.unpublishMsg;
  const latestVersionCode = payload.latestVersionCode !== undefined && payload.latestVersionCode !== ''
    ? Math.max(1, Number(payload.latestVersionCode) || prev.latestVersionCode)
    : prev.latestVersionCode;
  const latestVersionName = payload.latestVersionName !== undefined
    ? (sanitizeText_(payload.latestVersionName) || prev.latestVersionName)
    : prev.latestVersionName;
  const updateApkUrl = payload.updateApkUrl !== undefined ? sanitizeText_(payload.updateApkUrl) : prev.updateApkUrl;
  const updateNotes = payload.updateNotes !== undefined ? sanitizeText_(payload.updateNotes) : prev.updateNotes;
  const nowIso = new Date().toISOString();

  props.setProperties({
    APP_PUBLISHED: published ? 'true' : 'false',
    APP_UNPUBLISH_MSG: unpublishMsg,
    LATEST_APP_VERSION_CODE: String(latestVersionCode),
    LATEST_APP_VERSION_NAME: latestVersionName,
    UPDATE_APK_URL: updateApkUrl,
    UPDATE_NOTES: updateNotes,
    APP_CONFIG_UPDATED_AT: nowIso
  });

  if (payload.sendUpdateNotification === true && updateApkUrl) {
    createNotification_(
      'SURVEYOR',
      'ALL',
      'App Update Ready (v' + latestVersionName + ')',
      (updateNotes ? updateNotes + ' · ' : '') + 'Tap to install update without losing your data.',
      'APP_UPDATE',
      String(latestVersionCode)
    );
  } else if (prev.published && !published) {
    createNotification_('SURVEYOR', 'ALL', 'App Paused by Admin', unpublishMsg, 'APP_UNPUBLISHED', nowIso);
  }

  return Object.assign({ ok: true, appConfig: getAppConfig_() }, getAdminOverview_());
}

/* ==================== SURVEYORS & LOGIN ==================== */

function checkSurveyorAccount_(rawPhone, rawEmail) {
  const cfg = getAppConfig_();
  if (!cfg.published) {
    return { ok: false, unpublished: true, error: cfg.unpublishMsg, appConfig: cfg };
  }
  const phone = sanitizeText_(rawPhone).replace(/\D+/g, '').slice(-10);
  const email = sanitizeText_(rawEmail).toLowerCase();
  if (!phone && !email) throw new Error('Phone or email required');

  const env = getAdminEnvConfig_();
  if ((phone && env.adminPhone && phone === env.adminPhone) || (email && env.adminMail && email === env.adminMail)) {
    return {
      ok: true,
      exists: true,
      isAdmin: true,
      name: 'Admin',
      active: true,
      blocked: false,
      requiresPin: true
    };
  }

  const rows = readAllSurveyors_(getSurveyorSheet_());
  const match = rows.find(function(r) {
    return (email && r.email && r.email.toLowerCase() === email) || (phone && r.phone === phone);
  });
  if (!match) {
    return { ok: true, exists: false, isAdmin: false, name: '', active: true };
  }
  return {
    ok: true,
    exists: true,
    isAdmin: false,
    name: match.name,
    active: match.active,
    blocked: !match.active,
    requiresPin: Boolean(match.pin)
  };
}

function loginSurveyor_(payload) {
  const cfg = getAppConfig_();
  const email = sanitizeText_(payload.email).toLowerCase();
  const rawName = sanitizeText_(payload.name);
  const rawId = sanitizeText_(payload.identifier);
  let phone = sanitizeText_(payload.phone).replace(/\D+/g, '').slice(-10);
  if (!phone && rawId && rawId.indexOf('@') === -1) {
    const d = rawId.replace(/\D+/g, '').slice(-10);
    if (d.length === 10) phone = d;
  }
  let resolvedEmail = email;
  if (!resolvedEmail && rawId && rawId.indexOf('@') !== -1) {
    resolvedEmail = rawId.toLowerCase();
  }

  // Unified Login: check if identifier/phone/email matches Admin env first
  const env = getAdminEnvConfig_();
  const isAdminIdMatch = (phone && env.adminPhone && phone === env.adminPhone) ||
    (resolvedEmail && env.adminMail && resolvedEmail === env.adminMail);
  if (isAdminIdMatch) {
    return loginAdmin_({
      identifier: resolvedEmail || phone,
      phone: phone,
      email: resolvedEmail,
      adminPassword: payload.adminPassword || payload.adminPin || payload.password || payload.pin,
      deviceId: payload.deviceId,
      deviceModel: payload.deviceModel,
      deviceOs: payload.deviceOs
    });
  }

  if (!cfg.published) {
    return { ok: false, unpublished: true, error: cfg.unpublishMsg, appConfig: cfg };
  }
  const name = rawName || (resolvedEmail ? resolvedEmail.split('@')[0] : (phone ? 'Surveyor ' + phone.slice(-4) : ''));
  const pin = sanitizeText_(payload.password || payload.pin);
  const deviceModel = sanitizeText_(payload.deviceModel);
  const deviceOs = sanitizeText_(payload.deviceOs);
  const appVersion = sanitizeText_(payload.appVersion);
  const deviceId = sanitizeText_(payload.deviceId);
  if (!rawName && !resolvedEmail && phone.length < 10) throw new Error('Mobile number, name, or email required');

  const sheet = getSurveyorSheet_();
  const lock = LockService.getScriptLock();
  lock.waitLock(15000);
  try {
    const rows = readAllSurveyors_(sheet);
    let match = rows.find(function(r) {
      return (resolvedEmail && r.email && r.email.toLowerCase() === resolvedEmail)
        || (phone && r.phone === phone)
        || (rawName && r.name.toLowerCase() === rawName.toLowerCase());
    });
    const nowIso = new Date().toISOString();
    if (match) {
      if (match.pin && !resolvedEmail) {
        if (!pin || match.pin !== pin) {
          throw new Error('Incorrect PIN for ' + match.name);
        }
      }
      if (!match.active) {
        return {
          ok: false,
          blocked: true,
          surveyorId: match.surveyorId,
          name: match.name,
          error: 'Your account has been blocked by Admin. Please contact Admin.'
        };
      }
      if (phone && !match.phone) {
        sheet.getRange(match.rowNum, 3).setValue(phone);
        match.phone = phone;
      }
      const nextEmail = resolvedEmail || match.email || '';
      const nextModel = deviceModel || match.deviceModel || '';
      const nextOs = deviceOs || match.deviceOs || '';
      const nextAppVer = appVersion || match.appVersion || '';
      const nextDevId = deviceId || match.deviceId || '';
      sheet.getRange(match.rowNum, 11, 1, 6).setValues([[
        nowIso, nextEmail, nextModel, nextOs, nextAppVer, nextDevId
      ]]);
      match.email = nextEmail;
      match.deviceModel = nextModel;
      match.deviceOs = nextOs;
      match.appVersion = nextAppVer;
      match.deviceId = nextDevId;
    } else {
      if (!rawName && !resolvedEmail) {
        throw new Error('Please enter your full name to register');
      }
      const sid = 'SRV-' + (rows.length + 1).toString().padStart(3, '0');
      const newRow = [
        sid, name, phone, pin || '1234', 'TRUE', 0, 0, 0, 'Not set yet', '', nowIso,
        resolvedEmail, deviceModel, deviceOs, appVersion, deviceId, '', '', '', ''
      ];
      sheet.getRange(sheet.getLastRow() + 1, 1, 1, SURVEYOR_HEADERS.length).setValues([newRow]);
      match = {
        surveyorId: sid, name: name, phone: phone, active: true,
        email: resolvedEmail, deviceModel: deviceModel, deviceOs: deviceOs, appVersion: appVersion, deviceId: deviceId,
        monthlySalary: 0, paidSalary: 0, pendingSalary: 0, salaryNote: 'Not set yet', lastPaidAt: '',
        receiverName: '', receiverMobile: '', deliveryAddress: '', deliveryPincode: ''
      };
    }

    if ((match.email || '').toLowerCase() === 'nisathmylu@gmail.com') {
      ensureNisathmyluMigrationOnce_();
    }

    return {
      ok: true,
      role: 'SURVEYOR',
      surveyorId: match.surveyorId,
      name: match.name,
      phone: match.phone,
      email: match.email || '',
      deviceModel: match.deviceModel || '',
      deviceOs: match.deviceOs || '',
      appVersion: match.appVersion || '',
      deliveryBook: {
        receiverName: match.receiverName || '',
        receiverMobile: match.receiverMobile || '',
        deliveryAddress: match.deliveryAddress || '',
        deliveryPincode: match.deliveryPincode || ''
      },
      appConfig: cfg
    };
  } finally {
    lock.releaseLock();
  }
}

function updateSurveyorProfile_(payload) {
  const cfg = getAppConfig_();
  if (!cfg.published) {
    return { ok: false, unpublished: true, error: cfg.unpublishMsg, appConfig: cfg };
  }
  const surveyorId = sanitizeText_(payload && payload.surveyorId);
  const currentName = sanitizeText_(payload && (payload.currentName || payload.surveyor || payload.name));
  const nextName = sanitizeText_(payload && payload.name);
  const receiverName = sanitizeText_(payload && payload.receiverName) || nextName || currentName;
  const receiverMobile = sanitizeText_(payload && payload.receiverMobile).replace(/\D+/g, '').slice(-10);
  const deliveryAddress = sanitizeText_(payload && payload.deliveryAddress);
  const deliveryPincode = sanitizeText_(payload && payload.deliveryPincode).replace(/\D+/g, '').slice(0, 6);

  if (!surveyorId && !currentName) throw new Error('Surveyor ID or name required');

  const sheet = getSurveyorSheet_();
  const lock = LockService.getScriptLock();
  lock.waitLock(15000);
  try {
    const rows = readAllSurveyors_(sheet);
    const match = rows.find(function(r) {
      return (surveyorId && r.surveyorId === surveyorId) || (currentName && r.name.toLowerCase() === currentName.toLowerCase());
    });
    if (!match) throw new Error('Surveyor record not found');
    if (match.active === false) {
      return { ok: false, blocked: true, error: 'Your account has been blocked by Admin.' };
    }
    const finalName = nextName || match.name;
    const nowIso = new Date().toISOString();
    if (nextName && nextName !== match.name) {
      sheet.getRange(match.rowNum, 2).setValue(finalName);
    }
    sheet.getRange(match.rowNum, 11).setValue(nowIso);
    sheet.getRange(match.rowNum, 18).setNumberFormat('@');
    sheet.getRange(match.rowNum, 20).setNumberFormat('@');
    sheet.getRange(match.rowNum, 17, 1, 4).setValues([[
      receiverName, receiverMobile, deliveryAddress, deliveryPincode
    ]]);
    return {
      ok: true,
      surveyorId: match.surveyorId,
      name: finalName,
      deliveryBook: {
        receiverName: receiverName,
        receiverMobile: receiverMobile,
        deliveryAddress: deliveryAddress,
        deliveryPincode: deliveryPincode
      }
    };
  } finally {
    lock.releaseLock();
  }
}

function stripOuterQuotes_(s) {
  let out = sanitizeText_(s);
  if ((out.startsWith('"') && out.endsWith('"')) || (out.startsWith("'") && out.endsWith("'"))) {
    out = out.slice(1, -1).trim();
  }
  return out;
}

function getAdminEnvConfig_() {
  const rawAll = PropertiesService.getScriptProperties().getProperties();
  const norm = {};
  Object.keys(rawAll).forEach(function(k) {
    norm[String(k).trim().toUpperCase()] = rawAll[k];
  });
  const rawPhone = stripOuterQuotes_(norm['ADMIN_PHONE']);
  const rawMail = stripOuterQuotes_(norm['ADMIN_MAIL']);
  const rawPassword = stripOuterQuotes_(norm['ADMIN_PASSWORD']) || stripOuterQuotes_(norm['ADMIN_PIN']) || CONFIG.DEFAULT_ADMIN_PIN;
  const rawMax = parseInt(stripOuterQuotes_(norm['ADMIN_MAX_DEVICES']) || '3', 10);
  return {
    adminPhone: rawPhone ? rawPhone.replace(/\D+/g, '').slice(-10) : '',
    adminMail: rawMail ? rawMail.toLowerCase() : '',
    adminPassword: rawPassword,
    maxDevices: isNaN(rawMax) || rawMax < 1 ? 3 : Math.min(50, rawMax)
  };
}

function getAdminDevices_() {
  const raw = PropertiesService.getScriptProperties().getProperty('ADMIN_ACTIVE_DEVICES');
  if (!raw) return [];
  try {
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch (e) {
    return [];
  }
}

function saveAdminDevices_(list) {
  PropertiesService.getScriptProperties().setProperty('ADMIN_ACTIVE_DEVICES', JSON.stringify(list || []));
}

function loginAdmin_(payload) {
  const env = getAdminEnvConfig_();
  const password = sanitizeText_(payload && (payload.adminPassword || payload.adminPin || payload.password));
  if (!password || password !== env.adminPassword) {
    throw new Error('Invalid Admin password.');
  }

  const rawIdentifier = sanitizeText_(payload && payload.identifier);
  let phone = sanitizeText_(payload && payload.phone).replace(/\D+/g, '').slice(-10);
  let email = sanitizeText_(payload && payload.email).toLowerCase();
  if (rawIdentifier) {
    if (rawIdentifier.indexOf('@') !== -1 && !email) {
      email = rawIdentifier.toLowerCase();
    } else if (!phone) {
      const digits = rawIdentifier.replace(/\D+/g, '').slice(-10);
      if (digits.length === 10) phone = digits;
    }
  }

  if (env.adminPhone || env.adminMail) {
    const phoneOk = Boolean(env.adminPhone && phone && phone === env.adminPhone);
    const mailOk = Boolean(env.adminMail && email && email === env.adminMail);
    if (!phoneOk && !mailOk) {
      throw new Error('Admin Phone or Email does not match authorized Admin credentials.');
    }
  }

  const deviceId = sanitizeText_(payload && payload.deviceId) || ('ADM-' + Utilities.getUuid().slice(0, 8));
  const deviceModel = sanitizeText_(payload && payload.deviceModel) || 'Browser / Device';
  const deviceOs = sanitizeText_(payload && payload.deviceOs);
  const nowIso = new Date().toISOString();

  const lock = LockService.getScriptLock();
  lock.waitLock(15000);
  try {
    const devices = getAdminDevices_();
    const idx = devices.findIndex(function(d) { return d && d.deviceId === deviceId; });
    if (idx === -1 && devices.length >= env.maxDevices) {
      return {
        ok: false,
        maxDevicesReached: true,
        maxAdminDevices: env.maxDevices,
        activeDeviceCount: devices.length,
        adminDevices: devices,
        error: 'Admin device limit reached (' + devices.length + '/' + env.maxDevices + '). Logout from another device first.'
      };
    }
    const entry = {
      deviceId: deviceId,
      deviceModel: deviceModel,
      deviceOs: deviceOs,
      identifier: email || phone || 'Admin',
      loginAt: idx >= 0 && devices[idx].loginAt ? devices[idx].loginAt : nowIso,
      lastSeenAt: nowIso
    };
    if (idx >= 0) devices[idx] = entry;
    else devices.push(entry);
    saveAdminDevices_(devices);
    return {
      ok: true,
      role: 'ADMIN',
      name: 'NelTech Admin',
      deviceId: deviceId,
      maxAdminDevices: env.maxDevices,
      adminDevices: devices
    };
  } finally {
    lock.releaseLock();
  }
}

function logoutAdmin_(payload) {
  const deviceId = sanitizeText_(payload && payload.deviceId);
  if (!deviceId) return { ok: true };
  const lock = LockService.getScriptLock();
  lock.waitLock(10000);
  try {
    const devices = getAdminDevices_().filter(function(d) { return d && d.deviceId !== deviceId; });
    saveAdminDevices_(devices);
    return { ok: true, adminDevices: devices };
  } finally {
    lock.releaseLock();
  }
}

function adminRemoveDevice_(payload) {
  assertAdminPin_(payload && (payload.adminPin || payload.adminPassword));
  const targetId = sanitizeText_(payload && payload.targetDeviceId);
  const env = getAdminEnvConfig_();
  const lock = LockService.getScriptLock();
  lock.waitLock(10000);
  try {
    const devices = targetId
      ? getAdminDevices_().filter(function(d) { return d && d.deviceId !== targetId; })
      : [];
    saveAdminDevices_(devices);
    return {
      ok: true,
      maxAdminDevices: env.maxDevices,
      adminDevices: devices
    };
  } finally {
    lock.releaseLock();
  }
}

function getAdminPin_() {
  return getAdminEnvConfig_().adminPassword;
}

function assertAdminPin_(pin) {
  if (sanitizeText_(pin) !== getAdminPin_()) {
    throw new Error('Invalid Admin password.');
  }
}

function findSurveyorActiveStatus_(surveyorId, surveyorName) {
  const rows = readAllSurveyors_(getSurveyorSheet_());
  const cleanName = sanitizeText_(surveyorName).toLowerCase();
  const match = rows.find(function(r) {
    return (surveyorId && r.surveyorId === surveyorId) || (cleanName && r.name.toLowerCase() === cleanName);
  });
  return match ? match.active : true;
}

/* ==================== SURVEY SUBMISSION & STRICT 10M DEDUP ==================== */

function saveSurvey(payload) {
  if (!payload || typeof payload !== 'object') throw new Error('Invalid payload');
  const cfg = getAppConfig_();
  if (!cfg.published) {
    return { ok: false, unpublished: true, error: cfg.unpublishMsg, appConfig: cfg };
  }
  if (payload.surveyType && payload.surveyType !== CONFIG.SURVEY_TYPE) {
    throw new Error('Only electric_pole surveys allowed');
  }

  const answers = (payload.answers && typeof payload.answers === 'object') ? payload.answers : payload;
  const lat = Number(answers.lat);
  const lng = Number(answers.lng);
  if (!isValidCoord_(lat, lng)) {
    throw new Error('Valid GPS Latitude & Longitude required');
  }

  const rawPoleType = sanitizeText_(answers.poleType || payload.poleType).toLowerCase();
  const normalizedType = POLE_TYPE_MAP[rawPoleType] ? rawPoleType : 'concrete';
  const poleTypeLabel = POLE_TYPE_MAP[normalizedType];

  const lock = LockService.getScriptLock();
  lock.waitLock(30000);
  try {
    const sheet = getSurveySheet_();
    const surveyorName = sanitizeText_(payload.surveyor || answers.surveyor) || 'Surveyor';
    const surveyorId = sanitizeText_(payload.surveyorId || answers.surveyorId) || ensureSurveyorRecord_(surveyorName);
    if (!findSurveyorActiveStatus_(surveyorId, surveyorName)) {
      return { ok: false, blocked: true, error: 'Your account has been blocked by Admin. Survey saving is disabled.' };
    }
    const id = sanitizeText_(payload.id) || ('EP-' + Utilities.formatDate(new Date(), 'Asia/Kolkata', 'yyyyMMdd-HHmmss') + '-' + Math.random().toString(36).slice(2, 5).toUpperCase());

    // Idempotent check if same offline record already synced
    const existingRow = findRowBySurveyId_(sheet, id);
    if (existingRow > 1) {
      const existingPole = sanitizeText_(sheet.getRange(existingRow, 16).getValue());
      const existingGift = Number(sheet.getRange(existingRow, 4).getValue() || 0);
      const existingQrRaw = sanitizeText_(sheet.getRange(existingRow, 45).getValue());
      let existingCode5 = '';
      const cm = existingQrRaw.match(/"code5"\s*:\s*"?(\d{5})"?/);
      if (cm) existingCode5 = cm[1];
      if (!existingCode5) existingCode5 = allocateUniqueFiveDigitCode_(sheet);
      const wallet = computeGiftWallet_(surveyorId, surveyorName);
      return {
        ok: true,
        alreadySynced: true,
        id: id,
        poleId: existingPole,
        fiveDigitCode: existingCode5,
        poleType: poleTypeLabel,
        giftAwarded: existingGift,
        giftBalance: wallet.availableBalance,
        wallet: wallet
      };
    }

    // STRICT 10m duplicate check across ALL surveyors
    const nearby = findNearbyPolesPublic_(sheet, lat, lng, CONFIG.DUPLICATE_RADIUS_METERS, surveyorId, surveyorName);
    if (nearby.alreadySurveyedNearby) {
      const first = nearby.matches[0];
      return {
        ok: false,
        duplicate: true,
        existingPoleId: first.poleId || 'Registered Pole',
        distanceMeters: first.distanceMeters,
        isOwn: first.isOwn,
        error: 'Pole already registered ' + first.distanceMeters + 'm away (' + (first.poleId || 'Registered') + '). Re-survey blocked.'
      };
    }

    const allocated = allocateNextPoleCode_(sheet);
    const fiveDigitCode = allocateUniqueFiveDigitCode_(sheet);
    const nowIso = new Date().toISOString();
    const createdAt = sanitizeText_(payload.createdAt) || nowIso;
    const accuracy = sanitizeText_(answers.accuracy);
    const stepCount = sanitizeText_(answers.stepCount || payload.stepCount);
    const stepDelta = sanitizeText_(answers.stepDelta || payload.stepDelta);
    const isMock = (answers.isMockLocation === true || payload.isMockLocation === true) ? 'Yes' : 'No';
    const email = sanitizeText_(payload.email || answers.email).toLowerCase();
    const deviceModel = sanitizeText_(payload.deviceModel || answers.deviceModel);
    const deviceOs = sanitizeText_(payload.deviceOs || answers.deviceOs);
    const appVersion = sanitizeText_(payload.appVersion || answers.appVersion);
    const deviceId = sanitizeText_(payload.deviceId || answers.deviceId);
    const deviceInfo = [deviceModel, deviceOs, appVersion ? ('v' + appVersion) : ''].filter(Boolean).join(' · ');

    if (email || deviceModel || deviceId) {
      updateSurveyorTelemetry_(surveyorId, surveyorName, email, deviceModel, deviceOs, appVersion, deviceId);
    }

    const isRapid = payload.rapidSurvey === true || payload.rapidSurvey === 'true' ||
      answers.rapidSurvey === true || answers.rapidSurvey === 'true';
    const giftAwarded = isRapid ? creditSurveyGift_(surveyorId, surveyorName, id) : 0; // Rapid survey credits immediate 0.20–1.00 INR reward
    const row = new Array(SURVEY_HEADERS.length).fill('');
    row[0] = id;
    row[1] = 'submitted';
    row[2] = surveyorName;
    row[3] = giftAwarded;
    row[4] = createdAt;
    row[5] = nowIso;
    row[6] = sanitizeText_(answers.district);
    row[10] = sanitizeText_(answers.street);
    row[11] = sanitizeText_(answers.area);
    row[12] = sanitizeText_(answers.village);
    row[13] = sanitizeText_(answers.pincode);
    row[15] = allocated.poleId;
    row[16] = 'No';
    row[17] = 'Yes';
    row[18] = lat.toFixed(6);
    row[19] = lng.toFixed(6);
    row[20] = accuracy;
    const locProvider = sanitizeText_(answers.provider);
    const hybridFlag = answers.hybrid_used === true || answers.hybrid_used === 'true';
    row[21] = hybridFlag ? 'HYBRID_KALMAN' : (locProvider || 'GPS');
    row[22] = 'https://www.openstreetmap.org/?mlat=' + lat.toFixed(6) + '&mlon=' + lng.toFixed(6) + '#map=19/' + lat.toFixed(6) + '/' + lng.toFixed(6);
    row[23] = poleTypeLabel;
    row[39] = 'https://drive.google.com/drive/folders/' + CONFIG.DRIVE_FOLDER_ID;
    const qrUrl = 'https://neltech-electric-pole-survey.neltech2021.workers.dev/?qr=1&pole=' +
      encodeURIComponent(allocated.poleId) + '&code=' + encodeURIComponent(fiveDigitCode) +
      '&lat=' + lat.toFixed(6) + '&lng=' + lng.toFixed(6);
    row[44] = JSON.stringify({
      pole: allocated.poleId,
      code5: fiveDigitCode,
      lat: lat.toFixed(6),
      lng: lng.toFixed(6),
      qrUrl: qrUrl
    });
    row[46] = surveyorId;
    row[47] = stepCount;
    row[48] = stepDelta;
    row[49] = isMock;
    row[50] = email;
    const hybridMeta = {
      quality: sanitizeText_(answers.location_quality),
      samples: answers.sample_count || '',
      sats: answers.satellites_used !== undefined ? answers.satellites_used : '',
      dualFreq: answers.dual_frequency_detected !== undefined ? answers.dual_frequency_detected : '',
      alt: answers.altitude_meters !== undefined ? answers.altitude_meters : '',
      speed: answers.speed_mps !== undefined ? answers.speed_mps : '',
      durMs: answers.capture_duration_ms !== undefined ? answers.capture_duration_ms : ''
    };
    const hybridStr = Object.keys(hybridMeta).some(function(k) { return hybridMeta[k] !== ''; })
      ? (' | ' + JSON.stringify(hybridMeta)) : '';
    row[51] = deviceInfo + hybridStr;

    const rowNum = sheet.getLastRow() + 1;
    sheet.getRange(rowNum, 1).setNumberFormat('@');
    sheet.getRange(rowNum, 4).setNumberFormat('0.00');
    sheet.getRange(rowNum, 14).setNumberFormat('@');
    sheet.getRange(rowNum, 16).setNumberFormat('@');
    sheet.getRange(rowNum, 19, 1, 2).setNumberFormat('0.000000');
    sheet.getRange(rowNum, 1, 1, SURVEY_HEADERS.length).setValues([row]);
    SpreadsheetApp.flush();

    const wallet = computeGiftWallet_(surveyorId, surveyorName);
    const nextAfter = peekNextPoleCode_(sheet);
    const dailySpin = getDailySpinStatus_(surveyorId, surveyorName);

    return {
      ok: true,
      id: id,
      poleId: allocated.poleId,
      fiveDigitCode: fiveDigitCode,
      qrPayload: qrUrl,
      nextPoleId: nextAfter.poleId,
      poleType: normalizedType,
      poleTypeLabel: poleTypeLabel,
      lat: lat.toFixed(6),
      lng: lng.toFixed(6),
      accuracy: accuracy,
      address: [row[10], row[11], row[12], row[13], row[6]].filter(Boolean).join(', '),
      giftAwarded: giftAwarded,
      spinAvailable: !dailySpin.spinUsedToday,
      spinUsedToday: dailySpin.spinUsedToday,
      giftBalance: wallet.availableBalance,
      wallet: wallet,
      updatedAt: nowIso
    };
  } finally {
    lock.releaseLock();
  }
}

/* ==================== NEARBY POLES & MAP MARKERS ==================== */

function findNearbyPolesPublic_(sheet, lat, lng, radiusMeters, callerSurveyorId, callerName) {
  const lastRow = sheet.getLastRow();
  if (lastRow < 2) {
    return {
      ok: true, lat: lat, lng: lng, radiusMeters: radiusMeters,
      totalSurveys: 0, alreadySurveyedNearby: false, nearbyCount: 0, matches: []
    };
  }
  const cols = Math.max(sheet.getLastColumn(), SURVEY_HEADERS.length);
  const vals = sheet.getRange(2, 1, lastRow - 1, cols).getValues();
  const matches = [];
  let totalSurveys = 0;

  for (let i = 0; i < vals.length; i++) {
    const r = vals[i];
    const rowId = sanitizeText_(r[0]);
    if (!rowId) continue;
    totalSurveys++;
    const rLat = Number(r[18]), rLng = Number(r[19]);
    if (!isValidCoord_(rLat, rLng)) continue;
    const dist = haversineMeters_(lat, lng, rLat, rLng);
    if (dist <= radiusMeters) {
      const ownerName = sanitizeText_(r[2]);
      const ownerId = sanitizeText_(r[46]);
      const isOwn = (callerSurveyorId && ownerId && callerSurveyorId === ownerId) ||
        (callerName && ownerName && callerName.toLowerCase() === ownerName.toLowerCase());
      matches.push({
        poleId: sanitizeText_(r[15]) || rowId,
        poleType: normalizePoleTypeKey_(r[23]),
        poleTypeLabel: sanitizeText_(r[23]),
        distanceMeters: Math.round(dist * 10) / 10,
        isOwn: isOwn,
        lat: rLat.toFixed(6),
        lng: rLng.toFixed(6),
        address: [sanitizeText_(r[10]), sanitizeText_(r[11]), sanitizeText_(r[12]), sanitizeText_(r[13]), sanitizeText_(r[6])].filter(Boolean).join(', '),
        updatedAt: sanitizeText_(r[5])
      });
    }
  }
  matches.sort(function(a, b) { return a.distanceMeters - b.distanceMeters; });
  return {
    ok: true,
    lat: lat,
    lng: lng,
    radiusMeters: radiusMeters,
    totalSurveys: totalSurveys,
    alreadySurveyedNearby: matches.length > 0,
    nearbyCount: matches.length,
    matches: matches.slice(0, 15)
  };
}

function getMapMarkers_(sheet, callerSurveyorId, callerName, centerLat, centerLng) {
  const lastRow = sheet.getLastRow();
  if (lastRow < 2) return { ok: true, markers: [], totalSurveys: 0 };
  const cols = Math.max(sheet.getLastColumn(), SURVEY_HEADERS.length);
  const vals = sheet.getRange(2, 1, lastRow - 1, cols).getValues();
  const list = [];
  const hasCenter = isValidCoord_(centerLat, centerLng);

  for (let i = 0; i < vals.length; i++) {
    const r = vals[i];
    const rowId = sanitizeText_(r[0]);
    if (!rowId) continue;
    const rLat = Number(r[18]), rLng = Number(r[19]);
    if (!isValidCoord_(rLat, rLng)) continue;
    const dist = hasCenter ? haversineMeters_(centerLat, centerLng, rLat, rLng) : 0;
    const ownerName = sanitizeText_(r[2]);
    const ownerId = sanitizeText_(r[46]);
    const isOwn = (callerSurveyorId && ownerId && callerSurveyorId === ownerId) ||
      (callerName && ownerName && callerName.toLowerCase() === ownerName.toLowerCase());
    list.push({
      poleId: sanitizeText_(r[15]) || rowId,
      poleType: normalizePoleTypeKey_(r[23]),
      lat: rLat,
      lng: rLng,
      isOwn: isOwn,
      dist: dist
    });
  }
  if (hasCenter) {
    list.sort(function(a, b) { return a.dist - b.dist; });
  } else {
    list.reverse();
  }
  const markers = list.slice(0, 180).map(function(m) {
    return { poleId: m.poleId, poleType: m.poleType, lat: m.lat, lng: m.lng, isOwn: m.isOwn };
  });
  return { ok: true, totalSurveys: vals.length, markers: markers };
}

/* ==================== SURVEYOR DASHBOARD, SALARY & HISTORY ==================== */

function getSurveyorDashboard(surveyorId, surveyorName) {
  const cfg = getAppConfig_();
  if (!cfg.published) {
    return { ok: false, unpublished: true, error: cfg.unpublishMsg, appConfig: cfg };
  }
  const cleanName = sanitizeText_(surveyorName) || 'Surveyor';
  const srvSheet = getSurveyorSheet_();
  const surveyors = readAllSurveyors_(srvSheet);
  const srv = surveyors.find(function(s) {
    return (surveyorId && s.surveyorId === surveyorId) || s.name.toLowerCase() === cleanName.toLowerCase();
  }) || {
    surveyorId: surveyorId || '',
    name: cleanName,
    active: true,
    phone: '',
    email: '',
    deviceModel: '',
    deviceOs: '',
    appVersion: '',
    monthlySalary: 0,
    paidSalary: 0,
    pendingSalary: 0,
    salaryNote: 'Contact Admin for salary schedule',
    lastPaidAt: ''
  };

  if (srv.active === false) {
    const blockedChat = getChatMessages_('SURVEYOR', srv.surveyorId, srv.name);
    return {
      ok: false,
      blocked: true,
      error: 'Your account has been blocked by Admin. Please contact Admin.',
      appConfig: cfg,
      unreadChatCount: blockedChat.unreadCount || 0,
      surveyor: {
        surveyorId: srv.surveyorId,
        name: srv.name,
        phone: srv.phone,
        email: srv.email || '',
        active: false
      }
    };
  }

  const surveySheet = getSurveySheet_();
  const lastRow = surveySheet.getLastRow();
  const todayStr = Utilities.formatDate(new Date(), 'Asia/Kolkata', 'yyyy-MM-dd');
  let totalPoles = 0;
  let todayPoles = 0;
  let todayGift = 0;
  const history = [];

  if (lastRow >= 2) {
    const cols = Math.max(surveySheet.getLastColumn(), SURVEY_HEADERS.length);
    const vals = surveySheet.getRange(2, 1, lastRow - 1, cols).getValues();
    for (let i = vals.length - 1; i >= 0; i--) {
      const r = vals[i];
      const rName = sanitizeText_(r[2]);
      const rId = sanitizeText_(r[46]);
      const match = (srv.surveyorId && rId && srv.surveyorId === rId) || (rName.toLowerCase() === srv.name.toLowerCase());
      if (!match) continue;
      totalPoles++;
      const createdAt = sanitizeText_(r[4]) || sanitizeText_(r[5]);
      const istDate = createdAt ? Utilities.formatDate(new Date(createdAt), 'Asia/Kolkata', 'yyyy-MM-dd') : '';
      const giftAmt = roundInr_(Number(r[3] || 0));
      if (istDate === todayStr) {
        todayPoles++;
        todayGift = roundInr_(todayGift + giftAmt);
      }
      if (history.length < 60) {
        history.push({
          surveyId: sanitizeText_(r[0]),
          poleId: sanitizeText_(r[15]),
          poleType: normalizePoleTypeKey_(r[23]),
          poleTypeLabel: sanitizeText_(r[23]),
          address: [sanitizeText_(r[10]), sanitizeText_(r[11]), sanitizeText_(r[12]), sanitizeText_(r[13]), sanitizeText_(r[6])].filter(Boolean).join(', '),
          lat: sanitizeText_(r[18]),
          lng: sanitizeText_(r[19]),
          accuracy: sanitizeText_(r[20]),
          stepCount: sanitizeText_(r[47]),
          giftInr: giftAmt,
          createdAt: createdAt
        });
      }
    }
  }

  const wallet = computeGiftWallet_(srv.surveyorId, srv.name);
  const spinStatus = getDailySpinStatus_(srv.surveyorId, srv.name);
  const orders = getSurveyorGiftOrders_(srv.surveyorId, srv.name);
  const notifs = getNotifications_('SURVEYOR', srv.name);
  const chatSummary = getChatMessages_('SURVEYOR', srv.surveyorId, srv.name);

  return {
    ok: true,
    appConfig: cfg,
    surveyor: {
      surveyorId: srv.surveyorId,
      name: srv.name,
      phone: srv.phone,
      email: srv.email || '',
      deviceModel: srv.deviceModel || '',
      deviceOs: srv.deviceOs || '',
      appVersion: srv.appVersion || '',
      active: srv.active !== false
    },
    deliveryBook: {
      receiverName: srv.receiverName || '',
      receiverMobile: srv.receiverMobile || '',
      deliveryAddress: srv.deliveryAddress || '',
      deliveryPincode: srv.deliveryPincode || ''
    },
    stats: {
      totalPoles: totalPoles,
      todayPoles: todayPoles,
      todayGift: todayGift
    },
    salary: {
      monthlySalary: srv.monthlySalary,
      paidSalary: srv.paidSalary,
      pendingSalary: srv.pendingSalary,
      salaryNote: srv.salaryNote,
      lastPaidAt: srv.lastPaidAt
    },
    giftSummary: wallet,
    spinStatus: spinStatus,
    orders: orders,
    notifications: notifs.notifications,
    unreadNotifications: notifs.unreadCount,
    unreadChatCount: chatSummary.unreadCount || 0,
    history: history
  };
}

/* ==================== GIFT WALLET & ORDER ENGINE ==================== */

function creditSurveyGift_(surveyorId, surveyorName, surveyId) {
  const giftSheet = getGiftSheet_();
  const lastRow = giftSheet.getLastRow();
  if (lastRow >= 2) {
    const existing = giftSheet.getRange(2, 5, lastRow - 1, 2).getValues();
    for (let i = 0; i < existing.length; i++) {
      if (String(existing[i][0]).trim() === 'Reward' && String(existing[i][1]).trim() === surveyId) {
        return 0;
      }
    }
  }
  const paisa = Math.floor(Math.random() * (CONFIG.GIFT_MAX_PAISA - CONFIG.GIFT_MIN_PAISA + 1)) + CONFIG.GIFT_MIN_PAISA;
  const giftInr = roundInr_(paisa / 100);
  const txId = 'GFT-' + Utilities.formatDate(new Date(), 'Asia/Kolkata', 'yyyyMMdd-HHmmss') + '-' + Math.random().toString(36).slice(2, 5).toUpperCase();
  const rowNum = lastRow + 1;
  giftSheet.getRange(rowNum, 8).setNumberFormat('0.00');
  giftSheet.getRange(rowNum, 1, 1, GIFT_HEADERS.length).setValues([[
    txId, new Date().toISOString(), surveyorId, surveyorName, 'Reward', surveyId, '', giftInr, 'Electric Pole Survey Reward'
  ]]);
  return giftInr;
}

function computeGiftWallet_(surveyorId, surveyorName) {
  const giftSheet = getGiftSheet_();
  const lastRow = giftSheet.getLastRow();
  let lifetimeEarned = 0, reservedAmount = 0, spentAmount = 0;
  const targetName = sanitizeText_(surveyorName).toLowerCase();
  const recent = [];

  if (lastRow >= 2) {
    const vals = giftSheet.getRange(2, 1, lastRow - 1, GIFT_HEADERS.length).getValues();
    for (let i = 0; i < vals.length; i++) {
      const r = vals[i];
      const rSid = sanitizeText_(r[2]);
      const rName = sanitizeText_(r[3]).toLowerCase();
      const match = (surveyorId && rSid && surveyorId === rSid) || (targetName && rName === targetName);
      if (!match) continue;
      const type = sanitizeText_(r[4]);
      const amt = Number(r[7] || 0);
      if (type === 'Reward' || type === 'Survey Reward' || type === 'Spin Reward') lifetimeEarned += amt;
      else if (type === 'Order Reserved') reservedAmount += Math.abs(amt);
      else if (type === 'Order Released') reservedAmount -= Math.abs(amt);
      else if (type === 'Order Spent' || type === 'Order Redeemed') spentAmount += Math.abs(amt);

      recent.push({
        txId: sanitizeText_(r[0]),
        timestamp: sanitizeText_(r[1]),
        entryType: type,
        surveyId: sanitizeText_(r[5]),
        giftRequestId: sanitizeText_(r[6]),
        amount: roundInr_(amt),
        notes: sanitizeText_(r[8])
      });
    }
  }
  const earned = roundInr_(lifetimeEarned);
  const reserved = roundInr_(Math.max(0, reservedAmount));
  const spent = roundInr_(spentAmount);
  const available = roundInr_(Math.max(0, earned - reserved - spent));

  return {
    ok: true,
    surveyor: surveyorName,
    lifetimeEarned: earned,
    reservedAmount: reserved,
    spentAmount: spent,
    availableBalance: available,
    balance: available,
    recent: recent.slice(-12).reverse()
  };
}

function submitGiftOrderRequest_(payload) {
  const cfg = getAppConfig_();
  if (!cfg.published) {
    return { ok: false, unpublished: true, error: cfg.unpublishMsg, appConfig: cfg };
  }
  const surveyorName = sanitizeText_(payload.surveyor || payload.surveyorName) || 'Surveyor';
  const surveyorId = sanitizeText_(payload.surveyorId) || ensureSurveyorRecord_(surveyorName);
  if (!findSurveyorActiveStatus_(surveyorId, surveyorName)) {
    return { ok: false, blocked: true, error: 'Your account has been blocked by Admin.' };
  }
  const productUrl = sanitizeText_(payload.productUrl || payload.orderLink);
  const productName = sanitizeText_(payload.productName) || 'Gift Product';
  const platform = detectPlatform_(sanitizeText_(payload.platform), productUrl);
  const price = roundInr_(Number(payload.requestedPrice || payload.amount || 0));
  const deliveryFee = roundInr_(Number(payload.deliveryFee || 0));
  const totalReserve = roundInr_(price + deliveryFee);
  const receiverName = sanitizeText_(payload.receiverName) || surveyorName;
  const receiverMobile = sanitizeText_(payload.receiverMobile).replace(/\D+/g, '').slice(-10);
  const deliveryAddress = sanitizeText_(payload.deliveryAddress);
  const deliveryPincode = sanitizeText_(payload.deliveryPincode).replace(/\D+/g, '').slice(0, 6);

  if (!/^https?:\/\/.+/i.test(productUrl)) throw new Error('Valid Amazon / Flipkart / Meesho product link (https://...) required.');
  if (totalReserve <= 0) throw new Error('Valid product price (> ₹0) required.');
  if (receiverMobile.length < 10) throw new Error('10-digit Receiver Mobile Number required.');
  if (!deliveryAddress || deliveryPincode.length < 6) throw new Error('Full Delivery Address & 6-digit Pincode required.');

  const lock = LockService.getScriptLock();
  lock.waitLock(25000);
  try {
    const wallet = computeGiftWallet_(surveyorId, surveyorName);
    if (totalReserve > wallet.availableBalance) {
      throw new Error('Insufficient Gift Balance. Available: ₹' + wallet.availableBalance.toFixed(2));
    }

    const reqId = 'REQ-' + Utilities.formatDate(new Date(), 'Asia/Kolkata', 'yyMMdd-HHmm') + '-' + Math.random().toString(36).slice(2, 5).toUpperCase();
    const nowIso = new Date().toISOString();

    const giftSheet = getGiftSheet_();
    const gRow = giftSheet.getLastRow() + 1;
    giftSheet.getRange(gRow, 8).setNumberFormat('0.00');
    giftSheet.getRange(gRow, 1, 1, GIFT_HEADERS.length).setValues([[
      'TX-' + reqId, nowIso, surveyorId, surveyorName, 'Order Reserved', '', reqId, -totalReserve, platform + ' • ' + productName
    ]]);

    const orderSheet = getGiftOrdersSheet_();
    const oRow = orderSheet.getLastRow() + 1;
    orderSheet.getRange(oRow, 7, 1, 4).setNumberFormat('0.00');
    orderSheet.getRange(oRow, 14).setNumberFormat('@');
    orderSheet.getRange(oRow, 12).setNumberFormat('@');
    orderSheet.getRange(oRow, 1, 1, GIFT_ORDER_HEADERS.length).setValues([[
      reqId, surveyorId, surveyorName, platform, productUrl, productName,
      price, deliveryFee, totalReserve, 0,
      receiverName, receiverMobile, deliveryAddress, deliveryPincode,
      'REQUEST_RECEIVED', '', '', '', '', 'SURVEYOR', '', nowIso, nowIso
    ]]);

    createNotification_('ADMIN', 'ADMIN', 'New Gift Order Request',
      surveyorName + ' requested ' + platform + ' gift (' + productName + ', ₹' + totalReserve.toFixed(2) + ')',
      'GIFT_REQUEST', reqId);

    const updatedWallet = computeGiftWallet_(surveyorId, surveyorName);
    return {
      ok: true,
      giftRequestId: reqId,
      wallet: updatedWallet,
      orders: getSurveyorGiftOrders_(surveyorId, surveyorName)
    };
  } finally {
    lock.releaseLock();
  }
}

function cancelGiftOrderRequest_(payload) {
  const reqId = sanitizeText_(payload.giftRequestId);
  const surveyorName = sanitizeText_(payload.surveyor || payload.surveyorName);
  const surveyorId = sanitizeText_(payload.surveyorId);
  if (!findSurveyorActiveStatus_(surveyorId, surveyorName)) {
    return { ok: false, blocked: true, error: 'Your account has been blocked by Admin.' };
  }
  if (!reqId) throw new Error('Gift Request ID required');

  const lock = LockService.getScriptLock();
  lock.waitLock(20000);
  try {
    const orderSheet = getGiftOrdersSheet_();
    const rowNum = findGiftOrderRow_(orderSheet, reqId);
    if (rowNum < 2) throw new Error('Gift order not found');
    const row = orderSheet.getRange(rowNum, 1, 1, GIFT_ORDER_HEADERS.length).getValues()[0];
    const status = sanitizeText_(row[14]);
    if (status !== 'REQUEST_RECEIVED' && status !== 'APPROVED') {
      throw new Error('Cannot cancel after Admin placed external order (' + status + ')');
    }
    const reserved = Number(row[8] || 0);
    const nowIso = new Date().toISOString();
    orderSheet.getRange(rowNum, 15).setValue('CANCELLED');
    orderSheet.getRange(rowNum, 20).setValue('SURVEYOR');
    orderSheet.getRange(rowNum, 23).setValue(nowIso);

    if (reserved > 0) {
      const giftSheet = getGiftSheet_();
      const gRow = giftSheet.getLastRow() + 1;
      giftSheet.getRange(gRow, 8).setNumberFormat('0.00');
      giftSheet.getRange(gRow, 1, 1, GIFT_HEADERS.length).setValues([[
        'REL-' + reqId, nowIso, sanitizeText_(row[1]), sanitizeText_(row[2]),
        'Order Released', '', reqId, reserved, 'Cancelled by surveyor'
      ]]);
    }
    return {
      ok: true,
      wallet: computeGiftWallet_(surveyorId || sanitizeText_(row[1]), surveyorName || sanitizeText_(row[2])),
      orders: getSurveyorGiftOrders_(surveyorId || sanitizeText_(row[1]), surveyorName || sanitizeText_(row[2]))
    };
  } finally {
    lock.releaseLock();
  }
}

function getSurveyorGiftOrders_(surveyorId, surveyorName) {
  const sheet = getGiftOrdersSheet_();
  const lastRow = sheet.getLastRow();
  if (lastRow < 2) return [];
  const vals = sheet.getRange(2, 1, lastRow - 1, GIFT_ORDER_HEADERS.length).getValues();
  const target = sanitizeText_(surveyorName).toLowerCase();
  const out = [];
  for (let i = vals.length - 1; i >= 0; i--) {
    const r = vals[i];
    const match = (surveyorId && sanitizeText_(r[1]) === surveyorId) || (target && sanitizeText_(r[2]).toLowerCase() === target);
    if (!match) continue;
    out.push(mapGiftOrderRow_(r, false));
  }
  return out;
}

function mapGiftOrderRow_(r, isAdmin) {
  const status = sanitizeText_(r[14]);
  const otpRaw = sanitizeText_(r[18]);
  const otpAllowed = status !== 'DELIVERED' && status !== 'CANCELLED' && status !== 'REJECTED' && otpRaw !== '';
  return {
    giftRequestId: sanitizeText_(r[0]),
    surveyorId: sanitizeText_(r[1]),
    surveyorName: sanitizeText_(r[2]),
    platform: sanitizeText_(r[3]),
    productUrl: sanitizeText_(r[4]),
    productName: sanitizeText_(r[5]),
    requestedPrice: roundInr_(Number(r[6] || 0)),
    deliveryFee: roundInr_(Number(r[7] || 0)),
    reservedAmount: roundInr_(Number(r[8] || 0)),
    actualPaidAmount: roundInr_(Number(r[9] || 0)),
    receiverName: sanitizeText_(r[10]),
    receiverMobile: sanitizeText_(r[11]),
    deliveryAddress: sanitizeText_(r[12]),
    deliveryPincode: sanitizeText_(r[13]),
    orderStatus: status,
    externalOrderId: sanitizeText_(r[15]),
    trackingUrl: sanitizeText_(r[16]),
    expectedDelivery: sanitizeText_(r[17]),
    deliveryOtpAvailable: otpAllowed,
    deliveryOtp: (isAdmin || otpAllowed) ? otpRaw : '',
    statusSource: sanitizeText_(r[19]),
    adminRemarks: sanitizeText_(r[20]),
    createdAt: sanitizeText_(r[21]),
    updatedAt: sanitizeText_(r[22])
  };
}

/* ==================== ADMIN OPERATIONS & NOTIFICATIONS ==================== */

function getAdminOverview_() {
  const srvSheet = getSurveyorSheet_();
  const surveyors = readAllSurveyors_(srvSheet);
  const surveySheet = getSurveySheet_();
  const lastRow = surveySheet.getLastRow();
  const todayStr = Utilities.formatDate(new Date(), 'Asia/Kolkata', 'yyyy-MM-dd');
  let totalPoles = 0, todayPoles = 0;
  const countsBySrv = {};
  const recentPoles = [];

  if (lastRow >= 2) {
    const cols = Math.max(surveySheet.getLastColumn(), SURVEY_HEADERS.length);
    const vals = surveySheet.getRange(2, 1, lastRow - 1, cols).getValues();
    for (let i = vals.length - 1; i >= 0; i--) {
      const r = vals[i];
      const id = sanitizeText_(r[0]);
      if (!id) continue;
      totalPoles++;
      const sName = sanitizeText_(r[2]) || 'Surveyor';
      countsBySrv[sName.toLowerCase()] = (countsBySrv[sName.toLowerCase()] || 0) + 1;
      const dt = sanitizeText_(r[4]) || sanitizeText_(r[5]);
      if (dt && Utilities.formatDate(new Date(dt), 'Asia/Kolkata', 'yyyy-MM-dd') === todayStr) todayPoles++;
      if (recentPoles.length < 40) {
        recentPoles.push({
          surveyId: id,
          poleId: sanitizeText_(r[15]),
          surveyor: sName,
          poleType: normalizePoleTypeKey_(r[23]),
          address: [sanitizeText_(r[10]), sanitizeText_(r[11]), sanitizeText_(r[12]), sanitizeText_(r[6])].filter(Boolean).join(', '),
          lat: sanitizeText_(r[18]),
          lng: sanitizeText_(r[19]),
          accuracy: sanitizeText_(r[20]),
          stepCount: sanitizeText_(r[47]),
          createdAt: dt
        });
      }
    }
  }

  let totalPendingSalary = 0;
  const surveyorList = surveyors.map(function(s) {
    totalPendingSalary += s.pendingSalary;
    const wallet = computeGiftWallet_(s.surveyorId, s.name);
    return {
      surveyorId: s.surveyorId,
      name: s.name,
      phone: s.phone,
      email: s.email || '',
      deviceModel: s.deviceModel || '',
      deviceOs: s.deviceOs || '',
      appVersion: s.appVersion || '',
      deviceId: s.deviceId || '',
      lastSeenAt: s.updatedAt || '',
      active: s.active,
      monthlySalary: s.monthlySalary,
      paidSalary: s.paidSalary,
      pendingSalary: s.pendingSalary,
      salaryNote: s.salaryNote,
      lastPaidAt: s.lastPaidAt,
      poleCount: countsBySrv[s.name.toLowerCase()] || 0,
      giftBalance: wallet.availableBalance
    };
  });

  const orders = getAdminGiftOrders_().orders;
  const notifs = getNotifications_('ADMIN', 'ADMIN');
  const appConfig = getAppConfig_();
  const envCfg = getAdminEnvConfig_();
  const adminDevices = getAdminDevices_();
  const chatSummary = getChatMessages_('ADMIN', '', '');

  return {
    ok: true,
    appConfig: appConfig,
    maxAdminDevices: envCfg.maxDevices,
    adminDevices: adminDevices,
    unreadChatCount: chatSummary.unreadCount || 0,
    chatThreads: chatSummary.threads || [],
    totals: {
      totalPoles: totalPoles,
      todayPoles: todayPoles,
      totalSurveyors: surveyorList.length,
      pendingSalaryTotal: roundInr_(totalPendingSalary),
      pendingGiftOrders: orders.filter(function(o) { return o.orderStatus === 'REQUEST_RECEIVED' || o.orderStatus === 'APPROVED'; }).length
    },
    surveyors: surveyorList,
    recentPoles: recentPoles,
    orders: orders,
    notifications: notifs.notifications
  };
}

function getAdminGiftOrders_() {
  const sheet = getGiftOrdersSheet_();
  const lastRow = sheet.getLastRow();
  const orders = [];
  if (lastRow >= 2) {
    const vals = sheet.getRange(2, 1, lastRow - 1, GIFT_ORDER_HEADERS.length).getValues();
    for (let i = vals.length - 1; i >= 0; i--) {
      orders.push(mapGiftOrderRow_(vals[i], true));
    }
  }
  return { ok: true, orders: orders };
}

function adminUpdateSalary_(payload) {
  assertAdminPin_(payload.adminPin);
  const surveyorId = sanitizeText_(payload.surveyorId);
  const surveyorName = sanitizeText_(payload.surveyorName);
  const monthly = roundInr_(Number(payload.monthlySalary || 0));
  const paid = roundInr_(Number(payload.paidSalary || 0));
  const pending = payload.pendingSalary !== undefined && payload.pendingSalary !== ''
    ? roundInr_(Number(payload.pendingSalary))
    : roundInr_(Math.max(0, monthly - paid));
  const note = sanitizeText_(payload.salaryNote);

  const sheet = getSurveyorSheet_();
  const rows = readAllSurveyors_(sheet);
  const match = rows.find(function(r) {
    return (surveyorId && r.surveyorId === surveyorId) || (surveyorName && r.name.toLowerCase() === surveyorName.toLowerCase());
  });
  if (!match) throw new Error('Surveyor not found');

  const nowIso = new Date().toISOString();
  sheet.getRange(match.rowNum, 6, 1, 6).setValues([[
    monthly, paid, pending, note || match.salaryNote, paid > match.paidSalary ? nowIso : match.lastPaidAt, nowIso
  ]]);

  createNotification_('SURVEYOR', match.name, 'Gift Bonus Updated',
    'Bonus Limit: ₹' + monthly.toFixed(0) + ' | Released: ₹' + paid.toFixed(0) + ' | Pending: ₹' + pending.toFixed(0) + (note ? ' (' + note + ')' : ''),
    'SALARY_UPDATE', match.surveyorId);

  return getAdminOverview_();
}

function adminUpdateGiftOrder_(payload) {
  assertAdminPin_(payload.adminPin);
  const reqId = sanitizeText_(payload.giftRequestId);
  const newStatus = sanitizeText_(payload.orderStatus).toUpperCase();
  const validStatuses = ['APPROVED', 'REJECTED', 'ORDER_PLACED', 'SHIPPED', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED'];
  if (validStatuses.indexOf(newStatus) === -1) throw new Error('Invalid status: ' + newStatus);

  const lock = LockService.getScriptLock();
  lock.waitLock(25000);
  try {
    const orderSheet = getGiftOrdersSheet_();
    const rowNum = findGiftOrderRow_(orderSheet, reqId);
    if (rowNum < 2) throw new Error('Gift order not found');

    const row = orderSheet.getRange(rowNum, 1, 1, GIFT_ORDER_HEADERS.length).getValues()[0];
    const prevStatus = sanitizeText_(row[14]);
    const srvId = sanitizeText_(row[1]);
    const srvName = sanitizeText_(row[2]);
    const productName = sanitizeText_(row[5]);
    const reserved = Number(row[8] || 0);
    const actualPaid = payload.actualPaidAmount !== undefined && payload.actualPaidAmount !== ''
      ? roundInr_(Number(payload.actualPaidAmount))
      : roundInr_(Number(row[9] || reserved));
    const extOrderId = sanitizeText_(payload.externalOrderId) || sanitizeText_(row[15]);
    const trackingUrl = sanitizeText_(payload.trackingUrl) || sanitizeText_(row[16]);
    const expectedDelivery = sanitizeText_(payload.expectedDelivery) || sanitizeText_(row[17]);
    const deliveryOtp = newStatus === 'DELIVERED' ? '' : (sanitizeText_(payload.deliveryOtp) || sanitizeText_(row[18]));
    const remarks = sanitizeText_(payload.adminRemarks) || sanitizeText_(row[20]);
    const nowIso = new Date().toISOString();

    const giftSheet = getGiftSheet_();
    // Handle Reserved -> Released or Reserved -> Spent transitions once
    if ((newStatus === 'REJECTED' || newStatus === 'CANCELLED') && (prevStatus === 'REQUEST_RECEIVED' || prevStatus === 'APPROVED')) {
      const gRow = giftSheet.getLastRow() + 1;
      giftSheet.getRange(gRow, 8).setNumberFormat('0.00');
      giftSheet.getRange(gRow, 1, 1, GIFT_HEADERS.length).setValues([[
        'REL-' + reqId, nowIso, srvId, srvName, 'Order Released', '', reqId, reserved, 'Admin ' + newStatus + ': ' + remarks
      ]]);
    } else if ((newStatus === 'ORDER_PLACED' || newStatus === 'SHIPPED' || newStatus === 'OUT_FOR_DELIVERY' || newStatus === 'DELIVERED')
      && (prevStatus === 'REQUEST_RECEIVED' || prevStatus === 'APPROVED')) {
      const gRow1 = giftSheet.getLastRow() + 1;
      giftSheet.getRange(gRow1, 8, 2, 1).setNumberFormat('0.00');
      giftSheet.getRange(gRow1, 1, 2, GIFT_HEADERS.length).setValues([
        ['REL-' + reqId, nowIso, srvId, srvName, 'Order Released', '', reqId, reserved, 'Converted to final order'],
        ['SPN-' + reqId, nowIso, srvId, srvName, 'Order Spent', '', reqId, -actualPaid, 'Order ' + extOrderId]
      ]);
    }

    orderSheet.getRange(rowNum, 10).setValue(actualPaid);
    orderSheet.getRange(rowNum, 15, 1, 9).setValues([[
      newStatus, extOrderId, trackingUrl, expectedDelivery, deliveryOtp,
      sanitizeText_(payload.statusSource) || 'ADMIN', remarks, row[21] || nowIso, nowIso
    ]]);

    createNotification_('SURVEYOR', srvName, 'Gift Update: ' + newStatus.replace(/_/g, ' '),
      productName + (extOrderId ? ' (Order #' + extOrderId + ')' : '') + (expectedDelivery ? ' · Expected: ' + expectedDelivery : '') + (deliveryOtp ? ' · Delivery OTP ready in app' : ''),
      'GIFT_STATUS', reqId);

    return getAdminGiftOrders_();
  } finally {
    lock.releaseLock();
  }
}

function adminToggleSurveyor_(payload) {
  assertAdminPin_(payload.adminPin || payload.adminPassword);
  const surveyorId = sanitizeText_(payload.surveyorId);
  const surveyorName = sanitizeText_(payload.surveyorName);
  const activeBool = payload.active === true || String(payload.active).toUpperCase() === 'TRUE';

  const sheet = getSurveyorSheet_();
  const rows = readAllSurveyors_(sheet);
  const match = rows.find(function(r) {
    return (surveyorId && r.surveyorId === surveyorId) || (surveyorName && r.name.toLowerCase() === surveyorName.toLowerCase());
  });
  if (!match) throw new Error('Surveyor not found');

  sheet.getRange(match.rowNum, 5).setValue(activeBool ? 'TRUE' : 'FALSE');
  sheet.getRange(match.rowNum, 11).setValue(new Date().toISOString());

  createNotification_(
    'SURVEYOR',
    match.name,
    activeBool ? 'Account Activated' : 'Account Blocked by Admin',
    activeBool
      ? 'Your surveyor access has been re-enabled by Admin.'
      : 'Your surveyor account has been blocked by Admin. Use Enquiry to message Admin.',
    'ACCOUNT_STATUS',
    match.surveyorId
  );

  return getAdminOverview_();
}

function getChatMessages_(role, surveyorId, surveyorName) {
  const sheet = getChatSheet_();
  const lastRow = sheet.getLastRow();
  const cleanId = sanitizeText_(surveyorId);
  const cleanName = sanitizeText_(surveyorName);
  const targetThread = cleanId || (cleanName ? cleanName.toLowerCase() : '');

  const messages = [];
  const threadMap = {};
  let totalUnread = 0;

  if (lastRow >= 2) {
    const vals = sheet.getRange(2, 1, lastRow - 1, CHAT_HEADERS.length).getValues();
    for (let i = 0; i < vals.length; i++) {
      const r = vals[i];
      const msgId = sanitizeText_(r[0]);
      if (!msgId) continue;
      const tId = sanitizeText_(r[1]);
      const sId = sanitizeText_(r[2]);
      const sName = sanitizeText_(r[3]);
      const senderRole = sanitizeText_(r[4]).toUpperCase() === 'ADMIN' ? 'ADMIN' : 'SURVEYOR';
      const senderName = sanitizeText_(r[5]);
      const text = sanitizeText_(r[6]);
      const isRead = String(r[7]).toUpperCase() === 'TRUE';
      const createdAt = sanitizeText_(r[8]);

      const key = sId || tId || sName.toLowerCase();
      if (!threadMap[key]) {
        threadMap[key] = {
          threadId: key,
          surveyorId: sId,
          surveyorName: sName || 'Surveyor',
          lastMessage: '',
          lastSenderRole: senderRole,
          lastAt: '',
          unreadCount: 0
        };
      }
      threadMap[key].lastMessage = text;
      threadMap[key].lastSenderRole = senderRole;
      threadMap[key].lastAt = createdAt;
      if (!isRead && senderRole === 'SURVEYOR') {
        threadMap[key].unreadCount++;
      }

      const belongsToTarget = (cleanId && sId === cleanId)
        || (cleanName && sName.toLowerCase() === cleanName.toLowerCase())
        || (targetThread && tId === targetThread);

      if (role === 'ADMIN') {
        if (!isRead && senderRole === 'SURVEYOR') totalUnread++;
        if (!targetThread || belongsToTarget) {
          messages.push({
            id: msgId,
            threadId: tId,
            surveyorId: sId,
            surveyorName: sName,
            senderRole: senderRole,
            senderName: senderName,
            message: text,
            isRead: isRead,
            createdAt: createdAt
          });
        }
      } else if (belongsToTarget) {
        if (!isRead && senderRole === 'ADMIN') totalUnread++;
        messages.push({
          id: msgId,
          threadId: tId,
          surveyorId: sId,
          surveyorName: sName,
          senderRole: senderRole,
          senderName: senderName,
          message: text,
          isRead: isRead,
          createdAt: createdAt
        });
      }
    }
  }

  const threads = Object.keys(threadMap).map(function(k) { return threadMap[k]; });
  threads.sort(function(a, b) {
    return (b.lastAt || '').localeCompare(a.lastAt || '');
  });

  return {
    ok: true,
    threadId: targetThread,
    unreadCount: totalUnread,
    threads: role === 'ADMIN' ? threads : [],
    messages: messages.slice(-120)
  };
}

function sendChatMessage_(payload) {
  const senderRole = sanitizeText_(payload && payload.senderRole).toUpperCase() === 'ADMIN' ? 'ADMIN' : 'SURVEYOR';
  if (senderRole === 'ADMIN') {
    assertAdminPin_(payload.adminPin || payload.adminPassword);
  }
  let surveyorId = sanitizeText_(payload && payload.surveyorId);
  let surveyorName = sanitizeText_(payload && (payload.surveyorName || payload.surveyor));
  if (!surveyorId && !surveyorName) throw new Error('Surveyor details required for Enquiry chat.');
  if (!surveyorId && surveyorName) {
    surveyorId = ensureSurveyorRecord_(surveyorName);
  }
  if (!surveyorName) {
    const found = readAllSurveyors_(getSurveyorSheet_()).find(function(s) { return s.surveyorId === surveyorId; });
    surveyorName = found ? found.name : 'Surveyor';
  }

  const message = sanitizeText_(payload && payload.message).slice(0, 1000);
  if (!message) throw new Error('Message cannot be empty.');

  const senderName = senderRole === 'ADMIN'
    ? (sanitizeText_(payload && payload.senderName) || 'NelTech Admin')
    : surveyorName;
  const threadId = surveyorId || surveyorName.toLowerCase();
  const msgId = 'MSG-' + Utilities.formatDate(new Date(), 'Asia/Kolkata', 'yyMMdd-HHmmss') + '-' + Math.random().toString(36).slice(2, 5).toUpperCase();
  const nowIso = new Date().toISOString();

  const sheet = getChatSheet_();
  sheet.getRange(sheet.getLastRow() + 1, 1, 1, CHAT_HEADERS.length).setValues([[
    msgId, threadId, surveyorId, surveyorName, senderRole, senderName, message, 'FALSE', nowIso
  ]]);

  if (senderRole === 'SURVEYOR') {
    createNotification_('ADMIN', 'ADMIN', 'Enquiry from ' + surveyorName, message.slice(0, 120), 'CHAT_ENQUIRY', threadId);
  } else {
    createNotification_('SURVEYOR', surveyorName, 'Reply from Admin', message.slice(0, 120), 'CHAT_ENQUIRY', threadId);
  }

  return getChatMessages_(senderRole, surveyorId, surveyorName);
}

function markChatRead_(payload) {
  const readerRole = sanitizeText_(payload && payload.role).toUpperCase() === 'ADMIN' ? 'ADMIN' : 'SURVEYOR';
  if (readerRole === 'ADMIN') {
    assertAdminPin_(payload.adminPin || payload.adminPassword);
  }
  const cleanId = sanitizeText_(payload && payload.surveyorId);
  const cleanName = sanitizeText_(payload && (payload.surveyorName || payload.surveyor)).toLowerCase();
  const sheet = getChatSheet_();
  const lastRow = sheet.getLastRow();
  if (lastRow < 2) return { ok: true };

  const vals = sheet.getRange(2, 1, lastRow - 1, CHAT_HEADERS.length).getValues();
  const targetSenderRole = readerRole === 'ADMIN' ? 'SURVEYOR' : 'ADMIN';
  for (let i = 0; i < vals.length; i++) {
    const r = vals[i];
    if (sanitizeText_(r[4]).toUpperCase() !== targetSenderRole) continue;
    const sId = sanitizeText_(r[2]);
    const sName = sanitizeText_(r[3]).toLowerCase();
    const match = (cleanId && sId === cleanId) || (cleanName && sName === cleanName);
    if (!match) continue;
    if (String(r[7]).toUpperCase() !== 'TRUE') {
      sheet.getRange(i + 2, 8).setValue('TRUE');
    }
  }
  return { ok: true };
}

function adminSendNotification_(payload) {
  assertAdminPin_(payload.adminPin);
  const targetUser = sanitizeText_(payload.targetUser) || 'ALL';
  const title = sanitizeText_(payload.title) || 'NelTech Admin Notice';
  const message = sanitizeText_(payload.message);
  if (!message) throw new Error('Notification message required');
  createNotification_('SURVEYOR', targetUser, title, message, 'ADMIN_NOTICE', '');
  return { ok: true };
}

function createNotification_(targetRole, targetUser, title, message, eventType, refId) {
  const sheet = getNotifSheet_();
  const id = 'NTF-' + Utilities.formatDate(new Date(), 'Asia/Kolkata', 'yyMMdd-HHmmss') + '-' + Math.random().toString(36).slice(2, 4).toUpperCase();
  sheet.getRange(sheet.getLastRow() + 1, 1, 1, NOTIF_HEADERS.length).setValues([[
    id, targetRole, targetUser, title, message, eventType || 'INFO', refId || '', 'FALSE', new Date().toISOString()
  ]]);
}

function getNotifications_(role, user) {
  const sheet = getNotifSheet_();
  const lastRow = sheet.getLastRow();
  if (lastRow < 2) return { ok: true, unreadCount: 0, notifications: [] };
  const vals = sheet.getRange(2, 1, lastRow - 1, NOTIF_HEADERS.length).getValues();
  const uLow = sanitizeText_(user).toLowerCase();
  const out = [];
  let unread = 0;

  for (let i = vals.length - 1; i >= 0; i--) {
    const r = vals[i];
    if (sanitizeText_(r[1]) !== role) continue;
    const tUser = sanitizeText_(r[2]).toLowerCase();
    if (role === 'SURVEYOR' && tUser !== 'all' && uLow && tUser !== uLow) continue;
    const isRead = String(r[7]).toUpperCase() === 'TRUE';
    if (!isRead) unread++;
    if (out.length < 30) {
      out.push({
        id: sanitizeText_(r[0]),
        title: sanitizeText_(r[3]),
        message: sanitizeText_(r[4]),
        eventType: sanitizeText_(r[5]),
        refId: sanitizeText_(r[6]),
        isRead: isRead,
        createdAt: sanitizeText_(r[8])
      });
    }
  }
  return { ok: true, unreadCount: unread, notifications: out };
}

function markNotificationsRead_(payload) {
  const role = sanitizeText_(payload.role) || 'SURVEYOR';
  const user = sanitizeText_(payload.user).toLowerCase();
  const sheet = getNotifSheet_();
  const lastRow = sheet.getLastRow();
  if (lastRow < 2) return { ok: true };
  const vals = sheet.getRange(2, 1, lastRow - 1, NOTIF_HEADERS.length).getValues();
  for (let i = 0; i < vals.length; i++) {
    if (sanitizeText_(vals[i][1]) !== role) continue;
    const tUser = sanitizeText_(vals[i][2]).toLowerCase();
    if (role === 'SURVEYOR' && tUser !== 'all' && user && tUser !== user) continue;
    if (String(vals[i][7]).toUpperCase() !== 'TRUE') {
      sheet.getRange(i + 2, 8).setValue('TRUE');
    }
  }
  return { ok: true };
}

/* ==================== SMART GIFT TRACKING ENGINE ==================== */

function ingestNotificationEvent_(payload) {
  assertAdminPin_(payload.adminPin);
  const pkg = sanitizeText_(payload.packageName).toLowerCase();
  const title = sanitizeText_(payload.title);
  const text = sanitizeText_(payload.text);
  const combined = (title + ' ' + text).trim();
  if (!combined) return { ok: true, matched: false };

  let platform = '';
  if (pkg.indexOf('amazon') !== -1 || /amazon/i.test(combined)) platform = 'Amazon';
  else if (pkg.indexOf('flipkart') !== -1 || /flipkart/i.test(combined)) platform = 'Flipkart';
  else if (pkg.indexOf('meesho') !== -1 || /meesho/i.test(combined)) platform = 'Meesho';
  if (!platform) return { ok: true, matched: false, reason: 'Non-shopping notification ignored' };

  const parsed = parseTrackingText_(combined);
  if (!parsed.status && !parsed.orderId) return { ok: true, matched: false, reason: 'No tracking status detected' };

  const matched = applyTrackingUpdateToOrders_(platform, parsed, 'ANDROID_NOTIFICATION');
  return { ok: true, matched: matched.updated, giftRequestId: matched.giftRequestId, parsed: parsed };
}

function authorizeGmailAccess() {
  const threads = GmailApp.search('newer_than:14d (amazon OR flipkart OR meesho)', 0, 5);
  Logger.log('Gmail authorized! Matching threads: ' + threads.length);
  return { ok: true, threadsFound: threads.length };
}

function pollGiftOrderEmails() {
  if (typeof GmailApp === 'undefined') return { ok: false, error: 'GmailApp unavailable' };
  let threads = [];
  try {
    threads = GmailApp.search('newer_than:14d (amazon OR flipkart OR meesho)', 0, 20);
  } catch (e) {
    const msg = e && e.message ? e.message : String(e);
    if (/permission|auth|scope/i.test(msg)) {
      return {
        ok: false,
        error: 'Gmail not authorized (' + msg + '). Press F5 in Apps Script Editor -> Run authorizeGmailAccess -> Review permissions -> Advanced -> Allow.'
      };
    }
    return { ok: false, error: msg };
  }
  let updatedCount = 0;

  for (let i = 0; i < threads.length; i++) {
    const msgs = threads[i].getMessages();
    const msg = msgs[msgs.length - 1];
    const from = msg.getFrom().toLowerCase();
    const body = (msg.getSubject() + '\n' + msg.getPlainBody()).slice(0, 4000);
    let platform = '';
    if (from.indexOf('amazon') !== -1 || /\bamazon\b/i.test(body)) platform = 'Amazon';
    else if (from.indexOf('flipkart') !== -1 || /\bflipkart\b/i.test(body)) platform = 'Flipkart';
    else if (from.indexOf('meesho') !== -1 || /\bmeesho\b/i.test(body)) platform = 'Meesho';
    if (!platform) continue;

    const parsed = parseTrackingText_(body);
    if (!parsed.orderId || !parsed.status) continue;
    const res = applyTrackingUpdateToOrders_(platform, parsed, 'GMAIL');
    if (res.updated) updatedCount++;
  }
  return { ok: true, threadsScanned: threads.length, ordersUpdated: updatedCount, adminMail: getAdminEnvConfig_().adminMail };
}

function parseTrackingText_(text) {
  const orderMatch = text.match(/(?:Order\s*(?:ID|#|:)?\s*|OD)[A-Z0-9-]{6,22}/i);
  const orderId = orderMatch ? orderMatch[0].replace(/^Order\s*(?:ID|#|:)?\s*/i, '').trim() : '';
  const etaMatch = text.match(/(?:Arriving|Expected(?:\s+Delivery)?|Delivery\s+by)\s*[:\-]?\s*([A-Za-z0-9,\s]{4,24})/i);
  const expectedDelivery = etaMatch ? etaMatch[1].trim() : '';

  let status = '';
  if (/delivered/i.test(text)) status = 'DELIVERED';
  else if (/out\s+for\s+delivery/i.test(text)) status = 'OUT_FOR_DELIVERY';
  else if (/shipped|dispatched/i.test(text)) status = 'SHIPPED';
  else if (/order\s+(?:placed|confirmed)/i.test(text)) status = 'ORDER_PLACED';

  return { orderId: orderId, status: status, expectedDelivery: expectedDelivery };
}

function applyTrackingUpdateToOrders_(platform, parsed, source) {
  const sheet = getGiftOrdersSheet_();
  const lastRow = sheet.getLastRow();
  if (lastRow < 2) return { updated: false };
  const vals = sheet.getRange(2, 1, lastRow - 1, GIFT_ORDER_HEADERS.length).getValues();
  for (let i = vals.length - 1; i >= 0; i--) {
    const r = vals[i];
    const rStatus = sanitizeText_(r[14]);
    if (rStatus === 'DELIVERED' || rStatus === 'REJECTED' || rStatus === 'CANCELLED') continue;
    if (sanitizeText_(r[3]) !== platform) continue;
    const extId = sanitizeText_(r[15]);
    if (parsed.orderId && extId && extId.toLowerCase() !== parsed.orderId.toLowerCase()) continue;
    if (!extId && !parsed.orderId) continue;

    const reqId = sanitizeText_(r[0]);
    const srvName = sanitizeText_(r[2]);
    const nextStatus = parsed.status || rStatus;
    if (nextStatus === rStatus && !parsed.expectedDelivery) return { updated: false };

    const nowIso = new Date().toISOString();
    sheet.getRange(i + 2, 15).setValue(nextStatus);
    if (parsed.expectedDelivery) sheet.getRange(i + 2, 18).setValue(parsed.expectedDelivery);
    if (nextStatus === 'DELIVERED') sheet.getRange(i + 2, 19).setValue('');
    sheet.getRange(i + 2, 20).setValue(source);
    sheet.getRange(i + 2, 23).setValue(nowIso);

    createNotification_('SURVEYOR', srvName, 'Gift ' + nextStatus.replace(/_/g, ' '),
      sanitizeText_(r[5]) + ' (' + platform + ')' + (parsed.expectedDelivery ? ' · Expected: ' + parsed.expectedDelivery : ''),
      'GIFT_TRACKING', reqId);
    return { updated: true, giftRequestId: reqId };
  }
  return { updated: false };
}

/* ==================== SHEET & SEQUENCE HELPERS ==================== */

function getSurveySheet_() { return getOrCreateNamedSheet_(CONFIG.SURVEY_SHEET, SURVEY_HEADERS); }
function getSurveyorSheet_() { return getOrCreateNamedSheet_(CONFIG.SURVEYOR_SHEET, SURVEYOR_HEADERS); }
function getGiftSheet_() { return getOrCreateNamedSheet_(CONFIG.GIFT_SHEET, GIFT_HEADERS); }
function getGiftOrdersSheet_() { return getOrCreateNamedSheet_(CONFIG.GIFT_ORDERS_SHEET, GIFT_ORDER_HEADERS); }
function getNotifSheet_() { return getOrCreateNamedSheet_(CONFIG.NOTIF_SHEET, NOTIF_HEADERS); }
function getChatSheet_() { return getOrCreateNamedSheet_(CONFIG.CHAT_SHEET, CHAT_HEADERS); }

function getOrCreateNamedSheet_(name, headers) {
  const ss = SpreadsheetApp.openById(CONFIG.SPREADSHEET_ID);
  let sheet = ss.getSheetByName(name);
  if (!sheet) sheet = ss.insertSheet(name);
  if (sheet.getLastRow() === 0) {
    const r = sheet.getRange(1, 1, 1, headers.length);
    r.setValues([headers]).setBackground('#26734D').setFontColor('#ffffff').setFontWeight('bold');
    sheet.setFrozenRows(1);
  } else if (sheet.getLastColumn() < headers.length) {
    const startCol = sheet.getLastColumn() + 1;
    const extra = headers.slice(startCol - 1);
    sheet.getRange(1, startCol, 1, extra.length)
      .setValues([extra]).setBackground('#26734D').setFontColor('#ffffff').setFontWeight('bold');
  }
  return sheet;
}

function readAllSurveyors_(sheet) {
  const lastRow = sheet.getLastRow();
  if (lastRow < 2) return [];
  const cols = Math.max(sheet.getLastColumn(), SURVEYOR_HEADERS.length);
  const vals = sheet.getRange(2, 1, lastRow - 1, cols).getValues();
  return vals.map(function(r, idx) {
    return {
      rowNum: idx + 2,
      surveyorId: sanitizeText_(r[0]),
      name: sanitizeText_(r[1]),
      phone: sanitizeText_(r[2]),
      pin: sanitizeText_(r[3]),
      active: String(r[4]).toUpperCase() !== 'FALSE',
      monthlySalary: roundInr_(Number(r[5] || 0)),
      paidSalary: roundInr_(Number(r[6] || 0)),
      pendingSalary: roundInr_(Number(r[7] || 0)),
      salaryNote: sanitizeText_(r[8]),
      lastPaidAt: sanitizeText_(r[9]),
      updatedAt: sanitizeText_(r[10]),
      email: sanitizeText_(r[11]),
      deviceModel: sanitizeText_(r[12]),
      deviceOs: sanitizeText_(r[13]),
      appVersion: sanitizeText_(r[14]),
      deviceId: sanitizeText_(r[15]),
      receiverName: sanitizeText_(r[16]),
      receiverMobile: sanitizeText_(r[17]),
      deliveryAddress: sanitizeText_(r[18]),
      deliveryPincode: sanitizeText_(r[19])
    };
  }).filter(function(s) { return s.name; });
}

function updateSurveyorTelemetry_(surveyorId, surveyorName, email, deviceModel, deviceOs, appVersion, deviceId) {
  const sheet = getSurveyorSheet_();
  const rows = readAllSurveyors_(sheet);
  const match = rows.find(function(r) {
    return (surveyorId && r.surveyorId === surveyorId) || (surveyorName && r.name.toLowerCase() === surveyorName.toLowerCase());
  });
  if (!match) return;
  const nowIso = new Date().toISOString();
  sheet.getRange(match.rowNum, 11, 1, 6).setValues([[
    nowIso,
    email || match.email || '',
    deviceModel || match.deviceModel || '',
    deviceOs || match.deviceOs || '',
    appVersion || match.appVersion || '',
    deviceId || match.deviceId || ''
  ]]);
}

function ensureSurveyorRecord_(name) {
  const clean = sanitizeText_(name) || 'Surveyor';
  const sheet = getSurveyorSheet_();
  const rows = readAllSurveyors_(sheet);
  const found = rows.find(function(r) { return r.name.toLowerCase() === clean.toLowerCase(); });
  if (found) return found.surveyorId;
  const sid = 'SRV-' + (rows.length + 1).toString().padStart(3, '0');
  sheet.getRange(sheet.getLastRow() + 1, 1, 1, SURVEYOR_HEADERS.length)
    .setValues([[sid, clean, '', '1234', 'TRUE', 0, 0, 0, 'Not set yet', '', new Date().toISOString(), '', '', '', '', '', '', '', '', '']]);
  return sid;
}

function findRowBySurveyId_(sheet, id) {
  const lastRow = sheet.getLastRow();
  if (lastRow < 2 || !id) return -1;
  const vals = sheet.getRange(2, 1, lastRow - 1, 1).getValues();
  for (let i = 0; i < vals.length; i++) {
    if (sanitizeText_(vals[i][0]) === id) return i + 2;
  }
  return -1;
}

function findGiftOrderRow_(sheet, reqId) {
  const lastRow = sheet.getLastRow();
  if (lastRow < 2) return -1;
  const vals = sheet.getRange(2, 1, lastRow - 1, 1).getValues();
  for (let i = 0; i < vals.length; i++) {
    if (sanitizeText_(vals[i][0]) === reqId) return i + 2;
  }
  return -1;
}

function peekNextPoleCode_(sheet) {
  let maxNum = Number(PropertiesService.getScriptProperties().getProperty('LAST_ECPO_NUM') || 0);
  const lastRow = sheet.getLastRow();
  if (lastRow >= 2) {
    const vals = sheet.getRange(2, 16, lastRow - 1, 1).getValues();
    for (let i = 0; i < vals.length; i++) {
      const m = sanitizeText_(vals[i][0]).match(/^ecpo-(\d+)$/i);
      if (m && Number(m[1]) > maxNum) maxNum = Number(m[1]);
    }
  }
  const next = maxNum + 1;
  return { number: next, poleId: 'ecpo-' + next };
}

function allocateNextPoleCode_(sheet) {
  const next = peekNextPoleCode_(sheet);
  PropertiesService.getScriptProperties().setProperty('LAST_ECPO_NUM', String(next.number));
  return next;
}

function detectPlatform_(explicitPlatform, url) {
  if (/amazon/i.test(explicitPlatform) || /amazon\.|amzn\./i.test(url)) return 'Amazon';
  if (/flipkart/i.test(explicitPlatform) || /flipkart\.|fkrt\./i.test(url)) return 'Flipkart';
  if (/meesho/i.test(explicitPlatform) || /meesho\./i.test(url)) return 'Meesho';
  return explicitPlatform || 'Amazon';
}

function normalizePoleTypeKey_(val) {
  const s = sanitizeText_(val).toLowerCase();
  if (s.indexOf('transformer') !== -1) return 'transformer';
  if (s.indexOf('wood') !== -1) return 'wooden';
  if (s.indexOf('street') !== -1 || s.indexOf('light') !== -1) return 'streetlight';
  return 'concrete';
}

function isValidCoord_(lat, lng) {
  return Number.isFinite(lat) && Number.isFinite(lng) && Math.abs(lat) <= 90 && Math.abs(lng) <= 180 && (lat !== 0 || lng !== 0);
}

function haversineMeters_(lat1, lng1, lat2, lng2) {
  const R = 6371000, rad = Math.PI / 180;
  const dLat = (lat2 - lat1) * rad, dLng = (lng2 - lng1) * rad;
  const a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(lat1 * rad) * Math.cos(lat2 * rad) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
  return 2 * R * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

function getDailySpinStatus_(surveyorId, surveyorName) {
  const todayIst = Utilities.formatDate(new Date(), 'Asia/Kolkata', 'yyyy-MM-dd');
  const giftSheet = getGiftSheet_();
  const lastRow = giftSheet.getLastRow();
  const targetName = sanitizeText_(surveyorName).toLowerCase();
  if (lastRow < 2) {
    return { spinUsedToday: false, lastSpinTodayAmount: 0, spinDate: todayIst };
  }
  const vals = giftSheet.getRange(2, 1, lastRow - 1, GIFT_HEADERS.length).getValues();
  for (let i = vals.length - 1; i >= 0; i--) {
    const r = vals[i];
    const rSid = sanitizeText_(r[2]);
    const rName = sanitizeText_(r[3]).toLowerCase();
    const match = (surveyorId && rSid && surveyorId === rSid) || (targetName && rName === targetName);
    if (!match) continue;
    if (sanitizeText_(r[4]) !== 'Spin Reward') continue;
    const rawTs = r[1];
    const tsDate = rawTs ? new Date(rawTs) : null;
    if (tsDate && !isNaN(tsDate.getTime())) {
      const rowIst = Utilities.formatDate(tsDate, 'Asia/Kolkata', 'yyyy-MM-dd');
      if (rowIst === todayIst) {
        return {
          spinUsedToday: true,
          lastSpinTodayAmount: roundInr_(Number(r[7] || 0)),
          spinDate: todayIst
        };
      }
    }
  }
  return { spinUsedToday: false, lastSpinTodayAmount: 0, spinDate: todayIst };
}

function spinGiftReward_(payload) {
  const cfg = getAppConfig_();
  if (!cfg.published) {
    return { ok: false, unpublished: true, error: cfg.unpublishMsg, appConfig: cfg };
  }
  const surveyorName = sanitizeText_(payload.surveyor || payload.surveyorName) || 'Surveyor';
  const surveyorId = sanitizeText_(payload.surveyorId) || ensureSurveyorRecord_(surveyorName);
  if (!findSurveyorActiveStatus_(surveyorId, surveyorName)) {
    return { ok: false, blocked: true, error: 'Your account has been blocked by Admin.' };
  }
  const refSurveyId = sanitizeText_(payload.surveyId) || ('SPIN-' + Utilities.formatDate(new Date(), 'Asia/Kolkata', 'yyMMdd-HHmmss') + '-' + Math.random().toString(36).slice(2, 5).toUpperCase());

  const lock = LockService.getScriptLock();
  lock.waitLock(20000);
  try {
    const dailySpin = getDailySpinStatus_(surveyorId, surveyorName);
    if (dailySpin.spinUsedToday) {
      const w0 = computeGiftWallet_(surveyorId, surveyorName);
      return {
        ok: false,
        alreadySpunToday: true,
        spinUsedToday: true,
        lastSpinTodayAmount: dailySpin.lastSpinTodayAmount,
        wallet: w0,
        error: 'Spin & Win can only be used once per day. Come back tomorrow!'
      };
    }

    const giftSheet = getGiftSheet_();
    const lastRow = giftSheet.getLastRow();
    if (lastRow >= 2 && payload.surveyId) {
      const existing = giftSheet.getRange(2, 5, lastRow - 1, 2).getValues();
      for (let i = 0; i < existing.length; i++) {
        if ((sanitizeText_(existing[i][0]) === 'Spin Reward' || sanitizeText_(existing[i][0]) === 'Reward') && sanitizeText_(existing[i][1]) === refSurveyId) {
          const w0 = computeGiftWallet_(surveyorId, surveyorName);
          return { ok: true, alreadySpun: true, spinAwarded: 0, wallet: w0 };
        }
      }
    }

    // Wheel options inside [0.00, 1.00] INR
    let rewardInr = Number(payload.rewardInr);
    if (isNaN(rewardInr) || rewardInr < 0 || rewardInr > 1.0) {
      rewardInr = roundInr_(Math.floor(Math.random() * 101) / 100);
    } else {
      rewardInr = roundInr_(rewardInr);
    }

    const txId = 'SPN-' + Utilities.formatDate(new Date(), 'Asia/Kolkata', 'yyMMdd-HHmmss') + '-' + Math.random().toString(36).slice(2, 5).toUpperCase();
    const rowNum = giftSheet.getLastRow() + 1;
    giftSheet.getRange(rowNum, 8).setNumberFormat('0.00');
    giftSheet.getRange(rowNum, 1, 1, GIFT_HEADERS.length).setValues([[
      txId, new Date().toISOString(), surveyorId, surveyorName, 'Spin Reward', refSurveyId, '', rewardInr, 'Daily Spin Wheel Reward'
    ]]);

    if (rewardInr > 0 && payload.surveyId) {
      const sSheet = getSurveySheet_();
      const sRow = findRowBySurveyId_(sSheet, refSurveyId);
      if (sRow > 1) {
        sSheet.getRange(sRow, 4).setNumberFormat('0.00').setValue(rewardInr);
      }
    }

    const wallet = computeGiftWallet_(surveyorId, surveyorName);
    return {
      ok: true,
      surveyId: refSurveyId,
      spinAwarded: rewardInr,
      spinUsedToday: true,
      giftBalance: wallet.availableBalance,
      wallet: wallet
    };
  } finally {
    lock.releaseLock();
  }
}

function ensureNisathmyluMigrationOnce_() {
  const props = PropertiesService.getScriptProperties();
  if (props.getProperty('MIGRATED_143_NISATHMYLU_V1') === 'DONE') return;
  try {
    migrateSurveysToEmail_('nisathmylu@gmail.com', 'nisathmylu');
    props.setProperty('MIGRATED_143_NISATHMYLU_V1', 'DONE');
  } catch (ignore) {}
}

function migrateSurveysToEmail_(targetEmail, preferredName) {
  const cleanEmail = sanitizeText_(targetEmail).toLowerCase() || 'nisathmylu@gmail.com';
  const fallbackName = sanitizeText_(preferredName) || cleanEmail.split('@')[0];

  const lock = LockService.getScriptLock();
  lock.waitLock(30000);
  try {
    const srvSheet = getSurveyorSheet_();
    let rows = readAllSurveyors_(srvSheet);
    let srv = rows.find(function(r) { return r.email && r.email.toLowerCase() === cleanEmail; });
    if (!srv) {
      const sid = 'SRV-' + (rows.length + 1).toString().padStart(3, '0');
      srvSheet.getRange(srvSheet.getLastRow() + 1, 1, 1, SURVEYOR_HEADERS.length).setValues([[
        sid, fallbackName, '', '1234', 'TRUE', 0, 0, 0, '', '', new Date().toISOString(),
        cleanEmail, '', '', '', '', '', '', '', ''
      ]]);
      srv = { surveyorId: sid, name: fallbackName, email: cleanEmail };
    }

    const sSheet = getSurveySheet_();
    const sLast = sSheet.getLastRow();
    let migratedSurveys = 0;
    const surveyGiftPairs = {};

    if (sLast >= 2) {
      const cols = Math.max(sSheet.getLastColumn(), SURVEY_HEADERS.length);
      const sVals = sSheet.getRange(2, 1, sLast - 1, cols).getValues();
      for (let i = 0; i < sVals.length; i++) {
        const r = sVals[i];
        const sid = sanitizeText_(r[0]);
        if (!sid) continue;
        const rowEmail = sanitizeText_(r[50]).toLowerCase();
        const rowName = sanitizeText_(r[2]).toLowerCase();
        const rowSrvId = sanitizeText_(r[46]);
        // Reassign unowned/legacy "Surveyor" rows or rows already belonging to targetEmail
        const shouldClaim = (!rowEmail && (!rowSrvId || rowName === 'surveyor')) || rowEmail === cleanEmail || rowSrvId === srv.surveyorId;
        if (shouldClaim) {
          if (r[2] !== srv.name || r[46] !== srv.surveyorId || rowEmail !== cleanEmail) {
            sSheet.getRange(i + 2, 3).setValue(srv.name);
            sSheet.getRange(i + 2, 47).setValue(srv.surveyorId);
            sSheet.getRange(i + 2, 51).setValue(cleanEmail);
            migratedSurveys++;
          }
          const amt = roundInr_(Number(r[3] || 0));
          if (amt > 0) surveyGiftPairs[sid] = amt;
        }
      }
    }

    const giftSheet = getGiftSheet_();
    const gLast = giftSheet.getLastRow();
    const existingGiftBySurvey = {};
    let claimedGifts = 0;
    if (gLast >= 2) {
      const gVals = giftSheet.getRange(2, 1, gLast - 1, GIFT_HEADERS.length).getValues();
      for (let i = 0; i < gVals.length; i++) {
        const gr = gVals[i];
        const refSid = sanitizeText_(gr[5]);
        const gName = sanitizeText_(gr[3]).toLowerCase();
        const gSrvId = sanitizeText_(gr[2]);
        const eType = sanitizeText_(gr[4]);
        if (refSid) existingGiftBySurvey[refSid] = true;
        const belongsToMigratedSurvey = Boolean(refSid && surveyGiftPairs[refSid] !== undefined);
        const isUnownedGift = (!gSrvId && (gName === 'surveyor' || !gName)) || gSrvId === srv.surveyorId;
        if (belongsToMigratedSurvey || isUnownedGift) {
          const nextType = (eType === 'Reward' || eType === 'Survey Reward' || eType === 'Spin Reward' ||
            eType === 'Order Reserved' || eType === 'Order Released' || eType === 'Order Spent' || eType === 'Order Redeemed')
            ? eType : 'Reward';
          if (gSrvId !== srv.surveyorId || gr[3] !== srv.name || eType !== nextType) {
            giftSheet.getRange(i + 2, 3, 1, 3).setValues([[srv.surveyorId, srv.name, nextType]]);
            claimedGifts++;
          }
        }
      }
    }

    // Backfill any survey gift amounts missing from Gift ledger
    const missingRows = [];
    const nowIso = new Date().toISOString();
    Object.keys(surveyGiftPairs).forEach(function(sid) {
      if (!existingGiftBySurvey[sid]) {
        missingRows.push([
          'MIG-' + sid, nowIso, srv.surveyorId, srv.name, 'Reward', sid, '', surveyGiftPairs[sid], 'Migrated survey gift reward'
        ]);
      }
    });
    if (missingRows.length > 0) {
      const startRow = giftSheet.getLastRow() + 1;
      giftSheet.getRange(startRow, 8, missingRows.length, 1).setNumberFormat('0.00');
      giftSheet.getRange(startRow, 1, missingRows.length, GIFT_HEADERS.length).setValues(missingRows);
    }

    SpreadsheetApp.flush();
    const wallet = computeGiftWallet_(srv.surveyorId, srv.name);
    return {
      ok: true,
      surveyorId: srv.surveyorId,
      name: srv.name,
      email: cleanEmail,
      migratedSurveys: migratedSurveys,
      claimedGifts: claimedGifts,
      backfilledGifts: missingRows.length,
      wallet: wallet
    };
  } finally {
    lock.releaseLock();
  }
}

function roundInr_(n) { return Math.round(Number(n || 0) * 100) / 100; }
function sanitizeText_(v) { return (v === undefined || v === null) ? '' : String(v).trim(); }
function jsonResponse_(obj) { return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON); }

function extractProductInfo_(rawInput) {
  const raw = sanitizeText_(rawInput);
  const urlMatch = raw.match(/https?:\/\/[^\s"'<>]+/i);
  const targetUrl = urlMatch ? urlMatch[0] : raw;
  if (!/^https?:\/\/.+/i.test(targetUrl)) {
    throw new Error('Valid http/https product URL required');
  }

  let platform = detectPlatform_('', targetUrl);
  let resolvedUrl = targetUrl;
  let productName = '';
  let price = 0;

  // Check if pasted share text already contains ₹ price
  const sharePriceMatch = raw.match(/(?:₹|Rs\.?|INR)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)/i);
  if (sharePriceMatch) {
    price = roundInr_(Number(sharePriceMatch[1].replace(/,/g, '')));
  }

  try {
    const resp = UrlFetchApp.fetch(targetUrl, {
      followRedirects: true,
      muteHttpExceptions: true,
      headers: {
        'User-Agent': 'Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36',
        'Accept': 'text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8',
        'Accept-Language': 'en-IN,en;q=0.9'
      }
    });
    const html = resp.getContentText() || '';
    const ogUrl = matchMetaContent_(html, 'og:url') || matchCanonicalHref_(html);
    if (ogUrl && /^https?:\/\//i.test(ogUrl)) resolvedUrl = ogUrl;
    platform = detectPlatform_('', resolvedUrl + ' ' + targetUrl);

    // 1. Try JSON-LD Product schema
    const ldBlocks = html.match(/<script[^>]*type=["']application\/ld\+json["'][^>]*>([\s\S]*?)<\/script>/gi) || [];
    for (let i = 0; i < ldBlocks.length; i++) {
      const inner = ldBlocks[i].replace(/^<script[^>]*>/i, '').replace(/<\/script>$/i, '').trim();
      try {
        const parsed = JSON.parse(inner);
        const list = Array.isArray(parsed) ? parsed : [parsed];
        for (let j = 0; j < list.length; j++) {
          const item = list[j];
          if (item && (String(item['@type'] || '').toLowerCase().indexOf('product') !== -1 || item.offers)) {
            if (!productName && item.name) productName = decodeHtmlEntities_(sanitizeText_(item.name));
            const offers = Array.isArray(item.offers) ? item.offers[0] : item.offers;
            const pVal = offers && (offers.price || offers.lowPrice || (offers.priceSpecification && offers.priceSpecification.price));
            if (pVal && !price) price = roundInr_(Number(String(pVal).replace(/[^0-9.]/g, '')));
          }
        }
      } catch (ignore) {}
    }

    // 2. Amazon / Flipkart / Meesho / OpenGraph selectors
    if (!productName) {
      const amzTitle = html.match(/id=["']productTitle["'][^>]*>([\s\S]*?)<\/span>/i);
      const ogTitle = matchMetaContent_(html, 'og:title') || matchMetaName_(html, 'title');
      const docTitle = html.match(/<title[^>]*>([\s\S]*?)<\/title>/i);
      const cand = amzTitle ? amzTitle[1] : (ogTitle || (docTitle ? docTitle[1] : ''));
      productName = cleanProductTitle_(decodeHtmlEntities_(cand.replace(/<[^>]+>/g, ' ')));
    }

    if (!price) {
      const pricePatterns = [
        /<meta[^>]+(?:property|name)=["']product:price:amount["'][^>]+content=["']([0-9.,]+)["']/i,
        /<meta[^>]+itemprop=["']price["'][^>]+content=["']([0-9.,]+)["']/i,
        /class=["'][^"']*a-price-whole[^"']*["'][^>]*>\s*([0-9,]+)/i,
        /"priceAmount"\s*:\s*"?([0-9]+(?:\.[0-9]{1,2})?)"?/i,
        /"selling_price"\s*:\s*([0-9]+(?:\.[0-9]{1,2})?)/i,
        /"finalPrice"\s*:\s*(?:\{"value"\s*:)?\s*([0-9]+(?:\.[0-9]{1,2})?)/i,
        /(?:₹|&#8377;|Rs\.?)\s*([1-9][0-9,]*(?:\.[0-9]{1,2})?)/i
      ];
      for (let i = 0; i < pricePatterns.length; i++) {
        const m = html.match(pricePatterns[i]);
        if (m && m[1]) {
          const parsedPrice = roundInr_(Number(m[1].replace(/,/g, '')));
          if (parsedPrice > 0 && parsedPrice < 1000000) {
            price = parsedPrice;
            break;
          }
        }
      }
    }
  } catch (ignore) {}

  // 3. Slug fallback if HTML blocked by bot protection
  if (!productName) {
    productName = extractProductNameFromSlug_(resolvedUrl) || extractProductNameFromSlug_(targetUrl);
  }

  return {
    ok: true,
    platform: platform,
    productName: productName,
    price: price,
    resolvedUrl: resolvedUrl
  };
}

function matchMetaContent_(html, propName) {
  const r = new RegExp('<meta[^>]+property=["\']' + propName + '["\'][^>]+content=["\']([^"\']+)["\']', 'i');
  const m = html.match(r);
  if (m) return m[1];
  const r2 = new RegExp('<meta[^>]+content=["\']([^"\']+)["\'][^>]+property=["\']' + propName + '["\']', 'i');
  const m2 = html.match(r2);
  return m2 ? m2[1] : '';
}

function matchMetaName_(html, name) {
  const r = new RegExp('<meta[^>]+name=["\']' + name + '["\'][^>]+content=["\']([^"\']+)["\']', 'i');
  const m = html.match(r);
  return m ? m[1] : '';
}

function matchCanonicalHref_(html) {
  const m = html.match(/<link[^>]+rel=["']canonical["'][^>]+href=["']([^"\']+)["']/i);
  return m ? m[1] : '';
}

function decodeHtmlEntities_(s) {
  return sanitizeText_(s)
    .replace(/&amp;/g, '&')
    .replace(/&quot;/g, '"')
    .replace(/&#39;|&apos;/g, "'")
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/\s+/g, ' ');
}

function cleanProductTitle_(t) {
  return sanitizeText_(t)
    .replace(/^Buy\s+/i, '')
    .replace(/\s+Online at Best Price.*$/i, '')
    .replace(/\s*[-:|]\s*(?:Amazon\.in|Flipkart\.com|Meesho).*$/i, '')
    .replace(/^(?:Amazon\.in|Flipkart\.com|Meesho)\s*[-:|]\s*/i, '')
    .slice(0, 120)
    .trim();
}

function extractProductNameFromSlug_(u) {
  try {
    const clean = u.split('?')[0].split('#')[0];
    const segs = clean.replace(/^https?:\/\/[^/]+/i, '').split('/').filter(Boolean);
    for (let i = 0; i < segs.length; i++) {
      const seg = segs[i];
      if (seg === 'dp' || seg === 'gp' || seg === 'p' || seg === 'product' || seg === 's') continue;
      if (/^[A-Z0-9]{8,}$/.test(seg) || /^itm[a-z0-9]+$/i.test(seg)) continue;
      if (seg.indexOf('-') !== -1 && seg.length > 5) {
        return decodeURIComponent(seg).replace(/[-_+]+/g, ' ').replace(/\b\w/g, function(c) { return c.toUpperCase(); }).slice(0, 100).trim();
      }
    }
  } catch (ignore) {}
  return '';
}

/* ==================== UNIQUE 5-DIGIT CODE & DRIVE QR UPLOAD ==================== */

function allocateUniqueFiveDigitCode_(sheet) {
  const used = {};
  const lastRow = sheet.getLastRow();
  if (lastRow >= 2) {
    const qrVals = sheet.getRange(2, 45, lastRow - 1, 1).getValues();
    for (let i = 0; i < qrVals.length; i++) {
      const raw = sanitizeText_(qrVals[i][0]);
      if (!raw) continue;
      const m = raw.match(/"code5"\s*:\s*"?(\d{5})"?/) || raw.match(/\b(\d{5})\b/);
      if (m) used[m[1]] = true;
    }
  }
  const props = PropertiesService.getScriptProperties();
  const recentRaw = sanitizeText_(props.getProperty('RECENT_5DIGIT_CODES'));
  if (recentRaw) {
    recentRaw.split(',').forEach(function(c) {
      const clean = c.trim();
      if (/^\d{5}$/.test(clean)) used[clean] = true;
    });
  }

  let candidate = '';
  for (let tries = 0; tries < 250; tries++) {
    const n = Math.floor(10000 + Math.random() * 90000);
    const s = String(n);
    if (!used[s]) {
      candidate = s;
      break;
    }
  }
  if (!candidate) {
    for (let n = 10000; n <= 99999; n++) {
      const s = String(n);
      if (!used[s]) { candidate = s; break; }
    }
  }
  const nextRecent = (recentRaw ? recentRaw.split(',') : []).filter(function(x) { return /^\d{5}$/.test(x); });
  nextRecent.push(candidate);
  props.setProperty('RECENT_5DIGIT_CODES', nextRecent.slice(-150).join(','));
  return candidate;
}

function getOrCreateSurveyDriveFolder_() {
  if (CONFIG.DRIVE_FOLDER_ID) {
    try {
      return DriveApp.getFolderById(CONFIG.DRIVE_FOLDER_ID);
    } catch (ignore) {}
  }
  const it = DriveApp.getFoldersByName('Neltech Survey');
  if (it.hasNext()) return it.next();
  return DriveApp.createFolder('Neltech Survey');
}

function uploadSurveyQrImage_(payload) {
  const surveyId = sanitizeText_(payload.surveyId || payload.id);
  const poleId = sanitizeText_(payload.poleId) || 'ecpo';
  const code5 = sanitizeText_(payload.fiveDigitCode || payload.code5);
  const qrData = sanitizeText_(payload.qrData);
  let b64 = sanitizeText_(payload.imageBase64);
  if (!b64) throw new Error('QR image data is empty');
  const commaIdx = b64.indexOf(',');
  if (commaIdx !== -1) b64 = b64.slice(commaIdx + 1);

  const bytes = Utilities.base64Decode(b64);
  const safeName = (poleId + (code5 ? '_' + code5 : '') + '_QR.png').replace(/[^A-Za-z0-9_.-]+/g, '_');
  const blob = Utilities.newBlob(bytes, 'image/png', safeName);

  const folder = getOrCreateSurveyDriveFolder_();
  const file = folder.createFile(blob);
  try {
    file.setSharing(DriveApp.Access.ANYONE_WITH_LINK, DriveApp.Permission.VIEW);
  } catch (ignore) {}

  const fileUrl = file.getUrl();
  const folderUrl = folder.getUrl();

  const lock = LockService.getScriptLock();
  lock.waitLock(20000);
  try {
    const sheet = getSurveySheet_();
    let rowNum = surveyId ? findRowBySurveyId_(sheet, surveyId) : -1;
    if (rowNum <= 1 && poleId) {
      const lastRow = sheet.getLastRow();
      if (lastRow >= 2) {
        const poleVals = sheet.getRange(2, 16, lastRow - 1, 1).getValues();
        for (let i = poleVals.length - 1; i >= 0; i--) {
          if (sanitizeText_(poleVals[i][0]).toLowerCase() === poleId.toLowerCase()) {
            rowNum = i + 2;
            break;
          }
        }
      }
    }
    if (rowNum > 1) {
      sheet.getRange(rowNum, 40).setValue(folderUrl);
      if (qrData) sheet.getRange(rowNum, 45).setValue(qrData);
      sheet.getRange(rowNum, 46).setValue(fileUrl);
      SpreadsheetApp.flush();
    }
  } finally {
    lock.releaseLock();
  }

  return {
    ok: true,
    surveyId: surveyId,
    poleId: poleId,
    fiveDigitCode: code5,
    fileId: file.getId(),
    driveUrl: fileUrl,
    folderUrl: folderUrl
  };
}

function deleteSurvey_(payload) {
  if (!payload || typeof payload !== 'object') throw new Error('Invalid payload');
  const surveyId = sanitizeText_(payload.surveyId || payload.id);
  const poleId = sanitizeText_(payload.poleId);
  const surveyorId = sanitizeText_(payload.surveyorId);
  const surveyorName = sanitizeText_(payload.surveyor || payload.surveyorName);
  const adminPin = sanitizeText_(payload.adminPin || payload.adminPassword);

  let isAdmin = false;
  if (adminPin && adminPin === getAdminPin_()) {
    isAdmin = true;
  }

  if (!surveyId && !poleId) throw new Error('surveyId or poleId required');

  const lock = LockService.getScriptLock();
  lock.waitLock(30000);
  try {
    const sheet = getSurveySheet_();
    let rowNum = surveyId ? findRowBySurveyId_(sheet, surveyId) : -1;
    if (rowNum <= 1 && poleId) {
      const lastRow = sheet.getLastRow();
      if (lastRow >= 2) {
        const poleVals = sheet.getRange(2, 16, lastRow - 1, 1).getValues();
        for (let i = poleVals.length - 1; i >= 0; i--) {
          if (sanitizeText_(poleVals[i][0]).toLowerCase() === poleId.toLowerCase()) {
            rowNum = i + 2;
            break;
          }
        }
      }
    }
    if (rowNum <= 1) {
      return { ok: false, notFound: true, error: 'Survey record not found or already deleted.' };
    }

    const cols = Math.max(sheet.getLastColumn(), SURVEY_HEADERS.length);
    const rowVals = sheet.getRange(rowNum, 1, 1, cols).getValues()[0];
    const rowSurveyId = sanitizeText_(rowVals[0]);
    const rowPoleId = sanitizeText_(rowVals[15]);
    const rowSurveyorName = sanitizeText_(rowVals[2]);
    const rowSurveyorId = sanitizeText_(rowVals[46]);
    const rowGift = roundInr_(Number(rowVals[3] || 0));
    const qrDriveUrl = sanitizeText_(rowVals[45]);

    const ownsSurvey = Boolean(
      (surveyorId && rowSurveyorId && surveyorId === rowSurveyorId) ||
      (surveyorName && rowSurveyorName && surveyorName.toLowerCase() === rowSurveyorName.toLowerCase())
    );
    if (!isAdmin && !ownsSurvey) {
      return { ok: false, unauthorized: true, error: 'Only the surveyor who recorded this pole or Admin can delete it.' };
    }

    // Trash Drive QR image if present
    if (qrDriveUrl) {
      const idMatch = qrDriveUrl.match(/\/d\/([a-zA-Z0-9_-]+)/) || qrDriveUrl.match(/[?&]id=([a-zA-Z0-9_-]+)/);
      if (idMatch && idMatch[1]) {
        try {
          DriveApp.getFileById(idMatch[1]).setTrashed(true);
        } catch (ignore) {}
      }
    }

    sheet.deleteRow(rowNum);

    // Reverse any survey gift reward entry linked to this surveyId
    const giftSheet = getGiftSheet_();
    const gLast = giftSheet.getLastRow();
    if (gLast >= 2 && rowSurveyId) {
      const gVals = giftSheet.getRange(2, 1, gLast - 1, GIFT_HEADERS.length).getValues();
      for (let i = gVals.length - 1; i >= 0; i--) {
        const entryType = sanitizeText_(gVals[i][4]);
        const refSurveyId = sanitizeText_(gVals[i][5]);
        if (refSurveyId === rowSurveyId && (entryType === 'Reward' || entryType === 'Survey Reward')) {
          giftSheet.deleteRow(i + 2);
        }
      }
    }

    SpreadsheetApp.flush();
    const targetSrvId = rowSurveyorId || surveyorId;
    const targetSrvName = rowSurveyorName || surveyorName;
    const wallet = computeGiftWallet_(targetSrvId, targetSrvName);
    const nextAfter = peekNextPoleCode_(sheet);

    return {
      ok: true,
      deletedSurveyId: rowSurveyId,
      deletedPoleId: rowPoleId,
      giftReverted: rowGift,
      nextPoleId: nextAfter.poleId,
      giftBalance: wallet.availableBalance,
      wallet: wallet
    };
  } finally {
    lock.releaseLock();
  }
}
