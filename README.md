# Partner.CodeSamples

Partner API guide: https://docs.google.com/document/d/16bgvc6uqwwwl4q721GpJXElTYg0jZ2LZ8flGmShCirQ/edit

These samples show how to sign a request to the hBits partner API (every route under `/api/partner` and
`/api/partners`). Where the guide and this README differ about signing, follow this README.

## Request signing

Every request needs these headers. Make new headers for every request. Never reuse them.

| Header | Value |
|---|---|
| `x-partner-id` | Your partner id. |
| `x-domain` | One of the domains that hBits registered for you. |
| `x-timestamp` | The current Unix time in seconds, for example `1767225600`. |
| `x-nonce` | A new random value for each request: 16 to 128 characters of `A-Z a-z 0-9 _ -`. The samples use 16 random bytes as hex. |
| `x-signature` | `base64(HMAC-SHA256(partner secret, string to sign))`. |

The string to sign is six lines, joined with a single `\n` (no `\n` at the end):

```
METHOD
PATH
TIMESTAMP
NONCE
DOMAIN
BODY_SHA256
```

- `METHOD`: the HTTP method in capitals, for example `POST`.
- `PATH`: the URL path from `/api/` on. Leave out the host and the query string. For example
  `/api/partner/add/customer`.
- `TIMESTAMP`, `NONCE`, `DOMAIN`: the same values as in the headers.
- `BODY_SHA256`: the SHA-256 of the exact body bytes, as lowercase hex. For a request with no body (a
  `GET`), use the SHA-256 of the empty string:
  `e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855`.

Rules:

- Send the body as JSON, with `Content-Type: application/json`.
- Serialize the body once. Hash those bytes and send those same bytes. If your HTTP client serializes
  the body again, the hash can change and the API refuses the request.
- Keep your server clock correct (use NTP). The API refuses a timestamp that is more than 5 minutes
  away from its clock.
- The API refuses a nonce that you already used in the last 10 minutes.
- Keep the partner secret on your server only. Never put it in a browser, an app or a log.

The API answers `401` when the check fails. The `additionalDetails` field says why:

| `additionalDetails` | Meaning |
|---|---|
| `All headers not passed` | A header is missing. |
| `Request expired` | `x-timestamp` is not a whole number of seconds, or it is more than 5 minutes away. |
| `Invalid nonce` | `x-nonce` is too short, too long, or has other characters. |
| `Invalid Signature` | The signature does not match, or the body is not JSON. Check the path, the body bytes, the `Content-Type` and the secret. |
| `Request already used` | The nonce was already used. Make new headers for every request. |
| `Signed timestamp required` | The request has no `x-timestamp`. See "Moving from the old signature". |

## Test vector

Use it to check your code. The secret is a test value, not a real key.

| Input | Value |
|---|---|
| Secret | `test-secret-not-a-real-key` |
| Method | `POST` |
| Path | `/api/partner/add/customer` |
| Timestamp | `1767225600` |
| Nonce | `000102030405060708090a0b0c0d0e0f` |
| Domain | `https://partner.example.com` |
| Body | `{"firstname":"Test","lastname":"User","emailAddress":"test.user@example.com","mobileCountryCode":"+91","mobileNumber":"0000000000","country":"India"}` |

| Output | Value |
|---|---|
| Body SHA-256 | `ea14dda944fe89ba70d816fc5511b7a773498e660c29b82c1308d6fc45c2ed1f` |
| Signature | `DquRK6nnlVULGcw9UyxAYnO0x+mA+Zh2g9j2yAnM61I=` |

Every sample checks this vector first and prints `Test vector: OK`.

## Moving from the old signature

The old signature covered only the domain and the nonce, with no timestamp. A copy of one old request
works again and again. hBits now accepts both signatures for a short time. hBits will tell you the date
after which the API refuses the old signature.

1. Add the `x-timestamp` header.
2. Sign the string above in place of `domain + nonce`.
3. Make a new nonce and a new signature for every request.
4. Test in UAT before you change production.

## Samples

Each sample checks the test vector. To send one real request, set these environment variables:
`HBITS_API_BASE_URL` (the API address that hBits gave you, with no path after it), `HBITS_PARTNER_ID`,
`HBITS_PARTNER_SECRET` and `HBITS_PARTNER_DOMAIN`. The sample then calls
`GET /api/partners/properties?skip=0&take=1` and prints the HTTP status. It never prints the secret or
the signature.

| Language | File | Run |
|---|---|---|
| JavaScript (Node.js 18 or later) | `javascript/code.js` | `node javascript/code.js` |
| Python 3 | `python/code.py` | `python3 python/code.py` |
| PHP 7.4 or later, with curl | `php/code.php` | `php php/code.php` |
| Java 11 or later | `java/Main.java` | `java java/Main.java` |
| C# (.NET 6 or later) | `.net/code.cs` | Add the file to a console project, then `dotnet run`. |
