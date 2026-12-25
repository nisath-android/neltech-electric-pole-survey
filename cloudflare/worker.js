/**
 * Cloudflare Worker + Static Assets for NelTech • Electric Pole Survey
 *
 * - Serves static Web App from ./web
 * - Proxies /api/survey, /api/gift, /api/gift/order, /api/health to Apps Script Web App URL
 */

const CORS_HEADERS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type'
};

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === 'OPTIONS') {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    const target = (env.APPS_SCRIPT_URL || '').trim();

    if (url.pathname === '/api/health') {
      if (!target) {
        return json({
          ok: true,
          worker: 'neltech-electric-pole-survey',
          appsScriptConfigured: false,
          spreadsheetId: '189tQcG8aax78dRjsFhjVzHftUkYSn0N5wgCc4UVKMsU',
          driveFolderId: '1AWfOhrKwyJMZCYc37oWKRxPuX6o5PriK'
        });
      }
      return forwardGet(target, 'action=ping');
    }

    if (url.pathname === '/api/gift') {
      const surveyor = url.searchParams.get('surveyor') || 'Surveyor';
      if (!target) {
        return json({ ok: false, error: 'APPS_SCRIPT_URL not configured in Worker.' }, 503);
      }
      return forwardGet(target, 'action=giftSummary&surveyor=' + encodeURIComponent(surveyor));
    }

    if (url.pathname === '/api/next-pole') {
      if (!target) {
        return json({ ok: false, error: 'APPS_SCRIPT_URL not configured in Worker.' }, 503);
      }
      return forwardGet(target, 'action=nextPoleNumber');
    }

    if (url.pathname === '/api/survey-qr') {
      const id = url.searchParams.get('id') || '';
      if (!target) {
        return json({ ok: false, error: 'APPS_SCRIPT_URL not configured in Worker.' }, 503);
      }
      return forwardGet(target, 'action=getSurveyDetails&id=' + encodeURIComponent(id));
    }

    if (url.pathname === '/api/nearby-poles') {
      const lat = url.searchParams.get('lat') || '';
      const lng = url.searchParams.get('lng') || '';
      const radius = url.searchParams.get('radius') || '10';
      const excludeId = url.searchParams.get('excludeId') || '';
      if (!target) {
        return json({ ok: false, error: 'APPS_SCRIPT_URL not configured in Worker.' }, 503);
      }
      return forwardGet(
        target,
        'action=nearbyPoles&lat=' + encodeURIComponent(lat) +
        '&lng=' + encodeURIComponent(lng) +
        '&radius=' + encodeURIComponent(radius) +
        '&excludeId=' + encodeURIComponent(excludeId)
      );
    }

    if (url.pathname === '/api/gift/order') {
      if (request.method !== 'POST') return json({ ok: false, error: 'Use POST' }, 405);
      if (!target) return json({ ok: false, error: 'APPS_SCRIPT_URL not configured in Worker.' }, 503);
      const body = await request.text();
      let parsed;
      try { parsed = JSON.parse(body); } catch { return json({ ok: false, error: 'Invalid JSON.' }, 400); }
      parsed.action = 'placeGiftOrder';
      return forwardPost(target, parsed);
    }

    if (url.pathname === '/api/survey') {
      if (request.method !== 'POST') return json({ ok: false, error: 'Use POST' }, 405);
      if (!target) {
        return json({
          ok: false,
          error: 'APPS_SCRIPT_URL is not configured in Cloudflare Worker yet.'
        }, 503);
      }
      const body = await request.text();
      let parsed;
      try { parsed = JSON.parse(body); } catch { return json({ ok: false, error: 'Invalid JSON.' }, 400); }
      if (parsed.surveyType && parsed.surveyType !== 'electric_pole') {
        return json({ ok: false, error: 'Only electric_pole surveys are accepted.' }, 400);
      }
      return forwardPost(target, parsed);
    }

    if (env.ASSETS) {
      return env.ASSETS.fetch(request);
    }
    return new Response('Static assets binding missing.', { status: 500 });
  }
};

async function forwardGet(target, query) {
  try {
    const pingUrl = target + (target.includes('?') ? '&' : '?') + query;
    const res = await fetch(pingUrl, { redirect: 'follow' });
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
    const upstream = await fetch(target, {
      method: 'POST',
      headers: { 'Content-Type': 'text/plain;charset=utf-8' },
      body: JSON.stringify(payload),
      redirect: 'follow'
    });
    const respText = await upstream.text();
    return new Response(respText, {
      status: upstream.status,
      headers: { 'Content-Type': 'application/json; charset=utf-8', ...CORS_HEADERS }
    });
  } catch (err) {
    return json({ ok: false, error: 'Upstream Apps Script error: ' + err.message }, 502);
  }
}

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { 'Content-Type': 'application/json; charset=utf-8', ...CORS_HEADERS }
  });
}
