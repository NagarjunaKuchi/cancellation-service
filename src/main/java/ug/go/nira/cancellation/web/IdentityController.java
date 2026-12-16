package ug.go.nira.cancellation.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.security.CurrentActor;
import ug.go.nira.cancellation.service.IdentityService;

@RestController
@RequestMapping("/api/v1/ids")
@RequiredArgsConstructor
class IdentityController {
    private final IdentityService identity;

    /** POST, not GET, so the identifier stays out of URLs and access logs. */
    @PostMapping("/validate")
    IdValidationResult validate(@CurrentActor Actor actor, @Valid @RequestBody IdValidationRequest body) { return identity.validate(actor, body); }

    @GetMapping("/by-case/{applicationId}")
    IdDetails details(@CurrentActor Actor actor, @PathVariable String applicationId) { return identity.details(actor, applicationId); }
}
