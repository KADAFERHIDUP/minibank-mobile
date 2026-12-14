package io.github.kadaferhidup.minibank.mobile.data

import kotlinx.coroutines.delay
import okhttp3.Headers.Companion.headersOf
import retrofit2.Response
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Bank tiruan di dalam aplikasi untuk **mode demo**: bisa dicoba tanpa akun dan tanpa server.
 * Aturannya sama dengan MiniBank API (PIN, limit, saldo, Luhn, idempotensi), tapi semua data di memori
 * dan hilang saat keluar. Dipakai juga untuk render screenshot layar di test.
 */
class DemoApi(private val latencyMs: Long = 350, now: Instant = Instant.now()) : MiniBankApi {

    private val owner = "Ahmad Umraithi"
    private val limits = Limits.DEFAULT

    private data class Acc(val number: String, var balance: BigDecimal, val opened: Instant)

    private val accounts = mutableListOf(
        Acc(MAIN, BigDecimal("8750000.00"), now.minus(120, ChronoUnit.DAYS)),
        Acc(SAVING, BigDecimal("2500000.00"), now.minus(40, ChronoUnit.DAYS)),
    )

    /** Pihak lain yang bisa dituju saat transfer demo; nama disamarkan seperti cek rekening asli. */
    private val others = mapOf(
        SUSI_CAKE to "Su** Ca**",
        KANTIN to "Ka**** Ka****",
    )

    private val lines = mutableListOf<Pair<String, StatementLine>>() // nomor rekening -> baris mutasi
    private val idempotency = mutableMapOf<String, Transaction>()
    private var seq = 1000

    init {
        // riwayat 60 hari terakhir supaya beranda dan mutasi langsung berisi
        fun at(daysAgo: Long, hour: Int) = ZonedDateTime.ofInstant(now, Format.jakarta)
            .minusDays(daysAgo).withHour(hour).withMinute(15).toInstant()
        var bal: BigDecimal
        val history = listOf(
            Triple(58L, "DEPOSIT", BigDecimal("5000000")) to "Setor awal",
            Triple(44L, "OUT", BigDecimal("350000")) to "Kue ulang tahun",
            Triple(31L, "DEPOSIT", BigDecimal("2000000")) to "Setor tunai",
            Triple(20L, "OUT", BigDecimal("85000")) to "Makan siang",
            Triple(12L, "IN", BigDecimal("1500000")) to "Bayar desain spanduk",
            Triple(6L, "OUT", BigDecimal("250000")) to "Bolu pesanan",
            Triple(2L, "IN", BigDecimal("750000")) to "Proyek website",
            Triple(0L, "OUT", BigDecimal("45000")) to "Kopi",
        )
        bal = BigDecimal.ZERO.setScale(2)
        history.forEach { (t, note) ->
            val (days, kind, amount) = t
            val credit = kind != "OUT"
            bal = if (credit) bal + amount else bal - amount
            val (type, cp, cpName) = when (kind) {
                "DEPOSIT" -> Triple("DEPOSIT", "TUNAI", null)
                "IN" -> Triple("TRANSFER", SUSI_CAKE, others[SUSI_CAKE])
                else -> if (note.contains("Kue") || note.contains("Bolu")) Triple("TRANSFER", SUSI_CAKE, others[SUSI_CAKE])
                else Triple("TRANSFER", KANTIN, others[KANTIN])
            }
            lines += MAIN to StatementLine(
                date = at(days, 9 + (days % 9).toInt()).toString(),
                reference = nextRef(),
                type = type,
                direction = if (credit) "CREDIT" else "DEBIT",
                amount = amount.setScale(2),
                balanceAfter = bal,
                counterparty = cp,
                counterpartyName = cpName,
                description = note,
            )
        }
        accounts.first { it.number == MAIN }.balance = bal
        lines += SAVING to StatementLine(
            date = at(40, 10).toString(), reference = nextRef(), type = "DEPOSIT", direction = "CREDIT",
            amount = BigDecimal("2500000.00"), balanceAfter = BigDecimal("2500000.00"), counterparty = "TUNAI",
            description = "Setor awal tabungan",
        )
    }

    private fun nextRef() = "TRXDEMO" + (seq++)

    private suspend fun wait() {
        if (latencyMs > 0) delay(latencyMs)
    }

    private fun reject(code: String, message: String, status: Int = 422): Nothing =
        throw ApiError(code, message, httpStatus = status)

    override suspend fun login(body: LoginRequest): TokenResponse {
        wait(); return TokenResponse(TOKEN)
    }

    override suspend fun register(body: RegisterRequest): RegisterResponse =
        reject("VALIDATION_FAILED", "Mode demo tidak bisa membuat rekening baru. Keluar dari demo untuk mendaftar sungguhan.", 400)

    override suspend fun logout(bearer: String): Response<Unit> = Response.success(Unit)

    override suspend fun limits(): Limits = limits

    override suspend fun me(): Profile {
        wait()
        return Profile("demo", owner, "demo@minibank.app", "081200001234", "CUSTOMER", "2026-08-01T02:00:00Z")
    }

    override suspend fun accounts(): List<Account> {
        wait()
        return accounts.map { Account(it.number, "SAVINGS", "IDR", "ACTIVE", it.balance, it.opened.toString()) }
    }

    override suspend fun openAccount(): Account {
        wait()
        if (accounts.size >= limits.maxAccountsPerUser) {
            reject("ACCOUNT_LIMIT_REACHED", "Maksimal ${limits.maxAccountsPerUser} rekening per nasabah")
        }
        val acc = Acc(THIRD, BigDecimal("0.00"), Instant.now())
        accounts += acc
        return Account(acc.number, "SAVINGS", "IDR", "ACTIVE", acc.balance, acc.opened.toString())
    }

    override suspend fun inquiry(number: String): Inquiry {
        wait()
        if (!Validation.luhnValid(number)) reject("ACCOUNT_NOT_FOUND", "Nomor rekening tidak valid", 404)
        val name = others[number] ?: if (accounts.any { it.number == number }) "Ah*** Um******" else null
        return Inquiry(number, name ?: reject("ACCOUNT_NOT_FOUND", "Rekening tidak ditemukan. Di mode demo coba ${Format.accountNumber(SUSI_CAKE)}", 404))
    }

    override suspend fun statement(number: String, from: String?, to: String?, page: Int, size: Int): Statement {
        wait()
        val acc = accounts.firstOrNull { it.number == number } ?: reject("ACCOUNT_NOT_FOUND", "Rekening tidak ditemukan", 404)
        val start = from?.let(LocalDate::parse)
        val end = to?.let(LocalDate::parse)
        val items = lines.filter { it.first == number }.map { it.second }.filter { line ->
            val day = ZonedDateTime.parse(line.date).withZoneSameInstant(Format.jakarta).toLocalDate()
            (start == null || !day.isBefore(start)) && (end == null || !day.isAfter(end))
        }.sortedByDescending { it.date }
        return Statement(number, acc.balance, 0, size, items.size.toLong(), 1, items.take(size))
    }

    override suspend fun transfer(idempotencyKey: String, body: TransferRequest): Response<Transaction> {
        wait()
        idempotency[idempotencyKey]?.let { return Response.success(it, headersOf("Idempotent-Replayed", "true")) }
        if (body.pin != PIN) reject("INVALID_PIN", "PIN salah. PIN mode demo: $PIN")
        val amount = BigDecimal(body.amount).setScale(2)
        if (amount < limits.minTransfer) reject("INVALID_AMOUNT", "Minimal transfer ${Format.rupiah(limits.minTransfer)}")
        if (amount > limits.maxPerTransaction) reject("LIMIT_EXCEEDED", "Maksimal transfer per transaksi ${Format.rupiah(limits.maxPerTransaction)}")
        if (body.fromAccount == body.toAccount) reject("SAME_ACCOUNT", "Rekening asal dan tujuan tidak boleh sama")
        val from = accounts.firstOrNull { it.number == body.fromAccount } ?: reject("ACCOUNT_NOT_FOUND", "Rekening asal tidak ditemukan", 404)
        if (from.balance < amount) reject("INSUFFICIENT_BALANCE", "Saldo tidak cukup")
        val own = accounts.firstOrNull { it.number == body.toAccount }
        if (own == null && body.toAccount !in others) reject("DESTINATION_INVALID", "Rekening tujuan tidak dapat menerima dana")

        val now = Instant.now().toString()
        val ref = nextRef()
        from.balance -= amount
        lines += from.number to StatementLine(
            now, ref, "TRANSFER", "DEBIT", amount, from.balance, body.toAccount,
            others[body.toAccount] ?: "Ah*** Um******", body.description,
        )
        own?.let {
            it.balance += amount
            lines += it.number to StatementLine(now, ref, "TRANSFER", "CREDIT", amount, it.balance, from.number, "Ah*** Um******", body.description)
        }
        val tx = Transaction(ref, "TRANSFER", "COMPLETED", amount, body.description, from.number, body.toAccount, now)
        idempotency[idempotencyKey] = tx
        return Response.success(tx, headersOf("Idempotent-Replayed", "false"))
    }

    companion object {
        const val TOKEN = "demo-token"
        const val PIN = "246810"
        const val MAIN = "1020261200"
        const val SAVING = "1020261218"
        const val THIRD = "1077889903"
        const val SUSI_CAKE = "1044556676"
        const val KANTIN = "1055667784"
    }
}
