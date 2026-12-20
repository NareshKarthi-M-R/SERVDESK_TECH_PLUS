package com.myserv.servdesk.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "audit_vault")
public class AuditVaultEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticket_key", nullable = false, length = 32)
    private String ticketKey;

    @Column(name = "last_action", nullable = false, length = 64)
    private String lastAction;

    @Column(name = "actor_email", nullable = false, length = 180)
    private String actorEmail;

    @Column(name = "snapshot_title", nullable = false, length = 255)
    private String snapshotTitle;

    @Column(name = "snapshot_category", nullable = false, length = 100)
    private String snapshotCategory;

    @Column(name = "snapshot_status", nullable = false, length = 32)
    private String snapshotStatus;

    @Column(name = "snapshot_priority", nullable = false, length = 32)
    private String snapshotPriority;

    @Column(name = "requester_name", nullable = false, length = 150)
    private String requesterName;

    @Column(name = "requester_email", nullable = false, length = 180)
    private String requesterEmail;

    @Column(name = "assignee_name", length = 150)
    private String assigneeName;

    @Column(name = "assignee_email", length = 180)
    private String assigneeEmail;

    @Column(name = "assignee_avatar", length = 10)
    private String assigneeAvatar;

    @Column(name = "archived_at", nullable = false)
    private Instant archivedAt = Instant.now();

    public AuditVaultEntry() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTicketKey() { return ticketKey; }
    public void setTicketKey(String ticketKey) { this.ticketKey = ticketKey; }

    public String getLastAction() { return lastAction; }
    public void setLastAction(String lastAction) { this.lastAction = lastAction; }

    public String getActorEmail() { return actorEmail; }
    public void setActorEmail(String actorEmail) { this.actorEmail = actorEmail; }

    public String getSnapshotTitle() { return snapshotTitle; }
    public void setSnapshotTitle(String snapshotTitle) { this.snapshotTitle = snapshotTitle; }

    public String getSnapshotCategory() { return snapshotCategory; }
    public void setSnapshotCategory(String snapshotCategory) { this.snapshotCategory = snapshotCategory; }

    public String getSnapshotStatus() { return snapshotStatus; }
    public void setSnapshotStatus(String snapshotStatus) { this.snapshotStatus = snapshotStatus; }

    public String getSnapshotPriority() { return snapshotPriority; }
    public void setSnapshotPriority(String snapshotPriority) { this.snapshotPriority = snapshotPriority; }

    public String getRequesterName() { return requesterName; }
    public void setRequesterName(String requesterName) { this.requesterName = requesterName; }

    public String getRequesterEmail() { return requesterEmail; }
    public void setRequesterEmail(String requesterEmail) { this.requesterEmail = requesterEmail; }

    public String getAssigneeName() { return assigneeName; }
    public void setAssigneeName(String assigneeName) { this.assigneeName = assigneeName; }

    public String getAssigneeEmail() { return assigneeEmail; }
    public void setAssigneeEmail(String assigneeEmail) { this.assigneeEmail = assigneeEmail; }

    public String getAssigneeAvatar() { return assigneeAvatar; }
    public void setAssigneeAvatar(String assigneeAvatar) { this.assigneeAvatar = assigneeAvatar; }

    public Instant getArchivedAt() { return archivedAt; }
    public void setArchivedAt(Instant archivedAt) { this.archivedAt = archivedAt; }
}
