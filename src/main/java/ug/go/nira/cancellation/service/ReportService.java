package ug.go.nira.cancellation.service;

import ug.go.nira.cancellation.dto.Dtos.GuestToken;
import ug.go.nira.cancellation.security.Actor;

public interface ReportService {
    GuestToken guestToken(Actor actor, String dashboardId);
}
