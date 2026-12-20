package com.myserv.servdesk.controller;

import com.myserv.servdesk.dto.TicketDtos.TicketDto;
import com.myserv.servdesk.security.ServDeskPrincipal;
import com.myserv.servdesk.service.TicketService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/vault")
public class VaultController {

    private final TicketService ticketService;

    public VaultController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @GetMapping
    public ResponseEntity<List<TicketDto>> getVaultHistory(@AuthenticationPrincipal ServDeskPrincipal principal) {
        return ResponseEntity.ok(ticketService.getPermanentVault(principal));
    }

    @GetMapping("/export")
    public ResponseEntity<List<TicketDto>> exportVault(@AuthenticationPrincipal ServDeskPrincipal principal) {
        List<TicketDto> data = ticketService.getPermanentVault(principal);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"servdesk_audit_vault_" + System.currentTimeMillis() + ".json\"")
                .body(data);
    }
}
