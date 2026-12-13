# Exceptions and logging

## 3.3 Exceptions and logging

Three custom exceptions are used. ValidationException reports a broken business rule, PersistenceException reports a save or load failure and keeps the original cause, and ApiException carries an HTTP status and a safe message for the web client. Logging uses java.util.logging with INFO, WARNING and SEVERE levels. A test named SourceHygieneTest fails the build if System.out.print is found.
