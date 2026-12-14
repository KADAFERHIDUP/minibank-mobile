package io.github.kadaferhidup.minibank.mobile

import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.kadaferhidup.minibank.mobile.ui.MiniBankRoot
import io.github.kadaferhidup.minibank.mobile.ui.theme.MiniBankTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Saldo dan nomor rekening tidak boleh ikut tangkapan layar atau terlihat di daftar aplikasi terakhir.
        // Hanya di versi rilis: di versi debug layar perlu terlihat di mirroring Android Studio dan rekaman demo.
        if (!BuildConfig.DEBUG) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }
        // latar aplikasi selalu terang, jadi ikon status bar dan navigasi dipaksa gelap
        // (kalau tidak, di HP mode gelap ikonnya putih dan hilang di atas latar abu)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        val app = application as MiniBankApp
        setContent {
            MiniBankTheme {
                MiniBankRoot(app.session, app.repository)
            }
        }
    }
}
