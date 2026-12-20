package com.myserv.servdesk.repository;

import com.myserv.servdesk.model.TicketAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TicketAttachmentRepository extends JpaRepository<TicketAttachment, Long> {
    Optional<TicketAttachment> findByIdAndTicketTicketKey(Long id, String ticketKey);
}
