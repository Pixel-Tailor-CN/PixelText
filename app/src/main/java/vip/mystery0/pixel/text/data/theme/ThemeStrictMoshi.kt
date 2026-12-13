package vip.mystery0.pixel.text.data.theme

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.normalizedOrNull

/**
 * 备份校验专用严格 Moshi：颜色/图片引用遇到非 null、非对象、缺字段或非法值直接失败。
 * 本机索引读取继续使用容错的 [createThemeMoshi]，保留 2A 的局部回退语义。
 */
internal fun createStrictThemeMoshi(): Moshi = Moshi.Builder()
    .add(StrictThemeColorReferenceFactory)
    .add(StrictThemeImageReferenceFactory)
    .build()

private object StrictThemeColorReferenceFactory : JsonAdapter.Factory {
    override fun create(
        type: java.lang.reflect.Type,
        annotations: Set<Annotation>,
        moshi: Moshi,
    ): JsonAdapter<*>? {
        if (annotations.isNotEmpty()) return null
        return if (type == ThemeColorReference::class.java) StrictThemeColorReferenceAdapter else null
    }
}

private object StrictThemeImageReferenceFactory : JsonAdapter.Factory {
    override fun create(
        type: java.lang.reflect.Type,
        annotations: Set<Annotation>,
        moshi: Moshi,
    ): JsonAdapter<*>? {
        if (annotations.isNotEmpty()) return null
        return if (type == ThemeImageReference::class.java) StrictThemeImageReferenceAdapter else null
    }
}

private object StrictThemeColorReferenceAdapter : JsonAdapter<ThemeColorReference>() {
    override fun fromJson(reader: JsonReader): ThemeColorReference? {
        if (reader.peek() == JsonReader.Token.NULL) {
            reader.nextNull<Any?>()
            return null
        }
        if (reader.peek() != JsonReader.Token.BEGIN_OBJECT) {
            throw JsonDataException("invalid color reference")
        }
        reader.beginObject()
        var type: String? = null
        var value: String? = null
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "type" -> {
                    if (type != null) throw JsonDataException("duplicate color type")
                    type = requireString(reader, "color type")
                }
                "value" -> {
                    if (value != null) throw JsonDataException("duplicate color value")
                    value = requireString(reader, "color value")
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        val typeName = type ?: throw JsonDataException("missing color type")
        val colorType = ThemeColorType.entries.firstOrNull { it.name == typeName }
            ?: throw JsonDataException("unknown color type")
        val reference = ThemeColorReference(
            type = colorType,
            value = value ?: throw JsonDataException("missing color value"),
        )
        return reference.normalizedOrNull() ?: throw JsonDataException("invalid color value")
    }

    override fun toJson(writer: JsonWriter, value: ThemeColorReference?) {
        if (value == null) {
            writer.nullValue()
            return
        }
        writer.beginObject()
        writer.name("type").value(value.type.name)
        writer.name("value").value(value.value)
        writer.endObject()
    }
}

private object StrictThemeImageReferenceAdapter : JsonAdapter<ThemeImageReference>() {
    override fun fromJson(reader: JsonReader): ThemeImageReference? {
        if (reader.peek() == JsonReader.Token.NULL) {
            reader.nextNull<Any?>()
            return null
        }
        if (reader.peek() != JsonReader.Token.BEGIN_OBJECT) {
            throw JsonDataException("invalid image reference")
        }
        reader.beginObject()
        var assetId: String? = null
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "assetId" -> {
                    if (assetId != null) throw JsonDataException("duplicate asset id")
                    assetId = requireString(reader, "asset id")
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return ThemeImageReference(
            assetId = assetId ?: throw JsonDataException("missing asset id"),
        ).normalizedOrNull() ?: throw JsonDataException("invalid asset id")
    }

    override fun toJson(writer: JsonWriter, value: ThemeImageReference?) {
        if (value == null) {
            writer.nullValue()
            return
        }
        writer.beginObject()
        writer.name("assetId").value(value.assetId)
        writer.endObject()
    }
}

private fun requireString(reader: JsonReader, label: String): String {
    if (reader.peek() != JsonReader.Token.STRING) {
        throw JsonDataException("invalid $label")
    }
    return reader.nextString()
}
