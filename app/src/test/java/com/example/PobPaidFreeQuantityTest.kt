package com.example

import com.example.data.model.PobLineItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PobPaidFreeQuantityTest {

    @Test
    fun paidAndFreeQuantities_areSeparatedForBillingAndCombinedForStock() {
        val item = PobLineItem.calculate(
            productName = "Test Product",
            quantity = 5,
            mrp = 100.0,
            productCode = "TEST-01",
            ptr = 80.0,
            paidQuantity = 5,
            freeQuantity = 1
        )

        assertEquals(5L, item.billedQuantity)
        assertEquals(1L, item.freeQuantity)
        assertEquals(6L, item.quantity)
        assertEquals(6L, item.stockQuantity)
        assertEquals(500.0, item.grossAmount, 0.001)
        assertEquals(100.0, item.discountAmount, 0.001)
        assertEquals(400.0, item.netAmount, 0.001)
    }

    @Test
    fun paidAndFreeQuantities_areSerializedForFirestore() {
        val item = PobLineItem.calculate(
            productName = "Test Product",
            quantity = 5,
            mrp = 100.0,
            paidQuantity = 5,
            freeQuantity = 2
        )

        val map = item.toMap()
        assertEquals(5L, map["paidQuantity"])
        assertEquals(2L, map["freeQuantity"])
        assertEquals(7L, map["quantity"])
    }

    @Test
    fun legacyLineItem_withoutPaidFreeFields_keepsOriginalQuantity() {
        val legacy = PobLineItem(
            productName = "Legacy Product",
            quantity = 7,
            mrp = 100.0,
            grossAmount = 700.0,
            discountAmount = 140.0,
            netAmount = 560.0
        )

        assertEquals(7L, legacy.billedQuantity)
        assertEquals(7L, legacy.stockQuantity)
        assertEquals(0L, legacy.freeQuantity)
        assertEquals(7L, legacy.toMap()["paidQuantity"])
        assertEquals(0L, legacy.toMap()["freeQuantity"])
    }

    @Test
    fun freeQuantity_neverReducesBilledAmount() {
        val paidOnly = PobLineItem.calculate(
            productName = "Test Product",
            quantity = 5,
            mrp = 120.0,
            paidQuantity = 5,
            freeQuantity = 0
        )
        val withFree = PobLineItem.calculate(
            productName = "Test Product",
            quantity = 5,
            mrp = 120.0,
            paidQuantity = 5,
            freeQuantity = 3
        )

        assertEquals(paidOnly.netAmount, withFree.netAmount, 0.001)
        assertEquals(paidOnly.billedQuantity, withFree.billedQuantity)
        assertTrue(withFree.stockQuantity > paidOnly.stockQuantity)
    }
}
