package com.myserv.servdesk.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "ticket_attachments")
public class TicketAttachment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ticket_id", nullable = false)
    private Ticket ticket;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "file_size_display", nullable = false, length = 40)
    private String fileSizeDisplay;

    @Column(name = "content_type", nullable = false, length = 120)
    private String contentType;

    @Column(name = "is_image", nullable = false)
    private boolean isImage;

    @Lob
    @Column(name = "data", nullable = false, columnDefinition = "LONGBLOB")
    private byte[] data;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private Instant uploadedAt = Instant.now();

    public TicketAttachment() {}

    public TicketAttachment(String fileName, String fileSizeDisplay, String contentType, boolean isImage, byte[] data) {
        this.fileName = fileName;
        this.fileSizeDisplay = fileSizeDisplay;
        this.contentType = contentType;
        this.isImage = isImage;
        this.data = data;
        this.uploadedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Ticket getTicket() { return ticket; }
    public void setTicket(Ticket ticket) { this.ticket = ticket; }

    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }

    public String getFileSizeDisplay() { return fileSizeDisplay; }
    public void setFileSizeDisplay(String fileSizeDisplay) { this.fileSizeDisplay = fileSizeDisplay; }

    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }

    public boolean isImage() { return isImage; }
    public void setImage(boolean image) { isImage = image; }

    public byte[] getData() { return data; }
    public void setData(byte[] data) { this.data = data; }

    public Instant getUploadedAt() { return uploadedAt; }
    public void setUploadedAt(Instant uploadedAt) { this.uploadedAt = uploadedAt; }
}
