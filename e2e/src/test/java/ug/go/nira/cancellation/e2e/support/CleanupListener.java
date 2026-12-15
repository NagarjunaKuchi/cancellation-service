package ug.go.nira.cancellation.e2e.support;

import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestPlan;

/** Registered through META-INF/services. Removes test data after the whole run unless E2E_KEEP_DATA=true. */
public class CleanupListener implements TestExecutionListener {
    @Override public void testPlanExecutionFinished(TestPlan testPlan) {
        if ("true".equalsIgnoreCase(Config.get("E2E_KEEP_DATA", "false"))) return;
        try { Db.cleanup(); } catch (Exception e) { System.err.println("E2E cleanup failed: " + e.getMessage()); }
    }
}
