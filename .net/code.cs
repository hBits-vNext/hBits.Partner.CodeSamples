// hBits partner API: request signing. See README.md for the scheme.
// .NET 6 or later. Add this file to a console project, then run: dotnet run
using System;
using System.Collections.Generic;
using System.Net.Http;
using System.Security.Cryptography;
using System.Text;
using System.Threading.Tasks;

public class Program
{
    static string ToHex(byte[] bytes)
    {
        var hex = new StringBuilder();
        foreach (byte b in bytes)
        {
            hex.Append(b.ToString("x2"));
        }
        return hex.ToString();
    }

    static string Sha256Hex(string data)
    {
        using (SHA256 sha256 = SHA256.Create())
        {
            return ToHex(sha256.ComputeHash(Encoding.UTF8.GetBytes(data)));
        }
    }

    static string BuildStringToSign(string method, string path, string timestamp, string nonce, string domain, string body)
    {
        return string.Join("\n", method.ToUpperInvariant(), path, timestamp, nonce, domain, Sha256Hex(body));
    }

    static string GenerateSignature(string secret, string stringToSign)
    {
        using (var hmac = new HMACSHA256(Encoding.UTF8.GetBytes(secret)))
        {
            return Convert.ToBase64String(hmac.ComputeHash(Encoding.UTF8.GetBytes(stringToSign)));
        }
    }

    static string GenerateNonce()
    {
        return ToHex(RandomNumberGenerator.GetBytes(16));
    }

    // Returns the headers for one request. Make new headers for every request.
    // path: from /api/ on, with no query string. body: the exact string you send ("" for a GET).
    static Dictionary<string, string> SignPartnerRequest(string partnerId, string secret, string domain, string method, string path, string body)
    {
        string timestamp = DateTimeOffset.UtcNow.ToUnixTimeSeconds().ToString();
        string nonce = GenerateNonce();
        string stringToSign = BuildStringToSign(method, path, timestamp, nonce, domain, body);
        return new Dictionary<string, string>
        {
            { "x-partner-id", partnerId },
            { "x-domain", domain },
            { "x-timestamp", timestamp },
            { "x-nonce", nonce },
            { "x-signature", GenerateSignature(secret, stringToSign) },
        };
    }

    // Sends one signed request. body: the JSON string for a POST, or "" for a GET.
    // Serialize the body once. The signature covers these exact bytes.
    // Returns the HTTP status.
    static async Task<int> CallPartnerApi(string baseUrl, string partnerId, string secret, string domain, string method, string path, string query, string body)
    {
        var headers = SignPartnerRequest(partnerId, secret, domain, method, path, body);
        using (var client = new HttpClient())
        using (var request = new HttpRequestMessage(new HttpMethod(method), baseUrl + path + query))
        {
            foreach (var header in headers)
            {
                request.Headers.Add(header.Key, header.Value);
            }
            if (body.Length > 0)
            {
                request.Content = new StringContent(body, Encoding.UTF8, "application/json");
            }
            using (HttpResponseMessage response = await client.SendAsync(request))
            {
                return (int)response.StatusCode;
            }
        }
    }

    static bool CheckTestVector()
    {
        string body = "{\"firstname\":\"Test\",\"lastname\":\"User\",\"emailAddress\":\"test.user@example.com\","
            + "\"mobileCountryCode\":\"+91\",\"mobileNumber\":\"0000000000\",\"country\":\"India\"}";
        string stringToSign = BuildStringToSign(
            "POST",
            "/api/partner/add/customer",
            "1767225600",
            "000102030405060708090a0b0c0d0e0f",
            "https://partner.example.com",
            body);
        string signature = GenerateSignature("test-secret-not-a-real-key", stringToSign);
        bool ok = CryptographicOperations.FixedTimeEquals(
            Encoding.UTF8.GetBytes(signature),
            Encoding.UTF8.GetBytes("DquRK6nnlVULGcw9UyxAYnO0x+mA+Zh2g9j2yAnM61I="));
        Console.WriteLine("Test vector: " + (ok ? "OK" : "FAILED"));
        return ok;
    }

    public static async Task<int> Main()
    {
        if (!CheckTestVector())
        {
            return 1;
        }

        string baseUrl = Environment.GetEnvironmentVariable("HBITS_API_BASE_URL");
        string partnerId = Environment.GetEnvironmentVariable("HBITS_PARTNER_ID");
        string secret = Environment.GetEnvironmentVariable("HBITS_PARTNER_SECRET");
        string domain = Environment.GetEnvironmentVariable("HBITS_PARTNER_DOMAIN");
        if (string.IsNullOrEmpty(baseUrl) || string.IsNullOrEmpty(partnerId) || string.IsNullOrEmpty(secret) || string.IsNullOrEmpty(domain))
        {
            Console.WriteLine("Set HBITS_API_BASE_URL, HBITS_PARTNER_ID, HBITS_PARTNER_SECRET and HBITS_PARTNER_DOMAIN to send a request.");
            return 0;
        }

        // A POST looks the same, for example:
        // await CallPartnerApi(baseUrl, partnerId, secret, domain, "POST", "/api/partner/add/customer", "", customerJson);
        int status = await CallPartnerApi(baseUrl, partnerId, secret, domain, "GET", "/api/partners/properties", "?skip=0&take=1", "");
        Console.WriteLine("GET /api/partners/properties status: " + status);
        return 0;
    }
}
