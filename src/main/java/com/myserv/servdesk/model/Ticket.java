package com.myserv.servdesk.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "tickets")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticket_key", nullable = false, unique = true, length = 32)
    private String ticketKey;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, length = 32)
    private String status; // open, progress, review, resolved

    @Column(nullable = false, length = 32)
    private String priority; // low, medium, high, critical

    @Column(nullable = false, length = 100)
    private String category;

    @Column(name = "requester_name", nullable = false, length = 150)
    private String requesterName;

    @Column(name = "requester_email", nullable = false, length = 180)
    private String requesterEmail;

    @Column(name = "requester_avatar", nullable = false, length = 10)
    private String requesterAvatar;

    @Column(name = "assignee_name", length = 150)
    private String assigneeName;

    @Column(name = "assignee_email", length = 180)
    private String assigneeEmail;

    @Column(name = "assignee_avatar", length = 10)
    private String assigneeAvatar;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "ticket_affected_users", joinColumns = @JoinColumn(name = "ticket_id"))
    @Column(name = "user_email", length = 180)
    private List<String> affectedUsers = new ArrayList<>();

    @Column(name = "blast_radius", nullable = false)
    private int blastRadius = 1;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "ticket_tags", joinColumns = @JoinColumn(name = "ticket_id"))
    @Column(name = "tag_name", length = 80)
    private List<String> tags = new ArrayList<>();

    @Column(name = "sla_target_time")
    private Long slaTargetTime;

    @Column(name = "sla_display", length = 64)
    private String slaDisplay;

    @Column(name = "sla_status", nullable = false, length = 32)
    private String slaStatus = "ok";

    @Column(name = "active_in_queue", nullable = false)
    private boolean activeInQueue = true;

    @Column(name = "csat_score")
    private Integer csatScore;

    @Column(name = "csat_feedback", length = 500)
    private String csatFeedback;

    @Column(name = "csat_rated_at")
    private Instant csatRatedAt;

    @Column(name = "csat_rated_by", length = 150)
    private String csatRatedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @OneToMany(mappedBy = "ticket", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("createdAt ASC")
    private List<TicketTimelineEntry> timeline = new ArrayList<>();

    @OneToMany(mappedBy = "ticket", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("uploadedAt ASC")
    private List<TicketAttachment> attachments = new ArrayList<>();

    public Ticket() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTicketKey() { return ticketKey; }
    public void setTicketKey(String ticketKey) { this.ticketKey = ticketKey; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getRequesterName() { return requesterName; }
    public void setRequesterName(String requesterName) { this.requesterName = requesterName; }

    public String getRequesterEmail() { return requesterEmail; }
    public void setRequesterEmail(String requesterEmail) { this.requesterEmail = requesterEmail; }

    public String getRequesterAvatar() { return requesterAvatar; }
    public void setRequesterAvatar(String requesterAvatar) { this.requesterAvatar = requesterAvatar; }

    public String getAssigneeName() { return assigneeName; }
    public void setAssigneeName(String assigneeName) { this.assigneeName = assigneeName; }

    public String getAssigneeEmail() { return assigneeEmail; }
    public void setAssigneeEmail(String assigneeEmail) { this.assigneeEmail = assigneeEmail; }

    public String getAssigneeAvatar() { return assigneeAvatar; }
    public void setAssigneeAvatar(String assigneeAvatar) { this.assigneeAvatar = assigneeAvatar; }

    public List<String> getAffectedUsers() { return affectedUsers; }
    public void setAffectedUsers(List<String> affectedUsers) { this.affectedUsers = affectedUsers; }

    public int getBlastRadius() { return blastRadius; }
    public void setBlastRadius(int blastRadius) { this.blastRadius = blastRadius; }

    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags; }

    public Long getSlaTargetTime() { return slaTargetTime; }
    public void setSlaTargetTime(Long slaTargetTime) { this.slaTargetTime = slaTargetTime; }

    public String getSlaDisplay() { return slaDisplay; }
    public void setSlaDisplay(String slaDisplay) { this.slaDisplay = slaDisplay; }

    public String getSlaStatus() { return slaStatus; }
    public void setSlaStatus(String slaStatus) { this.slaStatus = slaStatus; }

    public boolean isActiveInQueue() { return activeInQueue; }
    public void setActiveInQueue(boolean activeInQueue) { this.activeInQueue = activeInQueue; }

    public Integer getCsatScore() { return csatScore; }
    public void setCsatScore(Integer csatScore) { this.csatScore = csatScore; }

    public String getCsatFeedback() { return csatFeedback; }
    public void setCsatFeedback(String csatFeedback) { this.csatFeedback = csatFeedback; }

    public Instant getCsatRatedAt() { return csatRatedAt; }
    public void setCsatRatedAt(Instant csatRatedAt) { this.csatRatedAt = csatRatedAt; }

    public String getCsatRatedBy() { return csatRatedBy; }
    public void setCsatRatedBy(String csatRatedBy) { this.csatRatedBy = csatRatedBy; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public List<TicketTimelineEntry> getTimeline() { return timeline; }
    public void setTimeline(List<TicketTimelineEntry> timeline) { this.timeline = timeline; }

    public List<TicketAttachment> getAttachments() { return attachments; }
    public void setAttachments(List<TicketAttachment> attachments) { this.attachments = attachments; }

    public void addTimelineEntry(TicketTimelineEntry entry) {
        entry.setTicket(this);
        this.timeline.add(entry);
    }

    public void addAttachment(TicketAttachment attachment) {
        attachment.setTicket(this);
        this.attachments.add(attachment);
    }
}
