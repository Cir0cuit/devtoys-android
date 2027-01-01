package com.cir0cuit.devtoys.tools.generators

import androidx.annotation.StringRes
import com.cir0cuit.devtoys.core.ui.Strings
import com.cir0cuit.devtoys.core.ui.UiException
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.requireUi
import com.cir0cuit.devtoys.core.ui.uiText
import com.google.zxing.Result
import com.google.zxing.client.result.AddressBookParsedResult
import com.google.zxing.client.result.CalendarParsedResult
import com.google.zxing.client.result.EmailAddressParsedResult
import com.google.zxing.client.result.ExpandedProductParsedResult
import com.google.zxing.client.result.GeoParsedResult
import com.google.zxing.client.result.ISBNParsedResult
import com.google.zxing.client.result.ParsedResult
import com.google.zxing.client.result.ProductParsedResult
import com.google.zxing.client.result.ResultParser
import com.google.zxing.client.result.SMSParsedResult
import com.google.zxing.client.result.TelParsedResult
import com.google.zxing.client.result.URIParsedResult
import com.google.zxing.client.result.VINParsedResult
import com.google.zxing.client.result.WifiParsedResult
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle

internal enum class FieldKind { TEXT, MULTILINE, URL, EMAIL, PHONE, DECIMAL, PASSWORD }

internal data class PayloadField(val key: String, @StringRes val label: Int, val kind: FieldKind = FieldKind.TEXT, val placeholder: String? = null)

/** Structured content a 2D code can carry. TEXT uses the free text field; Wi-Fi also has "security" and "hidden". */
internal enum class PayloadType(@StringRes val label: Int, val fields: List<PayloadField>) {
    TEXT(R.string.qr_gen_type_text, emptyList()),
    URL(R.string.qr_gen_type_link, listOf(PayloadField("url", R.string.qr_gen_field_link, FieldKind.URL, "https://example.com"))),
    WIFI(R.string.qr_gen_type_wifi, listOf(PayloadField("ssid", R.string.qr_gen_field_network_name), PayloadField("password", R.string.qr_gen_field_password, FieldKind.PASSWORD))),
    CONTACT(
        R.string.qr_gen_type_contact,
        listOf(
            PayloadField("first", R.string.qr_gen_field_first_name), PayloadField("last", R.string.qr_gen_field_last_name),
            PayloadField("phone", R.string.qr_gen_field_contact_phone, FieldKind.PHONE), PayloadField("email", R.string.qr_gen_field_email, FieldKind.EMAIL),
            PayloadField("org", R.string.qr_gen_field_organization), PayloadField("title", R.string.qr_gen_field_job_title),
            PayloadField("url", R.string.qr_gen_field_website, FieldKind.URL), PayloadField("address", R.string.qr_gen_field_address, FieldKind.MULTILINE),
        )
    ),
    EMAIL(
        R.string.qr_gen_type_email,
        listOf(PayloadField("to", R.string.qr_gen_field_to, FieldKind.EMAIL, "name@example.com"), PayloadField("subject", R.string.qr_gen_field_subject), PayloadField("body", R.string.qr_gen_field_message, FieldKind.MULTILINE))
    ),
    SMS(R.string.qr_gen_type_sms, listOf(PayloadField("number", R.string.qr_gen_field_phone_number, FieldKind.PHONE), PayloadField("message", R.string.qr_gen_field_message, FieldKind.MULTILINE))),
    PHONE(R.string.qr_gen_type_phone, listOf(PayloadField("number", R.string.qr_gen_field_phone_number, FieldKind.PHONE, "+31 20 123 4567"))),
    GEO(R.string.qr_gen_type_location, listOf(PayloadField("lat", R.string.qr_gen_field_latitude, FieldKind.DECIMAL, "52.3731"), PayloadField("lon", R.string.qr_gen_field_longitude, FieldKind.DECIMAL, "4.8922"))),
    EVENT(
        R.string.qr_gen_type_event,
        listOf(
            PayloadField("summary", R.string.qr_gen_field_title), PayloadField("location", R.string.qr_gen_field_event_location),
            PayloadField("start", R.string.qr_gen_field_starts, placeholder = "2026-10-17 18:00"), PayloadField("end", R.string.qr_gen_field_ends_optional, placeholder = "2026-10-17 19:00"),
        )
    ),
}

internal val WIFI_SECURITY = listOf("WPA" to UiText.Plain("WPA/WPA2"), "WEP" to UiText.Plain("WEP"), "nopass" to uiText(R.string.qr_gen_security_none))

/** Null when [password] suits [security]. An empty password needs a key for WPA and WEP but is not an error yet. */
internal fun wifiPasswordError(security: String, password: String): UiText? = when {
    security == "nopass" -> null
    password.isEmpty() -> uiText(if (security == "WEP") R.string.qr_gen_error_wep_key else R.string.qr_gen_error_wifi_password)
    security == "WPA" && password.length !in 8..63 -> uiText(R.string.qr_gen_error_wpa_length, password.length)
    else -> null
}

private fun escapeWifi(s: String) = s.replace(Regex("""([\\;,:"])"""), """\\$1""")

private fun escapeVcard(s: String) = s.replace("\\", "\\\\").replace(",", "\\,").replace(";", "\\;").replace("\n", "\\n")

private fun encodeQuery(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

private val EVENT_INPUT = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT)
private val ICAL_UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

private fun parseLocal(value: String, @StringRes error: Int): LocalDateTime = try {
    LocalDateTime.parse(value.trim(), EVENT_INPUT)
} catch (e: DateTimeParseException) {
    throw UiException(error)
}

/** Starts with a scheme: anything before "://", or one that is written without slashes. */
private val HAS_SCHEME = Regex("^([a-z][a-z0-9+.-]*://|(mailto|tel|sms|smsto|geo):)", RegexOption.IGNORE_CASE)

private val PLAIN_DEGREES = Regex("""[+-]?[0-9]{1,3}(\.[0-9]+)?""")

/** [text] as map apps read it (no plus sign or exponent), or null when it is not a number from -[max] to [max]. */
private fun degrees(text: String, max: Double): String? =
    text.takeIf { PLAIN_DEGREES.matches(it) && it.toDouble() in -max..max }?.removePrefix("+")

/** Builds the text a scanner app understands for [type]; throws [UiException] naming the field to fix. */
internal fun buildPayload(type: PayloadType, f: Map<String, String>, zone: ZoneId = ZoneId.systemDefault()): String {
    fun v(key: String) = f[key].orEmpty().trim()
    return when (type) {
        PayloadType.TEXT -> f["text"].orEmpty()
        PayloadType.URL -> {
            val url = v("url")
            requireUi(url.isNotEmpty()) { uiText(R.string.qr_gen_error_link) }
            if (HAS_SCHEME.containsMatchIn(url)) url else "https://$url"
        }
        PayloadType.WIFI -> {
            val ssid = f["ssid"].orEmpty()
            val security = f["security"].takeUnless { it.isNullOrEmpty() } ?: "WPA"
            val password = f["password"].orEmpty()
            requireUi(ssid.isNotEmpty()) { uiText(R.string.qr_gen_error_network_name) }
            wifiPasswordError(security, password)?.let { throw UiException(it) }
            buildString {
                append("WIFI:T:$security;S:${escapeWifi(ssid)};")
                if (security != "nopass") append("P:${escapeWifi(password)};")
                if (f["hidden"] == "true") append("H:true;")
                append(";")
            }
        }
        PayloadType.CONTACT -> {
            val first = v("first")
            val last = v("last")
            val org = v("org")
            requireUi(first.isNotEmpty() || last.isNotEmpty() || org.isNotEmpty()) { uiText(R.string.qr_gen_error_contact_name) }
            val full = listOf(first, last).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { org }
            buildString {
                append("BEGIN:VCARD\nVERSION:3.0\n")
                append("N:${escapeVcard(last)};${escapeVcard(first)};;;\n")
                append("FN:${escapeVcard(full)}\n")
                if (org.isNotEmpty()) append("ORG:${escapeVcard(org)}\n")
                if (v("title").isNotEmpty()) append("TITLE:${escapeVcard(v("title"))}\n")
                if (v("phone").isNotEmpty()) append("TEL:${v("phone")}\n")
                if (v("email").isNotEmpty()) append("EMAIL:${v("email")}\n")
                if (v("url").isNotEmpty()) append("URL:${v("url")}\n")
                if (v("address").isNotEmpty()) append("ADR:;;${escapeVcard(v("address"))};;;;\n")
                append("END:VCARD")
            }
        }
        PayloadType.EMAIL -> {
            val to = v("to")
            requireUi('@' in to && ' ' !in to) { uiText(R.string.qr_gen_error_email) }
            val query = listOfNotNull(
                v("subject").takeIf { it.isNotEmpty() }?.let { "subject=${encodeQuery(it)}" },
                v("body").takeIf { it.isNotEmpty() }?.let { "body=${encodeQuery(it)}" },
            )
            "mailto:$to" + if (query.isEmpty()) "" else query.joinToString("&", prefix = "?")
        }
        PayloadType.SMS -> {
            requireUi(v("number").isNotEmpty()) { uiText(R.string.qr_gen_error_phone_number) }
            "SMSTO:${v("number").filterNot { it == ' ' }}:${f["message"].orEmpty()}"
        }
        PayloadType.PHONE -> {
            val number = v("number").filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
            requireUi(number.any { it.isDigit() }) { uiText(R.string.qr_gen_error_phone_number) }
            "tel:$number"
        }
        PayloadType.GEO -> {
            val lat = degrees(v("lat"), 90.0)
            val lon = degrees(v("lon"), 180.0)
            requireUi(lat != null) { uiText(R.string.qr_gen_error_latitude) }
            requireUi(lon != null) { uiText(R.string.qr_gen_error_longitude) }
            "geo:$lat,$lon"
        }
        PayloadType.EVENT -> {
            requireUi(v("summary").isNotEmpty()) { uiText(R.string.qr_gen_error_event_title) }
            val start = parseLocal(v("start"), R.string.qr_gen_error_event_start)
            val end = if (v("end").isEmpty()) start.plusHours(1) else parseLocal(v("end"), R.string.qr_gen_error_event_end)
            requireUi(!end.isBefore(start)) { uiText(R.string.qr_gen_error_event_order) }
            fun utc(t: LocalDateTime) = t.atZone(zone).withZoneSameInstant(ZoneOffset.UTC).format(ICAL_UTC)
            buildString {
                append("BEGIN:VEVENT\nSUMMARY:${escapeVcard(v("summary"))}\n")
                append("DTSTART:${utc(start)}\nDTEND:${utc(end)}\n")
                if (v("location").isNotEmpty()) append("LOCATION:${escapeVcard(v("location"))}\n")
                append("END:VEVENT")
            }
        }
    }
}

/** A scanned code interpreted: what it is and its fields as label/value rows. */
internal class ScanInfo(val typeLabel: String, val rows: List<Pair<String, String>>, val parsed: ParsedResult)

private fun Array<String>?.joined() = this?.filter { it.isNotBlank() }?.joinToString("\n").orEmpty()

internal fun describeScan(hit: ScanHit, strings: Strings, zone: ZoneId = ZoneId.systemDefault()): ScanInfo {
    val parsed = ResultParser.parseResult(Result(hit.text, null, null, hit.format))
    val rows = mutableListOf<Pair<String, String>>()
    fun row(@StringRes label: Int, value: String?) { if (!value.isNullOrBlank()) rows += strings.get(label) to value }
    val label = when (parsed) {
        is URIParsedResult -> { row(R.string.qr_gen_field_link, parsed.getURI()); row(R.string.qr_gen_field_title, parsed.title); R.string.qr_gen_type_link }
        is WifiParsedResult -> {
            row(R.string.qr_gen_field_network, parsed.ssid)
            row(R.string.qr_gen_field_security, if (parsed.networkEncryption.equals("nopass", true)) strings.get(R.string.qr_gen_security_none) else parsed.networkEncryption)
            row(R.string.qr_gen_field_password, parsed.password)
            if (parsed.isHidden) row(R.string.qr_gen_field_hidden_network, strings.get(R.string.qr_gen_yes))
            R.string.qr_gen_scan_wifi
        }
        is AddressBookParsedResult -> {
            row(R.string.qr_gen_field_name, parsed.names.joined()); row(R.string.qr_gen_field_organization, parsed.org); row(R.string.qr_gen_field_job_title, parsed.title)
            row(R.string.qr_gen_field_contact_phone, parsed.phoneNumbers.joined()); row(R.string.qr_gen_field_email, parsed.emails.joined())
            row(R.string.qr_gen_field_address, parsed.addresses.joined()); row(R.string.qr_gen_field_website, parsed.getURLs().joined()); row(R.string.qr_gen_field_note, parsed.note)
            R.string.qr_gen_type_contact
        }
        is EmailAddressParsedResult -> { row(R.string.qr_gen_field_to, parsed.tos.joined()); row(R.string.qr_gen_field_cc, parsed.getCCs().joined()); row(R.string.qr_gen_field_subject, parsed.subject); row(R.string.qr_gen_field_message, parsed.body); R.string.qr_gen_type_email }
        is SMSParsedResult -> { row(R.string.qr_gen_field_to, parsed.numbers.joined()); row(R.string.qr_gen_field_subject, parsed.subject); row(R.string.qr_gen_field_message, parsed.body); R.string.qr_gen_type_sms }
        is TelParsedResult -> { row(R.string.qr_gen_field_number, parsed.number); R.string.qr_gen_scan_phone }
        is GeoParsedResult -> {
            row(R.string.qr_gen_field_latitude, parsed.latitude.toString()); row(R.string.qr_gen_field_longitude, parsed.longitude.toString())
            if (parsed.altitude > 0) row(R.string.qr_gen_field_altitude, "${parsed.altitude} m")
            row(R.string.qr_gen_field_query, parsed.query)
            R.string.qr_gen_type_location
        }
        is CalendarParsedResult -> {
            // ZXing gives all-day dates as midnight UTC.
            fun day(ts: Long) = LocalDate.from(Instant.ofEpochMilli(ts).atZone(ZoneOffset.UTC))
            fun time(ts: Long) = Instant.ofEpochMilli(ts).atZone(zone).format(EVENT_INPUT)
            val start = parsed.startTimestamp
            val end = parsed.endTimestamp
            row(R.string.qr_gen_field_title, parsed.summary)
            if (start >= 0) row(R.string.qr_gen_field_starts, if (parsed.isStartAllDay) day(start).toString() else time(start))
            // The end of an all-day event is the day after its last one.
            if (end >= 0) row(R.string.qr_gen_field_ends, if (parsed.isStartAllDay || parsed.isEndAllDay) day(end).minusDays(if (end > start) 1 else 0).toString() else time(end))
            row(R.string.qr_gen_field_event_location, parsed.location); row(R.string.qr_gen_field_description, parsed.description)
            R.string.qr_gen_type_event
        }
        is ISBNParsedResult -> { row(R.string.qr_gen_field_isbn, parsed.getISBN()); R.string.qr_gen_scan_book }
        is ProductParsedResult -> { row(R.string.qr_gen_field_product_code, parsed.normalizedProductID); R.string.qr_gen_scan_product }
        is ExpandedProductParsedResult -> {
            row(R.string.qr_gen_field_gtin, parsed.productID); row(R.string.qr_gen_field_lot, parsed.lotNumber); row(R.string.qr_gen_field_best_before, parsed.bestBeforeDate)
            row(R.string.qr_gen_field_expires, parsed.expirationDate); row(R.string.qr_gen_field_weight, parsed.weight)
            R.string.qr_gen_scan_gs1
        }
        is VINParsedResult -> {
            row(R.string.qr_gen_field_vin, parsed.getVIN()); row(R.string.qr_gen_field_manufacturer_code, parsed.worldManufacturerID); row(R.string.qr_gen_field_country_code, parsed.countryCode)
            if (parsed.modelYear > 0) row(R.string.qr_gen_field_model_year, parsed.modelYear.toString())
            R.string.qr_gen_scan_vin
        }
        else -> R.string.qr_gen_type_text
    }
    return ScanInfo(strings.get(label), rows, parsed)
}
