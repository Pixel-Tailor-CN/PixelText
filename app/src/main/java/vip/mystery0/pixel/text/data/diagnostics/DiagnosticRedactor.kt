package vip.mystery0.pixel.text.data.diagnostics

import java.io.BufferedReader
import java.io.Reader
import java.io.Writer

/**
 * 面向 PixelText 诊断日志的逐行自动脱敏器。
 * 保留异常类型、堆栈、版本号、阶段名与错误码，强制屏蔽号码、设备标识、令牌、IP 与潜在短信正文。
 */
object DiagnosticRedactor {
    private const val TRUNCATED_MARKER = "\n[TRUNCATED]\n"

    data class Result(val text: String, val replacements: Int)

    data class StreamStats(val bytesWritten: Int, val replacements: Int, val truncated: Boolean)

    // 保留 MCC+MNC 前 5 位的 IMSI 类字段。
    private val imsiKeyRegex = Regex(
        """(?i)\b(imsi|mImsi|subscriberId|mSubscriberId)(\s*[=:]\s*["']?)([0-9]{6,20})(["']?)""",
    )

    // 保留前 6 位的 ICCID / SIM 序列号字段。
    private val iccidKeyRegex = Regex(
        """(?i)\b(iccid|mIccId|simSerialNumber|cardId|cardString)(\s*[=:]\s*["']?)([0-9A-Fa-f]{7,24})(["']?)""",
    )

    // 设备标识、号码、地址与令牌类字段整体脱敏。
    private val sensitiveKeyValueRegex = Regex(
        """(?i)\b(imei|mImei|meid|esn|androidId|android_id|deviceId|device_id|phoneNumber|phone_number|line1Number|msisdn|mdn|eid|authorization|token|secret|password|passwd|address|sender|recipient|recipients)(\s*[=:]\s*["']?)([^\s,;}\]"']{1,96})(["']?)""",
    )

    // 潜在短信正文类字段（防御第三方库或系统日志意外输出正文）。
    private val smsBodyFieldRegex = Regex(
        """(?i)\b(smsBody|sms_body|messageBody|message_body|rawBody|raw_body)(\s*[=:]\s*)(.+)""",
    )

    // 电话号码型 number= 字段，不误伤普通计数。
    private val phoneNumberFieldRegex = Regex(
        """(?i)\b(number)(\s*[=:]\s*["']?)(\+?[0-9][0-9-]{5,20})(["']?)""",
    )

    // Bearer 凭据。
    private val bearerRegex = Regex("""(?i)\b(Bearer\s+)[A-Za-z0-9._~+/=-]{8,}""")

    // tel: / smsto: / sms: / mmsto: URI 中的号码。
    private val telUriRegex = Regex("""(?i)\b(tel:|sms:|smsto:|mms:|mmsto:)(\+?[0-9][0-9-]{4,20})""")

    // 独立出现的中国大陆手机号（带或不带 +86）。
    private val chinaPhoneRegex = Regex("""(?<![0-9A-Za-z])(?:\+?86[- ]?)?1[3-9]\d{9}(?!\d)""")

    // 独立 32 位 eUICC EID 与 19-20 位 ICCID。
    private val standaloneEidRegex = Regex("""(?<![0-9A-Za-z])(890[0-9]{29})(?!\d)""")
    private val standaloneIccidRegex = Regex("""(?<![0-9A-Za-z])(89[0-9]{17,18})(?!\d)""")

    // 非回环/非全零 IPv4 地址；排除版本号与构建号。
    private val ipv4Regex = Regex(
        """(?<![0-9A-Za-z._-])((?:25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)(?:\.(?:25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)){3})(?![0-9A-Za-z.])""",
    )

    // IPv6 地址，不误伤 HH:mm:ss 时间戳。
    private val ipv6Regex = Regex(
        """(?<![0-9A-Fa-f:])((?:[0-9A-Fa-f]{1,4}:){3,7}[0-9A-Fa-f]{0,4}|(?:[0-9A-Fa-f]{1,4}:){1,6}:[0-9A-Fa-f:]{1,30}|::[0-9A-Fa-f:]{1,30})(?![0-9A-Fa-f:])""",
    )

    private val ignorableValues = setOf("null", "none", "unknown", "unavailable", "<redacted>", "***", "true", "false")
    private val safeIps = setOf("127.0.0.1", "0.0.0.0", "::1", "::")

    fun redactLine(line: String): Result {
        var count = 0
        var current = line

        current = smsBodyFieldRegex.replace(current) { match ->
            count++
            "${match.groupValues[1]}${match.groupValues[2]}<REDACTED_BODY>"
        }

        current = bearerRegex.replace(current) { match ->
            count++
            "${match.groupValues[1]}<REDACTED_TOKEN>"
        }

        current = telUriRegex.replace(current) { match ->
            count++
            "${match.groupValues[1]}<REDACTED_PHONE>"
        }

        current = imsiKeyRegex.replace(current) { match ->
            count++
            "${match.groupValues[1]}${match.groupValues[2]}${match.groupValues[3].take(5)}***${match.groupValues[4]}"
        }

        current = iccidKeyRegex.replace(current) { match ->
            count++
            "${match.groupValues[1]}${match.groupValues[2]}${match.groupValues[3].take(6)}***${match.groupValues[4]}"
        }

        current = sensitiveKeyValueRegex.replace(current) { match ->
            val value = match.groupValues[3]
            if (isAlreadySafeOrRedacted(value)) {
                match.value
            } else {
                count++
                "${match.groupValues[1]}${match.groupValues[2]}<REDACTED>${match.groupValues[4]}"
            }
        }

        current = phoneNumberFieldRegex.replace(current) { match ->
            count++
            "${match.groupValues[1]}${match.groupValues[2]}<REDACTED>${match.groupValues[4]}"
        }

        current = standaloneEidRegex.replace(current) {
            count++
            "<REDACTED_EID>"
        }

        current = standaloneIccidRegex.replace(current) { match ->
            count++
            "${match.groupValues[1].take(6)}***"
        }

        current = chinaPhoneRegex.replace(current) {
            count++
            "<REDACTED_PHONE>"
        }

        current = ipv4Regex.replace(current) { match ->
            val ip = match.groupValues[1]
            if (ip in safeIps) match.value else {
                count++
                "<REDACTED_IP>"
            }
        }

        current = ipv6Regex.replace(current) { match ->
            val ip = match.groupValues[1]
            if (ip.lowercase() in safeIps || ip.all { it == ':' }) match.value else {
                count++
                "<REDACTED_IP>"
            }
        }

        return Result(current, count)
    }

    fun redactText(text: String): String =
        text.lineSequence().joinToString("\n") { redactLine(it).text }

    private fun isAlreadySafeOrRedacted(value: String): Boolean {
        val lower = value.lowercase()
        return lower in ignorableValues ||
            lower.startsWith("<redacted") ||
            lower.startsWith("[*") ||
            lower.contains("***")
    }

    fun redactStream(
        input: Reader,
        output: Writer,
        maxOutputBytes: Int = 2 * 1024 * 1024,
    ): StreamStats {
        val reader = input as? BufferedReader ?: BufferedReader(input)
        var bytesWritten = 0
        var totalReplacements = 0
        var truncated = false
        var firstLine = true

        while (true) {
            val rawLine = reader.readLine() ?: break
            val redacted = redactLine(rawLine)
            val piece = if (firstLine) redacted.text else "\n${redacted.text}"
            val pieceBytes = piece.toByteArray(Charsets.UTF_8).size
            if (bytesWritten + pieceBytes > maxOutputBytes) {
                truncated = true
                break
            }
            output.write(piece)
            bytesWritten += pieceBytes
            totalReplacements += redacted.replacements
            firstLine = false
        }

        if (truncated) {
            output.write(TRUNCATED_MARKER)
            bytesWritten += TRUNCATED_MARKER.toByteArray(Charsets.UTF_8).size
        }
        output.flush()
        return StreamStats(bytesWritten, totalReplacements, truncated)
    }
}
