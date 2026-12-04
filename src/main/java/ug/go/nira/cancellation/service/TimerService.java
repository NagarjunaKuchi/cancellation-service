package ug.go.nira.cancellation.service;

/** Fires elapsed stage timers. */
public interface TimerService {
    /** @return number of timers fired */
    int fireDueTimers();
}
