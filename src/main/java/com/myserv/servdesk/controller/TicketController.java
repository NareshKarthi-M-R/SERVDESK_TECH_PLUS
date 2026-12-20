package com.myserv.servdesk.controller;

import com.myserv.servdesk.dto.TicketDtos.*;
import com.myserv.servdesk.model.TicketAttachment;
import com.myserv.servdesk.security.ServDeskPrincipal;
import com.myserv.servdesk.service.TicketService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @GetMapping
    public ResponseEntity<List<TicketDto>> getActiveQueue(@AuthenticationPrincipal ServDeskPrincipal principal) {
        return ResponseEntity.ok(ticketService.getActiveTickets(principal));
    }

    @GetMapping("/{ticketKey}")
    public ResponseEntity<TicketDto> getOne(@PathVariable String ticketKey,
                                            @AuthenticationPrincipal ServDeskPrincipal principal) {
        return ResponseEntity.ok(ticketService.getTicketByKey(ticketKey, principal));
    }

    @GetMapping("/match")
    public ResponseEntity<?> matchSimilarOutage(@RequestParam("q") String query) {
        TicketDto match = ticketService.findSimilarOutage(query);
        if (match == null) {
            return ResponseEntity.ok(Map.of("matched", false));
        }
        return ResponseEntity.ok(Map.of("matched", true, "ticket", match));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<TicketDto> create(
            @RequestParam("title") String title,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "requesterName", required = false) String requesterName,
            @RequestParam(value = "requesterEmail", required = false) String requesterEmail,
            @RequestParam(value = "priority", defaultValue = "medium") String priority,
            @RequestParam(value = "category", defaultValue = "General") String category,
            @RequestParam(value = "files", required = false) List<MultipartFile> files,
            @AuthenticationPrincipal ServDeskPrincipal principal) {
        TicketDto created = ticketService.createTicket(
                title, description, requesterName, requesterEmail, priority, category, files, principal);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PatchMapping("/{ticketKey}/status")
    public ResponseEntity<TicketDto> updateStatus(@PathVariable String ticketKey,
                                                  @RequestBody StatusUpdateRequest req,
                                                  @AuthenticationPrincipal ServDeskPrincipal principal) {
        return ResponseEntity.ok(ticketService.updateStatus(ticketKey, req.getStatus(), principal));
    }

    @PatchMapping("/{ticketKey}/priority")
    public ResponseEntity<TicketDto> updatePriority(@PathVariable String ticketKey,
                                                    @RequestBody PriorityUpdateRequest req,
                                                    @AuthenticationPrincipal ServDeskPrincipal principal) {
        return ResponseEntity.ok(ticketService.updatePriority(ticketKey, req.getPriority(), principal));
    }

    @PatchMapping("/{ticketKey}/assignee")
    public ResponseEntity<TicketDto> updateAssignee(@PathVariable String ticketKey,
                                                    @RequestBody AssigneeUpdateRequest req,
                                                    @AuthenticationPrincipal ServDeskPrincipal principal) {
        return ResponseEntity.ok(ticketService.updateAssignee(ticketKey, req.getAssigneeName(), principal));
    }

    @PostMapping("/{ticketKey}/replies")
    public ResponseEntity<TicketDto> addReply(@PathVariable String ticketKey,
                                              @RequestBody ReplyRequest req,
                                              @AuthenticationPrincipal ServDeskPrincipal principal) {
        return ResponseEntity.ok(ticketService.addReply(ticketKey, req, principal));
    }

    @PostMapping("/{ticketKey}/csat")
    public ResponseEntity<TicketDto> submitCsat(@PathVariable String ticketKey,
                                                @RequestBody CsatRequest req,
                                                @AuthenticationPrincipal ServDeskPrincipal principal) {
        return ResponseEntity.ok(ticketService.submitCsat(ticketKey, req, principal));
    }

    @PostMapping("/{ticketKey}/subscribe")
    public ResponseEntity<TicketDto> subscribeOutage(@PathVariable String ticketKey,
                                                     @AuthenticationPrincipal ServDeskPrincipal principal) {
        return ResponseEntity.ok(ticketService.subscribeToOutage(ticketKey, principal));
    }

    @GetMapping("/{ticketKey}/attachments/{attachmentId}")
    public ResponseEntity<byte[]> downloadAttachment(@PathVariable String ticketKey,
                                                     @PathVariable Long attachmentId,
                                                     @AuthenticationPrincipal ServDeskPrincipal principal) {
        TicketAttachment att = ticketService.getAttachment(ticketKey, attachmentId, principal);
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        try {
            mediaType = MediaType.parseMediaType(att.getContentType());
        } catch (Exception ignored) {}

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + att.getFileName() + "\"")
                .body(att.getData());
    }

    @DeleteMapping("/active-queue")
    public ResponseEntity<Map<String, String>> clearActiveQueue(@AuthenticationPrincipal ServDeskPrincipal principal) {
        ticketService.clearActiveQueue(principal);
        return ResponseEntity.ok(Map.of("message", "Active queue cleared. Permanent Vault records remain safe."));
    }
}
