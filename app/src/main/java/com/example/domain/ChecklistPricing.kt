package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode

data class ParsedUnitPricing(
    val qty: BigDecimal,
    val unitPrice: BigDecimal
)

data class ChecklistEditPrefill(
    val qtyText: String,
    val unitPriceText: String,
    val legacySavedTotalPaise: Long?,
    val legacyQtyNote: String?
)

object ChecklistPricing {
    private val UNIT_PRICING_REGEX = Regex(
        """^\s*(\d+(?:\.\d+)?)\s*@\s*₹\s*(\d+(?:,\d+)*(?:\.\d+)?)(?:\s+[a-zA-Z./]+)?\s*$"""
    )
    private val PURE_NUMBER_REGEX = Regex("""^\s*(\d+(?:\.\d+)?)\s*$""")
    private val HUNDRED = BigDecimal(100)

    fun parseDecimal(raw: String): BigDecimal? {
        val clean = raw.replace(",", "").trim()
        if (clean.isEmpty()) return null
        return runCatching { BigDecimal(clean) }.getOrNull()
    }

    fun toPaise(amount: BigDecimal): Long {
        if (amount <= BigDecimal.ZERO) return 0L
        return amount
            .multiply(HUNDRED)
            .setScale(0, RoundingMode.HALF_UP)
            .toLong()
            .coerceAtLeast(0L)
    }

    fun paiseToBigDecimal(paise: Long): BigDecimal {
        if (paise <= 0L) return BigDecimal.ZERO
        return BigDecimal.valueOf(paise).divide(HUNDRED, 2, RoundingMode.HALF_UP)
    }

    fun computeTotalPaise(qty: BigDecimal, unitPricePaise: Long): Long {
        if (qty <= BigDecimal.ZERO || unitPricePaise <= 0L) return 0L
        return qty
            .multiply(BigDecimal.valueOf(unitPricePaise))
            .setScale(0, RoundingMode.HALF_UP)
            .toLong()
            .coerceAtLeast(0L)
    }

    fun formatQtyClean(qty: BigDecimal): String {
        val normalized = qty.stripTrailingZeros()
        return if (normalized.compareTo(BigDecimal.ZERO) == 0) "0" else normalized.toPlainString()
    }

    fun formatPricePlain(amount: BigDecimal): String {
        val scaled = amount.setScale(2, RoundingMode.HALF_UP)
        return if (scaled.stripTrailingZeros().scale() <= 0) {
            scaled.setScale(0, RoundingMode.HALF_UP).toPlainString()
        } else {
            scaled.toPlainString()
        }
    }

    fun formatPriceInput(amount: BigDecimal): String {
        if (amount <= BigDecimal.ZERO) return ""
        return formatPricePlain(amount)
    }

    fun encodeUnitPricing(qty: BigDecimal, unitPrice: BigDecimal): String {
        return "${formatQtyClean(qty)} @ ₹${formatPricePlain(unitPrice)}"
    }

    fun parseUnitPricing(quantity: String): ParsedUnitPricing? {
        val match = UNIT_PRICING_REGEX.matchEntire(quantity) ?: return null
        val qty = match.groupValues[1].toBigDecimalOrNull() ?: return null
        val price = match.groupValues[2].replace(",", "").toBigDecimalOrNull() ?: return null
        if (qty <= BigDecimal.ZERO || price < BigDecimal.ZERO) return null
        return ParsedUnitPricing(qty = qty, unitPrice = price)
    }

    fun formatDisplayQuantity(quantity: String): String {
        val parsed = parseUnitPricing(quantity) ?: return quantity
        return "${formatQtyClean(parsed.qty)} × ₹${formatPricePlain(parsed.unitPrice)}"
    }

    fun formatMoneyTotal(paise: Long): String {
        val bd = paiseToBigDecimal(paise)
        return "₹${formatPricePlain(bd)}"
    }

    fun formatPreview(qty: BigDecimal, unitPrice: BigDecimal, totalPaise: Long): String {
        return "${formatQtyClean(qty)} × ₹${formatPricePlain(unitPrice)} = ${formatMoneyTotal(totalPaise)}"
    }

    fun resolveEditPrefill(quantity: String, estimatedCost: Double): ChecklistEditPrefill {
        val parsed = parseUnitPricing(quantity)
        val savedTotalPaise = FinanceEngine.toPaise(estimatedCost)
        if (parsed != null) {
            return ChecklistEditPrefill(
                qtyText = formatQtyClean(parsed.qty),
                unitPriceText = formatPriceInput(parsed.unitPrice),
                legacySavedTotalPaise = null,
                legacyQtyNote = null
            )
        }

        val trimmedQty = quantity.trim()
        val pureNumMatch = PURE_NUMBER_REGEX.matchEntire(trimmedQty)
        val legacyQty = pureNumMatch?.groupValues?.get(1)?.toBigDecimalOrNull()
            ?.takeIf { it > BigDecimal.ZERO }

        return if (legacyQty != null && savedTotalPaise > 0L) {
            val totalBd = paiseToBigDecimal(savedTotalPaise)
            val inferredUnit = totalBd.divide(legacyQty, 2, RoundingMode.HALF_UP)
            ChecklistEditPrefill(
                qtyText = formatQtyClean(legacyQty),
                unitPriceText = formatPriceInput(inferredUnit),
                legacySavedTotalPaise = savedTotalPaise,
                legacyQtyNote = null
            )
        } else {
            ChecklistEditPrefill(
                qtyText = "",
                unitPriceText = if (savedTotalPaise > 0L) formatPriceInput(paiseToBigDecimal(savedTotalPaise)) else "",
                legacySavedTotalPaise = if (savedTotalPaise > 0L) savedTotalPaise else null,
                legacyQtyNote = trimmedQty.takeIf { it.isNotEmpty() && legacyQty == null }
            )
        }
    }
}
