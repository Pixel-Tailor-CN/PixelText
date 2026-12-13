package vip.mystery0.pixel.text.data.theme

import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonReader
import okio.Buffer

private const val MAX_JSON_DEPTH = 64

/**
 * 解析 JSON 对象并保留整数的原始 Long 精度。
 *
 * Moshi 的 `Map<String, Any?>` 适配器默认把数字读成 Double，2^53+1 会丢精度。
 * 本解析器把可放进 Long 的整数读成 Long；非整数仍读 Double，供严格结构校验拒绝。
 * 同时拒绝重复键与过深嵌套，避免备份/索引载荷静默覆盖或栈溢出。
 */
internal fun parseJsonValuePreservingLongs(json: String): Any? {
    val reader = JsonReader.of(Buffer().writeUtf8(json))
    val value = readJsonValue(reader, 0)
    if (reader.peek() != JsonReader.Token.END_DOCUMENT) {
        throw JsonDataException("trailing json tokens")
    }
    return value
}

internal fun parseJsonObjectPreservingLongs(json: String): Map<String, Any?> {
    val value = parseJsonValuePreservingLongs(json) as? Map<*, *>
        ?: throw JsonDataException("json root is not an object")
    return value.toJsonCompatibleMap()
}

@Suppress("UNCHECKED_CAST")
internal fun Map<*, *>.toJsonCompatibleMap(): Map<String, Any?> {
    val result = LinkedHashMap<String, Any?>(size)
    for ((key, value) in this) {
        if (key !is String) {
            throw JsonDataException("json object key is not a string")
        }
        result[key] = value
    }
    return result
}

private fun readJsonValue(reader: JsonReader, depth: Int): Any? {
    if (depth > MAX_JSON_DEPTH) {
        throw JsonDataException("json nesting too deep")
    }
    return when (reader.peek()) {
        JsonReader.Token.BEGIN_OBJECT -> {
            reader.beginObject()
            val map = LinkedHashMap<String, Any?>()
            while (reader.hasNext()) {
                val name = reader.nextName()
                if (map.containsKey(name)) {
                    throw JsonDataException("duplicate json key")
                }
                map[name] = readJsonValue(reader, depth + 1)
            }
            reader.endObject()
            map
        }
        JsonReader.Token.BEGIN_ARRAY -> {
            reader.beginArray()
            val list = mutableListOf<Any?>()
            while (reader.hasNext()) {
                list += readJsonValue(reader, depth + 1)
            }
            reader.endArray()
            list
        }
        JsonReader.Token.STRING -> reader.nextString()
        JsonReader.Token.NUMBER -> {
            val token = reader.nextString()
            token.toLongOrNull() ?: token.toDoubleOrNull()?.takeIf { it.isFinite() }
            ?: throw JsonDataException("invalid json number")
        }
        JsonReader.Token.BOOLEAN -> reader.nextBoolean()
        JsonReader.Token.NULL -> {
            reader.nextNull<Any?>()
            null
        }
        else -> throw JsonDataException("unexpected json token")
    }
}
