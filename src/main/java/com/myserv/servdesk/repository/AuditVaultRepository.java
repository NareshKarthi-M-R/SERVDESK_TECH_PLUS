package com.myserv.servdesk.repository;

import com.myserv.servdesk.model.AuditVaultEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AuditVaultRepository extends JpaRepository<AuditVaultEntry, Long> {
    Optional<AuditVaultEntry> findByTicketKey(String ticketKey);
    List<AuditVaultEntry> findAllByOrderByArchivedAtDesc();
}
