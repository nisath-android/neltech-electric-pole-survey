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

      if (request.method !== 'POST') return json({ ok: false, error: 'Use POST' }, 405);

      let parsed;
      try {
        parsed = JSON.parse(await request.text());
      } catch {
        return json({ ok: false, error: 'Invalid JSON body.' }, 400);
      }

      const routeActionMap = {
        '/api/login': 'loginSurveyor',
        '/api/admin/login': 'loginAdmin',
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
