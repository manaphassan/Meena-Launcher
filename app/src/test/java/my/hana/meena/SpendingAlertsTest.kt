package my.hana.meena

import my.hana.meena.data.system.ParsedPayment
import my.hana.meena.data.system.parseIncomingAlert
import my.hana.meena.data.system.parseSpendingAlert
import my.hana.meena.data.system.suspiciousMerchant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpendingAlertsTest {
    @Test fun acceptsConfirmedOutgoingPayments() {
        assertEquals(ParsedPayment(25.4, "Village Park Restaurant"),
            parseSpendingAlert("", "You paid RM 25.40 at Village Park Restaurant.", "MYR"))
        assertEquals(ParsedPayment(6000.0, "Win Cafe"),
            parseSpendingAlert("Payment successful", "You paid RM6,000.00 at Win Cafe", "MYR"))
        assertEquals(ParsedPayment(1205.25, "Cafe"),
            parseSpendingAlert("Payment successful", "USD 1,205.25 at Cafe", "usd"))
        assertEquals(ParsedPayment(5.0, "Cafe @ Mall"), parseSpendingAlert("", "You paid RM5 at Cafe @ Mall", "MYR"))
        assertEquals(ParsedPayment(12.0, null), parseSpendingAlert("", "Your account was debited £12", "GBP"))
    }

    @Test fun acceptsMalayPaymentsAndDebits() {
        assertEquals(ParsedPayment(10.5, "Kedai Ali"),
            parseSpendingAlert("", "Anda telah membayar RM10.50 kepada Kedai Ali", "MYR"))
        assertEquals(ParsedPayment(8.0, "Win Cafe"),
            parseSpendingAlert("Pembayaran berjaya", "RM8 di Win Cafe", "MYR"))
        assertEquals(ParsedPayment(15.0, null),
            parseSpendingAlert("", "Akaun anda telah didebitkan sebanyak MYR15", "MYR"))
    }

    @Test fun walletDebitIsOutgoingOnlyAndDoesNotCaptureFreeFormReasons() {
        val debit = "Your account has been debited RM100.00 for TNG eWallet"
        assertEquals(ParsedPayment(100.0, "TNG eWallet"), parseSpendingAlert("", debit, "MYR"))
        assertNull(parseIncomingAlert("", debit, "MYR"))
        assertEquals(ParsedPayment(100.0, "TNG eWallet reload"),
            parseSpendingAlert("", "$debit reload.", "MYR"))
        assertEquals(ParsedPayment(10.0, null), parseSpendingAlert("", "Debited RM10 for Ali", "MYR"))
    }

    @Test fun confirmedCreditsTransfersAndReloadsReturnOnlyTheAmount() {
        for ((title, body) in listOf(
            "" to "Your account has been credited RM100.00",
            "" to "MYR 100 has been credited to your account",
            "DuitNow" to "You have received RM100 from Ali",
            "Transfer received" to "RM100 from Ali",
            "DuitNow" to "Received RM100 from Ali",
            "" to "Pindahan sebanyak RM100 telah diterima",
            "" to "Akaun anda telah dikreditkan sebanyak RM100",
            "" to "Anda telah menerima RM100 daripada Ali",
            "Pindahan diterima" to "RM100",
            "TNG eWallet" to "Reload successful: RM100",
            "" to "Wallet top-up of RM100 was successful",
            "Tambah nilai berjaya" to "RM100"
        )) {
            assertEquals(body, 100.0, parseIncomingAlert(title, body, "MYR"))
            assertNull(body, parseSpendingAlert(title, body, "MYR"))
        }
    }

    @Test fun rejectsMixedDirectionsAndUnconfirmedOrUnrelatedReceipts() {
        for (body in listOf(
            "Ali received RM10", "Merchant received RM10", "Ali telah menerima RM10",
            "You received RM10 off", "You received RM10 voucher", "You received RM10. Transfer to Ali successful",
            "RM10", "Incoming transfer RM10", "Transfer successful RM10", "Reload RM10",
            "You received a receipt for RM10", "You received RM10 cashback", "Refund credited RM10",
            "You received RM10 request", "RM10 will be credited", "Reload successful RM10 pending",
            "Permintaan RM10 diterima", "Tambah nilai RM10 gagal", "Bayaran balik RM10 diterima",
            "You paid RM10 and received", "Debited RM10 and credited", "You sent and received RM10",
            "Anda telah membayar dan menerima RM10", "Debited RM10. Reload successful"
        )) {
            assertNull(body, parseIncomingAlert("", body, "MYR"))
            assertNull(body, parseSpendingAlert("", body, "MYR"))
        }
        assertNull(parseIncomingAlert("Payment successful", "You received RM10", "MYR"))
        assertNull(parseSpendingAlert("Reload successful", "You paid RM10", "MYR"))
    }

    @Test fun promotionsOverridePaymentEvidence() {
        for (body in listOf(
            "Anda telah membayar RM10 kepada ganjaran", "You paid RM5 to win! T&C apply",
            "Menangi sehingga RM6,000", "Spend RM20 for a chance to win", "Win RM20 today", "Win RM 20", "Spend RM20 and win prizes", "Earn RM10 today",
            "Dapatkan pulangan tunai RM10", "Promosi RM9", "RM12 terma dan syarat dikenakan",
            "Get RM10 cashback", "RM20 voucher", "You paid RM10 at Cafe. Claim your reward"
        )) assertNull(body, parseSpendingAlert("Payment successful", body, "MYR"))
        assertNull(parseSpendingAlert("Win big!", "You paid RM5 at Cafe", "MYR"))
    }

    @Test fun rejectsNonPaymentsEvenUnderSuccessTitle() {
        for (body in listOf(
            "Balance", "Received", "Refund", "Payment failed", "Payment pending", "Payment reversed",
            "Payment request", "Your daily transfer limit is", "Available credit:", "You can spend up to",
            "Incoming transfer", "Payment declined", "Payment from Ali", "Not successful", "OTP",
            "Pembayaran gagal", "Tidak berjaya", "Bayaran ditolak", "Transaksi dibatalkan",
            "Bayaran balik", "Pembayaran balik", "Wang dikreditkan", "Transaksi tertangguh", "Anda menerima", "Wang diterima", "Dikreditkan", "Pindahan masuk",
            "Baki akaun", "Had harian", "Permintaan bayaran", "Menunggu kelulusan", "Belum berjaya"
        )) assertNull(body, parseSpendingAlert("Payment successful", "$body RM6,000.00", "MYR"))
        assertNull(parseSpendingAlert("Payment", "RM50 at Cafe", "MYR"))
    }

    @Test fun requiresOnePositiveUnambiguousAmountInConfiguredCurrency() {
        for (amount in listOf("USD 40", "RM10.123", "RM1,2", "RM0", "RM-1", "RM2 and USD3",
            "RM2 and RM3", "RM5 and $4", "RM5 and ¥4", "RM" + "9".repeat(400))) {
            assertNull(amount, parseSpendingAlert("", "You paid $amount at Cafe", "MYR"))
            assertNull(amount, parseIncomingAlert("", "You received $amount", "MYR"))
        }
    }

    @Test fun flagsSuspectHistoricalLabelsWithoutTreatingNamesAsOffers() {
        for (label in listOf(" ", " Card Transaction ", "your payment method", "RM6,000.00", "12.50",
            "USD 45", "kepada ganjaran", "win! t&c apply", "menangi sehingga RM6,000", "cashback")) {
            assertTrue(label, suspiciousMerchant(label))
        }
        for (name in listOf("Win Cafe", "Darwin Books", "7-Eleven", "Village Park Restaurant")) {
            assertFalse(name, suspiciousMerchant(name))
        }
    }
}
