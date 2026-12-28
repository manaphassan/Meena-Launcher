package my.hana.meena.data.system

internal data class ParsedPayment(val amount: Double, val merchant: String?)

private val promotion = Regex(
    """\b(?:promos?|promotions?|promosi|offers?|deals?|discounts?|diskaun|vouchers?|baucar|coupons?|kupon|""" +
        """cash\s*back|off|pulangan tunai|rewards?|ganjaran|prizes?|hadiah|contest|peraduan|kempen|tawaran|""" +
        """earn|redeem|tebus|menangi|memenangi|peluang|dapatkan|jimat|up to|sehingga|chance to win|""" +
        """win(?=\s*(?:[!.,]|(?:rm|[a-z]{3})\s*\d|\d|$)| (?:big|up to|cash|a|an)\b)|t\s*&\s*cs?|terms (?:and|&) conditions|terma (?:dan|&) syarat)\b""",
    RegexOption.IGNORE_CASE
)

private val excluded = Regex(
    """\b(?:balance|refund\w*|revers\w*|declin\w*|denied|failed|unsuccessful|processing|awaiting|will be|""" +
        """pending|request\w*|cancel\w*|otp|due|scheduled|reminder|not|attempt\w*|expired|limits?|""" +
        """available credit|credit available|baki|akan|sedang diproses|permohonan|diminta|""" +
        """(?:pem)?bayaran balik|dikembalikan|dipulangkan|gagal|ditolak|dibatalkan|tidak|belum|""" +
        """menunggu|tertangguh|tertunda|dijadualkan|permintaan|peringatan|had|kredit tersedia)\b""",
    RegexOption.IGNORE_CASE
)

private val outgoing = Regex(
    """\b(?:you (?:have )?(?:paid|spent|sent|transferred)|debited|payment (?:successful|completed|made)|""" +
        """successful (?:card )?purchase|purchase successful|paid (?:at|to)|anda (?:telah )?(?:membayar|memindahkan)|""" +
        """didebitkan|(?:pembayaran|bayaran|pembelian) (?:telah )?berjaya)\b""",
    RegexOption.IGNORE_CASE
)

private const val amountPattern =
    """(?<![\p{L}\d])([a-z]{3}|rm|rp|[£€₹₩₱฿₺])\s*([0-9]{1,3}(?:,[0-9]{3})++|[0-9]++)(\.[0-9]{1,2})?(?![\d\p{L}]|[.,]\d)"""
private val money = Regex(amountPattern, RegexOption.IGNORE_CASE)
private const val reload = """(?:reload|top[ -]?up|tambah nilai)"""
private val reloadSuccess = Regex(
    """\b(?:$reload(?: (?:of |sebanyak )?$amountPattern)? (?:was |is |telah )?(?:successful|completed|berjaya)|""" +
        """(?:successful|completed) $reload|(?:successfully reloaded|successfully topped up|berjaya ditambah nilai))\b""",
    RegexOption.IGNORE_CASE
)
private val incomingHint = Regex(
    """\b(?:received|incoming|credited|(?:payment|transfer) from|menerima|diterima|dikreditkan|masuk|daripada)\b""",
    RegexOption.IGNORE_CASE
)
private val outgoingHint = Regex(
    """\b(?:paid|spent|sent|transfer(?:red)? to|withdrawn|charged|membayar|memindahkan|dihantar|dipindahkan ke)\b""",
    RegexOption.IGNORE_CASE
)
private val confirmedReceipt = Regex(
    """(?:^(?:received|menerima)|\b(?:you (?:have )?(?:successfully )?received|anda (?:telah )?menerima|""" +
        """credited|dikreditkan|diterima))(?: (?:with|an amount of|sebanyak|sejumlah))?[: ]+$amountPattern|""" +
        """$amountPattern (?:has been |was |telah )?(?:successfully |berjaya )?(?:credited|received|dikreditkan|diterima)\b|""" +
        """\b(?:transfer received|payment received|pindahan diterima|bayaran diterima)\b""",
    RegexOption.IGNORE_CASE
)


private val currencies = mapOf("RM" to "MYR", "RP" to "IDR", "£" to "GBP", "€" to "EUR",
    "₹" to "INR", "₩" to "KRW", "₱" to "PHP", "฿" to "THB", "₺" to "TRY")
private val merchantPattern = Regex("""\b(?:at|to|di|kepada)\s+([^.,\r\n]+)""", RegexOption.IGNORE_CASE)
private val walletDestination = Regex(
    """\b(?:for|untuk)\s+((?:TNG eWallet|Touch 'n Go eWallet|GrabPay|Boost|ShopeePay)(?: $reload)?|$reload)\.?\s*$""",
    RegexOption.IGNORE_CASE
)
private val whitespace = Regex("""[\s\p{Z}]+""")

internal fun parseSpendingAlert(title: String, text: String, currencyCode: String): ParsedPayment? {
    val message = whitespace.replace("$title $text", " ")
    if (!outgoing.containsMatchIn(message) || incomingHint.containsMatchIn(message)) return null
    if (reloadSuccess.containsMatchIn(message)) return null
    val amount = alertAmount(message, currencyCode) ?: return null
    val merchant = (merchantPattern.find(text) ?: walletDestination.find(text))
        ?.groupValues?.get(1)?.trim()?.take(32)?.ifBlank { null }
    return ParsedPayment(amount, merchant)
}

internal fun parseIncomingAlert(title: String, text: String, currencyCode: String): Double? {
    val body = whitespace.replace(text.trim(), " ")
    val message = whitespace.replace("$title $body".trim(), " ")
    if (outgoing.containsMatchIn(message) || outgoingHint.containsMatchIn(message)) return null
    if (!confirmedReceipt.containsMatchIn(message) && !confirmedReceipt.containsMatchIn(body) &&
        !reloadSuccess.containsMatchIn(message)) return null
    return alertAmount(message, currencyCode)
}

private fun alertAmount(message: String, currencyCode: String): Double? {
    if (promotion.containsMatchIn(message) || excluded.containsMatchIn(message)) return null
    if ('$' in message || '¥' in message) return null
    val match = money.findAll(message).singleOrNull() ?: return null

    val (unit, whole, fraction) = match.destructured
    val code = unit.uppercase()
    if (!currencyCode.equals(currencies[code] ?: code, ignoreCase = true)) return null
    val amount = (whole.replace(",", "") + fraction).toDoubleOrNull() ?: return null
    return amount.takeIf { it.isFinite() && it > 0 }
}

internal fun suspiciousMerchant(merchant: String): Boolean {
    val label = whitespace.replace(merchant.trim(), " ").lowercase()
    return label.none { it.isLetter() } || label == "card transaction" || label == "your payment method" ||
        money.matches(label) || promotion.containsMatchIn(label)
}
