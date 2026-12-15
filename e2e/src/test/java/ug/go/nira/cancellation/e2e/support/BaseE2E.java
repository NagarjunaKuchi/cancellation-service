package ug.go.nira.cancellation.e2e.support;

import io.restassured.response.Response;
import java.util.List;
import java.util.Map;
import org.awaitility.Awaitility;
import java.time.Duration;
import java.util.concurrent.Callable;

/** Common helpers for assertions. */
public abstract class BaseE2E {
    protected static void await(Duration max, Callable<Boolean> cond) {
        Awaitility.await().atMost(max).pollInterval(Duration.ofMillis(500)).until(cond);
    }
    /** Runs the callables at (nearly) the same instant and returns their results in order. */
    protected static <T> List<T> parallel(List<Callable<T>> tasks) {
        try {
            var pool = java.util.concurrent.Executors.newFixedThreadPool(tasks.size());
            var gate = new java.util.concurrent.CountDownLatch(1);
            List<java.util.concurrent.Future<T>> fs = new java.util.ArrayList<>();
            for (Callable<T> t : tasks) fs.add(pool.submit(() -> { gate.await(); return t.call(); }));
            gate.countDown();
            List<T> out = new java.util.ArrayList<>();
            for (var f : fs) out.add(f.get(120, java.util.concurrent.TimeUnit.SECONDS));
            pool.shutdown();
            return out;
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    protected static Response create(String user, Map<String, Object> body) { return Api.createCase(user, body, null); }
    protected static List<String> docs(String user) { return TestData.uploadMandatory(user, "NIN"); }
}
