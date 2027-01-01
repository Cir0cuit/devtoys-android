package com.cir0cuit.devtoys.tools.reference

import com.cir0cuit.devtoys.core.ui.Strings

// --- Status code details ----------------------------------------------------------------------

/** Status codes defined in RFC 9110 §15, in section order per class (15.2 = 1xx ... 15.6 = 5xx). */
private val RFC9110_CODES = listOf(
    listOf(100, 101),
    listOf(200, 201, 202, 203, 204, 205, 206),
    listOf(300, 301, 302, 303, 304, 305, 306, 307, 308),
    (400..417).toList() + listOf(418, 421, 422, 426),
    listOf(500, 501, 502, 503, 504, 505)
)

private val OTHER_SPECS = mapOf(
    102 to "RFC 2518 (WebDAV)", 103 to "RFC 8297",
    207 to "RFC 4918 (WebDAV)", 208 to "RFC 5842 (WebDAV)", 226 to "RFC 3229",
    423 to "RFC 4918 (WebDAV)", 424 to "RFC 4918 (WebDAV)", 425 to "RFC 8470",
    428 to "RFC 6585", 429 to "RFC 6585", 431 to "RFC 6585", 451 to "RFC 7725",
    506 to "RFC 2295", 507 to "RFC 4918 (WebDAV)", 508 to "RFC 5842 (WebDAV)",
    510 to "RFC 2774", 511 to "RFC 6585"
)

/** The document and section that defines [code], e.g. "RFC 9110 §15.5.5" for 404. */
internal fun httpSpec(code: Int, strings: Strings): String {
    val cls = code / 100
    val index = RFC9110_CODES.getOrNull(cls - 1)?.indexOf(code) ?: -1
    return if (index >= 0) "RFC 9110 §15.${cls + 1}.${index + 1}" else OTHER_SPECS[code] ?: strings.get(R.string.http_not_standardized)
}

/** Heuristically cacheable status codes (RFC 9110 §15.1). */
internal val CACHEABLE_BY_DEFAULT = setOf(200, 203, 204, 206, 300, 301, 308, 404, 405, 410, 414, 501)

/** Codes where retrying the same request later can succeed. */
internal val WORTH_RETRYING = setOf(408, 425, 429, 502, 503, 504)

internal fun httpHasBody(code: Int): Boolean = code >= 200 && code != 204 && code != 205 && code != 304

internal val HTTP_STATUS_HEADERS = mapOf(
    101 to "Upgrade, Connection",
    103 to "Link",
    201 to "Location",
    206 to "Content-Range",
    300 to "Location",
    301 to "Location",
    302 to "Location",
    303 to "Location",
    304 to "ETag, Last-Modified, Cache-Control",
    307 to "Location",
    308 to "Location",
    401 to "WWW-Authenticate",
    405 to "Allow",
    407 to "Proxy-Authenticate",
    408 to "Connection: close",
    412 to "If-Match, If-Unmodified-Since",
    413 to "Retry-After",
    415 to "Content-Type, Accept-Encoding",
    416 to "Content-Range",
    426 to "Upgrade",
    428 to "If-Match, If-Unmodified-Since",
    429 to "Retry-After",
    503 to "Retry-After"
)

/** Usual causes and fixes for the codes developers meet most. */
internal val HTTP_STATUS_TIPS = mapOf(
    101 to R.string.http_tip_101,
    201 to R.string.http_tip_201,
    204 to R.string.http_tip_204,
    206 to R.string.http_tip_206,
    301 to R.string.http_tip_301,
    302 to R.string.http_tip_302,
    303 to R.string.http_tip_303,
    304 to R.string.http_tip_304,
    307 to R.string.http_tip_307,
    308 to R.string.http_tip_308,
    400 to R.string.http_tip_400,
    401 to R.string.http_tip_401,
    403 to R.string.http_tip_403,
    404 to R.string.http_tip_404,
    405 to R.string.http_tip_405,
    408 to R.string.http_tip_408,
    409 to R.string.http_tip_409,
    410 to R.string.http_tip_410,
    412 to R.string.http_tip_412,
    413 to R.string.http_tip_413,
    415 to R.string.http_tip_415,
    422 to R.string.http_tip_422,
    429 to R.string.http_tip_429,
    500 to R.string.http_tip_500,
    502 to R.string.http_tip_502,
    503 to R.string.http_tip_503,
    504 to R.string.http_tip_504
)

// --- Methods ----------------------------------------------------------------------------------

internal class HttpMethod(
    val name: String,
    val description: String,
    val safe: Boolean,
    val idempotent: Boolean,
    val cacheable: String,
    val requestBody: String
)

/** RFC 9110 §9 and RFC 5789 (PATCH). */
internal fun httpMethods(strings: Strings): List<HttpMethod> {
    val yes = strings.get(R.string.http_yes)
    val no = strings.get(R.string.http_no)
    val rarely = strings.get(R.string.http_cacheable_rarely)
    val optional = strings.get(R.string.http_body_optional)
    val noMeaning = strings.get(R.string.http_body_no_meaning)
    return listOf(
        HttpMethod("GET", strings.get(R.string.http_method_get), true, true, yes, noMeaning),
        HttpMethod("HEAD", strings.get(R.string.http_method_head), true, true, yes, noMeaning),
        HttpMethod("POST", strings.get(R.string.http_method_post), false, false, rarely, yes),
        HttpMethod("PUT", strings.get(R.string.http_method_put), false, true, no, yes),
        HttpMethod("PATCH", strings.get(R.string.http_method_patch), false, false, no, yes),
        HttpMethod("DELETE", strings.get(R.string.http_method_delete), false, true, no, noMeaning),
        HttpMethod("OPTIONS", strings.get(R.string.http_method_options), true, true, no, optional),
        HttpMethod("TRACE", strings.get(R.string.http_method_trace), true, true, no, no),
        HttpMethod("CONNECT", strings.get(R.string.http_method_connect), false, false, no, noMeaning)
    )
}

// --- Headers ----------------------------------------------------------------------------------

internal class HttpHeader(val name: String, val kind: String, val description: String, val example: String)

/** Headers by group; the first value is the string resource of the group's heading. */
internal fun httpHeaders(strings: Strings): List<Pair<Int, List<HttpHeader>>> {
    val request = strings.get(R.string.http_kind_request)
    val response = strings.get(R.string.http_kind_response)
    val both = strings.get(R.string.http_kind_both)
    return listOf(
        R.string.http_group_caching to listOf(
            HttpHeader("Cache-Control", both, strings.get(R.string.http_header_cache_control), "public, max-age=31536000, immutable"),
            HttpHeader("ETag", response, strings.get(R.string.http_header_etag), "\"33a64df5\""),
            HttpHeader("Last-Modified", response, strings.get(R.string.http_header_last_modified), "Wed, 21 Oct 2015 07:28:00 GMT"),
            HttpHeader("Expires", response, strings.get(R.string.http_header_expires), "Wed, 21 Oct 2015 07:28:00 GMT"),
            HttpHeader("Age", response, strings.get(R.string.http_header_age), "24"),
            HttpHeader("Vary", response, strings.get(R.string.http_header_vary), "Accept-Encoding, Origin")
        ),
        R.string.http_group_conditional to listOf(
            HttpHeader("If-None-Match", request, strings.get(R.string.http_header_if_none_match), "\"33a64df5\""),
            HttpHeader("If-Modified-Since", request, strings.get(R.string.http_header_if_modified_since), "Wed, 21 Oct 2015 07:28:00 GMT"),
            HttpHeader("If-Match", request, strings.get(R.string.http_header_if_match), "\"33a64df5\""),
            HttpHeader("If-Unmodified-Since", request, strings.get(R.string.http_header_if_unmodified_since), "Wed, 21 Oct 2015 07:28:00 GMT"),
            HttpHeader("Range", request, strings.get(R.string.http_header_range), "bytes=0-1023"),
            HttpHeader("Accept-Ranges", response, strings.get(R.string.http_header_accept_ranges), "bytes"),
            HttpHeader("Content-Range", response, strings.get(R.string.http_header_content_range), "bytes 0-1023/146515")
        ),
        R.string.http_group_content to listOf(
            HttpHeader("Content-Type", both, strings.get(R.string.http_header_content_type), "application/json; charset=utf-8"),
            HttpHeader("Content-Length", both, strings.get(R.string.http_header_content_length), "348"),
            HttpHeader("Content-Encoding", both, strings.get(R.string.http_header_content_encoding), "gzip"),
            HttpHeader("Content-Disposition", response, strings.get(R.string.http_header_content_disposition), "attachment; filename=\"report.pdf\""),
            HttpHeader("Content-Language", response, strings.get(R.string.http_header_content_language), "en-US"),
            HttpHeader("Accept", request, strings.get(R.string.http_header_accept), "application/json, text/plain;q=0.9"),
            HttpHeader("Accept-Encoding", request, strings.get(R.string.http_header_accept_encoding), "gzip, deflate, br, zstd"),
            HttpHeader("Accept-Language", request, strings.get(R.string.http_header_accept_language), "en-US,en;q=0.9"),
            HttpHeader("Transfer-Encoding", both, strings.get(R.string.http_header_transfer_encoding), "chunked")
        ),
        R.string.http_group_authentication to listOf(
            HttpHeader("Authorization", request, strings.get(R.string.http_header_authorization), "Bearer eyJhbGciOiJIUzI1NiJ9..."),
            HttpHeader("WWW-Authenticate", response, strings.get(R.string.http_header_www_authenticate), "Bearer realm=\"api\", error=\"invalid_token\""),
            HttpHeader("Proxy-Authorization", request, strings.get(R.string.http_header_proxy_authorization), "Basic dXNlcjpwYXNzd29yZA=="),
            HttpHeader("Proxy-Authenticate", response, strings.get(R.string.http_header_proxy_authenticate), "Basic realm=\"proxy\""),
            HttpHeader("Cookie", request, strings.get(R.string.http_header_cookie), "session=abc123; theme=dark"),
            HttpHeader("Set-Cookie", response, strings.get(R.string.http_header_set_cookie), "session=abc123; Path=/; Secure; HttpOnly; SameSite=Lax")
        ),
        R.string.http_group_cors to listOf(
            HttpHeader("Origin", request, strings.get(R.string.http_header_origin), "https://app.example.com"),
            HttpHeader("Access-Control-Allow-Origin", response, strings.get(R.string.http_header_access_control_allow_origin), "https://app.example.com"),
            HttpHeader("Access-Control-Allow-Methods", response, strings.get(R.string.http_header_access_control_allow_methods), "GET, POST, PUT, DELETE"),
            HttpHeader("Access-Control-Allow-Headers", response, strings.get(R.string.http_header_access_control_allow_headers), "Content-Type, Authorization"),
            HttpHeader("Access-Control-Allow-Credentials", response, strings.get(R.string.http_header_access_control_allow_credentials), "true"),
            HttpHeader("Access-Control-Expose-Headers", response, strings.get(R.string.http_header_access_control_expose_headers), "X-Request-Id"),
            HttpHeader("Access-Control-Max-Age", response, strings.get(R.string.http_header_access_control_max_age), "86400"),
            HttpHeader("Access-Control-Request-Method", request, strings.get(R.string.http_header_access_control_request_method), "PUT"),
            HttpHeader("Access-Control-Request-Headers", request, strings.get(R.string.http_header_access_control_request_headers), "Content-Type, Authorization")
        ),
        R.string.http_group_security to listOf(
            HttpHeader("Strict-Transport-Security", response, strings.get(R.string.http_header_strict_transport_security), "max-age=63072000; includeSubDomains; preload"),
            HttpHeader("Content-Security-Policy", response, strings.get(R.string.http_header_content_security_policy), "default-src 'self'; img-src 'self' data:"),
            HttpHeader("X-Content-Type-Options", response, strings.get(R.string.http_header_x_content_type_options), "nosniff"),
            HttpHeader("X-Frame-Options", response, strings.get(R.string.http_header_x_frame_options), "DENY"),
            HttpHeader("Referrer-Policy", response, strings.get(R.string.http_header_referrer_policy), "strict-origin-when-cross-origin"),
            HttpHeader("Permissions-Policy", response, strings.get(R.string.http_header_permissions_policy), "camera=(), geolocation=(self)"),
            HttpHeader("Cross-Origin-Opener-Policy", response, strings.get(R.string.http_header_cross_origin_opener_policy), "same-origin"),
            HttpHeader("Cross-Origin-Embedder-Policy", response, strings.get(R.string.http_header_cross_origin_embedder_policy), "require-corp"),
            HttpHeader("Cross-Origin-Resource-Policy", response, strings.get(R.string.http_header_cross_origin_resource_policy), "same-site")
        ),
        R.string.http_group_routing to listOf(
            HttpHeader("Host", request, strings.get(R.string.http_header_host), "api.example.com"),
            HttpHeader("User-Agent", request, strings.get(R.string.http_header_user_agent), "curl/8.5.0"),
            HttpHeader("Referer", request, strings.get(R.string.http_header_referer), "https://example.com/page"),
            HttpHeader("Location", response, strings.get(R.string.http_header_location), "/users/42"),
            HttpHeader("Retry-After", response, strings.get(R.string.http_header_retry_after), "120"),
            HttpHeader("Allow", response, strings.get(R.string.http_header_allow), "GET, HEAD, POST"),
            HttpHeader("Connection", both, strings.get(R.string.http_header_connection), "keep-alive"),
            HttpHeader("Upgrade", both, strings.get(R.string.http_header_upgrade), "websocket"),
            HttpHeader("Expect", request, strings.get(R.string.http_header_expect), "100-continue"),
            HttpHeader("Forwarded", request, strings.get(R.string.http_header_forwarded), "for=192.0.2.60;proto=https;by=203.0.113.43"),
            HttpHeader("X-Forwarded-For", request, strings.get(R.string.http_header_x_forwarded_for), "203.0.113.195, 70.41.3.18"),
            HttpHeader("X-Forwarded-Proto", request, strings.get(R.string.http_header_x_forwarded_proto), "https"),
            HttpHeader("Via", both, strings.get(R.string.http_header_via), "1.1 proxy.example.com"),
            HttpHeader("Alt-Svc", response, strings.get(R.string.http_header_alt_svc), "h3=\":443\"; ma=86400"),
            HttpHeader("Link", response, strings.get(R.string.http_header_link), "</style.css>; rel=preload; as=style"),
            HttpHeader("Server", response, strings.get(R.string.http_header_server), "nginx"),
            HttpHeader("Date", response, strings.get(R.string.http_header_date), "Wed, 21 Oct 2015 07:28:00 GMT"),
            HttpHeader("X-Request-Id", both, strings.get(R.string.http_header_x_request_id), "f058ebd6-02f7-4d3f-942e-904344e8cde5")
        )
    )
}
