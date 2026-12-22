<?php
// hBits partner API: request signing. See README.md for the scheme.
// PHP 7.4 or later, with the curl extension.

function buildStringToSign($method, $path, $timestamp, $nonce, $domain, $body) {
    $bodyHash = hash('sha256', $body);
    return implode("\n", [strtoupper($method), $path, $timestamp, $nonce, $domain, $bodyHash]);
}

function generateSignature($secret, $stringToSign) {
    return base64_encode(hash_hmac('sha256', $stringToSign, $secret, true));
}

function generateNonce() {
    return bin2hex(random_bytes(16));
}

// Returns the headers for one request. Make new headers for every request.
// $path: from /api/ on, with no query string. $body: the exact string you send ('' for a GET).
function signPartnerRequest($partnerId, $secret, $domain, $method, $path, $body) {
    $timestamp = (string) time();
    $nonce = generateNonce();
    $stringToSign = buildStringToSign($method, $path, $timestamp, $nonce, $domain, $body);
    return [
        'x-partner-id' => $partnerId,
        'x-domain' => $domain,
        'x-timestamp' => $timestamp,
        'x-nonce' => $nonce,
        'x-signature' => generateSignature($secret, $stringToSign),
    ];
}

// Sends one signed request. $payload: an array for a POST, or null for a GET.
// Returns the HTTP status.
function callPartnerApi($baseUrl, $partnerId, $secret, $domain, $method, $path, $query, $payload) {
    // Serialize the body once. The signature covers these exact bytes.
    $body = $payload === null ? '' : json_encode($payload);
    $headers = signPartnerRequest($partnerId, $secret, $domain, $method, $path, $body);
    if ($body !== '') {
        $headers['Content-Type'] = 'application/json';
    }
    $headerLines = [];
    foreach ($headers as $name => $value) {
        $headerLines[] = $name . ': ' . $value;
    }

    $curl = curl_init($baseUrl . $path . $query);
    curl_setopt($curl, CURLOPT_CUSTOMREQUEST, $method);
    curl_setopt($curl, CURLOPT_HTTPHEADER, $headerLines);
    curl_setopt($curl, CURLOPT_RETURNTRANSFER, true);
    if ($body !== '') {
        curl_setopt($curl, CURLOPT_POSTFIELDS, $body);
    }
    curl_exec($curl);
    $status = curl_getinfo($curl, CURLINFO_HTTP_CODE);
    curl_close($curl);
    return $status;
}

function checkTestVector() {
    $body = '{"firstname":"Test","lastname":"User","emailAddress":"test.user@example.com",'
        . '"mobileCountryCode":"+91","mobileNumber":"0000000000","country":"India"}';
    $stringToSign = buildStringToSign(
        'POST',
        '/api/partner/add/customer',
        '1767225600',
        '000102030405060708090a0b0c0d0e0f',
        'https://partner.example.com',
        $body
    );
    $signature = generateSignature('test-secret-not-a-real-key', $stringToSign);
    $ok = hash_equals('DquRK6nnlVULGcw9UyxAYnO0x+mA+Zh2g9j2yAnM61I=', $signature);
    echo 'Test vector: ' . ($ok ? 'OK' : 'FAILED') . "\n";
    return $ok;
}

if (!checkTestVector()) {
    exit(1);
}

$baseUrl = getenv('HBITS_API_BASE_URL');
$partnerId = getenv('HBITS_PARTNER_ID');
$secret = getenv('HBITS_PARTNER_SECRET');
$domain = getenv('HBITS_PARTNER_DOMAIN');
if (!$baseUrl || !$partnerId || !$secret || !$domain) {
    echo "Set HBITS_API_BASE_URL, HBITS_PARTNER_ID, HBITS_PARTNER_SECRET and HBITS_PARTNER_DOMAIN to send a request.\n";
    exit(0);
}

// A POST looks the same, for example:
// callPartnerApi($baseUrl, $partnerId, $secret, $domain, 'POST', '/api/partner/add/customer', '', $customer);
$status = callPartnerApi($baseUrl, $partnerId, $secret, $domain, 'GET', '/api/partners/properties', '?skip=0&take=1', null);
echo 'GET /api/partners/properties status: ' . $status . "\n";
