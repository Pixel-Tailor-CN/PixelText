package vip.mystery0.pixel.text

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import vip.mystery0.pixel.text.data.theme.AndroidThemePackageUriGateway
import vip.mystery0.pixel.text.ui.screen.theme.ThemeImportScreenContent
import vip.mystery0.pixel.text.ui.theme.PixelTextAppTheme
import vip.mystery0.pixel.text.util.AppLocaleManager
import vip.mystery0.pixel.text.viewmodel.ThemeImportViewModel

/**
 * 专用外部 `.pttheme` 文件预览与安装入口（`ACTION_VIEW + content + application/vnd.pixeltext.theme+zip`）。
 * 严格隔离于短信/设置/发送链路，不向任何其他页面转发私有 URI 或外部参数。
 *
 * 旋转重建时沿用存活的 ViewModel 会话；若进程被杀后从最近任务重建，新 ViewModel 尚未开始，
 * `ensureExternalImport` 会仅以安全预过滤与当前仍被授权的 Intent 异步重新校验，不将私有 URI 存入 SavedState。
 */
class ThemePackageImportActivity : ComponentActivity() {
    private val viewModel: ThemeImportViewModel by viewModel()
    private val uriGateway: AndroidThemePackageUriGateway by inject()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapBaseContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        viewModel.ensureExternalImport {
            uriGateway.extractExternalRawInput(intent)
        }

        setContent {
            PixelTextAppTheme {
                ThemeImportScreenContent(
                    viewModel = viewModel,
                    onClose = { finish() },
                    onReselectFile = null,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.startExternalImport(uriGateway.extractExternalRawInput(intent))
    }
}
