package io.github.kadaferhidup.minibank.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.kadaferhidup.minibank.mobile.data.BankRepository
import io.github.kadaferhidup.minibank.mobile.data.DemoApi
import io.github.kadaferhidup.minibank.mobile.data.Session
import io.github.kadaferhidup.minibank.mobile.ui.account.AccountScreen
import io.github.kadaferhidup.minibank.mobile.ui.auth.AuthViewModel
import io.github.kadaferhidup.minibank.mobile.ui.auth.LoginScreen
import io.github.kadaferhidup.minibank.mobile.ui.auth.RegisterScreen
import io.github.kadaferhidup.minibank.mobile.ui.home.BankViewModel
import io.github.kadaferhidup.minibank.mobile.ui.statement.StatementScreen
import io.github.kadaferhidup.minibank.mobile.ui.statement.StatementViewModel
import io.github.kadaferhidup.minibank.mobile.ui.theme.MB
import io.github.kadaferhidup.minibank.mobile.ui.theme.MiniBankTheme
import io.github.kadaferhidup.minibank.mobile.ui.transfer.TransferScreen
import io.github.kadaferhidup.minibank.mobile.ui.transfer.TransferViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Render setiap layar dengan data mode demo, untuk memeriksa tampilan (teks terpotong, kotak keluar batas).
 * Gambar disimpan Paparazzi; CI mengunggahnya supaya bisa dilihat tanpa emulator.
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class ScreenshotBase(device: DeviceConfig) {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = device, theme = "android:Theme.Material.Light.NoActionBar", maxPercentDifference = 100.0)

    private lateinit var session: Session
    private lateinit var repo: BankRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        session = Session()
        repo = BankRepository(DemoApi(latencyMs = 0), session)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun shot(name: String, content: @Composable () -> Unit) = paparazzi.snapshot(name) {
        MiniBankTheme { Box(Modifier.fillMaxSize().background(MB.Bg)) { content() } }
    }

    private fun loggedIn(): BankViewModel {
        repo.startDemo(DemoApi(latencyMs = 0))
        return BankViewModel(repo)
    }

    @Test
    fun login() {
        val vm = AuthViewModel(repo)
        shot("01_masuk") { LoginScreen(vm, notice = null, onRegister = {}) }
    }

    @Test
    fun register() {
        val vm = AuthViewModel(repo)
        shot("02_daftar") { RegisterScreen(vm, onBack = {}) }
    }

    @Test
    fun home() {
        repo.startDemo(DemoApi(latencyMs = 0))
        shot("03_beranda") { MiniBankRoot(session, repo) }
    }

    @Test
    fun transferSteps() {
        val bank = loggedIn()
        val vm = TransferViewModel(repo)
        shot("04_transfer_tujuan") { TransferScreen(vm, bank.selected, bank.limits, {}, {}) }
        vm.onToAccount(DemoApi.SUSI_CAKE)
        vm.checkRecipient(bank.selected?.accountNumber)
        vm.onAmount("125000")
        vm.onDescription("Bayar pesanan bolu ulang tahun")
        shot("05_transfer_nominal") { TransferScreen(vm, bank.selected, bank.limits, {}, {}) }
        vm.toConfirm(bank.selected?.balance, bank.limits)
        shot("06_transfer_konfirmasi") { TransferScreen(vm, bank.selected, bank.limits, {}, {}) }
        vm.onPin(DemoApi.PIN)
        vm.send(bank.selected!!.accountNumber) {}
        shot("07_transfer_struk") { TransferScreen(vm, bank.selected, bank.limits, {}, {}) }
    }

    @Test
    fun transferErrors() {
        val bank = loggedIn()
        val vm = TransferViewModel(repo)
        vm.onToAccount("1234567890")
        vm.checkRecipient(bank.selected?.accountNumber)
        shot("08_transfer_salah_nomor") { TransferScreen(vm, bank.selected, bank.limits, {}, {}) }
    }

    @Test
    fun statement() {
        val bank = loggedIn()
        val vm = StatementViewModel(repo)
        bank.selected?.let { vm.load(it.accountNumber) }
        shot("09_mutasi") { StatementScreen(vm, bank.selected, 0) }
    }

    @Test
    fun account() {
        val bank = loggedIn()
        shot("10_akun") { AccountScreen(bank) }
    }
}

class ScreenshotPixel5 : ScreenshotBase(DeviceConfig.PIXEL_5)

/** Layar sempit (360 dp) untuk memeriksa teks dan tombol yang keluar batas. */
class ScreenshotNarrow : ScreenshotBase(DeviceConfig.NEXUS_5)
