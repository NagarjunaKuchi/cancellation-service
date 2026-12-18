package ug.go.nira.cancellation.service;

/** Gives cases that arrived while no officer of the needed role was active to the next active officer (BRD 7.1 rule 7). */
public interface UnassignedCaseService {
    /** @return how many cases were assigned in this run */
    int assignWaitingCases();
}
