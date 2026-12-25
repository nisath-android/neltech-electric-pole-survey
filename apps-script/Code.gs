/**
 * NelTech • Electric Pole Survey — Google Apps Script Backend
 *
 * Saves Electric Pole survey records to Google Sheets,
 * uploads captured photos to Google Drive ("Neltech Survey / Electric Pole"),
 * credits a random Gift (₹0.20 – ₹1.00) per survey submission,
 * and saves Amazon / Flipkart order links once ₹100+ is reached.
 */

const CONFIG = {
  SPREADSHEET_ID: '189tQcG8aax78dRjsFhjVzHftUkYSn0N5wgCc4UVKMsU',
  SHEET_NAME: 'Electric Pole Surveys',
  GIFT_SHEET_NAME: 'Gift',
  ROOT_SURVEY_FOLDER_ID: '1kvyeYnT4z9Up2Kn2lD1tsz9N7JKA651v',
  ELECTRIC_POLE_FOLDER_ID: '1AWfOhrKwyJMZCYc37oWKRxPuX6o5PriK',
  SURVEY_TYPE: 'electric_pole',
  GIFT_MIN_PAISA: 20,
  GIFT_MAX_PAISA: 100,
  ORDER_THRESHOLD_INR: 100
};

const HEADERS = [
  'Survey ID',
  'Status',
  'Surveyor',
  'Gift (INR)',
  'Created At',
  'Updated At',
  'District',
  'Local Body',
  'Taluk',
  'Ward',
  'Street',
  'Area',
  'Village',
  'Pincode',
  'Landmark',
  'Pole ID',
  'No Pole ID Marked',
  'Pole Number Present',
  'Latitude',
  'Longitude',
  'GPS Accuracy (m)',
  'Location Source',
  'Map Link',
  'Pole Type',
  'Purpose',
  'Estimated Height (m)',
  'Installation Date',
  'Current Condition',
  'Street Light Present',
  'Street Light Working',
  'Visible Cracks',
  'Visible Rust',
  'Pole Leaning',
  'Tree Branch Obstruction',
  'Base Damage',
  'Replacement Assessment',
  'Last Inspection Date',
  'Maintenance Status',
  'Notes',
  'Drive Photo Folder',
  'Photo: Full Pole',
  'Photo: Pole Number',
  'Photo: Base Condition',
  'Photo: Damage',
  'QR Data',
  'QR Code'
];

const GIFT_HEADERS = [
  'Transaction ID',
  'Timestamp',
  'Surveyor',
  'Reward Name',
  'Entry Type',
  'Survey ID',
  'Platform',
  'Amount (INR)',
  'Balance (INR)',
  'Order Link',
  'Notes'
];

const PHOTO_KEYS = ['full', 'number', 'base', 'damage'];

const VALUE_LABELS = {
  poleType: {
    concrete: 'Concrete Pole (கான்கிரீட் கம்பம்)',
    steel: 'Steel Pole (எஃகு கம்பம்)',
    lattice: 'Lattice Pole (குறுக்கு கட்டமைப்புக் கம்பம்)',
    wood: 'Wooden Pole (மரக்கம்பம்)',
    other: 'Other (வேறு வகை)',
    unknown: 'Unknown (தெரியவில்லை)'
  },
  purpose: {
    distribution: 'Power Distribution (மின்விநியோகம்)',
    street: 'Street Light (தெருவிளக்கு)',
    transformer: 'Transformer Support',
    telecom: 'Telecom / Internet',
    unused: 'Unused (பயன்பாட்டில் இல்லை)',
    unknown: 'Unknown (தெரியவில்லை)'
  },
  condition: {
    good: 'Good Condition (நல்ல நிலை)',
    crack: 'Cracked / Damaged (விரிசல் / சேதம்)',
    tilted: 'Tilted Pole (சாய்ந்த கம்பம்)',
    critical: 'Critical Condition (அவசர ஆய்வு தேவை)',
    unknown: 'Unknown (தெரியவில்லை)',
    na: 'N/A (பொருந்தாது)'
  },
  choice: {
    yes: 'Yes (ஆம்)',
    no: 'No (இல்லை)',
    expert: 'Expert Review',
    unknown: 'Unknown (தெரியவில்லை)',
    na: 'N/A (பொருந்தாது)'
  }
};

function doGet(e) {
  const action = e && e.parameter && e.parameter.action;
  if (action === 'ping') {
    return jsonResponse_({ ok: true, surveyType: CONFIG.SURVEY_TYPE, sheetName: CONFIG.SHEET_NAME, giftSheet: CONFIG.GIFT_SHEET_NAME });
  }
  if (action === 'giftSummary') {
    const surveyor = sanitizeText_(e.parameter.surveyor) || 'Surveyor';
    return jsonResponse_(getGiftSummary(surveyor));
  }
  if (action === 'nextPoleNumber') {
    const sheet = getOrCreateSurveySheet_();
    const nextCode = peekNextPoleCode_(sheet);
    return jsonResponse_({ ok: true, nextPoleId: nextCode.poleId, nextNumber: nextCode.number });
  }
  if (action === 'getSurveyDetails') {
    const id = sanitizeText_(e.parameter.id);
    const sheet = getOrCreateSurveySheet_();
    const rowNum = findRowBySurveyId_(sheet, id);
    if (rowNum <= 1) return jsonResponse_({ ok: false, error: 'Survey ID not found in sheet.' });
    return jsonResponse_(buildQrDetailsFromSheetRow_(sheet, rowNum));
  }
  if (action === 'nearbyPoles') {
    const lat = Number(e.parameter.lat);
    const lng = Number(e.parameter.lng);
    const radius = Math.max(1, Math.min(500, Number(e.parameter.radius || 10)));
    const excludeId = sanitizeText_(e.parameter.excludeId);
    if (!Number.isFinite(lat) || !Number.isFinite(lng) || Math.abs(lat) > 90 || Math.abs(lng) > 180) {
      return jsonResponse_({ ok: false, error: 'Valid lat & lng required for 10m nearby check.' });
    }
    const sheet = getOrCreateSurveySheet_();
    return jsonResponse_(findNearbyPolesInSheet_(sheet, lat, lng, radius, excludeId));
  }

  return HtmlService.createHtmlOutputFromFile('Index')
    .setTitle('NelTech • Electric Pole Survey')
    .addMetaTag('viewport', 'width=device-width, initial-scale=1, viewport-fit=cover')
    .setXFrameOptionsMode(HtmlService.XFrameOptionsMode.ALLOWALL);
}

function doPost(e) {
  try {
    const raw = (e && e.postData && e.postData.contents) ? e.postData.contents : '{}';
    const payload = JSON.parse(raw);
    if (payload.action === 'placeGiftOrder') {
      return jsonResponse_(placeGiftOrder(payload));
    }
    if (payload.action === 'giftSummary') {
      return jsonResponse_(getGiftSummary(payload.surveyor || 'Surveyor'));
    }
    return jsonResponse_(saveSurvey(payload));
  } catch (err) {
    return jsonResponse_({
      ok: false,
      error: err && err.message ? err.message : String(err)
    });
  }
}

function setupSheet() {
  const sheet = getOrCreateSurveySheet_();
  const giftSheet = getOrCreateGiftSheet_();
  getElectricPoleFolder_();
  return { ok: true, sheetName: sheet.getName(), giftSheetName: giftSheet.getName(), spreadsheetId: CONFIG.SPREADSHEET_ID };
}

function saveSurvey(payload) {
  if (!payload || typeof payload !== 'object') {
    throw new Error('Invalid survey payload.');
  }
  if (payload.surveyType && payload.surveyType !== CONFIG.SURVEY_TYPE) {
    throw new Error('This endpoint only accepts Electric Pole Survey records.');
  }

  const lock = LockService.getScriptLock();
  lock.waitLock(30000);

  try {
    const nowIso = new Date().toISOString();
    const id = sanitizeText_(payload.id) || ('EP-' + Utilities.formatDate(new Date(), 'Asia/Kolkata', 'yyyyMMdd-HHmmss') + '-' + Math.random().toString(36).slice(2, 5).toUpperCase());
    const status = sanitizeText_(payload.status) || 'submitted';
    const createdAt = sanitizeText_(payload.createdAt) || nowIso;
    const updatedAt = sanitizeText_(payload.updatedAt) || nowIso;
    const answers = payload.answers && typeof payload.answers === 'object' ? payload.answers : {};
    const surveyor = sanitizeText_(payload.surveyor || answers.surveyor) || 'Surveyor';

    const sheet = getOrCreateSurveySheet_();
    const existingRow = findRowBySurveyId_(sheet, id);

    // Ensure automatic ecpo-1, ecpo-2, ecpo-3... pole naming if not explicitly skipped
    if (!answers.noPoleId) {
      const providedPole = sanitizeText_(answers.poleId);
      if (!providedPole) {
        answers.poleId = allocateNextPoleCode_(sheet).poleId;
      } else {
        recordHighestPoleNumber_(providedPole);
      }
    }

    const driveResult = uploadSurveyPhotos_(id, answers);

    // Credit random Gift (₹0.20 to ₹1.00) once per submitted survey ID
    const giftResult = awardSurveyGiftIfEligible_(surveyor, id, status);
    const existingGiftVal = existingRow > 1 ? Number(sheet.getRange(existingRow, 4).getValue() || 0) : 0;
    const rowGiftAmount = giftResult.giftAwarded > 0 ? giftResult.giftAwarded : existingGiftVal;

    const rowNumber = existingRow > 1 ? existingRow : (sheet.getLastRow() + 1);
    const sheetRowUrl = 'https://docs.google.com/spreadsheets/d/' + CONFIG.SPREADSHEET_ID + '/edit#gid=' + sheet.getSheetId() + '&range=A' + rowNumber;
    const qrColLetter = columnToLetter_(HEADERS.length - 1);

    const row = buildSheetRow_({
      id: id,
      status: status,
      surveyor: surveyor,
      giftAmount: rowGiftAmount,
      createdAt: createdAt,
      updatedAt: updatedAt,
      answers: answers,
      folderUrl: driveResult.folderUrl,
      photoUrls: driveResult.photoUrls,
      sheetRowUrl: sheetRowUrl,
      rowNumber: rowNumber,
      qrFormula: '=IMAGE("https://api.qrserver.com/v1/create-qr-code/?size=200x200&data=" & ENCODEURL(' + qrColLetter + rowNumber + '))'
    });

    // Check whether another pole was already surveyed within 10m of these coordinates
    const latNum = Number(answers.lat);
    const lngNum = Number(answers.lng);
    const nearbySummary = (answers.lat !== undefined && answers.lat !== '' && answers.lng !== undefined && answers.lng !== '' && Number.isFinite(latNum) && Number.isFinite(lngNum))
      ? findNearbyPolesInSheet_(sheet, latNum, lngNum, 10, id)
      : { totalSurveys: Math.max(0, sheet.getLastRow() - 1), nearbyCount: 0, alreadySurveyedNearby: false, matches: [] };

    formatDataRow_(sheet, rowNumber);
    sheet.getRange(rowNumber, 1, 1, HEADERS.length).setValues([row]);
    SpreadsheetApp.flush();

    // Generate final QR payload directly from the saved Google Spreadsheet row
    const qrBundle = buildQrDetailsFromSheetRow_(sheet, rowNumber);

    return {
      ok: true,
      id: id,
      poleId: sanitizeText_(answers.poleId),
      status: status,
      surveyor: surveyor,
      rowNumber: rowNumber,
      sheetRowUrl: sheetRowUrl,
      qrData: qrBundle.qrData,
      sheetDetails: qrBundle.sheetDetails,
      totalSurveys: nearbySummary.totalSurveys + (existingRow > 1 ? 0 : 1),
      nearbyCount: nearbySummary.nearbyCount,
      alreadySurveyedNearby: nearbySummary.alreadySurveyedNearby,
      nearbyMatches: nearbySummary.matches,
      updatedAt: updatedAt,
      folderUrl: driveResult.folderUrl,
      photoUrls: driveResult.photoUrls,
      photoFileIds: driveResult.photoFileIds,
      giftName: 'Gift',
      giftAwarded: giftResult.giftAwarded,
      giftBalance: giftResult.balance,
      totalEarned: giftResult.totalEarned,
      totalRedeemed: giftResult.totalRedeemed,
      canOrder: giftResult.balance >= CONFIG.ORDER_THRESHOLD_INR,
      orderThreshold: CONFIG.ORDER_THRESHOLD_INR
    };
  } finally {
    lock.releaseLock();
  }
}

function getGiftSummary(surveyorName) {
  const surveyor = sanitizeText_(surveyorName) || 'Surveyor';
  const giftSheet = getOrCreateGiftSheet_();
  const stats = computeSurveyorGiftStats_(giftSheet, surveyor);
  return {
    ok: true,
    surveyor: surveyor,
    giftName: 'Gift',
    totalEarned: stats.totalEarned,
    totalRedeemed: stats.totalRedeemed,
    balance: stats.balance,
    canOrder: stats.balance >= CONFIG.ORDER_THRESHOLD_INR,
    orderThreshold: CONFIG.ORDER_THRESHOLD_INR,
    recent: stats.recent
  };
}

function placeGiftOrder(payload) {
  if (!payload || typeof payload !== 'object') {
    throw new Error('Invalid order payload.');
  }
  const surveyor = sanitizeText_(payload.surveyor) || 'Surveyor';
  const platform = sanitizeText_(payload.platform);
  const orderLink = sanitizeText_(payload.orderLink);
  const notes = sanitizeText_(payload.notes);

  if (platform !== 'Amazon' && platform !== 'Flipkart') {
    throw new Error('Platform must be Amazon or Flipkart.');
  }
  if (!/^https?:\/\/.+/i.test(orderLink)) {
    throw new Error('Please provide a valid Amazon/Flipkart order or product URL (https://...).');
  }

  const lock = LockService.getScriptLock();
  lock.waitLock(30000);

  try {
    const giftSheet = getOrCreateGiftSheet_();
    const stats = computeSurveyorGiftStats_(giftSheet, surveyor);
    const requestedAmount = Number(payload.amount || CONFIG.ORDER_THRESHOLD_INR);
    const redeemAmount = roundInr_(Number.isFinite(requestedAmount) && requestedAmount >= CONFIG.ORDER_THRESHOLD_INR ? requestedAmount : CONFIG.ORDER_THRESHOLD_INR);

    if (stats.balance < CONFIG.ORDER_THRESHOLD_INR) {
      throw new Error('Minimum ₹' + CONFIG.ORDER_THRESHOLD_INR + ' Gift balance required. Current balance: ₹' + stats.balance.toFixed(2));
    }
    if (redeemAmount > stats.balance) {
      throw new Error('Order amount ₹' + redeemAmount.toFixed(2) + ' exceeds Gift balance ₹' + stats.balance.toFixed(2));
    }

    const newBalance = roundInr_(stats.balance - redeemAmount);
    const txId = 'GFT-ORD-' + Utilities.formatDate(new Date(), 'Asia/Kolkata', 'yyyyMMdd-HHmmss') + '-' + Math.random().toString(36).slice(2, 5).toUpperCase();
    const nowIso = new Date().toISOString();

    const rowNumber = giftSheet.getLastRow() + 1;
    giftSheet.getRange(rowNumber, 8, 1, 2).setNumberFormat('0.00');
    giftSheet.getRange(rowNumber, 1, 1, GIFT_HEADERS.length).setValues([[
      txId,
      nowIso,
      surveyor,
      'Gift',
      'Order Redeemed',
      '',
      platform,
      -redeemAmount,
      newBalance,
      orderLink,
      notes || (platform + ' Gift order placed')
    ]]);

    const updatedStats = computeSurveyorGiftStats_(giftSheet, surveyor);
    return {
      ok: true,
      transactionId: txId,
      surveyor: surveyor,
      platform: platform,
      orderLink: orderLink,
      redeemedAmount: redeemAmount,
      balance: updatedStats.balance,
      totalEarned: updatedStats.totalEarned,
      totalRedeemed: updatedStats.totalRedeemed,
      canOrder: updatedStats.balance >= CONFIG.ORDER_THRESHOLD_INR,
      orderThreshold: CONFIG.ORDER_THRESHOLD_INR,
      rowNumber: rowNumber,
      recent: updatedStats.recent
    };
  } finally {
    lock.releaseLock();
  }
}

function awardSurveyGiftIfEligible_(surveyor, surveyId, status) {
  const giftSheet = getOrCreateGiftSheet_();
  const stats = computeSurveyorGiftStats_(giftSheet, surveyor);

  if (status !== 'submitted' || hasGiftForSurvey_(giftSheet, surveyId)) {
    return {
      giftAwarded: 0,
      balance: stats.balance,
      totalEarned: stats.totalEarned,
      totalRedeemed: stats.totalRedeemed
    };
  }

  // Random 20 paisa to 100 paisa (₹0.20 to ₹1.00)
  const paisa = Math.floor(Math.random() * (CONFIG.GIFT_MAX_PAISA - CONFIG.GIFT_MIN_PAISA + 1)) + CONFIG.GIFT_MIN_PAISA;
  const giftAmount = roundInr_(paisa / 100);
  const newBalance = roundInr_(stats.balance + giftAmount);
  const txId = 'GFT-' + Utilities.formatDate(new Date(), 'Asia/Kolkata', 'yyyyMMdd-HHmmss') + '-' + Math.random().toString(36).slice(2, 5).toUpperCase();

  const rowNumber = giftSheet.getLastRow() + 1;
  giftSheet.getRange(rowNumber, 8, 1, 2).setNumberFormat('0.00');
  giftSheet.getRange(rowNumber, 1, 1, GIFT_HEADERS.length).setValues([[
    txId,
    new Date().toISOString(),
    surveyor,
    'Gift',
    'Survey Reward',
    surveyId,
    '',
    giftAmount,
    newBalance,
    '',
    'Random reward (₹0.20 - ₹1.00) for Electric Pole Survey'
  ]]);

  return {
    giftAwarded: giftAmount,
    balance: newBalance,
    totalEarned: roundInr_(stats.totalEarned + giftAmount),
    totalRedeemed: stats.totalRedeemed
  };
}

function hasGiftForSurvey_(giftSheet, surveyId) {
  const lastRow = giftSheet.getLastRow();
  if (lastRow < 2) return false;
  const rows = giftSheet.getRange(2, 5, lastRow - 1, 2).getValues();
  for (let i = 0; i < rows.length; i++) {
    if (String(rows[i][0]).trim() === 'Survey Reward' && String(rows[i][1]).trim() === surveyId) {
      return true;
    }
  }
  return false;
}

function computeSurveyorGiftStats_(giftSheet, surveyor) {
  const lastRow = giftSheet.getLastRow();
  let totalEarned = 0;
  let totalRedeemed = 0;
  const entries = [];
  const target = surveyor.toLowerCase();

  if (lastRow >= 2) {
    const vals = giftSheet.getRange(2, 1, lastRow - 1, GIFT_HEADERS.length).getValues();
    for (let i = 0; i < vals.length; i++) {
      const r = vals[i];
      const rowSurveyor = String(r[2] || 'Surveyor').trim().toLowerCase();
      if (rowSurveyor !== target) continue;
      const amt = Number(r[7] || 0);
      if (amt >= 0) totalEarned += amt;
      else totalRedeemed += Math.abs(amt);
      entries.push({
        transactionId: String(r[0] || ''),
        timestamp: String(r[1] || ''),
        entryType: String(r[4] || ''),
        surveyId: String(r[5] || ''),
        platform: String(r[6] || ''),
        amount: roundInr_(amt),
        orderLink: String(r[9] || '')
      });
    }
  }

  const earned = roundInr_(totalEarned);
  const redeemed = roundInr_(totalRedeemed);
  return {
    totalEarned: earned,
    totalRedeemed: redeemed,
    balance: roundInr_(Math.max(0, earned - redeemed)),
    recent: entries.slice(-10).reverse()
  };
}

function roundInr_(num) {
  return Math.round(Number(num || 0) * 100) / 100;
}

function getOrCreateSurveySheet_() {
  const ss = SpreadsheetApp.openById(CONFIG.SPREADSHEET_ID);
  let sheet = ss.getSheetByName(CONFIG.SHEET_NAME);

  if (!sheet) {
    const sheets = ss.getSheets();
    if (sheets.length === 1 && sheets[0].getLastRow() === 0 && sheets[0].getLastColumn() === 0) {
      sheet = sheets[0];
      sheet.setName(CONFIG.SHEET_NAME);
    } else {
      sheet = ss.insertSheet(CONFIG.SHEET_NAME);
    }
  }

  ensureHeaders_(sheet, HEADERS);
  return sheet;
}

function getOrCreateGiftSheet_() {
  const ss = SpreadsheetApp.openById(CONFIG.SPREADSHEET_ID);
  let sheet = ss.getSheetByName(CONFIG.GIFT_SHEET_NAME);
  if (!sheet) {
    sheet = ss.insertSheet(CONFIG.GIFT_SHEET_NAME);
  }
  ensureHeaders_(sheet, GIFT_HEADERS);
  return sheet;
}

function ensureHeaders_(sheet, headerList) {
  const lastRow = sheet.getLastRow();
  if (lastRow === 0) {
    const headerRange = sheet.getRange(1, 1, 1, headerList.length);
    headerRange.setValues([headerList]);
    headerRange
      .setBackground('#155d47')
      .setFontColor('#ffffff')
      .setFontWeight('bold')
      .setVerticalAlignment('middle')
      .setWrap(true);
    sheet.setFrozenRows(1);
    sheet.setRowHeight(1, 34);
    for (let c = 1; c <= headerList.length; c++) {
      sheet.setColumnWidth(c, 160);
    }
  }
}

function formatDataRow_(sheet, rowNumber) {
  const range = sheet.getRange(rowNumber, 1, 1, HEADERS.length);
  range.setVerticalAlignment('top');
  sheet.getRange(rowNumber, 1).setNumberFormat('@');
  sheet.getRange(rowNumber, 4).setNumberFormat('0.00');
  sheet.getRange(rowNumber, 10).setNumberFormat('@');
  sheet.getRange(rowNumber, 14).setNumberFormat('@');
  sheet.getRange(rowNumber, 16).setNumberFormat('@');
  sheet.getRange(rowNumber, 19, 1, 2).setNumberFormat('0.000000');
}

function getNextPoleNumber() {
  const sheet = getOrCreateSurveySheet_();
  return peekNextPoleCode_(sheet);
}

function getNearbyPoles(lat, lng, radius, excludeId) {
  const latNum = Number(lat);
  const lngNum = Number(lng);
  const radNum = Math.max(1, Math.min(500, Number(radius || 10)));
  if (!Number.isFinite(latNum) || !Number.isFinite(lngNum) || Math.abs(latNum) > 90 || Math.abs(lngNum) > 180) {
    return { ok: false, error: 'Valid lat & lng required for 10m nearby check.' };
  }
  const sheet = getOrCreateSurveySheet_();
  return findNearbyPolesInSheet_(sheet, latNum, lngNum, radNum, sanitizeText_(excludeId));
}

function peekNextPoleCode_(sheet) {
  let maxNum = Number(PropertiesService.getScriptProperties().getProperty('LAST_ECPO_NUM') || 0);
  const poleColIdx = HEADERS.indexOf('Pole ID') + 1;
  const lastRow = sheet.getLastRow();
  if (lastRow >= 2 && poleColIdx > 0) {
    const vals = sheet.getRange(2, poleColIdx, lastRow - 1, 1).getValues();
    for (let i = 0; i < vals.length; i++) {
      const m = String(vals[i][0] || '').trim().match(/^ecpo-(\d+)$/i);
      if (m) {
        const n = Number(m[1]);
        if (n > maxNum) maxNum = n;
      }
    }
  }
  const nextNum = maxNum + 1;
  return { ok: true, number: nextNum, poleId: 'ecpo-' + nextNum };
}

function allocateNextPoleCode_(sheet) {
  const next = peekNextPoleCode_(sheet);
  PropertiesService.getScriptProperties().setProperty('LAST_ECPO_NUM', String(next.number));
  return next;
}

function recordHighestPoleNumber_(poleId) {
  const m = String(poleId || '').trim().match(/^ecpo-(\d+)$/i);
  if (!m) return;
  const n = Number(m[1]);
  const prev = Number(PropertiesService.getScriptProperties().getProperty('LAST_ECPO_NUM') || 0);
  if (n > prev) {
    PropertiesService.getScriptProperties().setProperty('LAST_ECPO_NUM', String(n));
  }
}

function columnToLetter_(col) {
  let temp = '';
  let letter = '';
  while (col > 0) {
    temp = (col - 1) % 26;
    letter = String.fromCharCode(temp + 65) + letter;
    col = (col - temp - 1) / 26;
  }
  return letter;
}

function buildQrDetailsFromSheetRow_(sheet, rowNumber) {
  const vals = sheet.getRange(rowNumber, 1, 1, HEADERS.length).getValues()[0];
  const map = {};
  for (let i = 0; i < HEADERS.length - 1; i++) {
    map[HEADERS[i]] = vals[i] === undefined || vals[i] === null ? '' : String(vals[i]);
  }
  const sheetRowUrl = 'https://docs.google.com/spreadsheets/d/' + CONFIG.SPREADSHEET_ID + '/edit#gid=' + sheet.getSheetId() + '&range=A' + rowNumber;
  const details = {
    surveyId: map['Survey ID'] || '',
    poleId: map['Pole ID'] || '',
    rowNumber: rowNumber,
    surveyor: map['Surveyor'] || '',
    district: map['District'] || '',
    street: map['Street'] || '',
    area: map['Area'] || '',
    village: map['Village'] || '',
    pincode: map['Pincode'] || '',
    latitude: map['Latitude'] || '',
    longitude: map['Longitude'] || '',
    poleType: map['Pole Type'] || '',
    condition: map['Current Condition'] || '',
    giftInr: map['Gift (INR)'] || '',
    updatedAt: map['Updated At'] || '',
    sheetRowUrl: sheetRowUrl
  };
  const qrLines = [
    'NELTECH ELECTRIC POLE',
    'Pole: ' + (details.poleId || details.surveyId),
    'Survey ID: ' + details.surveyId,
    'Sheet Row: #' + rowNumber,
    'Type: ' + (details.poleType || '-'),
    'Condition: ' + (details.condition || '-'),
    'Street: ' + (details.street || '-'),
    'Area: ' + (details.area || '-'),
    'Village: ' + (details.village || '-'),
    'Pincode: ' + (details.pincode || '-'),
    'District: ' + (details.district || '-'),
    'GPS: ' + (details.latitude && details.longitude ? (details.latitude + ',' + details.longitude) : '-'),
    'Surveyor: ' + (details.surveyor || 'Surveyor'),
    'Sheet: ' + sheetRowUrl
  ];
  return {
    ok: true,
    qrData: qrLines.join('\n'),
    sheetDetails: details
  };
}

function haversineMeters_(lat1, lng1, lat2, lng2) {
  const R = 6371000;
  const toRad = function(deg) { return (deg * Math.PI) / 180; };
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) *
    Math.sin(dLng / 2) * Math.sin(dLng / 2);
  return 2 * R * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

function findNearbyPolesInSheet_(sheet, lat, lng, radiusMeters, excludeId) {
  const lastRow = sheet.getLastRow();
  if (lastRow < 2) {
    return {
      ok: true,
      lat: lat,
      lng: lng,
      radiusMeters: radiusMeters,
      totalSurveys: 0,
      totalWithGps: 0,
      alreadySurveyedNearby: false,
      nearbyCount: 0,
      matches: []
    };
  }
  const vals = sheet.getRange(2, 1, lastRow - 1, HEADERS.length).getValues();
  const idx = {
    id: HEADERS.indexOf('Survey ID'),
    status: HEADERS.indexOf('Status'),
    surveyor: HEADERS.indexOf('Surveyor'),
    updatedAt: HEADERS.indexOf('Updated At'),
    district: HEADERS.indexOf('District'),
    street: HEADERS.indexOf('Street'),
    area: HEADERS.indexOf('Area'),
    village: HEADERS.indexOf('Village'),
    pincode: HEADERS.indexOf('Pincode'),
    poleId: HEADERS.indexOf('Pole ID'),
    lat: HEADERS.indexOf('Latitude'),
    lng: HEADERS.indexOf('Longitude'),
    poleType: HEADERS.indexOf('Pole Type'),
    condition: HEADERS.indexOf('Current Condition')
  };
  let totalSurveys = 0;
  let totalWithGps = 0;
  const matches = [];
  const sheetGid = sheet.getSheetId();

  for (let i = 0; i < vals.length; i++) {
    const r = vals[i];
    const rowId = String(r[idx.id] || '').trim();
    if (!rowId) continue;
    totalSurveys++;
    const rawLat = r[idx.lat];
    const rawLng = r[idx.lng];
    if (rawLat === '' || rawLat === null || rawLng === '' || rawLng === null) continue;
    const rLat = Number(rawLat);
    const rLng = Number(rawLng);
    if (!Number.isFinite(rLat) || !Number.isFinite(rLng)) continue;
    totalWithGps++;
    if (excludeId && rowId === excludeId) continue;

    const dist = haversineMeters_(lat, lng, rLat, rLng);
    if (dist <= radiusMeters) {
      const rowNum = i + 2;
      matches.push({
        surveyId: rowId,
        poleId: String(r[idx.poleId] || '').trim(),
        status: String(r[idx.status] || '').trim(),
        surveyor: String(r[idx.surveyor] || 'Surveyor').trim(),
        distanceMeters: Math.round(dist * 10) / 10,
        poleType: String(r[idx.poleType] || '').trim(),
        condition: String(r[idx.condition] || '').trim(),
        street: String(r[idx.street] || '').trim(),
        area: String(r[idx.area] || '').trim(),
        village: String(r[idx.village] || '').trim(),
        pincode: String(r[idx.pincode] || '').trim(),
        district: String(r[idx.district] || '').trim(),
        lat: String(rawLat),
        lng: String(rawLng),
        updatedAt: String(r[idx.updatedAt] || '').trim(),
        rowNumber: rowNum,
        sheetRowUrl: 'https://docs.google.com/spreadsheets/d/' + CONFIG.SPREADSHEET_ID + '/edit#gid=' + sheetGid + '&range=A' + rowNum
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
    totalWithGps: totalWithGps,
    alreadySurveyedNearby: matches.length > 0,
    nearbyCount: matches.length,
    matches: matches.slice(0, 20)
  };
}

function findRowBySurveyId_(sheet, id) {
  const lastRow = sheet.getLastRow();
  if (lastRow < 2) return -1;
  const ids = sheet.getRange(2, 1, lastRow - 1, 1).getValues();
  for (let i = 0; i < ids.length; i++) {
    if (String(ids[i][0]).trim() === id) {
      return i + 2;
    }
  }
  return -1;
}

function getElectricPoleFolder_() {
  try {
    return DriveApp.getFolderById(CONFIG.ELECTRIC_POLE_FOLDER_ID);
  } catch (e) {
    const root = DriveApp.getFolderById(CONFIG.ROOT_SURVEY_FOLDER_ID);
    const matches = root.getFoldersByName('Electric Pole');
    return matches.hasNext() ? matches.next() : root.createFolder('Electric Pole');
  }
}

function uploadSurveyPhotos_(surveyId, answers) {
  const parentFolder = getElectricPoleFolder_();
  const hasAnyPhoto = PHOTO_KEYS.some(function(k) {
    const p = answers['photo_' + k];
    return p && (p.data || p.driveUrl);
  });

  const existingFolder = findExistingSubfolder_(parentFolder, surveyId);
  if (!hasAnyPhoto && !existingFolder) {
    return { folderUrl: '', photoUrls: {}, photoFileIds: {} };
  }

  const polePart = sanitizeFilename_(answers.poleId || 'NoPoleID');
  const folderName = surveyId + '_' + polePart;
  const surveyFolder = ensureSubfolder_(parentFolder, existingFolder, folderName);

  const photoUrls = {};
  const photoFileIds = {};

  PHOTO_KEYS.forEach(function(key) {
    const photoObj = answers['photo_' + key];

    if (!photoObj) {
      trashMatchingFiles_(surveyFolder, surveyId + '_' + key);
      return;
    }

    if ((photoObj.driveUrl && photoObj.uploaded) || (photoObj.driveUrl && !photoObj.data)) {
      photoUrls[key] = photoObj.driveUrl;
      if (photoObj.driveFileId) photoFileIds[key] = photoObj.driveFileId;
      return;
    }

    if (photoObj.data && typeof photoObj.data === 'string' && photoObj.data.indexOf('data:image/') === 0) {
      const blob = dataUrlToBlob_(photoObj.data, surveyId + '_' + key + '.jpg');
      trashMatchingFiles_(surveyFolder, surveyId + '_' + key);

      const file = surveyFolder.createFile(blob);
      const descParts = ['Survey ID: ' + surveyId];
      if (answers.poleId) descParts.push('Pole ID: ' + answers.poleId);
      if (photoObj.capturedAt) descParts.push('Captured: ' + photoObj.capturedAt);
      if (photoObj.lat && photoObj.lng) descParts.push('GPS: ' + photoObj.lat + ', ' + photoObj.lng);
      file.setDescription(descParts.join(' | '));

      photoUrls[key] = file.getUrl();
      photoFileIds[key] = file.getId();
    }
  });

  return {
    folderUrl: surveyFolder.getUrl(),
    photoUrls: photoUrls,
    photoFileIds: photoFileIds
  };
}

function trashMatchingFiles_(folder, prefix) {
  const files = folder.getFiles();
  while (files.hasNext()) {
    const f = files.next();
    const name = f.getName();
    if (name === prefix + '.jpg' || name === prefix + '.png' || name === prefix + '.jpeg') {
      f.setTrashed(true);
    }
  }
}

function findExistingSubfolder_(parentFolder, surveyId) {
  const all = parentFolder.getFolders();
  while (all.hasNext()) {
    const f = all.next();
    if (f.getName().indexOf(surveyId + '_') === 0 || f.getName() === surveyId) {
      return f;
    }
  }
  return null;
}

function ensureSubfolder_(parentFolder, existingFolder, preferredName) {
  if (existingFolder) {
    if (existingFolder.getName() !== preferredName) {
      existingFolder.setName(preferredName);
    }
    return existingFolder;
  }
  return parentFolder.createFolder(preferredName);
}

function dataUrlToBlob_(dataUrl, filename) {
  const parts = dataUrl.split(',');
  const meta = parts[0] || '';
  const base64 = parts[1] || '';
  const mimeMatch = meta.match(/data:(image\/[a-zA-Z0-9.+-]+);base64/);
  const mimeType = mimeMatch ? mimeMatch[1] : 'image/jpeg';
  const ext = mimeType === 'image/png' ? '.png' : '.jpg';
  const finalName = filename.replace(/\.(jpg|jpeg|png)$/i, ext);
  const bytes = Utilities.base64Decode(base64);
  return Utilities.newBlob(bytes, mimeType, finalName);
}

function buildSheetRow_(rec) {
  const a = rec.answers || {};
  const lat = a.lat !== undefined && a.lat !== null && a.lat !== '' ? String(a.lat) : '';
  const lng = a.lng !== undefined && a.lng !== null && a.lng !== '' ? String(a.lng) : '';
  const mapLink = (lat && lng) ? ('https://www.google.com/maps?q=' + encodeURIComponent(lat + ',' + lng)) : '';

  const purposeText = Array.isArray(a.purpose)
    ? a.purpose.map(function(p) { return VALUE_LABELS.purpose[p] || p; }).join(', ')
    : (a.purpose ? (VALUE_LABELS.purpose[a.purpose] || String(a.purpose)) : '');

  const choiceText = function(val) {
    if (val === undefined || val === null || val === '') return '';
    return VALUE_LABELS.choice[val] || String(val);
  };

  const qrDataText = [
    'NELTECH ELECTRIC POLE',
    'Pole: ' + (sanitizeText_(a.poleId) || rec.id),
    'Survey ID: ' + rec.id,
    'Sheet Row: #' + (rec.rowNumber || ''),
    'Type: ' + (a.poleType ? (VALUE_LABELS.poleType[a.poleType] || String(a.poleType)) : '-'),
    'Condition: ' + (a.condition ? (VALUE_LABELS.condition[a.condition] || String(a.condition)) : '-'),
    'Street: ' + (sanitizeText_(a.street) || '-'),
    'Area: ' + (sanitizeText_(a.area) || '-'),
    'Village: ' + (sanitizeText_(a.village) || '-'),
    'Pincode: ' + (sanitizeText_(a.pincode) || '-'),
    'District: ' + (sanitizeText_(a.district) || '-'),
    'GPS: ' + ((lat && lng) ? (lat + ',' + lng) : '-'),
    'Surveyor: ' + (rec.surveyor || 'Surveyor'),
    'Sheet: ' + (rec.sheetRowUrl || '')
  ].join('\n');

  return [
    rec.id,
    rec.status,
    rec.surveyor || 'Surveyor',
    rec.giftAmount || 0,
    rec.createdAt,
    rec.updatedAt,
    sanitizeText_(a.district),
    sanitizeText_(a.localBody),
    sanitizeText_(a.taluk),
    sanitizeText_(a.ward),
    sanitizeText_(a.street),
    sanitizeText_(a.area),
    sanitizeText_(a.village),
    sanitizeText_(a.pincode),
    sanitizeText_(a.landmark),
    sanitizeText_(a.poleId),
    a.noPoleId ? 'Yes' : 'No',
    choiceText(a.poleNumberPresent),
    lat,
    lng,
    sanitizeText_(a.accuracy),
    sanitizeText_(a.locationSource),
    mapLink,
    a.poleType ? (VALUE_LABELS.poleType[a.poleType] || String(a.poleType)) : '',
    purposeText,
    sanitizeText_(a.height),
    sanitizeText_(a.installation),
    a.condition ? (VALUE_LABELS.condition[a.condition] || String(a.condition)) : '',
    choiceText(a.streetLight),
    choiceText(a.lightWorking),
    choiceText(a.cracks),
    choiceText(a.rust),
    choiceText(a.tilt),
    choiceText(a.branches),
    choiceText(a.baseDamage),
    choiceText(a.replace),
    sanitizeText_(a.lastInspection),
    sanitizeText_(a.maintenance),
    sanitizeText_(a.notes),
    rec.folderUrl || '',
    rec.photoUrls.full || '',
    rec.photoUrls.number || '',
    rec.photoUrls.base || '',
    rec.photoUrls.damage || '',
    qrDataText,
    rec.qrFormula || ''
  ];
}

function sanitizeText_(val) {
  if (val === undefined || val === null) return '';
  return String(val).trim();
}

function sanitizeFilename_(val) {
  return String(val || 'NoPoleID')
    .trim()
    .replace(/[\\/:*?"<>|#%]+/g, '-')
    .replace(/\s+/g, '_')
    .slice(0, 40) || 'NoPoleID';
}

function jsonResponse_(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
