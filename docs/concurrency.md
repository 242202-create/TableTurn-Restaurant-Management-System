# Concurrency

## 3.5 Concurrency

The web server handles requests on a thread pool, and AutoSaveService saves data every 30 seconds on a daemon thread. Methods of Store that change shared data are synchronized, the autosave calls the same synchronized save method, and payment operations use a lock for each payment so that two requests cannot charge or refund the same order twice. A shutdown hook stops the autosave thread.
