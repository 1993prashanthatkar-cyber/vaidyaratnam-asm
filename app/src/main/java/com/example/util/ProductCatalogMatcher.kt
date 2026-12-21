package com.example.util

import com.example.data.model.AyurvedicProduct
import com.example.data.model.EditableScanRow
import com.example.data.model.MatchConfidence
import com.example.data.model.POB_DISCOUNT_PERCENT
import com.example.data.model.PriceListItem
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannedStockStatement
import com.example.data.model.StockComparisonRow
import com.example.data.model.VaidyaratnamCatalog
import kotlin.math.abs

data class MasterCatalogEntry(
    val code: String,
    val name: String,
    val mrp: Double,
    val ptr: Double,
    val sellingPrice: Double,
    val packSize: String = "",
    val fromSavedPriceList: Boolean = false,
    val category: String = ""
)

data class ProductMatchResult(
    val entry: MasterCatalogEntry?,
    val confidence: MatchConfidence
)

object ProductCatalogMatcher {

    fun buildEffectiveCatalog(latestPriceList: ScannedPriceList?): List<MasterCatalogEntry> {
        val merged = linkedMapOf<String, MasterCatalogEntry>()

        // Seed with built-in Vaidyaratnam Product Master
        VaidyaratnamCatalog.products.forEach { prod ->
            val defaultPtr = prod.mrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
            merged[normalizeCode(prod.code)] = MasterCatalogEntry(
                code = prod.code,
                name = prod.name,
                mrp = prod.mrp,
                ptr = defaultPtr,
                sellingPrice = defaultPtr,
                fromSavedPriceList = false,
                category = prod.category
            )
        }

        // Overlay or append entries from latest approved ScannedPriceList using Product Code primarily
        latestPriceList?.items.orEmpty().forEach { item ->
            val rawPrimaryCode = item.productCode.ifBlank { item.matchedProductCode }
            val key = normalizeCode(rawPrimaryCode).ifBlank {
                "PL-${normalizeName(item.productName).take(12)}-${normalizeCode(item.packSize)}"
            }
            val displayCode = rawPrimaryCode.ifBlank { key }
            val existing = merged[key]
            val resolvedMrp = if (item.mrp > 0.0) item.mrp else (existing?.mrp ?: 0.0)
            val resolvedPtr = when {
                item.ptr > 0.0 -> item.ptr
                existing != null && existing.ptr > 0.0 -> existing.ptr
                else -> resolvedMrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
            }
            val resolvedSelling = when {
                item.sellingPrice > 0.0 -> item.sellingPrice
                else -> resolvedPtr
            }
            val resolvedName = item.productName.ifBlank {
                item.matchedProductName.ifBlank { existing?.name.orEmpty() }
            }
            merged[key] = MasterCatalogEntry(
                code = existing?.code ?: displayCode,
                name = resolvedName,
                mrp = resolvedMrp,
                ptr = resolvedPtr,
                sellingPrice = resolvedSelling,
                packSize = item.packSize.ifBlank { existing?.packSize.orEmpty() },
                fromSavedPriceList = true,
                category = item.category.ifBlank { existing?.category.orEmpty() }
            )
        }

        return merged.values.toList()
    }

    fun matchProduct(
        extractedCode: String,
        extractedName: String,
        latestPriceList: ScannedPriceList? = null
    ): ProductMatchResult {
        val catalog = buildEffectiveCatalog(latestPriceList)
        return matchAgainstCatalog(extractedCode, extractedName, catalog)
    }

    fun matchAgainstCatalog(
        extractedCode: String,
        extractedName: String,
        catalog: List<MasterCatalogEntry>
    ): ProductMatchResult {
        val cleanCode = normalizeCode(extractedCode)
        val cleanName = normalizeName(extractedName)

        if (cleanCode.isNotEmpty()) {
            catalog.firstOrNull { normalizeCode(it.code) == cleanCode }?.let { exactByCode ->
                return ProductMatchResult(exactByCode, MatchConfidence.HIGH)
            }
        }

        if (cleanName.isNotEmpty()) {
            catalog.firstOrNull { normalizeName(it.name) == cleanName }?.let { exactByName ->
                return ProductMatchResult(exactByName, MatchConfidence.HIGH)
            }

            // Token + substring similarity scoring
            var bestEntry: MasterCatalogEntry? = null
            var bestScore = 0.0

            val extractedTokens = cleanName.split(" ").filter { it.length >= 2 }.toSet()
            for (candidate in catalog) {
                val candNorm = normalizeName(candidate.name)
                val candTokens = candNorm.split(" ").filter { it.length >= 2 }.toSet()

                val overlap = if (extractedTokens.isNotEmpty() && candTokens.isNotEmpty()) {
                    val inter = extractedTokens.intersect(candTokens).size.toDouble()
                    val union = extractedTokens.union(candTokens).size.toDouble()
                    inter / union
                } else 0.0

                val prefixOrContains = when {
                    candNorm.contains(cleanName) || cleanName.contains(candNorm) -> 0.88
                    else -> 0.0
                }

                val editSim = 1.0 - (levenshtein(cleanName, candNorm).toDouble() / maxOf(cleanName.length, candNorm.length, 1))
                val score = maxOf(prefixOrContains, (overlap * 0.65) + (editSim * 0.35), editSim)

                if (score > bestScore) {
                    bestScore = score
                    bestEntry = candidate
                }
            }

            return when {
                bestEntry != null && bestScore >= 0.72 -> ProductMatchResult(bestEntry, MatchConfidence.HIGH)
                bestEntry != null && bestScore >= 0.48 -> ProductMatchResult(bestEntry, MatchConfidence.MEDIUM)
                bestEntry != null && bestScore >= 0.32 -> ProductMatchResult(bestEntry, MatchConfidence.LOW)
                else -> ProductMatchResult(null, MatchConfidence.UNMATCHED)
            }
        }

        return ProductMatchResult(null, MatchConfidence.UNMATCHED)
    }

    /**
     * Product-Code-first matcher used for Price Lists so two distinct product codes with similar names
     * (or different pack sizes) are NEVER falsely merged or overwritten onto a different SKU.
     */
    fun matchProductByCodePrimary(
        extractedCode: String,
        extractedName: String,
        catalog: List<MasterCatalogEntry>
    ): ProductMatchResult {
        val cleanCode = normalizeCode(extractedCode)
        val cleanName = normalizeName(extractedName)

        if (cleanCode.isNotEmpty()) {
            val exactByCode = catalog.firstOrNull { normalizeCode(it.code) == cleanCode }
            return if (exactByCode != null) {
                ProductMatchResult(exactByCode, MatchConfidence.HIGH)
            } else {
                // Distinct printed Product Code that is not in seed master stays distinct (UNMATCHED), not merged by name similarity!
                ProductMatchResult(null, MatchConfidence.UNMATCHED)
            }
        }

        if (cleanName.isNotEmpty()) {
            val exactFullName = catalog.firstOrNull {
                normalizeNameWithPack(it.name) == normalizeNameWithPack(extractedName)
            }
            if (exactFullName != null) {
                return ProductMatchResult(exactFullName, MatchConfidence.HIGH)
            }
            val exactBaseName = catalog.filter { normalizeName(it.name) == cleanName }
            if (exactBaseName.size == 1) {
                return ProductMatchResult(exactBaseName.single(), MatchConfidence.MEDIUM)
            }
        }

        return ProductMatchResult(null, MatchConfidence.UNMATCHED)
    }

    fun enrichRowWithCatalog(
        row: EditableScanRow,
        latestPriceList: ScannedPriceList?,
        overrideProduct: AyurvedicProduct? = null,
        section: com.example.data.model.ScannerSection = com.example.data.model.ScannerSection.STOCK_STATEMENT
    ): EditableScanRow {
        val catalog = buildEffectiveCatalog(latestPriceList)
        val match = if (overrideProduct != null) {
            val entry = catalog.firstOrNull { normalizeCode(it.code) == normalizeCode(overrideProduct.code) }
                ?: MasterCatalogEntry(
                    code = overrideProduct.code,
                    name = overrideProduct.name,
                    mrp = overrideProduct.mrp,
                    ptr = overrideProduct.mrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0),
                    sellingPrice = overrideProduct.mrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0),
                    category = overrideProduct.category
                )
            ProductMatchResult(entry, MatchConfidence.HIGH)
        } else if (section == com.example.data.model.ScannerSection.PRICE_LIST) {
            matchProductByCodePrimary(row.productCode, row.productName, catalog)
        } else {
            matchAgainstCatalog(row.productCode, row.productName, catalog)
        }

        val entry = match.entry
        if (section == com.example.data.model.ScannerSection.PRICE_LIST && overrideProduct == null) {
            val resolvedCategory = row.category.ifBlank { entry?.category.orEmpty() }
            val updatedUncertainFields = buildPriceListUncertainFields(
                existingFlags = row.uncertainFields,
                productCode = row.productCode,
                productName = row.productName,
                category = resolvedCategory,
                mrp = row.mrp,
                ptr = row.ptr
            )
            return row.copy(
                category = resolvedCategory,
                matchedProductCode = entry?.code.orEmpty(),
                matchedProductName = entry?.name.orEmpty(),
                matchConfidence = match.confidence,
                uncertainFields = updatedUncertainFields,
                uncertaintyReason = buildPriceListNote(row.uncertaintyReason, row.productCode, row.productName, row.mrp, row.ptr)
            )
        }

        val resolvedMrp = if (row.mrp > 0.0) row.mrp else (entry?.mrp ?: 0.0)
        val resolvedPtr = when {
            row.ptr > 0.0 -> row.ptr
            entry != null && entry.ptr > 0.0 -> entry.ptr
            resolvedMrp > 0.0 -> resolvedMrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
            else -> 0.0
        }
        val resolvedSelling = if (row.sellingPrice > 0.0) row.sellingPrice else (entry?.sellingPrice ?: resolvedPtr)

        val reason = when {
            row.productName.isBlank() && overrideProduct == null -> "Missing product name"
            match.confidence == MatchConfidence.UNMATCHED -> "Not found in product master — verify before saving"
            match.confidence == MatchConfidence.LOW -> "Low match confidence — verify product mapping"
            row.mrp > 0.0 && entry != null && abs(row.mrp - entry.mrp) > entry.mrp * 0.25 ->
                "MRP differs significantly from catalog (₹${entry.mrp})"
            else -> row.uncertaintyReason
        }

        return row.copy(
            productCode = if (overrideProduct != null) overrideProduct.code else row.productCode.ifBlank { entry?.code.orEmpty() },
            productName = if (overrideProduct != null) overrideProduct.name else row.productName.ifBlank { entry?.name.orEmpty() },
            category = if (overrideProduct != null) overrideProduct.category else row.category.ifBlank { entry?.category.orEmpty() },
            matchedProductCode = entry?.code.orEmpty(),
            matchedProductName = entry?.name.orEmpty(),
            mrp = resolvedMrp,
            ptr = resolvedPtr,
            sellingPrice = resolvedSelling,
            matchConfidence = match.confidence,
            uncertaintyReason = reason,
            uncertainFields = if (overrideProduct != null) emptySet() else row.uncertainFields,
            isConfirmedByUser = if (overrideProduct != null) true else row.isConfirmedByUser
        )
    }

    fun compareStockStatements(
        older: ScannedStockStatement,
        newer: ScannedStockStatement
    ): List<StockComparisonRow> {
        fun keyFor(code: String, name: String): String =
            normalizeCode(code).ifBlank { normalizeName(name) }

        val mapBefore = older.items.associateBy { keyFor(it.matchedProductCode.ifBlank { it.productCode }, it.matchedProductName.ifBlank { it.productName }) }
        val mapAfter = newer.items.associateBy { keyFor(it.matchedProductCode.ifBlank { it.productCode }, it.matchedProductName.ifBlank { it.productName }) }

        val allKeys = (mapBefore.keys + mapAfter.keys).distinct()
        return allKeys.map { key ->
            val beforeItem = mapBefore[key]
            val afterItem = mapAfter[key]
            val code = afterItem?.matchedProductCode?.ifBlank { afterItem.productCode }
                ?: beforeItem?.matchedProductCode?.ifBlank { beforeItem.productCode }
                ?: ""
            val name = afterItem?.matchedProductName?.ifBlank { afterItem.productName }
                ?: beforeItem?.matchedProductName?.ifBlank { beforeItem.productName }
                ?: key
            StockComparisonRow(
                productKey = key,
                productCode = code,
                productName = name,
                stockBefore = beforeItem?.availableStock ?: 0L,
                stockAfter = afterItem?.availableStock ?: 0L,
                valueBefore = beforeItem?.stockValue ?: 0.0,
                valueAfter = afterItem?.stockValue ?: 0.0
            )
        }.sortedByDescending { abs(it.deltaStock) }
    }

    data class MergedRowsResult<T>(
        val rows: List<T>,
        val duplicatesMergedCount: Int
    )

    fun canonicalProductKey(
        productCode: String,
        productName: String,
        latestPriceList: ScannedPriceList? = null
    ): String {
        val match = matchProduct(productCode, productName, latestPriceList)
        val matchedCode = match.entry?.code.orEmpty()
        if (matchedCode.isNotBlank() &&
            (match.confidence == MatchConfidence.HIGH || match.confidence == MatchConfidence.MEDIUM)
        ) {
            return normalizeCode(matchedCode)
        }
        val cleanCode = normalizeCode(productCode)
        val cleanName = normalizeName(productName)
        return when {
            cleanCode.isNotBlank() -> cleanCode
            cleanName.isNotBlank() -> cleanName
            else -> ""
        }
    }

    private fun confidenceRank(confidence: MatchConfidence): Int = when (confidence) {
        MatchConfidence.HIGH -> 3
        MatchConfidence.MEDIUM -> 2
        MatchConfidence.LOW -> 1
        MatchConfidence.UNMATCHED -> 0
    }

    fun mergeAndDeduplicateScanRows(
        existingRows: List<EditableScanRow>,
        incomingRows: List<EditableScanRow>,
        section: com.example.data.model.ScannerSection,
        latestPriceList: ScannedPriceList?
    ): MergedRowsResult<EditableScanRow> {
        val combined = existingRows + incomingRows
        if (combined.isEmpty()) return MergedRowsResult(emptyList(), 0)

        val catalog = buildEffectiveCatalog(latestPriceList)
        val deduped = linkedMapOf<String, EditableScanRow>()
        var duplicatesMerged = 0

        if (section == com.example.data.model.ScannerSection.PRICE_LIST) {
            for (rawRow in combined) {
                val enriched = enrichPriceListRowAgainstCatalog(rawRow, catalog)
                val matchedExistingKey = findExactPriceListDuplicateKey(deduped, enriched)
                if (matchedExistingKey == null) {
                    val uniqueKey = "pl_${enriched.sourcePageNumber}_${deduped.size}_${enriched.rowId}"
                    deduped[uniqueKey] = enriched
                } else {
                    duplicatesMerged++
                    deduped[matchedExistingKey] = mergeTwoPriceListRows(deduped.getValue(matchedExistingKey), enriched)
                }
            }
            return MergedRowsResult(
                rows = deduped.values.toList(),
                duplicatesMergedCount = duplicatesMerged
            )
        }

        for (rawRow in combined) {
            val enriched = enrichRowAgainstCatalog(rawRow, catalog)
            val key = canonicalProductKey(
                productCode = enriched.matchedProductCode.ifBlank { enriched.productCode },
                productName = enriched.matchedProductName.ifBlank { enriched.productName },
                latestPriceList = latestPriceList
            ).ifBlank { "blank_${enriched.rowId}" }

            val prev = deduped[key]
            if (prev == null) {
                deduped[key] = enriched
            } else {
                duplicatesMerged++
                deduped[key] = mergeTwoScanRows(prev, enriched, section)
            }
        }

        return MergedRowsResult(
            rows = deduped.values.toList(),
            duplicatesMergedCount = duplicatesMerged
        )
    }

    /**
     * Price List rows match by Product Code primarily and NEVER invent missing prices or product codes.
     */
    private fun enrichPriceListRowAgainstCatalog(
        row: EditableScanRow,
        catalog: List<MasterCatalogEntry>
    ): EditableScanRow {
        val match = matchProductByCodePrimary(row.productCode, row.productName, catalog)
        val entry = match.entry
        val resolvedCategory = row.category.ifBlank { entry?.category.orEmpty() }
        val resolvedFields = buildPriceListUncertainFields(
            existingFlags = row.uncertainFields,
            productCode = row.productCode,
            productName = row.productName,
            category = resolvedCategory,
            mrp = row.mrp,
            ptr = row.ptr
        )
        return row.copy(
            matchedProductCode = entry?.code.orEmpty(),
            matchedProductName = entry?.name.orEmpty(),
            category = resolvedCategory,
            packSize = row.packSize.ifBlank { entry?.packSize.orEmpty() },
            matchConfidence = if (confidenceRank(match.confidence) >= confidenceRank(row.matchConfidence)) {
                match.confidence
            } else {
                row.matchConfidence
            },
            uncertainFields = resolvedFields,
            uncertaintyReason = buildPriceListNote(row.uncertaintyReason, row.productCode, row.productName, row.mrp, row.ptr)
        )
    }

    /**
     * Requirement #6 & #7: Remove duplicate rows ONLY when Product Code AND product details
     * (normalized product name, pack size, and compatible MRP/PTR) genuinely match.
     * Never merge rows with different product codes or different names/packs.
     */
    private fun findExactPriceListDuplicateKey(
        existing: Map<String, EditableScanRow>,
        candidate: EditableScanRow
    ): String? {
        val candCode = normalizeCode(candidate.productCode)
        val candName = normalizeNameWithPack(candidate.productName)
        val candPack = normalizeCode(candidate.packSize)
        if (candName.isBlank() && candCode.isBlank()) return null

        return existing.entries.firstOrNull { (_, prev) ->
            val prevCode = normalizeCode(prev.productCode)
            val prevName = normalizeNameWithPack(prev.productName)
            val prevPack = normalizeCode(prev.packSize)

            // Both codes must match identically (and neither can be distinct non-empty codes)
            val codeMatches = when {
                candCode.isNotEmpty() && prevCode.isNotEmpty() -> candCode == prevCode
                candCode.isEmpty() && prevCode.isEmpty() -> true
                else -> false
            }
            if (!codeMatches) return@firstOrNull false

            // Product name & pack details must also match.
            // If both carry explicit pack sizes, those pack sizes MUST match (200ml != 450ml != 5000ml).
            // Only fall back to base name match when one side omits the parenthetical pack size AND codes match.
            val nameMatches = when {
                prevName.isNotEmpty() && prevName == candName -> true
                candCode.isNotEmpty() && prevCode == candCode &&
                    normalizeName(prev.productName).isNotEmpty() &&
                    normalizeName(prev.productName) == normalizeName(candidate.productName) &&
                    (com.example.data.model.extractPackSizeLabel(prev.productName, prev.packSize).isBlank() ||
                        com.example.data.model.extractPackSizeLabel(candidate.productName, candidate.packSize).isBlank()) -> true
                else -> false
            }
            val effPrevPack = normalizeCode(com.example.data.model.extractPackSizeLabel(prev.productName, prev.packSize))
            val effCandPack = normalizeCode(com.example.data.model.extractPackSizeLabel(candidate.productName, candidate.packSize))
            val packMatches = effPrevPack.isEmpty() || effCandPack.isEmpty() || effPrevPack == effCandPack
            if (!nameMatches || !packMatches) return@firstOrNull false

            // Check price details compatibility (same MRP/PTR or missing in one row)
            val mrpMatches = prev.mrp <= 0.0 || candidate.mrp <= 0.0 || abs(prev.mrp - candidate.mrp) < 0.01
            val ptrMatches = prev.ptr <= 0.0 || candidate.ptr <= 0.0 || abs(prev.ptr - candidate.ptr) < 0.01
            mrpMatches && ptrMatches
        }?.key
    }

    private fun mergeTwoPriceListRows(
        prev: EditableScanRow,
        next: EditableScanRow
    ): EditableScanRow {
        val resolvedMrp = if (prev.mrp > 0.0) prev.mrp else next.mrp
        val resolvedPtr = if (prev.ptr > 0.0) prev.ptr else next.ptr
        val resolvedSelling = if (prev.sellingPrice > 0.0) prev.sellingPrice else next.sellingPrice
        val resolvedCategory = prev.category.ifBlank { next.category }
        val resolvedPack = prev.packSize.ifBlank { next.packSize }
        val resolvedUncertain = buildPriceListUncertainFields(
            existingFlags = (prev.uncertainFields intersect next.uncertainFields),
            productCode = prev.productCode.ifBlank { next.productCode },
            productName = prev.productName.ifBlank { next.productName },
            category = resolvedCategory,
            mrp = resolvedMrp,
            ptr = resolvedPtr
        )
        return prev.copy(
            productCode = prev.productCode.ifBlank { next.productCode },
            productName = prev.productName.ifBlank { next.productName },
            category = resolvedCategory,
            packSize = resolvedPack,
            mrp = resolvedMrp,
            ptr = resolvedPtr,
            sellingPrice = resolvedSelling,
            uncertainFields = resolvedUncertain,
            uncertaintyReason = buildPriceListNote(
                prev.uncertaintyReason.ifBlank { next.uncertaintyReason },
                prev.productCode.ifBlank { next.productCode },
                prev.productName.ifBlank { next.productName },
                resolvedMrp,
                resolvedPtr
            ),
            isConfirmedByUser = resolvedUncertain.isEmpty() && (prev.isConfirmedByUser || next.isConfirmedByUser)
        )
    }

    private fun enrichRowAgainstCatalog(
        row: EditableScanRow,
        catalog: List<MasterCatalogEntry>
    ): EditableScanRow {
        val match = matchAgainstCatalog(row.productCode, row.productName, catalog)
        val entry = match.entry
        val resolvedMrp = if (row.mrp > 0.0) row.mrp else (entry?.mrp ?: 0.0)
        val resolvedPtr = when {
            row.ptr > 0.0 -> row.ptr
            entry != null && entry.ptr > 0.0 -> entry.ptr
            resolvedMrp > 0.0 -> resolvedMrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
            else -> 0.0
        }
        val resolvedSelling = if (row.sellingPrice > 0.0) row.sellingPrice else (entry?.sellingPrice ?: resolvedPtr)
        return row.copy(
            productCode = row.productCode.ifBlank { entry?.code.orEmpty() },
            productName = row.productName.ifBlank { entry?.name.orEmpty() },
            category = row.category.ifBlank { entry?.category.orEmpty() },
            matchedProductCode = entry?.code.orEmpty(),
            matchedProductName = entry?.name.orEmpty(),
            packSize = row.packSize.ifBlank { entry?.packSize.orEmpty() },
            mrp = resolvedMrp,
            ptr = resolvedPtr,
            sellingPrice = resolvedSelling,
            matchConfidence = if (confidenceRank(match.confidence) >= confidenceRank(row.matchConfidence)) {
                match.confidence
            } else {
                row.matchConfidence
            }
        )
    }

    private fun mergeTwoScanRows(
        prev: EditableScanRow,
        next: EditableScanRow,
        section: com.example.data.model.ScannerSection
    ): EditableScanRow {
        val preferNextMeta = confidenceRank(next.matchConfidence) > confidenceRank(prev.matchConfidence)
        val resolvedConfidence = if (preferNextMeta) next.matchConfidence else prev.matchConfidence
        val resolvedMrp = when {
            prev.mrp > 0.0 && next.mrp > 0.0 -> if (preferNextMeta) next.mrp else prev.mrp
            prev.mrp > 0.0 -> prev.mrp
            else -> next.mrp
        }
        val resolvedPtr = when {
            prev.ptr > 0.0 && next.ptr > 0.0 -> if (preferNextMeta) next.ptr else prev.ptr
            prev.ptr > 0.0 -> prev.ptr
            else -> next.ptr
        }
        val resolvedSelling = when {
            prev.sellingPrice > 0.0 -> prev.sellingPrice
            else -> next.sellingPrice
        }

        val prevBatch = prev.batchNumber.trim()
        val nextBatch = next.batchNumber.trim()
        val distinctBatches = prevBatch.isNotBlank() &&
            nextBatch.isNotBlank() &&
            !prevBatch.equals(nextBatch, ignoreCase = true)

        val mergedQty: Long
        val mergedFreeQty: Long
        val mergedStockValue: Double
        val mergedBatch: String

        when (section) {
            com.example.data.model.ScannerSection.PRICE_LIST -> {
                mergedQty = maxOf(prev.quantity, next.quantity)
                mergedFreeQty = maxOf(prev.freeQuantity, next.freeQuantity)
                mergedStockValue = maxOf(prev.stockValue, next.stockValue)
                mergedBatch = prevBatch.ifBlank { nextBatch }
            }
            com.example.data.model.ScannerSection.STOCK_STATEMENT -> {
                if (distinctBatches) {
                    mergedQty = prev.quantity + next.quantity
                    mergedFreeQty = prev.freeQuantity + next.freeQuantity
                    mergedStockValue = prev.stockValue + next.stockValue
                    mergedBatch = listOf(prevBatch, nextBatch)
                        .flatMap { it.split(",") }
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .joinToString(", ")
                } else {
                    // Same/blank batch across pages -> prevent accidental double-counting from repeated page headers
                    mergedQty = when {
                        prev.quantity == next.quantity -> prev.quantity
                        prev.quantity == 0L -> next.quantity
                        next.quantity == 0L -> prev.quantity
                        else -> maxOf(prev.quantity, next.quantity)
                    }
                    mergedFreeQty = maxOf(prev.freeQuantity, next.freeQuantity)
                    mergedStockValue = if (prev.stockValue > 0.0) prev.stockValue else next.stockValue
                    mergedBatch = prevBatch.ifBlank { nextBatch }
                }
            }
            com.example.data.model.ScannerSection.PRIMARY_ORDER,
            com.example.data.model.ScannerSection.ORDER_IMAGE -> {
                mergedQty = when {
                    prev.quantity == 0L -> next.quantity
                    next.quantity == 0L -> prev.quantity
                    prev.quantity == next.quantity -> prev.quantity
                    else -> prev.quantity + next.quantity
                }
                mergedFreeQty = prev.freeQuantity + next.freeQuantity
                mergedStockValue = if (resolvedPtr > 0.0) mergedQty * resolvedPtr else maxOf(prev.stockValue, next.stockValue)
                mergedBatch = prevBatch.ifBlank { nextBatch }
            }
        }

        val combinedNote = listOf(prev.uncertaintyReason, next.uncertaintyReason)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" • ")

        return prev.copy(
            productCode = prev.productCode.ifBlank { next.productCode },
            productName = prev.productName.ifBlank { next.productName },
            matchedProductCode = prev.matchedProductCode.ifBlank { next.matchedProductCode },
            matchedProductName = prev.matchedProductName.ifBlank { next.matchedProductName },
            packSize = prev.packSize.ifBlank { next.packSize },
            batchNumber = mergedBatch,
            quantity = mergedQty,
            freeQuantity = mergedFreeQty,
            mrp = resolvedMrp,
            ptr = resolvedPtr,
            sellingPrice = resolvedSelling,
            stockValue = mergedStockValue,
            matchConfidence = resolvedConfidence,
            uncertaintyReason = combinedNote,
            isConfirmedByUser = prev.isConfirmedByUser && next.isConfirmedByUser
        )
    }

    fun mergeAndDeduplicatePurchaseBillRows(
        existing: List<com.example.data.ai.PurchaseBillDraftRow>,
        incoming: List<com.example.data.ai.PurchaseBillDraftRow>,
        latestPriceList: ScannedPriceList?
    ): MergedRowsResult<com.example.data.ai.PurchaseBillDraftRow> {
        val combined = existing + incoming
        if (combined.isEmpty()) return MergedRowsResult(emptyList(), 0)
        val deduped = linkedMapOf<String, com.example.data.ai.PurchaseBillDraftRow>()
        var mergedCount = 0

        for (row in combined) {
            val match = matchProduct(row.productCode, row.productName, latestPriceList)
            val entry = match.entry
            val enriched = row.copy(
                productCode = row.productCode.ifBlank { entry?.code.orEmpty() },
                productName = row.productName.ifBlank { entry?.name.orEmpty() },
                matchedProductCode = entry?.code ?: row.matchedProductCode,
                matchedProductName = entry?.name ?: row.matchedProductName,
                packSize = row.packSize.ifBlank { entry?.packSize.orEmpty() },
                unitMrp = if (row.unitMrp > 0.0) row.unitMrp else (entry?.mrp ?: 0.0),
                unitPtr = if (row.unitPtr > 0.0) row.unitPtr else (entry?.ptr ?: 0.0)
            )
            val baseKey = canonicalProductKey(
                enriched.matchedProductCode.ifBlank { enriched.productCode },
                enriched.matchedProductName.ifBlank { enriched.productName },
                latestPriceList
            ).ifBlank { "bill_${enriched.rowId}" }
            val packKey = normalizeCode(
                com.example.data.model.extractPackSizeLabel(enriched.productName, enriched.packSize)
            )
            val batchKey = normalizeCode(enriched.batchNumber)
            val key = listOf(baseKey, packKey, batchKey).joinToString("__")
            val prev = deduped[key]
            if (prev == null) {
                deduped[key] = enriched
            } else {
                mergedCount++
                val identicalQty = prev.purchaseQty == enriched.purchaseQty && prev.freeQty == enriched.freeQty
                val mergedPurchase = if (identicalQty) prev.purchaseQty else (prev.purchaseQty + enriched.purchaseQty)
                val mergedFree = if (identicalQty) prev.freeQty else (prev.freeQty + enriched.freeQty)
                val mergedAmount = if (identicalQty) {
                    maxOf(prev.lineAmount, enriched.lineAmount)
                } else {
                    prev.lineAmount + enriched.lineAmount
                }
                deduped[key] = prev.copy(
                    packSize = prev.packSize.ifBlank { enriched.packSize },
                    batchNumber = prev.batchNumber.ifBlank { enriched.batchNumber },
                    purchaseQty = mergedPurchase,
                    freeQty = mergedFree,
                    unitMrp = if (prev.unitMrp > 0.0) prev.unitMrp else enriched.unitMrp,
                    unitPtr = if (prev.unitPtr > 0.0) prev.unitPtr else enriched.unitPtr,
                    lineAmount = mergedAmount
                )
            }
        }
        return MergedRowsResult(deduped.values.toList(), mergedCount)
    }

    internal fun buildPriceListUncertainFields(
        existingFlags: Set<String>,
        productCode: String,
        productName: String,
        category: String,
        mrp: Double,
        ptr: Double
    ): Set<String> = buildSet {
        existingFlags.forEach { flag ->
            val validStill = when (flag) {
                EditableScanRow.FIELD_PRODUCT_CODE -> productCode.isBlank()
                EditableScanRow.FIELD_PRODUCT_NAME -> productName.isBlank()
                EditableScanRow.FIELD_CATEGORY -> category.isBlank()
                EditableScanRow.FIELD_MRP -> mrp <= 0.0 || (ptr > 0.0 && ptr > mrp)
                EditableScanRow.FIELD_PTR -> ptr <= 0.0 || (mrp > 0.0 && ptr > mrp)
                else -> false
            }
            if (validStill) add(flag)
        }
        if (productCode.isBlank()) add(EditableScanRow.FIELD_PRODUCT_CODE)
        if (productName.isBlank()) add(EditableScanRow.FIELD_PRODUCT_NAME)
        if (mrp <= 0.0) add(EditableScanRow.FIELD_MRP)
        if (ptr <= 0.0) add(EditableScanRow.FIELD_PTR)
        if (mrp > 0.0 && ptr > mrp) {
            add(EditableScanRow.FIELD_MRP)
            add(EditableScanRow.FIELD_PTR)
        }
    }

    internal fun buildPriceListNote(
        ocrNote: String,
        productCode: String,
        productName: String,
        mrp: Double,
        ptr: Double
    ): String {
        val cleanedOcr = ocrNote
            .split("•")
            .map { it.trim() }
            .filter {
                it.isNotBlank() &&
                    !it.equals("Unmatched product in master", ignoreCase = true) &&
                    !it.startsWith("Low confidence", ignoreCase = true) &&
                    !it.startsWith("Missing Product Code", ignoreCase = true) &&
                    !it.startsWith("Missing MRP", ignoreCase = true) &&
                    !it.startsWith("Missing PTR", ignoreCase = true) &&
                    !it.startsWith("PTR exceeds MRP", ignoreCase = true)
            }
        return buildList {
            addAll(cleanedOcr)
            if (productCode.isBlank()) add("Missing Product Code")
            if (productName.isBlank()) add("Missing product name")
            if (mrp <= 0.0) add("Missing MRP")
            if (ptr <= 0.0) add("Missing PTR")
            if (mrp > 0.0 && ptr > mrp) add("PTR exceeds MRP — check column alignment")
        }.distinct().joinToString(" • ")
    }

    fun normalizeCode(raw: String): String =
        raw.uppercase().replace(Regex("[^A-Z0-9]"), "")

    fun normalizeName(raw: String): String =
        raw.lowercase()
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    fun normalizeNameWithPack(raw: String): String =
        raw.lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in a.indices) {
            curr[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                curr[j + 1] = minOf(curr[j] + 1, prev[j + 1] + 1, prev[j] + cost)
            }
            curr.copyInto(prev)
        }
        return prev[b.length]
    }
}
