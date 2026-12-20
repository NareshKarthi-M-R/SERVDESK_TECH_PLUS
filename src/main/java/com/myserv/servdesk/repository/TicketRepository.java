package com.myserv.servdesk.repository;

import com.myserv.servdesk.model.Ticket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    Optional<Ticket> findByTicketKey(String ticketKey);

    List<Ticket> findByActiveInQueueTrueOrderByCreatedAtDesc();

    List<Ticket> findAllByOrderByUpdatedAtDesc();

    List<Ticket> findByActiveInQueueTrueAndStatusNotOrderByUpdatedAtDesc(String status);

    @Query("SELECT COALESCE(MAX(t.id), 0) FROM Ticket t")
    long findMaxId();

    @Query("SELECT DISTINCT t FROM Ticket t LEFT JOIN FETCH t.timeline WHERE t.ticketKey = :ticketKey")
    Optional<Ticket> findDetailedByTicketKey(@Param("ticketKey") String ticketKey);
}
