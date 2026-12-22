# hBits partner API: request signing. See README.md for the scheme.
# Python 3, standard library only.
import base64
import hashlib
import hmac
import json
import os
import secrets
import sys
import time
import urllib.error
import urllib.request


def build_string_to_sign(method, path, timestamp, nonce, domain, body):
    body_hash = hashlib.sha256(body.encode('utf-8')).hexdigest()
    return '\n'.join([method.upper(), path, timestamp, nonce, domain, body_hash])


def generate_signature(secret, string_to_sign):
    digest = hmac.new(secret.encode('utf-8'), string_to_sign.encode('utf-8'), hashlib.sha256).digest()
    return base64.b64encode(digest).decode('utf-8')


def generate_nonce():
    return secrets.token_hex(16)


# Returns the headers for one request. Make new headers for every request.
# path: from /api/ on, with no query string. body: the exact string you send ('' for a GET).
def sign_partner_request(partner_id, secret, domain, method, path, body):
    timestamp = str(int(time.time()))
    nonce = generate_nonce()
    string_to_sign = build_string_to_sign(method, path, timestamp, nonce, domain, body)
    return {
        'x-partner-id': partner_id,
        'x-domain': domain,
        'x-timestamp': timestamp,
        'x-nonce': nonce,
        'x-signature': generate_signature(secret, string_to_sign),
    }


# Sends one signed request. payload: a dict for a POST, or None for a GET.
# Returns the HTTP status.
def call_partner_api(base_url, partner_id, secret, domain, method, path, query, payload):
    # Serialize the body once. The signature covers these exact bytes.
    body = '' if payload is None else json.dumps(payload, separators=(',', ':'))
    headers = sign_partner_request(partner_id, secret, domain, method, path, body)
    if body:
        headers['Content-Type'] = 'application/json'
    request = urllib.request.Request(
        base_url + path + query,
        data=body.encode('utf-8') if body else None,
        headers=headers,
        method=method,
    )
    try:
        with urllib.request.urlopen(request) as response:
            return response.status
    except urllib.error.HTTPError as error:
        return error.code


def check_test_vector():
    body = ('{"firstname":"Test","lastname":"User","emailAddress":"test.user@example.com",'
            '"mobileCountryCode":"+91","mobileNumber":"0000000000","country":"India"}')
    string_to_sign = build_string_to_sign(
        'POST',
        '/api/partner/add/customer',
        '1767225600',
        '000102030405060708090a0b0c0d0e0f',
        'https://partner.example.com',
        body,
    )
    signature = generate_signature('test-secret-not-a-real-key', string_to_sign)
    ok = hmac.compare_digest(signature, 'DquRK6nnlVULGcw9UyxAYnO0x+mA+Zh2g9j2yAnM61I=')
    print('Test vector:', 'OK' if ok else 'FAILED')
    return ok


def main():
    if not check_test_vector():
        sys.exit(1)

    base_url = os.environ.get('HBITS_API_BASE_URL')
    partner_id = os.environ.get('HBITS_PARTNER_ID')
    secret = os.environ.get('HBITS_PARTNER_SECRET')
    domain = os.environ.get('HBITS_PARTNER_DOMAIN')
    if not (base_url and partner_id and secret and domain):
        print('Set HBITS_API_BASE_URL, HBITS_PARTNER_ID, HBITS_PARTNER_SECRET and HBITS_PARTNER_DOMAIN to send a request.')
        return

    # A POST looks the same, for example:
    # call_partner_api(base_url, partner_id, secret, domain, 'POST', '/api/partner/add/customer', '', customer)
    status = call_partner_api(
        base_url, partner_id, secret, domain, 'GET', '/api/partners/properties', '?skip=0&take=1', None
    )
    print('GET /api/partners/properties status:', status)


if __name__ == '__main__':
    main()
