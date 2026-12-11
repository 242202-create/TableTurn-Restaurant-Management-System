package tableturn;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Coordinates feedback and customer-support conversations for a restaurant.
 */
final class FeedbackChatService {
    private final Store store;

    FeedbackChatService(Store store) {
        this.store = store;
    }

    List<Object> customerNotifications(Store.Session session) {
        int customerId = Integer.parseInt(session.user());
        List<Object> result = new ArrayList<>();
        for (Map<String, Object> refund : store.refundRecords()) {
            Order order = store.findOrderForService((int) Json.n0(refund.get("orderId")));
            if (order == null || order.customerId != customerId) {
                continue;
            }
            String status = Json.s(refund.get("status"));
            if (List.of("APPROVED", "REJECTED", "REFUNDED", "COMPLETED",
                    "PROCESSING", "FAILED").contains(status)) {
                Map<String, Object> notification = new LinkedHashMap<>();
                notification.put("type", "REFUND");
                notification.put("id", refund.get("id"));
                notification.put("orderId", order.id);
                notification.put("status", status.equals("COMPLETED") ? "REFUNDED"
                        : (status.equals("PROCESSING") || status.equals("FAILED"))
                                ? "APPROVED" : status);
                notification.put("reason", refund.getOrDefault("decisionReason", ""));
                notification.put("createdAt",
                        refund.getOrDefault("updatedAt", refund.get("createdAt")));
                result.add(notification);
            }
        }
        for (Map<String, Object> row : store.feedbackRecords()) {
            if (Json.n0(row.get("customerId")) == customerId
                    && !Json.s(row.get("reply")).isEmpty()) {
                Map<String, Object> notification = new LinkedHashMap<>();
                notification.put("type", "FEEDBACK_REPLY");
                notification.put("id", row.get("id"));
                notification.put("orderId", row.get("orderId"));
                notification.put("reply", row.get("reply"));
                notification.put("createdAt",
                        row.getOrDefault("repliedAt", row.get("createdAt")));
                result.add(notification);
            }
        }
        for (Map<String, Object> conversation : store.conversationRecords()) {
            if (Json.n0(conversation.get("customerId")) != customerId) {
                continue;
            }
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> messages =
                    (List<Map<String, Object>>) conversation.get("messages");
            if (messages == null || messages.isEmpty()) {
                continue;
            }
            Map<String, Object> last = messages.get(messages.size() - 1);
            if (!"CUSTOMER".equals(Json.s(last.get("role")))) {
                Map<String, Object> notification = new LinkedHashMap<>();
                notification.put("type", "CHAT");
                notification.put("id", conversation.get("id"));
                notification.put("createdAt", last.get("createdAt"));
                notification.put("message", last.get("text"));
                result.add(notification);
            }
        }
        return result;
    }

    Map<String, Object> submitFeedback(Map<String, Object> input, Store.Session session) {
        int orderId = (int) Json.n0(input.get("orderId"));
        Order order = store.findOrderForService(orderId);
        if (order == null || order.customerId != Integer.parseInt(session.user())) {
            throw new ApiException(404, "Order not found");
        }
        if (!List.of("COMPLETED", "READY", "SERVED").contains(order.status)) {
            throw new ApiException(400, "Feedback is available after the order is ready");
        }
        String type = Json.s(input.get("type")).toUpperCase(Locale.ROOT);
        if (!List.of("FOOD", "SERVICE", "STAFF").contains(type)) {
            throw new ApiException(400, "Feedback type must be FOOD, SERVICE or STAFF");
        }
        int itemId = (int) Json.n0(input.get("itemId"));
        String itemName = "";
        if (type.equals("FOOD")) {
            for (OrderItem item : order.items) {
                if (item.itemId == itemId) {
                    itemName = item.name;
                    break;
                }
            }
            if (itemName.isEmpty()) {
                throw new ApiException(400,
                        "You can only review food items from this order");
            }
        }
        String department = store.cleanForService(input.get("department"), 40)
                .toUpperCase(Locale.ROOT);
        if (type.equals("STAFF") && !List.of(
                "OWNER / MANAGEMENT", "ADMIN / CUSTOMER SUPPORT", "RESTAURANT STAFF",
                "KITCHEN STAFF / CHEF", "WAITER / SERVING STAFF",
                "DELIVERY STAFF", "CASHIER / BILLING STAFF").contains(department)) {
            throw new ApiException(400, "Select a valid staff or department");
        }
        for (Map<String, Object> existing : store.feedbackRecords()) {
            if (Json.n0(existing.get("customerId")) == order.customerId
                    && Json.n0(existing.get("orderId")) == orderId
                    && Json.s(existing.get("type")).equals(type)
                    && (!type.equals("FOOD")
                            || Json.n0(existing.get("itemId")) == itemId)
                    && (!type.equals("STAFF")
                            || (Json.s(existing.get("department")).equals(department)
                                    && Json.s(existing.get("target"))
                                            .equals(store.cleanForService(
                                                    input.get("target"), 60))))) {
                throw new ApiException(409,
                        "You have already submitted this feedback for the order");
            }
        }
        int overall = (int) Json.n0(input.get("rating"));
        if (overall < 1 || overall > 5) {
            throw new ApiException(400, "Rating must be between 1 and 5");
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", "FB-" + (store.feedbackRecords().size() + 1));
        row.put("customerId", order.customerId);
        row.put("customerName", order.customerName);
        row.put("restaurant", store.restaurantNameForService());
        row.put("orderId", order.id);
        row.put("type", type);
        row.put("itemId", itemId);
        row.put("itemName", itemName);
        row.put("department", department);
        row.put("target", store.cleanForService(input.get("target"), 60));
        row.put("rating", overall);
        for (String field : List.of("quality", "taste", "quantity", "presentation", "price")) {
            if (type.equals("FOOD")) {
                int rating = (int) Json.n0(input.get(field));
                if (rating < 1 || rating > 5) {
                    throw new ApiException(400,
                            field + " rating must be between 1 and 5");
                }
                row.put(field, rating);
            }
        }
        String review = store.cleanForService(input.get("review"), 1000);
        if (review.isEmpty()) {
            throw new ApiException(400, "Please enter your review");
        }
        row.put("review", review);
        row.put("reply", "");
        row.put("status", "OPEN");
        row.put("createdAt", System.currentTimeMillis());
        store.feedbackRecords().add(row);
        store.auditForService(session.user(), "FEEDBACK_SUBMITTED",
                row.get("id").toString(), Map.of("orderId", orderId, "type", type));
        store.persistForService();
        return row;
    }

    List<Object> feedbackList(Store.Session session) {
        List<Object> result = new ArrayList<>();
        for (int index = store.feedbackRecords().size() - 1; index >= 0; index--) {
            Map<String, Object> row = store.feedbackRecords().get(index);
            if (staffCanSeeFeedback(session, row)) {
                result.add(new LinkedHashMap<>(row));
            }
        }
        return result;
    }

    List<Object> customerFeedback(Store.Session session) {
        int customerId = Integer.parseInt(session.user());
        List<Object> result = new ArrayList<>();
        for (Map<String, Object> row : store.feedbackRecords()) {
            if (Json.n0(row.get("customerId")) == customerId) {
                result.add(new LinkedHashMap<>(row));
            }
        }
        return result;
    }

    Map<String, Object> replyFeedback(String id, String reply, Store.Session session) {
        String text = store.cleanForService(reply, 1000);
        if (text.isEmpty()) {
            throw new ApiException(400, "Reply is required");
        }
        for (Map<String, Object> row : store.feedbackRecords()) {
            if (id.equals(Json.s(row.get("id")))) {
                if (!staffCanSeeFeedback(session, row)) {
                    throw new ApiException(403, "You cannot access this feedback");
                }
                row.put("reply", text);
                row.put("repliedBy", session.user());
                row.put("repliedAt", System.currentTimeMillis());
                store.persistForService();
                return row;
            }
        }
        throw new ApiException(404, "Feedback not found");
    }

    Map<String, Object> updateFeedbackStatus(
            String id, String status, Store.Session session) {
        String next = status.toUpperCase(Locale.ROOT);
        if (!List.of("OPEN", "IN_REVIEW", "RESOLVED").contains(next)) {
            throw new ApiException(400,
                    "Feedback status must be OPEN, IN_REVIEW or RESOLVED");
        }
        for (Map<String, Object> row : store.feedbackRecords()) {
            if (id.equals(Json.s(row.get("id")))) {
                if (!staffCanSeeFeedback(session, row)) {
                    throw new ApiException(403, "You cannot access this feedback");
                }
                row.put("status", next);
                row.put("actionBy", session.user());
                row.put("actionAt", System.currentTimeMillis());
                store.auditForService(session.user(), "FEEDBACK_" + next, id,
                        Map.of("orderId", row.get("orderId")));
                store.persistForService();
                return row;
            }
        }
        throw new ApiException(404, "Feedback not found");
    }

    List<Object> listChats(Store.Session session) {
        List<Object> result = new ArrayList<>();
        for (int index = store.conversationRecords().size() - 1; index >= 0; index--) {
            Map<String, Object> conversation = store.conversationRecords().get(index);
            if (canAccessChat(conversation, session)) {
                result.add(new LinkedHashMap<>(conversation));
            }
        }
        return result;
    }

    List<Map<String, Object>> chatMessagesForDraft(
            String conversationId, Store.Session session) {
        Map<String, Object> conversation = null;
        for (Map<String, Object> candidate : store.conversationRecords()) {
            if (conversationId.equals(Json.s(candidate.get("id")))) {
                conversation = candidate;
                break;
            }
        }
        if (conversation == null) {
            throw new ApiException(404, "Conversation not found");
        }
        if ("CUSTOMER".equals(session.role()) || !canAccessChat(conversation, session)) {
            throw new ApiException(403, "You cannot access this conversation");
        }
        Object value = conversation.get("messages");
        if (!(value instanceof List<?> source)) {
            return List.of();
        }
        List<Map<String, Object>> messages = new ArrayList<>();
        for (Object item : source) {
            if (item instanceof Map<?, ?> message) {
                Map<String, Object> safe = new LinkedHashMap<>();
                safe.put("role", message.get("role"));
                safe.put("text", message.get("text"));
                messages.add(safe);
            }
        }
        return messages;
    }

    Map<String, Object> postChatMessage(String conversationId, String message,
            String department, int orderId, Store.Session session) {
        String text = store.cleanForService(message, 2000);
        if (text.isEmpty()) {
            throw new ApiException(400, "Message cannot be empty");
        }
        Map<String, Object> conversation = null;
        if (!conversationId.isEmpty()) {
            for (Map<String, Object> candidate : store.conversationRecords()) {
                if (conversationId.equals(Json.s(candidate.get("id")))) {
                    conversation = candidate;
                    break;
                }
            }
        } else if ("CUSTOMER".equals(session.role())) {
            conversation = createConversation(department, orderId, session);
        } else {
            throw new ApiException(400,
                    "Start a conversation from the customer account");
        }
        if (conversation == null) {
            throw new ApiException(404, "Conversation not found");
        }
        if (!canAccessChat(conversation, session)) {
            throw new ApiException(403, "You cannot access this conversation");
        }
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> messages =
                (List<Map<String, Object>>) conversation.get("messages");
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", messages.size() + 1);
        row.put("sender", session.user());
        row.put("role", session.role());
        row.put("text", text);
        row.put("createdAt", System.currentTimeMillis());
        messages.add(row);
        conversation.put("updatedAt", row.get("createdAt"));
        store.persistForService();
        return new LinkedHashMap<>(conversation);
    }

    private Map<String, Object> createConversation(
            String department, int orderId, Store.Session session) {
        Map<String, Object> conversation = new LinkedHashMap<>();
        conversation.put("id", "CH-" + (store.conversationRecords().size() + 1));
        conversation.put("customerId", Integer.parseInt(session.user()));
        Customer customer = store.customerForService(Integer.parseInt(session.user()));
        conversation.put("customerName", customer == null ? "Customer" : customer.name);
        conversation.put("restaurant", store.restaurantNameForService());
        if (orderId > 0) {
            Order order = store.findOrderForService(orderId);
            if (order == null || order.customerId != Integer.parseInt(session.user())) {
                throw new ApiException(404, "Order not found");
            }
        }
        String target = department.toUpperCase(Locale.ROOT);
        if (!List.of("GENERAL", "FOOD", "REFUND", "PAYMENT",
                "DELIVERY", "SERVICE").contains(target)) {
            throw new ApiException(400, "Select a valid conversation department");
        }
        conversation.put("orderId", orderId);
        conversation.put("department", target.equals("REFUND") ? "PAYMENT"
                : target.equals("FOOD") ? "KITCHEN" : target);
        conversation.put("messages", new ArrayList<Map<String, Object>>());
        conversation.put("createdAt", System.currentTimeMillis());
        store.conversationRecords().add(conversation);
        return conversation;
    }

    private boolean staffCanSeeFeedback(Store.Session session,
            Map<String, Object> row) {
        String role = session.role();
        if (role.equals("OWNER") || role.equals("ADMIN") || role.equals("MANAGER")) {
            return true;
        }
        String department = Json.s(row.get("department"));
        if (role.equals("KITCHEN")) {
            return Json.s(row.get("type")).equals("FOOD")
                    || department.equals("KITCHEN STAFF / CHEF");
        }
        if (role.equals("SUPPORT")) {
            return department.equals("ADMIN / CUSTOMER SUPPORT");
        }
        if (role.equals("STAFF")) {
            return department.equals("RESTAURANT STAFF");
        }
        if (role.equals("WAITER")) {
            return department.equals("WAITER / SERVING STAFF")
                    || department.equals("RESTAURANT STAFF");
        }
        if (role.equals("DELIVERY")) {
            return department.equals("DELIVERY STAFF");
        }
        if (role.equals("CASHIER")) {
            return department.equals("CASHIER / BILLING STAFF");
        }
        return false;
    }

    private boolean canAccessChat(Map<String, Object> conversation,
            Store.Session session) {
        if ("CUSTOMER".equals(session.role())) {
            return Json.n0(conversation.get("customerId"))
                    == Integer.parseInt(session.user());
        }
        String department = Json.s(conversation.get("department"));
        if (List.of("OWNER", "ADMIN", "MANAGER", "SUPPORT")
                .contains(session.role())) {
            return true;
        }
        if ("KITCHEN".equals(session.role())) {
            return department.equals("KITCHEN") || department.equals("FOOD");
        }
        if ("WAITER".equals(session.role())) {
            return department.equals("SERVICE") || department.equals("GENERAL");
        }
        if ("STAFF".equals(session.role())) {
            return department.equals("SERVICE") || department.equals("GENERAL");
        }
        if ("DELIVERY".equals(session.role())) {
            return department.equals("DELIVERY");
        }
        if ("CASHIER".equals(session.role())) {
            return department.equals("PAYMENT");
        }
        return false;
    }
}
