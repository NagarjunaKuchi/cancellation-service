package ug.go.nira.cancellation.web;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import ug.go.nira.cancellation.dto.Dtos.GuestToken;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.security.CurrentActor;
import ug.go.nira.cancellation.service.ReportService;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
class ReportController {
    private final ReportService reports;

    @GetMapping("/guest-token")
    GuestToken guestToken(@CurrentActor Actor actor, @RequestParam("dashboard") String dashboard) { return reports.guestToken(actor, dashboard); }
}
