// hBits partner API: request signing. See README.md for the scheme.
// Node.js 18 or later (for fetch).
const crypto = require('crypto');

function sha256Hex(data) {
  return crypto.createHash('sha256').update(data, 'utf8').digest('hex');
}

function buildStringToSign(method, path, timestamp, nonce, domain, body) {
  return [
    method.toUpperCase(),
    path,
    timestamp,
    nonce,
    domain,
    sha256Hex(body),
  ].join('\n');
}

function generateSignature(secret, stringToSign) {
  return crypto
    .createHmac('sha256', secret)
    .update(stringToSign, 'utf8')
    .digest('base64');
}

function generateNonce() {
  return crypto.randomBytes(16).toString('hex');
}

// Returns the headers for one request. Make new headers for every request.
// path: from /api/ on, with no query string. body: the exact string you send ('' for a GET).
function signPartnerRequest(partnerId, secret, domain, method, path, body) {
  const timestamp = String(Math.floor(Date.now() / 1000));
  const nonce = generateNonce();
  const stringToSign = buildStringToSign(
    method,
    path,
    timestamp,
    nonce,
    domain,
    body,
  );
  return {
    'x-partner-id': partnerId,
    'x-domain': domain,
    'x-timestamp': timestamp,
    'x-nonce': nonce,
    'x-signature': generateSignature(secret, stringToSign),
  };
}

// Sends one signed request. payload: an object for a POST, or null for a GET.
async function callPartnerApi(baseUrl, partnerId, secret, domain, method, path, query, payload) {
  // Serialize the body once. The signature covers these exact bytes.
  const body = payload === null ? '' : JSON.stringify(payload);
  const headers = signPartnerRequest(partnerId, secret, domain, method, path, body);
  if (body !== '') {
    headers['Content-Type'] = 'application/json';
  }
  return fetch(baseUrl + path + query, {
    method,
    headers,
    body: body === '' ? undefined : body,
  });
}

function checkTestVector() {
  const body =
    '{"firstname":"Test","lastname":"User","emailAddress":"test.user@example.com","mobileCountryCode":"+91","mobileNumber":"0000000000","country":"India"}';
  const stringToSign = buildStringToSign(
    'POST',
    '/api/partner/add/customer',
    '1767225600',
    '000102030405060708090a0b0c0d0e0f',
    'https://partner.example.com',
    body,
  );
  const signature = generateSignature('test-secret-not-a-real-key', stringToSign);
  const ok = signature === 'DquRK6nnlVULGcw9UyxAYnO0x+mA+Zh2g9j2yAnM61I=';
  console.log('Test vector:', ok ? 'OK' : 'FAILED');
  return ok;
}

async function main() {
  if (!checkTestVector()) {
    process.exit(1);
  }

  const baseUrl = process.env.HBITS_API_BASE_URL;
  const partnerId = process.env.HBITS_PARTNER_ID;
  const secret = process.env.HBITS_PARTNER_SECRET;
  const domain = process.env.HBITS_PARTNER_DOMAIN;
  if (!baseUrl || !partnerId || !secret || !domain) {
    console.log(
      'Set HBITS_API_BASE_URL, HBITS_PARTNER_ID, HBITS_PARTNER_SECRET and HBITS_PARTNER_DOMAIN to send a request.',
    );
    return;
  }

  // A POST looks the same, for example:
  // callPartnerApi(baseUrl, partnerId, secret, domain, 'POST', '/api/partner/add/customer', '', customer)
  const response = await callPartnerApi(
    baseUrl,
    partnerId,
    secret,
    domain,
    'GET',
    '/api/partners/properties',
    '?skip=0&take=1',
    null,
  );
  console.log('GET /api/partners/properties status:', response.status);
}

main();
