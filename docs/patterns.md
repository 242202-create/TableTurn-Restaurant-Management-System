# Design patterns

## 3.1 Design patterns

| Pattern | Category | Classes involved | Problem it solves |
|---|---|---|---|
| Factory | Creational | OrderFactory, PaymentStrategyFactory | A browser could send its own prices. Orders are built only from server menu data. |
| Facade | Structural | StaffSwingController | The desktop screen needs a few operations, not the whole Store class. |
| Observer | Behavioral | Store, ChangeObserver, StaffSwingApp | The kitchen list refreshes when an order changes. |
| State | Behavioral | OrderState, OrderWorkflow | Stops illegal status jumps such as Pending to Completed. |
| Strategy | Behavioral | PaymentStrategy, CashPaymentStrategy | Separates settlement rules. Cash is currently the only strategy. |
