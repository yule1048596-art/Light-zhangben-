package com.example.data

import com.example.data.local.TransactionEntity
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale

enum class BillSource(val label: String, val defaultAccount: String) {
    WECHAT_PAY("微信支付账单", "微信支付"),
    ALIPAY("支付宝账单", "支付宝"),
    QING_LEDGER("轻账本 CSV", "微信支付"),
}

data class ParsedBillItem(
    val id: String,
    val type: TransactionType,
    val amountCents: Long,
    val categoryId: String,
    val note: String,
    val detectedAccountName: String?,
    val toAccountName: String?,
    val occurredAtMillis: Long,
    val yearMonth: String,
    val rawPayMethod: String,
    val isDuplicate: Boolean,
)

data class BillImportPreview(
    val fileName: String,
    val source: BillSource,
    val defaultAccountName: String,
    val items: List<ParsedBillItem>,
    val duplicateCount: Int,
    val skippedNeutralCount: Int,
    val skippedStatusCount: Int,
    val skippedInvalidCount: Int,
) {
    val newItems: List<ParsedBillItem> get() = items.filter { !it.isDuplicate }
    val newExpenseCents: Long get() = newItems.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents }
    val newIncomeCents: Long get() = newItems.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents }
    val totalSkippedNonDuplicate: Int get() = skippedNeutralCount + skippedStatusCount + skippedInvalidCount
}

object BillCsvImporter {
    private val DATE_FORMATS = listOf(
        "yyyy-MM-dd HH:mm:ss", "yyyy/MM/dd HH:mm:ss",
        "yyyy-MM-dd HH:mm", "yyyy/MM/dd HH:mm",
        "yyyy-M-d H:mm:ss", "yyyy/M/d H:mm:ss",
        "yyyy-M-d H:mm", "yyyy/M/d H:mm",
        "yyyy-MM-dd", "yyyy/MM/dd",
    )

    private val SKIP_STATUS_KEYWORDS = listOf(
        "交易关闭", "支付失败", "已撤销", "等待付款", "等待确认",
        "已全额退款", "对方已退还", "退款关闭", "未支付",
        "退款成功", "部分退款", "退款处理中", "已退款",
    )

    fun decodeCsvBytes(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val hasUtf8Bom = bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        if (hasUtf8Bom) return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        val utf8Text = runCatching {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        }.getOrNull()
        if (utf8Text != null && looksDecodedProperly(utf8Text)) return utf8Text
        return runCatching { String(bytes, Charset.forName("GB18030")) }
            .getOrElse { utf8Text ?: String(bytes, Charsets.UTF_8) }
    }

    private fun looksDecodedProperly(text: String): Boolean {
        val sample = text.take(2000)
        if (sample.any { it == '\uFFFD' }) return false
        val anchors = listOf("交易时间", "交易创建时间", "微信支付", "支付宝", "收/支", "金额")
        return anchors.any { sample.contains(it) } || sample.none { it.code > 127 }
    }

    fun parseCsvRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = text.length
        while (i < len) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && text[i + 1] == '"') { cell.append('"'); i += 2; continue }
                    inQuotes = false
                } else {
                    cell.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> if (cell.isEmpty()) inQuotes = true else cell.append(ch)
                    ',' -> { currentRow.add(cleanCell(cell.toString())); cell.clear() }
                    '\r', '\n' -> {
                        if (ch == '\r' && i + 1 < len && text[i + 1] == '\n') i++
                        currentRow.add(cleanCell(cell.toString())); cell.clear()
                        if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    else -> cell.append(ch)
                }
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cleanCell(cell.toString()))
            if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow.toList())
        }
        return rows
    }

    private fun cleanCell(raw: String): String =
        raw.replace("\uFEFF", "").trim { it <= ' ' || it == '\t' || it == '\u3000' }

    fun parse(
        rawBytes: ByteArray,
        fileName: String,
        existingTransactions: List<TransactionEntity>,
        customCategories: List<LedgerCategory>,
        availableAccountNames: List<String>,
    ): BillImportPreview {
        val text = decodeCsvBytes(rawBytes)
        val rows = parseCsvRows(text)
        require(rows.isNotEmpty()) { "账单文件为空" }

        val (headerIndex, source, headerMap) = locateHeader(rows, text.take(1600))
            ?: throw IllegalArgumentException("未识别为微信支付、支付宝或轻账本 CSV 账单格式")

        val existingIds = existingTransactions.mapTo(HashSet()) { it.id }
        val existingFingerprints = existingTransactions.mapTo(HashSet()) {
            fingerprint(it.occurredAtMillis, TransactionType.fromRaw(it.type), it.amountCents, it.accountName, it.note)
        }
        val seenIdsInFile = HashSet<String>()
        val seenFingerprintsInFile = HashSet<String>()
        val parsed = mutableListOf<ParsedBillItem>()
        var duplicateCount = 0
        var skippedNeutral = 0
        var skippedStatus = 0
        var skippedInvalid = 0

        for (rowIdx in (headerIndex + 1) until rows.size) {
            val row = rows[rowIdx]
            if (row.size < 3 || row.firstOrNull()?.startsWith("----") == true) continue
            val col = { names: List<String> ->
                names.firstNotNullOfOrNull { key -> headerMap[key]?.let { row.getOrNull(it) } }.orEmpty()
            }
            val timeRaw = col(listOf("交易时间", "付款时间", "交易创建时间"))
            val amountRaw = col(listOf("金额(元)", "金额（元）", "金额"))
            if ((timeRaw.isEmpty() && amountRaw.isEmpty()) || (timeRaw.contains("共") && timeRaw.contains("笔"))) continue

            val statusRaw = col(listOf("当前状态", "交易状态"))
            if (SKIP_STATUS_KEYWORDS.any { statusRaw.contains(it) }) { skippedStatus++; continue }

            val type = parseDirection(col(listOf("收/支", "收支", "资金状态")))
            if (type == null) { skippedNeutral++; continue }

            val occurredAt = parseTimestamp(timeRaw)
            val isNegativeRefund = type == TransactionType.EXPENSE && amountRaw.trimStart().let {
                it.startsWith("-") || it.startsWith("¥-") || it.startsWith("￥-")
            }
            if (isNegativeRefund) { skippedStatus++; continue }
            val amountCents = parseAmountCents(amountRaw)
            if (occurredAt == null || amountCents == null || amountCents <= 0L) { skippedInvalid++; continue }

            val counterparty = col(listOf("交易对方")).takeUnless { it == "/" }.orEmpty()
            val product = col(listOf("商品", "商品说明", "商品名称")).takeUnless { it == "/" }.orEmpty()
            val rawCat = stripCsvFormulaGuard(source, col(listOf("交易分类", "分类", "交易类型")).takeUnless { it == "/" }.orEmpty())
            val payMethod = stripCsvFormulaGuard(source, col(listOf("支付方式", "收/付款方式", "账户")).takeUnless { it == "/" }.orEmpty())
            val toAccount = stripCsvFormulaGuard(source, col(listOf("转入账户"))).takeIf { it.isNotEmpty() }
            val remark = stripCsvFormulaGuard(source, col(listOf("备注")).takeUnless { it == "/" }.orEmpty())
            val orderId = col(listOf("交易单号", "交易订单号", "交易号", "账单ID")).replace(Regex("\\s+"), "")

            val detectedAccount = resolveAccountName(source, payMethod, availableAccountNames)
            val effectiveAccount = detectedAccount ?: availableAccountNames.firstOrNull { it == source.defaultAccount }
                ?: availableAccountNames.firstOrNull()
                ?: source.defaultAccount
            if (type == TransactionType.TRANSFER && (toAccount == null || toAccount == effectiveAccount)) {
                skippedNeutral++
                continue
            }

            val note = buildNote(source, counterparty, product, remark)
            val stableId = buildStableId(source, orderId, occurredAt, type, amountCents, note)
            val categoryId = matchCategoryId(type, rawCat, "$counterparty $product $remark", customCategories)
            val fp = fingerprint(occurredAt, type, amountCents, effectiveAccount, note)
            val hasExternalOrderId = orderId.isNotEmpty()
            val isDup = if (hasExternalOrderId) {
                stableId in existingIds || stableId in seenIdsInFile
            } else {
                stableId in existingIds || stableId in seenIdsInFile ||
                    fp in existingFingerprints || fp in seenFingerprintsInFile
            }
            seenIdsInFile.add(stableId)
            seenFingerprintsInFile.add(fp)
            if (isDup) duplicateCount++

            parsed.add(
                ParsedBillItem(
                    id = stableId,
                    type = type,
                    amountCents = amountCents,
                    categoryId = categoryId,
                    note = note,
                    detectedAccountName = detectedAccount,
                    toAccountName = if (type == TransactionType.TRANSFER) toAccount else null,
                    occurredAtMillis = occurredAt,
                    yearMonth = LedgerDateUtils.yearMonthFromMillis(occurredAt),
                    rawPayMethod = payMethod,
                    isDuplicate = isDup,
                )
            )
        }

        val defaultAccount = availableAccountNames.firstOrNull { it == source.defaultAccount }
            ?: availableAccountNames.firstOrNull()
            ?: source.defaultAccount

        return BillImportPreview(
            fileName = fileName,
            source = source,
            defaultAccountName = defaultAccount,
            items = parsed.sortedByDescending { it.occurredAtMillis },
            duplicateCount = duplicateCount,
            skippedNeutralCount = skippedNeutral,
            skippedStatusCount = skippedStatus,
            skippedInvalidCount = skippedInvalid,
        )
    }

    private data class HeaderMatch(val rowIndex: Int, val source: BillSource, val indexByCol: Map<String, Int>)

    private fun locateHeader(rows: List<List<String>>, preamble: String): HeaderMatch? {
        for (idx in rows.indices) {
            val row = rows[idx]
            if (row.size < 4) continue
            val map = buildMap<String, Int> {
                row.forEachIndexed { colIdx, raw -> if (raw.isNotEmpty() && raw !in this) put(raw, colIdx) }
            }
            val hasTime = "交易时间" in map || "交易创建时间" in map || "付款时间" in map
            val hasAmount = "金额(元)" in map || "金额（元）" in map || "金额" in map
            val hasDir = "收/支" in map || "收支" in map || "资金状态" in map
            if (!hasTime || !hasAmount || !hasDir) continue

            val source = when {
                "交易时间" in map && "分类" in map && "账户" in map && "转入账户" in map -> BillSource.QING_LEDGER
                "交易分类" in map || "收/付款方式" in map || "交易订单号" in map || "交易创建时间" in map ||
                    preamble.contains("支付宝") -> BillSource.ALIPAY
                "交易类型" in map && "商品" in map && "支付方式" in map ||
                    preamble.contains("微信支付") -> BillSource.WECHAT_PAY
                else -> BillSource.QING_LEDGER
            }
            return HeaderMatch(idx, source, map)
        }
        return null
    }

    private fun parseDirection(raw: String): TransactionType? = when {
        raw.contains("支出") -> TransactionType.EXPENSE
        raw.contains("收入") -> TransactionType.INCOME
        raw.contains("转账") -> TransactionType.TRANSFER
        else -> null
    }

    private fun parseTimestamp(raw: String): Long? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null
        for (pattern in DATE_FORMATS) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(cleaned)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun parseAmountCents(raw: String): Long? {
        val cleaned = raw.replace("¥", "").replace("￥", "").replace(",", "")
            .replace("+", "").replace("-", "").trim()
        return LedgerFormatters.parseYuanToCents(cleaned, allowNegative = false, allowZero = false)
    }

    private fun buildNote(source: BillSource, counterparty: String, product: String, remark: String): String {
        if (source == BillSource.QING_LEDGER) return remark.take(120)
        val parts = mutableListOf<String>()
        if (counterparty.isNotEmpty()) parts.add(counterparty)
        if (product.isNotEmpty() && !product.equals(counterparty, ignoreCase = true) && !counterparty.contains(product)) {
            parts.add(product)
        }
        if (remark.isNotEmpty() && parts.none { it.contains(remark) }) parts.add(remark)
        return parts.joinToString(" ").take(120)
    }

    private fun buildStableId(
        source: BillSource,
        orderId: String,
        occurredAtMillis: Long,
        type: TransactionType,
        amountCents: Long,
        note: String,
    ): String {
        if (source == BillSource.QING_LEDGER && orderId.isNotEmpty()) return orderId.take(80)
        val prefix = when (source) {
            BillSource.WECHAT_PAY -> "wx"
            BillSource.ALIPAY -> "ali"
            BillSource.QING_LEDGER -> "ql"
        }
        if (orderId.isNotEmpty()) return "${prefix}_${orderId.take(64)}"
        val raw = "$prefix|$occurredAtMillis|${type.name}|$amountCents|$note"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        val hex = digest.take(12).joinToString("") { "%02x".format(it) }
        return "${prefix}_$hex"
    }

    private fun stripCsvFormulaGuard(source: BillSource, value: String): String {
        if (source != BillSource.QING_LEDGER) return value
        return if (value.length >= 2 && value[0] == '\'' && value[1] in charArrayOf('=', '+', '-', '@')) {
            value.substring(1)
        } else {
            value
        }
    }

    private fun fingerprint(
        occurredAtMillis: Long,
        type: TransactionType,
        amountCents: Long,
        accountName: String,
        note: String,
    ): String {
        val minuteBucket = occurredAtMillis / 60_000L
        val normalized = note.trim().lowercase()
        return "$minuteBucket|${type.name}|$amountCents|${accountName.trim().lowercase()}|${normalized.hashCode()}"
    }

    private fun resolveAccountName(
        source: BillSource,
        payMethod: String,
        availableAccounts: List<String>,
    ): String? {
        if (payMethod.isEmpty()) return null
        availableAccounts.firstOrNull { it.equals(payMethod, ignoreCase = true) }?.let { return it }
        return when {
            payMethod.contains("信用卡") || payMethod.contains("花呗") ->
                availableAccounts.firstOrNull { it.contains("信用卡") }
            payMethod.contains("储蓄卡") || payMethod.contains("借记卡") || payMethod.contains("银行") ->
                availableAccounts.firstOrNull { it.contains("银行卡") }
            payMethod.contains("零钱") ->
                availableAccounts.firstOrNull { it.contains("微信") }
            payMethod.contains("余额") || payMethod.contains("支付宝") ->
                availableAccounts.firstOrNull { it.contains("支付宝") }
            source == BillSource.QING_LEDGER -> payMethod.take(30)
            else -> null
        }
    }

    fun matchCategoryId(
        type: TransactionType,
        rawCategory: String,
        details: String,
        customCategories: List<LedgerCategory>,
    ): String {
        if (type == TransactionType.TRANSFER) return "transfer"
        val combined = "$rawCategory $details".lowercase()

        // 1. Exact or substring match against user custom categories
        customCategories.firstOrNull { it.type == type && it.name.isNotBlank() && combined.contains(it.name.lowercase()) }
            ?.let { return it.id }

        // 2. Direct built-in category name match (covers QingLedger CSV & Alipay native categories)
        val builtIn = if (type == TransactionType.INCOME) LedgerCatalog.incomeCategories else LedgerCatalog.expenseCategories
        builtIn.firstOrNull { rawCategory.equals(it.name, ignoreCase = true) }?.let { return it.id }

        if (type == TransactionType.INCOME) {
            return when {
                containsAny(combined, "工资", "薪资", "发薪", "薪酬", "代发") -> "salary"
                containsAny(combined, "奖金", "绩效", "年终", "提成", "分红") -> "bonus"
                containsAny(combined, "理财", "利息", "收益", "基金", "股票", "余额宝", "零钱通") -> "investment"
                containsAny(combined, "兼职", "稿费", "外包", "副业", "报酬") -> "part_time"
                containsAny(combined, "红包", "礼金", "转账", "亲友", "退款") -> "gift"
                else -> "other_income"
            }
        }

        // 3. Alipay native category & Chinese daily merchant heuristics (Expense)
        return when {
            containsAny(
                combined,
                "餐饮", "美食", "美团", "饿了么", "麦当劳", "肯德基", "星巴克", "瑞幸", "库迪",
                "喜茶", "霸王茶姬", "蜜雪", "茶百道", "奈雪", "海底捞", "火锅", "烧烤", "外卖",
                "食堂", "快餐", "早餐", "午餐", "晚餐", "奶茶", "咖啡", "甜品", "面包", "烘焙",
                "便利店", "全家", "罗森", "7-11", "超市", "盒马", "山姆", "叮咚", "朴朴", "生鲜", "水果",
            ) -> "food"

            containsAny(
                combined,
                "交通", "出行", "滴滴", "高德", "打车", "曹操", "t3", "哈啰", "青桔", "单车",
                "地铁", "公交", "通卡", "12306", "铁路", "火车", "高铁", "航空", "机票", "南航",
                "国航", "东航", "加油", "石化", "石油", "高速", "etc", "停车", "顺风车",
            ) -> "transport"

            containsAny(
                combined,
                "购物", "日用百货", "服饰", "装扮", "数码", "电器", "美容", "美发", "家居", "家装",
                "淘宝", "天猫", "京东", "拼多多", "抖音商城", "唯品会", "得物", "小米", "apple",
                "华为", "优衣库", "名创优品", "屈臣氏", "丝芙兰", "商城", "百货", "网购",
            ) -> "shopping"

            containsAny(
                combined,
                "住房", "房租", "物业", "水费", "电费", "燃气", "煤气", "宽带", "话费", "充值缴费",
                "通信", "移动", "联通", "电信", "自如", "链家", "贝壳", "暖气", "供暖",
            ) -> "housing"

            containsAny(
                combined,
                "娱乐", "文化休闲", "运动户外", "电影", "猫眼", "淘票票", "网易云", "qq音乐", "腾讯视频",
                "爱奇艺", "优酷", "哔哩哔哩", "b站", "steam", "游戏", "ktv", "剧本杀", "酒店",
                "携程", "飞猪", "去哪儿", "门票", "景点", "旅游",
            ) -> "entertainment"

            containsAny(
                combined,
                "医疗", "健康", "医院", "药房", "药店", "诊所", "体检", "美年", "牙科", "口腔",
                "医保", "门诊", "健身", "瑜伽",
            ) -> "health"

            containsAny(
                combined,
                "学习", "教育", "培训", "学费", "书店", "书籍", "图书", "当当", "微信读书",
                "得到", "极客时间", "考试", "报名费", "文具", "文教",
            ) -> "education"

            else -> "other_expense"
        }
    }

    private fun containsAny(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it) }
}
