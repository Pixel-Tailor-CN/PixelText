package vip.mystery0.pixel.text.data.theme

import com.squareup.moshi.Moshi
import vip.mystery0.pixel.text.domain.theme.ThemeColorReferenceAdapter
import vip.mystery0.pixel.text.domain.theme.ThemeImageReferenceAdapter

/**
 * 产品与测试共用的真实 Moshi 配置，包含颜色与图片字段级适配器。
 * 不在持久化层另建简化序列化路径。
 */
internal fun createThemeMoshi(): Moshi = Moshi.Builder()
    .add(ThemeColorReferenceAdapter.FACTORY)
    .add(ThemeImageReferenceAdapter.FACTORY)
    .build()
