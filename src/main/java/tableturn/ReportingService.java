package tableturn;

import java.time.LocalDateTime;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds report and transaction views from restaurant orders.
 */
final class ReportingService {
    private final Store store;

    ReportingService(Store store) {
        this.store = store;
    }

    Map<String, Object> reports(Map<String, String> filters) {
        int total = 0;
        int completed = 0;
        int cancelled = 0;
        int pending = 0;
        double sales = 0;
        Map<String, Integer> categories = new LinkedHashMap<>();
        Map<String, Integer> methods = new LinkedHashMap<>();
        Map<String, Integer> topItems = new LinkedHashMap<>();
        Map<Integer, Integer> peakHours = new LinkedHashMap<>();
        Map<String, Double> typeSales = new LinkedHashMap<>();
        Map<String, Integer> tableTurns = new LinkedHashMap<>();
        int dine = 0;
        int parcel = 0;
        String from = filters.getOrDefault("from", "");
        String to = filters.getOrDefault("to", "");
        String method = filters.getOrDefault("method", "");
        for (Order order : store.orderRecords()) {
            if (!from.isEmpty()
                    && order.createdAt < store.parseDateForService(from, false)) {
                continue;
            }
            if (!to.isEmpty()
                    && order.createdAt > store.parseDateForService(to, true)) {
                continue;
            }
            if (!method.isEmpty()
                    && !order.paymentMethod.equalsIgnoreCase(method)) {
                continue;
            }
            total++;
            if ("COMPLETED".equals(order.status)) {
                completed++;
                double net = order.total - order.refundedAmount;
                sales += net;
                typeSales.merge(order.type, net, Double::sum);
                if ("DINE_IN".equals(order.type) && !order.table.isBlank()) {
                    String tableDay = order.table + ":" + new Date(order.createdAt)
                            .toInstant()
                            .atZone(java.time.ZoneId.systemDefault())
                            .toLocalDate();
                    tableTurns.merge(tableDay, 1, Integer::sum);
                }
            }
            if ("CANCELLED".equals(order.status)) {
                cancelled++;
            }
            if (!"COMPLETED".equals(order.status)
                    && !"CANCELLED".equals(order.status)) {
                pending++;
            }
            if ("DINE_IN".equals(order.type)) {
                dine++;
            } else {
                parcel++;
            }
            methods.merge(order.paymentMethod.isEmpty()
                    ? "CASH" : order.paymentMethod, 1, Integer::sum);
            LocalDateTime created = java.time.Instant.ofEpochMilli(order.createdAt)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDateTime();
            peakHours.merge(created.getHour(), 1, Integer::sum);
            for (OrderItem item : order.items) {
                MenuItem menuItem = store.findMenuForService(item.itemId);
                String category = menuItem == null
                        ? "Uncategorized" : menuItem.category;
                categories.merge(category, item.qty, Integer::sum);
                topItems.merge(menuItem == null ? "Unknown item" : menuItem.name,
                        item.qty, Integer::sum);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalOrders", total);
        result.put("completed", completed);
        result.put("cancelled", cancelled);
        result.put("pending", pending);
        result.put("totalSales", store.roundForService(sales));
        result.put("dineIn", dine);
        result.put("parcel", parcel);
        result.put("paymentMethods", methods);
        result.put("categories", categories);
        result.put("topItems", topItems);
        result.put("averageOrder",
                store.roundForService(completed == 0 ? 0 : sales / completed));
        result.put("parcelSales",
                store.roundForService(typeSales.getOrDefault("PARCEL", 0d)));
        result.put("dineInSales",
                store.roundForService(typeSales.getOrDefault("DINE_IN", 0d)));
        result.put("tableTurnover",
                tableTurns.values().stream().mapToInt(Integer::intValue).sum());
        int peakHour = peakHours.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(-1);
        result.put("peakHour",
                peakHour < 0 ? "-" : String.format(Locale.ROOT, "%02d:00", peakHour));
        return result;
    }

    List<Object> transactions(Map<String, String> filters) {
        List<Object> transactionResult = new java.util.ArrayList<Object>();
        for (int index = store.orderRecords().size() - 1; index >= 0; index--) {
            Order order = store.orderRecords().get(index);
            String method = order.paymentMethod.isEmpty()
                    ? "CASH" : order.paymentMethod;
            String query = filters.getOrDefault("query", "").toLowerCase();
            String methodFilter = filters.getOrDefault("method", "");
            String statusFilter = filters.getOrDefault("status", "");
            if (!query.isEmpty()
                    && !("TT-" + order.id).toLowerCase().contains(query)
                    && !String.valueOf(order.id).contains(query)
                    && !(order.paymentReference != null
                            && order.paymentReference.toLowerCase().contains(query))
                    && !(order.customerName != null
                            && order.customerName.toLowerCase().contains(query))
                    && !(order.phone != null && order.phone.contains(query))) {
                continue;
            }
            if (!methodFilter.isEmpty()
                    && !method.equalsIgnoreCase(methodFilter)) {
                continue;
            }
            if (!statusFilter.isEmpty()
                    && !order.paymentStatus.equalsIgnoreCase(statusFilter)) {
                continue;
            }
            Map<String, Object> transaction = new LinkedHashMap<>();
            transaction.put("transactionId", "TT-" + order.id);
            transaction.put("orderId", order.id);
            transaction.put("customerName", order.customerName);
            transaction.put("phone", order.phone);
            transaction.put("method", method);
            transaction.put("amount", order.total);
            transaction.put("createdAt", order.createdAt);
            transaction.put("status", order.paymentStatus);
            transaction.put("reference", order.paymentReference);
            transaction.put("refundedAmount", order.refundedAmount);
            transaction.put("refundStatus", order.refundedAmount <= 0 ? "NONE"
                    : order.refundedAmount >= order.total
                            ? "COMPLETED" : "PARTIALLY_REFUNDED");
            transactionResult.add(transaction);
        }
        return transactionResult;
    }

    Map<String, Object> paymentOverview() {
        double revenue = 0;
        double cash = 0;
        double card = 0;
        double jazz = 0;
        double easypaisa = 0;
        double online = 0;
        double refunds = 0;
        int paid = 0;
        int pending = 0;
        int failed = 0;
        long day = Store.ONE_DAY_MILLIS;
        long now = System.currentTimeMillis();
        double today = 0;
        double week = 0;
        double month = 0;
        for (Order order : store.orderRecords()) {
            if (List.of("PAID", "PARTIALLY_REFUNDED", "REFUNDED")
                    .contains(order.paymentStatus)) {
                double net = order.total - order.refundedAmount;
                revenue += net;
                paid++;
                if ("CASH".equals(order.paymentMethod)) {
                    cash += net;
                } else if (order.paymentMethod.contains("CARD")) {
                    card += net;
                } else if ("JAZZCASH".equals(order.paymentMethod)) {
                    jazz += net;
                } else if ("EASYPAISA".equals(order.paymentMethod)) {
                    easypaisa += net;
                } else {
                    online += net;
                }
                if (now - order.paidAt <= day) {
                    today += net;
                }
                if (now - order.paidAt <= 7 * day) {
                    week += net;
                }
                if (now - order.paidAt <= 30 * day) {
                    month += net;
                }
            } else if (List.of("PENDING", "UNPAID")
                    .contains(order.paymentStatus)) {
                pending++;
            } else if ("FAILED".equals(order.paymentStatus)) {
                failed++;
            }
            refunds += order.refundedAmount;
        }
        Map<String, Object> overview = new LinkedHashMap<>();
        overview.put("revenue", store.roundForService(revenue));
        overview.put("cash", store.roundForService(cash));
        overview.put("card", store.roundForService(card));
        overview.put("jazzCash", store.roundForService(jazz));
        overview.put("easyPaisa", store.roundForService(easypaisa));
        overview.put("online", store.roundForService(online));
        overview.put("refunded", store.roundForService(refunds));
        overview.put("paid", paid);
        overview.put("pending", pending);
        overview.put("failed", failed);
        overview.put("today", store.roundForService(today));
        overview.put("week", store.roundForService(week));
        overview.put("month", store.roundForService(month));
        overview.put("methods", store.paymentMethodRecords());
        return overview;
    }
}
