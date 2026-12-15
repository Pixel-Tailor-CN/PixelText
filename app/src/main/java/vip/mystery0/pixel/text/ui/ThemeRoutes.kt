package vip.mystery0.pixel.text.ui

import java.util.Base64
import vip.mystery0.pixel.text.domain.theme.ThemeEditorSection
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadState
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorLaunchSpec

internal const val THEME_LIBRARY_ROUTE = "themes"
internal const val THEME_IMPORT_ROUTE = "themes/import"
internal const val THEME_EDITOR_ROUTE = "themes/editor/{source}?id={id}&section={section}&seed={seed}"

// 安装 ID 可能含路径和查询分隔符。使用 URL 安全字符，避免导航层再次解码百分号或加号。
private fun encodeThemeId(id: String): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(id.toByteArray())

private fun decodeThemeId(value: String?): String? {
    if (value.isNullOrEmpty()) return null
    val id = try {
        Base64.getUrlDecoder().decode(value).decodeToString()
    } catch (_: IllegalArgumentException) {
        return null
    }
    return id.takeIf { it.isNotBlank() && encodeThemeId(it) == value }
}

internal fun themeEditorRoute(spec: ThemeEditorLaunchSpec): String = when (spec) {
    is ThemeEditorLaunchSpec.EditInstalled ->
        "themes/editor/edit?id=${encodeThemeId(spec.themeId)}&section=${spec.initialSection.name.lowercase()}"
    is ThemeEditorLaunchSpec.CreateFromExisting ->
        "themes/editor/existing?id=${encodeThemeId(spec.sourceThemeId)}"
    is ThemeEditorLaunchSpec.CreateFromColor ->
        "themes/editor/color" + (spec.initialSeedColor?.let { "?seed=$it" } ?: "")
    // 由新会话的系统选择器接收照片，路由及其恢复状态均不携带照片地址。
    is ThemeEditorLaunchSpec.CreateFromImage -> "themes/editor/image"
}

internal fun themeEditorLaunchSpec(
    source: String?,
    id: String?,
    section: String?,
    seed: String?,
): ThemeEditorLaunchSpec? {
    return when (source) {
        "edit" -> {
            val initial = when (section) {
                null, "shapes_typography" -> ThemeEditorSection.GLOBAL
                else -> ThemeEditorSection.entries.firstOrNull { it.name.lowercase() == section } ?: return null
            }
            ThemeEditorLaunchSpec.EditInstalled(decodeThemeId(id) ?: return null, initial)
        }
        "existing" -> ThemeEditorLaunchSpec.CreateFromExisting(decodeThemeId(id) ?: return null)
        "color" -> ThemeEditorLaunchSpec.CreateFromColor(
            if (seed == null) null else seed.toIntOrNull() ?: return null,
        )
        "image" -> ThemeEditorLaunchSpec.CreateFromImage()
        else -> null
    }
}

internal fun legacyDetailLaunchSpec(
    boundId: String?,
    state: ThemeLibraryLoadState,
): ThemeEditorLaunchSpec.EditInstalled? {
    val id = boundId ?: (state as? ThemeLibraryLoadState.Ready)?.library?.activeThemeId ?: return null
    return ThemeEditorLaunchSpec.EditInstalled(id, ThemeEditorSection.DETAIL)
}
