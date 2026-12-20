package com.myserv.servdesk.dto;

import java.util.List;

public class TicketDtos {

    public static class PersonRefDto {
        private String name;
        private String email;
        private String avatar;

        public PersonRefDto() {}
        public PersonRefDto(String name, String email, String avatar) {
            this.name = name;
            this.email = email;
            this.avatar = avatar;
        }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getAvatar() { return avatar; }
        public void setAvatar(String avatar) { this.avatar = avatar; }
    }

    public static class TimelineItemDto {
        private String author;
        private String type;
        private String timestamp;
        private String content;

        public TimelineItemDto() {}
        public TimelineItemDto(String author, String type, String timestamp, String content) {
            this.author = author;
            this.type = type;
            this.timestamp = timestamp;
            this.content = content;
        }

        public String getAuthor() { return author; }
        public void setAuthor(String author) { this.author = author; }
        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        public String getTimestamp() { return timestamp; }
        public void setTimestamp(String timestamp) { this.timestamp = timestamp; }
        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
    }

    public static class AttachmentMetaDto {
        private Long id;
        private String name;
        private String size;
        private String type;
        private boolean isImage;
        private String url;

        public AttachmentMetaDto() {}
        public AttachmentMetaDto(Long id, String name, String size, String type, boolean isImage, String url) {
            this.id = id;
            this.name = name;
            this.size = size;
            this.type = type;
            this.isImage = isImage;
            this.url = url;
        }

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getSize() { return size; }
        public void setSize(String size) { this.size = size; }
        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        public boolean getIsImage() { return isImage; }
        public void setIsImage(boolean isImage) { this.isImage = isImage; }
        public String getUrl() { return url; }
        public void setUrl(String url) { this.url = url; }
    }

    public static class CsatDto {
        private Integer score;
        private String feedback;
        private String ratedAt;
        private String ratedBy;

        public CsatDto() {}
        public CsatDto(Integer score, String feedback, String ratedAt, String ratedBy) {
            this.score = score;
            this.feedback = feedback;
            this.ratedAt = ratedAt;
            this.ratedBy = ratedBy;
        }

        public Integer getScore() { return score; }
        public void setScore(Integer score) { this.score = score; }
        public String getFeedback() { return feedback; }
        public void setFeedback(String feedback) { this.feedback = feedback; }
        public String getRatedAt() { return ratedAt; }
        public void setRatedAt(String ratedAt) { this.ratedAt = ratedAt; }
        public String getRatedBy() { return ratedBy; }
        public void setRatedBy(String ratedBy) { this.ratedBy = ratedBy; }
    }

    public static class TicketDto {
        private String id; // Maps to ticketKey (e.g. TCK-1001)
        private String title;
        private String description;
        private String status;
        private String priority;
        private String category;
        private PersonRefDto requester;
        private PersonRefDto assignee;
        private List<String> affectedUsers;
        private int blastRadius;
        private List<String> tags;
        private String sla;
        private String slaStatus;
        private Long slaTargetTime;
        private String createdAt;
        private String updatedAt;
        private List<AttachmentMetaDto> attachments;
        private CsatDto csat;
        private List<TimelineItemDto> timeline;
        private String lastAction;
        private String archivedAt;

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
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
        public PersonRefDto getRequester() { return requester; }
        public void setRequester(PersonRefDto requester) { this.requester = requester; }
        public PersonRefDto getAssignee() { return assignee; }
        public void setAssignee(PersonRefDto assignee) { this.assignee = assignee; }
        public List<String> getAffectedUsers() { return affectedUsers; }
        public void setAffectedUsers(List<String> affectedUsers) { this.affectedUsers = affectedUsers; }
        public int getBlastRadius() { return blastRadius; }
        public void setBlastRadius(int blastRadius) { this.blastRadius = blastRadius; }
        public List<String> getTags() { return tags; }
        public void setTags(List<String> tags) { this.tags = tags; }
        public String getSla() { return sla; }
        public void setSla(String sla) { this.sla = sla; }
        public String getSlaStatus() { return slaStatus; }
        public void setSlaStatus(String slaStatus) { this.slaStatus = slaStatus; }
        public Long getSlaTargetTime() { return slaTargetTime; }
        public void setSlaTargetTime(Long slaTargetTime) { this.slaTargetTime = slaTargetTime; }
        public String getCreatedAt() { return createdAt; }
        public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
        public String getUpdatedAt() { return updatedAt; }
        public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
        public List<AttachmentMetaDto> getAttachments() { return attachments; }
        public void setAttachments(List<AttachmentMetaDto> attachments) { this.attachments = attachments; }
        public CsatDto getCsat() { return csat; }
        public void setCsat(CsatDto csat) { this.csat = csat; }
        public List<TimelineItemDto> getTimeline() { return timeline; }
        public void setTimeline(List<TimelineItemDto> timeline) { this.timeline = timeline; }
        public String getLastAction() { return lastAction; }
        public void setLastAction(String lastAction) { this.lastAction = lastAction; }
        public String getArchivedAt() { return archivedAt; }
        public void setArchivedAt(String archivedAt) { this.archivedAt = archivedAt; }
    }

    public static class StatusUpdateRequest {
        private String status;
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
    }

    public static class PriorityUpdateRequest {
        private String priority;
        public String getPriority() { return priority; }
        public void setPriority(String priority) { this.priority = priority; }
    }

    public static class AssigneeUpdateRequest {
        private String assigneeName;
        public String getAssigneeName() { return assigneeName; }
        public void setAssigneeName(String assigneeName) { this.assigneeName = assigneeName; }
    }

    public static class ReplyRequest {
        private String type; // customer or internal
        private String content;
        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
    }

    public static class CsatRequest {
        private Integer score;
        private String feedback;
        public Integer getScore() { return score; }
        public void setScore(Integer score) { this.score = score; }
        public String getFeedback() { return feedback; }
        public void setFeedback(String feedback) { this.feedback = feedback; }
    }
}
