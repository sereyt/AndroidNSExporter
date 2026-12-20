#!/usr/bin/env node
// Local mock for Nightscout + LibreView used by tools/CoreSmokeTest.
// No real credentials are used here. It never prints request passwords.
//
// MOCK_MODE=full  -> mock both Nightscout and LibreView
// MOCK_MODE=lv    -> mock only LibreView (for testing against a real Nightscout)
const http = require('http');
const fs = require('fs');
const { URL } = require('url');

const PORT = Number(process.env.PORT || 18080);
const MODE = process.env.MOCK_MODE || 'full';
const ERROR = process.env.MOCK_ERROR || '';
const CAPTURE = process.env.CAPTURE_PATH || '/tmp/lv_payload.json';
const BASE = Date.parse(process.env.MOCK_BASE || '2026-12-01T00:00:00Z');
const DAYS = Number(process.env.MOCK_DAYS || 5);
let nsEntriesRejectedOnce = false;
let nsEntries502Once = false;
let nsEntriesRedirectedOnce = false;
let lvImportWrongTokenOnce = false;

const entries = [];
for (let i = 0; i <= DAYS * 24 * 60; i++) {
    const ts = BASE + i * 60000;
    entries.push({
        _id: 'g' + i,
        sgv: 90 + (i % 120),
        date: ts,
        direction: i % 5 === 0 ? 'FortyFiveUp' : (i % 7 === 0 ? 'FortyFiveDown' : 'Flat'),
        type: 'sgv',
        app: 'mock',
        device: 'mock'
    });
}

const insulinBase = BASE + 2 * 3600000;
const treatments = [
    {
        _id: 't1', created_at: new Date(insulinBase).toISOString(), eventType: 'Correction Bolus',
        insulin: 1.5, insulinInjections: JSON.stringify([{ insulin: 'Fiasp', units: 1.5 }])
    },
    {
        _id: 't2', created_at: new Date(insulinBase + 2 * 3600000).toISOString(),
        eventType: 'Correction Bolus', insulin: 10,
        insulinInjections: JSON.stringify([{ insulin: 'Lantus', units: 10 }])
    },
    {
        _id: 't3', created_at: new Date(insulinBase + 24 * 3600000).toISOString(),
        eventType: 'Correction Bolus', insulin: 2,
        insulinInjections: JSON.stringify([{ insulin: 'Toujeo', units: 2 }])
    },
    {
        _id: 'c1', created_at: new Date(insulinBase + 1000).toISOString(),
        eventType: 'Meal Bolus', insulin: 2, carbs: 45
    },
    {
        _id: 'c2', created_at: new Date(insulinBase + 7000).toISOString(),
        eventType: 'Meal Bolus', insulin: 1, carbs: 30
    }
];

function authOk(req) {
    if (req.headers['api-secret']) {
        return true;
    }
    return req.headers['authorization'] === 'Bearer mock-jwt';
}

function readBody(req, cb) {
    const chunks = [];
    req.on('data', c => chunks.push(c));
    req.on('end', () => cb(Buffer.concat(chunks).toString('utf8')));
}

function send(res, code, obj) {
    const body = JSON.stringify(obj);
    res.writeHead(code, {
        'Content-Type': 'application/json',
        'Content-Length': Buffer.byteLength(body)
    });
    res.end(body);
}

function sendHtml(res, code, title, detail) {
    const body = '<!DOCTYPE html><html><head><title>' + title + '</title></head>'
        + '<body><center><h1>' + title + '</h1></center>'
        + '<hr><center>' + detail + '</center></body></html>';
    res.writeHead(code, {
        'Content-Type': 'text/html; charset=utf-8',
        'Content-Length': Buffer.byteLength(body)
    });
    res.end(body);
}

const server = http.createServer((req, res) => {
    const u = new URL(req.url, `http://127.0.0.1:${PORT}`);
    const path = u.pathname;

    // --- LibreView ---
    if (path === '/lsl/api/nisperson/getauthentication' && req.method === 'POST') {
        readBody(req, body => {
            if (ERROR === 'lv_auth_502') {
                sendHtml(res, 502, '502 Bad Gateway', 'mock upstream unavailable');
                return;
            }
            if (ERROR === 'lv_auth_reason') {
                send(res, 200, { status: 1, reason: 'invalidUserOrPassword', result: {} });
                return;
            }
            if (ERROR === 'lv_auth_wrong_device') {
                send(res, 200, { status: 20, reason: 'wrongDeviceForUser', result: {} });
                return;
            }
            if (ERROR === 'lv_auth_lockout') {
                send(res, 200, {
                    status: 429,
                    data: { code: 60, message: 'locked', data: { lockout: 300 } }
                });
                return;
            }
            let parsed = {};
            try { parsed = JSON.parse(body); } catch (e) {}
            console.log('LV auth', JSON.stringify({
                setDevice: parsed.SetDevice,
                deviceIdPresent: !!parsed.DeviceId,
                userNamePresent: !!parsed.UserName,
                gateway: parsed.GatewayType
            }));
            send(res, 200, {
                status: 0,
                result: { UserToken: 'mock-user-token', UserName: parsed.UserName || 'mock' }
            });
        });
        return;
    }

    if (path === '/lsl/api/measurements' && req.method === 'POST') {
        readBody(req, body => {
            if (ERROR === 'lv_import_503') {
                sendHtml(res, 503, '503 Service Unavailable', 'mock import unavailable');
                return;
            }
            if (ERROR === 'lv_import_no_result') {
                send(res, 200, { status: 0, reason: '' });
                return;
            }
            if (ERROR === 'lv_import_wrong_device_token_once' && !lvImportWrongTokenOnce) {
                lvImportWrongTokenOnce = true;
                send(res, 200, { status: 20, reason: 'wrongDeviceInToken', result: {} });
                return;
            }
            if (ERROR === 'lv_import_lockout') {
                send(res, 200, {
                    status: 429,
                    data: { code: 60, message: 'locked', data: { lockout: 300 } }
                });
                return;
            }
            let payload = null;
            try {
                payload = JSON.parse(body);
                fs.writeFileSync(CAPTURE, body);
            } catch (e) {
                send(res, 200, { status: 1, reason: 'invalidJson', result: {} });
                return;
            }
            const log = (payload.DeviceData && payload.DeviceData.measurementLog) || {};
            const counts = {
                ScheduledGlucoseCount: (log.scheduledContinuousGlucoseEntries || []).length,
                UnScheduledGlucoseCount: (log.unscheduledContinuousGlucoseEntries || []).length,
                InsulinCount: (log.insulinEntries || []).length,
                FoodCount: (log.foodEntries || []).length
            };
            counts.TotalCount = Object.values(counts).reduce((a, b) => a + b, 0);
            console.log('LV import', JSON.stringify(counts));
            send(res, 200, {
                status: 0,
                reason: '',
                result: {
                    UploadId: 'mock-upload',
                    Status: 0,
                    MeasurementCounts: counts
                }
            });
        });
        return;
    }

    // --- Nightscout ---
    if (MODE === 'full' && path === '/api/v2/authorization/request/testtoken' && req.method === 'GET') {
        send(res, 200, { token: 'mock-jwt' });
        return;
    }

    if (MODE === 'full' && path === '/api/v1/entries/sgv.json' && req.method === 'GET') {
        if (ERROR === 'ns_entries_502') {
            sendHtml(res, 502, '502 Bad Gateway', 'mock upstream unavailable');
            return;
        }
        if (ERROR === 'ns_entries_401_once' && !nsEntriesRejectedOnce) {
            nsEntriesRejectedOnce = true;
            send(res, 401, { message: 'Unauthorized (simulated expired JWT)' });
            return;
        }
        if (ERROR === 'ns_entries_502_once' && !nsEntries502Once) {
            nsEntries502Once = true;
            sendHtml(res, 502, '502 Bad Gateway', 'mock transient failure');
            return;
        }
        if (ERROR === 'ns_entries_redirect_once' && !nsEntriesRedirectedOnce) {
            nsEntriesRedirectedOnce = true;
            res.writeHead(301, { 'Location': '/api/v1/entries/sgv.json' + u.search });
            res.end();
            return;
        }
        if (!authOk(req)) {
            send(res, 401, { message: 'Unauthorized' });
            return;
        }
        if (ERROR === 'ns_entries_too_large') {
            res.writeHead(200, {'Content-Type': 'application/json'});
            res.end('["' + 'x'.repeat(33 * 1024 * 1024) + '"]');
            return;
        }
        const from = Number(u.searchParams.get('find[date][$gte]'));
        const to = Number(u.searchParams.get('find[date][$lte]'));
        const filtered = entries
            .filter(e => e.date >= from && e.date <= to)
            .sort((a, b) => b.date - a.date);
        console.log('NS sgv', new Date(from).toISOString(), new Date(to).toISOString(), filtered.length);
        send(res, 200, filtered);
        return;
    }

    if (MODE === 'full' && path === '/api/v1/treatments.json' && req.method === 'GET') {
        if (ERROR === 'ns_treatments_503') {
            sendHtml(res, 503, '503 Service Unavailable', 'mock treatments unavailable');
            return;
        }
        if (!authOk(req)) {
            send(res, 401, { message: 'Unauthorized' });
            return;
        }
        const from = Date.parse(u.searchParams.get('find[created_at][$gte]'));
        const to = Date.parse(u.searchParams.get('find[created_at][$lte]'));
        const insulinOnly = u.searchParams.has('find[insulin][$gt]');
        const carbsOnly = u.searchParams.has('find[carbs][$gt]');
        let filtered = treatments
            .filter(t => {
                const ts = Date.parse(t.created_at);
                return ts >= from && ts <= to;
            })
            .sort((a, b) => Date.parse(b.created_at) - Date.parse(a.created_at));
        if (insulinOnly) {
            filtered = filtered.filter(t => t.insulin > 0);
        }
        if (carbsOnly) {
            filtered = filtered.filter(t => t.carbs > 0);
        }
        console.log('NS treatments', insulinOnly ? 'insulin' : (carbsOnly ? 'carbs' : 'all'), filtered.length);
        send(res, 200, filtered);
        return;
    }

    send(res, 404, { message: 'Not found' });
});

server.listen(PORT, '127.0.0.1', () => {
    console.log('mock listening on http://127.0.0.1:' + PORT + ' mode=' + MODE);
});
