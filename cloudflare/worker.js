/**
 * Cloudflare Worker + Static Assets Gateway for NelTech Electric Pole Survey
 *
 * Keeps the Google Apps Script URL & Sheet ID strictly private behind env.APPS_SCRIPT_URL.
 */

const CORS_HEADERS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type'
};

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === 'OPTIONS') return new Response(null, { status: 204, headers: CORS_HEADERS });

    const target = (env.APPS_SCRIPT_URL || '').trim();

    if (url.pathname.startsWith('/api/')) {
      if (!target) return json({ ok: false, error: 'Service not configured yet.' }, 503);

      if (url.pathname === '/api/health') return forwardGet(target, 'action=ping');
      if (url.pathname === '/api/app-status') return forwardGet(target, 'action=appStatus');
      if (url.pathname === '/api/check-account') {
        return forwardGet(target, 'action=checkAccount&' + url.searchParams.toString());
      }
      if (url.pathname === '/api/next-pole') return forwardGet(target, 'action=nextPoleNumber');

      if (url.pathname === '/api/nearby-poles') {
        return forwardGet(target, 'action=nearbyPoles&' + url.searchParams.toString());
      }
      if (url.pathname === '/api/map-poles') {
        return forwardGet(target, 'action=mapPoles&' + url.searchParams.toString());
      }
      if (url.pathname === '/api/dashboard') {
        return forwardGet(target, 'action=surveyorDashboard&' + url.searchParams.toString());
      }
      if (url.pathname === '/api/gift') {
        return forwardGet(target, 'action=giftSummary&' + url.searchParams.toString());
      }
      if (url.pathname === '/api/notifications') {
        return forwardGet(target, 'action=notifications&' + url.searchParams.toString());
      }
      if (url.pathname === '/api/admin/overview') {
        return forwardGet(target, 'action=adminOverview&' + url.searchParams.toString());
      }
      if (url.pathname === '/api/admin/orders') {
        return forwardGet(target, 'action=adminGiftOrders&' + url.searchParams.toString());
      }
      if (url.pathname === '/api/chat') {
        return forwardGet(target, 'action=chatMessages&' + url.searchParams.toString());
      }
      if (url.pathname === '/api/extract-product') {
        return handleExtractProduct(target, url.searchParams);
      }

      if (request.method !== 'POST') return json({ ok: false, error: 'Use POST' }, 405);

      let parsed;
      try {
        parsed = JSON.parse(await request.text());
      } catch {
        return json({ ok: false, error: 'Invalid JSON body.' }, 400);
      }

      const routeActionMap = {
        '/api/survey/qr-upload': 'uploadSurveyQr',
        '/api/survey/delete': 'deleteSurvey',
        '/api/login': 'loginSurveyor',
        '/api/profile': 'updateProfile',
        '/api/gift/spin': 'spinGiftReward',
        '/api/admin/login': 'loginAdmin',
        '/api/admin/logout': 'logoutAdmin',
        '/api/admin/remove-device': 'adminRemoveDevice',
        '/api/admin/toggle-surveyor': 'adminToggleSurveyor',
        '/api/chat/send': 'sendChatMessage',
        '/api/chat/read': 'markChatRead',
        '/api/gift/order': 'placeGiftOrder',
        '/api/gift/cancel': 'cancelGiftOrder',
        '/api/notifications/read': 'markNotificationsRead',
        '/api/admin/salary': 'adminUpdateSalary',
        '/api/admin/order': 'adminUpdateGiftOrder',
        '/api/admin/notify': 'adminSendNotification',
        '/api/admin/app-config': 'adminUpdateAppConfig',
        '/api/admin/notification-event': 'notificationEvent',
        '/api/admin/poll-emails': 'adminPollEmails'
      };

      if (routeActionMap[url.pathname]) {
        parsed.action = routeActionMap[url.pathname];
        return forwardPost(target, parsed);
      }

      if (url.pathname === '/api/survey') {
        if (parsed.surveyType && parsed.surveyType !== 'electric_pole') {
          return json({ ok: false, error: 'Only electric_pole surveys are accepted.' }, 400);
        }
        return forwardPost(target, parsed);
      }

      return json({ ok: false, error: 'Unknown API route' }, 404);
    }

    if (env.ASSETS) return env.ASSETS.fetch(request);
    return new Response('Static assets binding missing.', { status: 500 });
  }
};

async function handleExtractProduct(target, searchParams) {
  const raw = (searchParams.get('url') || searchParams.get('text') || '').trim();
  const urlMatch = raw.match(/https?:\/\/[^\s"'<>]+/i);
  const targetUrl = urlMatch ? urlMatch[0] : raw;
  if (!/^https?:\/\/.+/i.test(targetUrl)) return json({ ok: false, error: 'Valid URL required' }, 400);

  let result = { ok: true, platform: detectPlatform(targetUrl), productName: '', price: 0, resolvedUrl: targetUrl };
  const sharePrice = raw.match(/(?:₹|Rs\.?|INR)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)/i);
  if (sharePrice) result.price = Math.round(Number(sharePrice[1].replace(/,/g, '')) * 100) / 100;

  try {
    const r = await fetch(targetUrl, {
      redirect: 'follow',
      headers: {
        'User-Agent': 'Mozilla/5.0 (Linux; Android 13; SM-M066B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/121.0.0.0 Mobile Safari/537.36',
        'Accept': 'text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8',
        'Accept-Language': 'en-IN,en;q=0.9'
      }
    });
    if (r.url) result.resolvedUrl = r.url;
    result.platform = detectPlatform(result.resolvedUrl + ' ' + targetUrl);
    const html = await r.text();
    const parsed = parseProductHtml(html);
    if (parsed.productName) result.productName = parsed.productName;
    if (parsed.price > 0 && !result.price) result.price = parsed.price;
  } catch {}

  if (!result.productName || !result.price) {
    try {
      const gasRes = await fetch(target + (target.includes('?') ? '&' : '?') + 'action=extractProduct&' + searchParams.toString(), { redirect: 'follow' });
      const gasJson = await gasRes.json();
      if (gasJson && gasJson.ok) {
        if (!result.productName && gasJson.productName) result.productName = gasJson.productName;
        if (!result.price && gasJson.price) result.price = Number(gasJson.price);
        if (gasJson.resolvedUrl && result.resolvedUrl === targetUrl) result.resolvedUrl = gasJson.resolvedUrl;
      }
    } catch {}
  }

  if (!result.productName) {
    result.productName = extractSlugName(result.resolvedUrl) || extractSlugName(targetUrl);
  }
  return json(result);
}

function detectPlatform(u) {
  if (/flipkart\.|fkrt\./i.test(u)) return 'Flipkart';
  if (/meesho\./i.test(u)) return 'Meesho';
  return 'Amazon';
}

function parseProductHtml(html) {
  let productName = '';
  let price = 0;
  const ldBlocks = html.match(/<script[^>]*type=["']application\/ld\+json["'][^>]*>([\s\S]*?)<\/script>/gi) || [];
  for (const blk of ldBlocks) {
    try {
      const inner = blk.replace(/^<script[^>]*>/i, '').replace(/<\/script>$/i, '').trim();
      const parsed = JSON.parse(inner);
      const list = Array.isArray(parsed) ? parsed : [parsed];
      for (const item of list) {
        if (item && (String(item['@type'] || '').toLowerCase().includes('product') || item.offers)) {
          if (!productName && item.name) productName = cleanTitle(item.name);
          const offers = Array.isArray(item.offers) ? item.offers[0] : item.offers;
          const pVal = offers && (offers.price || offers.lowPrice || offers.priceSpecification?.price);
          if (pVal && !price) price = Math.round(Number(String(pVal).replace(/[^0-9.]/g, '')) * 100) / 100;
        }
      }
    } catch {}
  }
  if (!productName) {
    const amz = html.match(/id=["']productTitle["'][^>]*>([\s\S]*?)<\/span>/i);
    const og = html.match(/<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']/i)
      || html.match(/<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:title["']/i);
    const doc = html.match(/<title[^>]*>([\s\S]*?)<\/title>/i);
    const cand = amz ? amz[1] : (og ? og[1] : (doc ? doc[1] : ''));
    productName = cleanTitle(cand.replace(/<[^>]+>/g, ' '));
  }
  if (!price) {
    const patterns = [
      /<meta[^>]+(?:property|name)=["']product:price:amount["'][^>]+content=["']([0-9.,]+)["']/i,
      /class=["'][^"']*a-price-whole[^"']*["'][^>]*>\s*([0-9,]+)/i,
      /"priceAmount"\s*:\s*"?([0-9]+(?:\.[0-9]{1,2})?)"?/i,
      /"selling_price"\s*:\s*([0-9]+(?:\.[0-9]{1,2})?)/i,
      /"finalPrice"\s*:\s*(?:\{"value"\s*:)?\s*([0-9]+(?:\.[0-9]{1,2})?)/i,
      /(?:₹|&#8377;|Rs\.?)\s*([1-9][0-9,]*(?:\.[0-9]{1,2})?)/i
    ];
    for (const re of patterns) {
      const m = html.match(re);
      if (m && m[1]) {
        const val = Math.round(Number(m[1].replace(/,/g, '')) * 100) / 100;
        if (val > 0 && val < 1000000) { price = val; break; }
      }
    }
  }
  return { productName, price };
}

function cleanTitle(s) {
  return String(s || '')
    .replace(/&amp;/g, '&').replace(/&quot;/g, '"').replace(/&#39;|&apos;/g, "'").replace(/\s+/g, ' ').trim()
    .replace(/^Buy\s+/i, '')
    .replace(/\s+Online at Best Price.*$/i, '')
    .replace(/\s*[-:|]\s*(?:Amazon\.in|Flipkart\.com|Meesho).*$/i, '')
    .replace(/^(?:Amazon\.in|Flipkart\.com|Meesho)\s*[-:|]\s*/i, '')
    .slice(0, 120).trim();
}

function extractSlugName(u) {
  try {
    const segs = u.split('?')[0].split('#')[0].replace(/^https?:\/\/[^/]+/i, '').split('/').filter(Boolean);
    for (const seg of segs) {
      if (['dp', 'gp', 'p', 'product', 's'].includes(seg)) continue;
      if (/^[A-Z0-9]{8,}$/.test(seg) || /^itm[a-z0-9]+$/i.test(seg)) continue;
      if (seg.includes('-') && seg.length > 5) {
        return decodeURIComponent(seg).replace(/[-_+]+/g, ' ').replace(/\b\w/g, c => c.toUpperCase()).slice(0, 100).trim();
      }
    }
  } catch {}
  return '';
}

async function forwardGet(target, query) {
  try {
    const url = target + (target.includes('?') ? '&' : '?') + query;
    const res = await fetch(url, { redirect: 'follow' });
    const text = await res.text();
    return new Response(text, {
      status: res.status,
      headers: { 'Content-Type': 'application/json; charset=utf-8', ...CORS_HEADERS }
    });
  } catch (err) {
    return json({ ok: false, error: err.message }, 502);
  }
}

async function forwardPost(target, payload) {
  try {
    const res = await fetch(target, {
      method: 'POST',
      headers: { 'Content-Type': 'text/plain;charset=utf-8' },
      body: JSON.stringify(payload),
      redirect: 'follow'
    });
    const text = await res.text();
    return new Response(text, {
      status: res.status,
      headers: { 'Content-Type': 'application/json; charset=utf-8', ...CORS_HEADERS }
    });
  } catch (err) {
    return json({ ok: false, error: 'Backend error: ' + err.message }, 502);
  }
}

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { 'Content-Type': 'application/json; charset=utf-8', ...CORS_HEADERS }
  });
}
