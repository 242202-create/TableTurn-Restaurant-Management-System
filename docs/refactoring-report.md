# Refactoring report

## 5. Refactoring and Code Quality

Static analysis reports were saved before refactoring and again afterwards. Each refactoring was committed separately after the tests passed. The figures below come from the report files dated before the interface redesign.

| Metric | Before | After |
|---|---|---|
| Checkstyle warnings | 2,188 | 0 |
| PMD violations | 9 | 0 |
| SpotBugs findings | 49 | 0 |
| Duplicated code blocks | 1 | 0 |
| Longest method in Store, lines | 130 | 62 |
| Javadoc warnings | 66 | 0 |
| Store class, lines | 2,298 | 2,049 |
| Line coverage | 29.5 percent | 71.83 percent |

## 5.1 Smell 1: large class

Store handled orders, security, customers, menu, feedback, chat and reports. Extract Class moved these into OrderFactory, OrderWorkflow, AccountSecurity, CustomerService, MenuService, FeedbackChatService and ReportingService. Order creation now looks like this:

```
// Before: Store.createOrder parsed items, checked the table,
// calculated the bill and built the Order in one method.
// After:
Order o = OrderFactory.create(in, cu, staff, restaurantOpen, tables,
    paymentMethods, this::paymentMethodConfigured, this::tableKeyOk,
    taxPercent, menu, nextOrderId++, now, estimateMinutes());
```

## 5.2 Smell 2: duplicated code

createCheckout and createRefund in StripeGateway repeated the same request building and error handling. Extract Method moved it into one method.

```
// Before: two separate blocks built, sent and parsed the request.
// After:
Map<String, Object> result = send(url, secretKey, idempotencyKey,
    fields, fallbackMessage);
```

## 5.3 Smell 3: long method

createStripeCheckout was 130 lines and mixed session reuse, clean up and the request. Extract Method split out the preparation and reset steps.

```
// After:
CheckoutAttempt prepared =
    prepareCheckoutAttempt(id, previousSession, secret, attempt);
if (!prepared.url().isEmpty()) return Map.of("url", prepared.url());
```

Open smells: Store is still large, Main.api is about 245 lines and FeedbackChatService combines two responsibilities. They are recorded for later work.
