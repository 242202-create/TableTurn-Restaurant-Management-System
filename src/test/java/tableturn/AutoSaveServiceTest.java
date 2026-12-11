package tableturn;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

import static org.junit.Assert.assertTrue;

/**
 * Tests lifecycle and asynchronous execution of the autosave service.
 */
public class AutoSaveServiceTest {
    @Test
    public void startIsIdempotentAndCloseStopsTheWorker() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        AutoSaveService service = new AutoSaveService(() -> {
            calls.incrementAndGet();
            started.countDown();
        }, 0, 1);

        service.start();
        service.start();
        assertTrue(started.await(2, TimeUnit.SECONDS));
        service.close();

        int before = calls.get();
        Thread.sleep(100);
        assertTrue(calls.get() == before);
    }
}
