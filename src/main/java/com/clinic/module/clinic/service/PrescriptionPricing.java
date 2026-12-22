package com.clinic.module.clinic.service;

import com.clinic.module.clinic.entity.PrescriptionItem;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Prescription amounts use the catalog unit price captured on each order line and the prescribed quantity.
 * Frequency and duration are administration instructions and do not change the dispensed package count.
 */
public final class PrescriptionPricing {
    private PrescriptionPricing() {
    }

    public static BigDecimal subtotal(BigDecimal unitPrice, Integer quantity) {
        BigDecimal price = unitPrice == null ? BigDecimal.ZERO : unitPrice;
        int safeQuantity = quantity == null ? 0 : quantity;
        return price.multiply(BigDecimal.valueOf(safeQuantity)).setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal total(List<PrescriptionItem> items) {
        return items.stream()
                .map(item -> subtotal(item.getUnitPrice(), item.getQuantity()))
                .reduce(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal totalOrStored(List<PrescriptionItem> items, BigDecimal storedTotal) {
        if (items == null || items.isEmpty()) {
            return storedTotal == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                    : storedTotal.setScale(2, RoundingMode.HALF_UP);
        }
        return total(items);
    }
}
