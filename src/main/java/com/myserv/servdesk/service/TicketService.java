package com.myserv.servdesk.service;

import com.myserv.servdesk.dto.TicketDtos.*;
import com.myserv.servdesk.exception.ApiException;
import com.myserv.servdesk.model.*;
import com.myserv.servdesk.repository.AuditVaultRepository;
import com.myserv.servdesk.repository.EmployeeRepository;
import com.myserv.servdesk.repository.TicketAttachmentRepository;
import com.myserv.servdesk.repository.TicketRepository;
import com.myserv.servdesk.security.ServDeskPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class TicketService {

    private static final DateTimeFormatter VAULT_DATE_FMT =
            DateTimeFormatter.ofPattern("MMM d, yyyy, hh:mm a").withZone(ZoneId.systemDefault());

    private static final Map<String, List<String>> CLUSTER_ALIASES = Map.of(
            "vpn", List.of("vpn", "cisco", "anyconnect", "tunnel", "gateway", "remote access"),
            "network", List.of("network", "wifi", "internet", "connectivity", "dns", "lan", "ethernet"),
            "sso", List.of("sso", "okta", "login", "saml", "auth", "authentication", "password"),
            "email", List.of("email", "outlook", "exchange", "office365", "mail"),
            "server", List.of("server", "cloud", "aws", "gateway", "cluster", "down", "outage"),
            "hardware", List.of("macbook", "laptop", "battery", "thermal", "keyboard", "screen")
    );

    private final TicketRepository ticketRepository;
    private final TicketAttachmentRepository attachmentRepository;
    private final AuditVaultRepository vaultRepository;
    private final EmployeeRepository employeeRepository;
    private final EmployeeService employeeService;

    @Value("${servdesk.auto-escalation-threshold:5}")
    private int autoEscalationThreshold;

    public TicketService(TicketRepository ticketRepository,
                         TicketAttachmentRepository attachmentRepository,
                         AuditVaultRepository vaultRepository,
                         EmployeeRepository employeeRepository,
                         EmployeeService employeeService) {
        this.ticketRepository = ticketRepository;
        this.attachmentRepository = attachmentRepository;
        this.vaultRepository = vaultRepository;
        this.employeeRepository = employeeRepository;
        this.employeeService = employeeService;
    }

    @Transactional(readOnly = true)
    public List<TicketDto> getActiveTickets(ServDeskPrincipal principal) {
        List<Ticket> active = ticketRepository.findByActiveInQueueTrueOrderByCreatedAtDesc();
        boolean isEmployee = "EMPLOYEE".equals(principal.getRole());

        return active.stream()
                .filter(t -> !isEmployee || isVisibleToEmployee(t, principal.getEmail()))
                .map(t -> toDto(t, isEmployee, null))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public TicketDto getTicketByKey(String ticketKey, ServDeskPrincipal principal) {
        Ticket ticket = ticketRepository.findByTicketKey(ticketKey)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ticket not found: " + ticketKey));

        boolean isEmployee = "EMPLOYEE".equals(principal.getRole());
        if (isEmployee && !isVisibleToEmployee(ticket, principal.getEmail())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You do not have access to this ticket.");
        }

        AuditVaultEntry vault = vaultRepository.findByTicketKey(ticketKey).orElse(null);
        return toDto(ticket, isEmployee, vault);
    }

    @Transactional
    public TicketDto createTicket(String title,
                                  String description,
                                  String requesterName,
                                  String requesterEmail,
                                  String priority,
                                  String category,
                                  List<MultipartFile> files,
                                  ServDeskPrincipal principal) {
        String cleanTitle = title != null ? title.trim() : "";
        if (cleanTitle.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ticket title is required.");
        }

        String reqName = (requesterName != null && !requesterName.isBlank()) ? requesterName.trim() : principal.getName();
        String reqEmail = (requesterEmail != null && !requesterEmail.isBlank()) ? requesterEmail.trim().toLowerCase() : principal.getEmail();

        if (!employeeService.isCorporateEmail(reqEmail)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Requester email must belong to the authorized corporate domain.");
        }

        String cleanPriority = normalizePriority(priority);
        String cleanCategory = (category != null && !category.isBlank()) ? category.trim() : "General";
        String cleanDesc = (description != null && !description.isBlank()) ? description.trim() : "No description provided.";

        long nextSeq = Math.max(1004L, 1000L + ticketRepository.findMaxId() + 1L);
        String ticketKey = "TCK-" + nextSeq;
        while (ticketRepository.findByTicketKey(ticketKey).isPresent()) {
            nextSeq++;
            ticketKey = "TCK-" + nextSeq;
        }

        int prioHours = switch (cleanPriority) {
            case "critical" -> 1;
            case "high" -> 4;
            case "low" -> 48;
            default -> 24;
        };
        long slaTargetTime = Instant.now().toEpochMilli() + prioHours * 3600_000L;

        Ticket ticket = new Ticket();
        ticket.setTicketKey(ticketKey);
        ticket.setTitle(cleanTitle);
        ticket.setDescription(cleanDesc);
        ticket.setStatus("open");
        ticket.setPriority(cleanPriority);
        ticket.setCategory(cleanCategory);
        ticket.setRequesterName(reqName);
        ticket.setRequesterEmail(reqEmail);
        ticket.setRequesterAvatar(employeeService.computeInitials(reqName, "U"));

        if ("SERVICE_PROVIDER".equals(principal.getRole()) || "ADMIN".equals(principal.getRole())) {
            ticket.setAssigneeName(principal.getName());
            ticket.setAssigneeEmail(principal.getEmail());
            ticket.setAssigneeAvatar(principal.getAvatar());
        }

        ticket.setAffectedUsers(new ArrayList<>(List.of(reqEmail)));
        ticket.setBlastRadius(1);
        ticket.setTags(new ArrayList<>(List.of(cleanCategory)));
        ticket.setSlaTargetTime(slaTargetTime);
        ticket.setSlaDisplay(prioHours + "h 00m left");
        ticket.setSlaStatus("ok");
        ticket.setActiveInQueue(true);

        ticket.addTimelineEntry(new TicketTimelineEntry(
                reqName,
                "customer",
                !cleanDesc.equals("No description provided.") ? cleanDesc : cleanTitle,
                Instant.now()
        ));

        if (files != null) {
            for (MultipartFile file : files) {
                if (file == null || file.isEmpty()) continue;
                if (file.getSize() > 5L * 1024 * 1024) {
                    throw new ApiException(HttpStatus.BAD_REQUEST,
                            "File \"" + file.getOriginalFilename() + "\" exceeds the 5MB corporate attachment limit.");
                }
                try {
                    String contentType = file.getContentType() != null ? file.getContentType() : "application/octet-stream";
                    boolean isImg = contentType.startsWith("image/");
                    String origName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "attachment";
                    ticket.addAttachment(new TicketAttachment(
                            origName,
                            formatFileSize(file.getSize()),
                            contentType,
                            isImg,
                            file.getBytes()
                    ));
                } catch (IOException ex) {
                    throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to read uploaded attachment.");
                }
            }
        }

        Ticket saved = ticketRepository.save(ticket);
        AuditVaultEntry vault = recordVaultAction(saved, "CREATED", principal.getEmail());
        return toDto(saved, "EMPLOYEE".equals(principal.getRole()), vault);
    }

    @Transactional
    public TicketDto updateStatus(String ticketKey, String newStatus, ServDeskPrincipal principal) {
        requireSupportOrAdmin(principal);
        String cleanStatus = normalizeStatus(newStatus);

        Ticket ticket = ticketRepository.findByTicketKey(ticketKey)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ticket not found: " + ticketKey));

        ticket.setStatus(cleanStatus);
        ticket.setUpdatedAt(Instant.now());

        if ("resolved".equals(cleanStatus)) {
            ticket.setSlaDisplay("Resolved");
            ticket.setSlaStatus("ok");
            if (ticket.getBlastRadius() > 1) {
                ticket.addTimelineEntry(new TicketTimelineEntry(
                        principal.getName() + " (" + principal.getRole() + ")",
                        "customer",
                        "[BROADCAST RESOLUTION] Master incident resolved. All " + ticket.getBlastRadius()
                                + " subscribed corporate employees have been notified.",
                        Instant.now()
                ));
            }
        }

        Ticket saved = ticketRepository.save(ticket);
        AuditVaultEntry vault = recordVaultAction(saved, "STATUS_" + cleanStatus.toUpperCase(), principal.getEmail());
        return toDto(saved, false, vault);
    }

    @Transactional
    public TicketDto updatePriority(String ticketKey, String newPriority, ServDeskPrincipal principal) {
        requireSupportOrAdmin(principal);
        String cleanPriority = normalizePriority(newPriority);

        Ticket ticket = ticketRepository.findByTicketKey(ticketKey)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ticket not found: " + ticketKey));

        ticket.setPriority(cleanPriority);
        ticket.setUpdatedAt(Instant.now());

        Ticket saved = ticketRepository.save(ticket);
        AuditVaultEntry vault = recordVaultAction(saved, "PRIORITY_" + cleanPriority.toUpperCase(), principal.getEmail());
        return toDto(saved, false, vault);
    }

    @Transactional
    public TicketDto updateAssignee(String ticketKey, String assigneeName, ServDeskPrincipal principal) {
        requireSupportOrAdmin(principal);

        Ticket ticket = ticketRepository.findByTicketKey(ticketKey)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ticket not found: " + ticketKey));

        if (assigneeName == null || assigneeName.isBlank()) {
            ticket.setAssigneeName(null);
            ticket.setAssigneeEmail(null);
            ticket.setAssigneeAvatar(null);
        } else {
            Employee staff = employeeRepository.findAll().stream()
                    .filter(e -> e.getName().equalsIgnoreCase(assigneeName.trim()))
                    .findFirst()
                    .orElse(null);
            if (staff != null) {
                ticket.setAssigneeName(staff.getName());
                ticket.setAssigneeEmail(staff.getEmail());
                ticket.setAssigneeAvatar(staff.getAvatar());
            } else {
                ticket.setAssigneeName(assigneeName.trim());
                ticket.setAssigneeEmail("");
                ticket.setAssigneeAvatar(employeeService.computeInitials(assigneeName, "ST"));
            }
        }

        ticket.setUpdatedAt(Instant.now());
        Ticket saved = ticketRepository.save(ticket);
        AuditVaultEntry vault = recordVaultAction(saved, "ASSIGNED", principal.getEmail());
        return toDto(saved, false, vault);
    }

    @Transactional
    public TicketDto addReply(String ticketKey, ReplyRequest req, ServDeskPrincipal principal) {
        String content = req.getContent() != null ? req.getContent().trim() : "";
        if (content.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Reply content cannot be empty.");
        }

        Ticket ticket = ticketRepository.findByTicketKey(ticketKey)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ticket not found: " + ticketKey));

        boolean isEmployee = "EMPLOYEE".equals(principal.getRole());
        if (isEmployee && !isVisibleToEmployee(ticket, principal.getEmail())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You do not have access to reply on this ticket.");
        }

        String mode = "internal".equalsIgnoreCase(req.getType()) ? "internal" : "customer";
        if (isEmployee && "internal".equals(mode)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Corporate employees cannot post internal support notes.");
        }

        ticket.addTimelineEntry(new TicketTimelineEntry(
                principal.getName() + " (" + principal.getRole() + ")",
                mode,
                content,
                Instant.now()
        ));
        ticket.setUpdatedAt(Instant.now());

        Ticket saved = ticketRepository.save(ticket);
        AuditVaultEntry vault = recordVaultAction(saved, "REPLIED", principal.getEmail());
        return toDto(saved, isEmployee, vault);
    }

    @Transactional
    public TicketDto submitCsat(String ticketKey, CsatRequest req, ServDeskPrincipal principal) {
        if (req.getScore() == null || req.getScore() < 1 || req.getScore() > 5) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CSAT score must be between 1 and 5 stars.");
        }

        Ticket ticket = ticketRepository.findByTicketKey(ticketKey)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ticket not found: " + ticketKey));

        if (!"resolved".equals(ticket.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CSAT ratings can only be submitted for resolved tickets.");
        }

        if (ticket.getCsatScore() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "CSAT feedback has already been submitted for this ticket.");
        }

        String feedback = (req.getFeedback() != null && !req.getFeedback().isBlank())
                ? req.getFeedback().trim()
                : "Satisfactory resolution.";

        ticket.setCsatScore(req.getScore());
        ticket.setCsatFeedback(feedback);
        ticket.setCsatRatedAt(Instant.now());
        ticket.setCsatRatedBy(principal.getName());

        ticket.addTimelineEntry(new TicketTimelineEntry(
                principal.getName() + " (Corporate Employee)",
                "customer",
                "Submitted " + req.getScore() + "-Star CSAT Rating: \"" + feedback + "\"",
                Instant.now()
        ));
        ticket.setUpdatedAt(Instant.now());

        Ticket saved = ticketRepository.save(ticket);
        AuditVaultEntry vault = recordVaultAction(saved, "CSAT_RATED", principal.getEmail());
        return toDto(saved, "EMPLOYEE".equals(principal.getRole()), vault);
    }

    @Transactional
    public TicketDto subscribeToOutage(String ticketKey, ServDeskPrincipal principal) {
        Ticket ticket = ticketRepository.findByTicketKey(ticketKey)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Incident not found: " + ticketKey));

        if ("resolved".equals(ticket.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This incident is already resolved.");
        }

        String userEmail = principal.getEmail().toLowerCase();
        boolean alreadySubscribed = ticket.getAffectedUsers().stream()
                .anyMatch(e -> e.equalsIgnoreCase(userEmail));

        if (!alreadySubscribed) {
            ticket.getAffectedUsers().add(userEmail);
            ticket.setBlastRadius(ticket.getAffectedUsers().size());

            boolean autoEscalated = false;
            if (ticket.getBlastRadius() >= autoEscalationThreshold && !"critical".equals(ticket.getPriority())) {
                ticket.setPriority("critical");
                ticket.setSlaDisplay("1h left");
                ticket.setSlaStatus("warning");
                ticket.setSlaTargetTime(Instant.now().toEpochMilli() + 3600_000L);
                autoEscalated = true;
            }

            ticket.addTimelineEntry(new TicketTimelineEntry(
                    principal.getName() + " (Corporate Employee)",
                    "customer",
                    "Confirmed affected by this incident (+1 Impacted User). Subscribed to resolution alerts.",
                    Instant.now()
            ));

            if (autoEscalated) {
                ticket.addTimelineEntry(new TicketTimelineEntry(
                        "System Sentinel",
                        "internal",
                        "Priority automatically escalated to CRITICAL: Incident blast radius reached "
                                + ticket.getBlastRadius() + " affected corporate employees.",
                        Instant.now()
                ));
            }

            ticket.setUpdatedAt(Instant.now());
            ticket = ticketRepository.save(ticket);
            AuditVaultEntry vault = recordVaultAction(ticket, "OUTAGE_SUBSCRIBED", principal.getEmail());
            return toDto(ticket, "EMPLOYEE".equals(principal.getRole()), vault);
        }

        AuditVaultEntry vault = vaultRepository.findByTicketKey(ticketKey).orElse(null);
        return toDto(ticket, "EMPLOYEE".equals(principal.getRole()), vault);
    }

    @Transactional(readOnly = true)
    public TicketDto findSimilarOutage(String input) {
        if (input == null || input.trim().length() < 3) return null;

        String normalized = input.toLowerCase().replaceAll("[^a-z0-9\\s]", " ");
        List<String> tokens = Arrays.stream(normalized.split("\\s+"))
                .filter(w -> w.length() >= 3)
                .toList();
        if (tokens.isEmpty()) return null;

        List<Ticket> candidates = ticketRepository.findByActiveInQueueTrueAndStatusNotOrderByUpdatedAtDesc("resolved");
        for (Ticket ticket : candidates) {
            String ticketStr = (ticket.getTitle() + " " + ticket.getCategory() + " " + String.join(" ", ticket.getTags()))
                    .toLowerCase();

            for (String token : tokens) {
                if (ticketStr.contains(token)) {
                    return toDto(ticket, true, null);
                }
                for (List<String> aliasList : CLUSTER_ALIASES.values()) {
                    if (aliasList.contains(token) && aliasList.stream().anyMatch(ticketStr::contains)) {
                        return toDto(ticket, true, null);
                    }
                }
            }
        }
        return null;
    }

    @Transactional
    public void clearActiveQueue(ServDeskPrincipal principal) {
        requireSupportOrAdmin(principal);
        List<Ticket> active = ticketRepository.findByActiveInQueueTrueOrderByCreatedAtDesc();
        for (Ticket t : active) {
            t.setActiveInQueue(false);
        }
        ticketRepository.saveAll(active);
    }

    @Transactional(readOnly = true)
    public List<TicketDto> getPermanentVault(ServDeskPrincipal principal) {
        List<AuditVaultEntry> entries = vaultRepository.findAllByOrderByArchivedAtDesc();
        Map<String, Ticket> ticketMap = ticketRepository.findAllByOrderByUpdatedAtDesc().stream()
                .collect(Collectors.toMap(Ticket::getTicketKey, t -> t, (a, b) -> a));

        String role = principal.getRole();
        String email = principal.getEmail().toLowerCase();
        String name = principal.getName();

        List<TicketDto> result = new ArrayList<>();
        for (AuditVaultEntry entry : entries) {
            Ticket t = ticketMap.get(entry.getTicketKey());
            if ("EMPLOYEE".equals(role)) {
                boolean allowed = entry.getRequesterEmail().equalsIgnoreCase(email)
                        || (t != null && isVisibleToEmployee(t, email));
                if (!allowed) continue;
            } else if ("SERVICE_PROVIDER".equals(role)) {
                boolean assigned = entry.getAssigneeEmail() != null && entry.getAssigneeEmail().equalsIgnoreCase(email);
                boolean authored = t != null && t.getTimeline().stream()
                        .anyMatch(tl -> tl.getAuthor() != null && tl.getAuthor().contains(name));
                if (!assigned && !authored) continue;
            }

            if (t != null) {
                result.add(toDto(t, "EMPLOYEE".equals(role), entry));
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public TicketAttachment getAttachment(String ticketKey, Long attachmentId, ServDeskPrincipal principal) {
        Ticket ticket = ticketRepository.findByTicketKey(ticketKey)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ticket not found."));

        if ("EMPLOYEE".equals(principal.getRole()) && !isVisibleToEmployee(ticket, principal.getEmail())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Access denied to this attachment.");
        }

        return attachmentRepository.findByIdAndTicketTicketKey(attachmentId, ticketKey)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Attachment not found."));
    }

    public AuditVaultEntry recordVaultAction(Ticket ticket, String actionType, String actorEmail) {
        AuditVaultEntry entry = vaultRepository.findByTicketKey(ticket.getTicketKey())
                .orElseGet(AuditVaultEntry::new);

        entry.setTicketKey(ticket.getTicketKey());
        entry.setLastAction(actionType);
        entry.setActorEmail(actorEmail != null ? actorEmail : "system@myserv.com");
        entry.setSnapshotTitle(ticket.getTitle());
        entry.setSnapshotCategory(ticket.getCategory());
        entry.setSnapshotStatus(ticket.getStatus());
        entry.setSnapshotPriority(ticket.getPriority());
        entry.setRequesterName(ticket.getRequesterName());
        entry.setRequesterEmail(ticket.getRequesterEmail());
        entry.setAssigneeName(ticket.getAssigneeName());
        entry.setAssigneeEmail(ticket.getAssigneeEmail());
        entry.setAssigneeAvatar(ticket.getAssigneeAvatar());
        entry.setArchivedAt(Instant.now());

        return vaultRepository.save(entry);
    }

    private boolean isVisibleToEmployee(Ticket ticket, String email) {
        if (email == null) return false;
        if (ticket.getRequesterEmail() != null && ticket.getRequesterEmail().equalsIgnoreCase(email)) {
            return true;
        }
        return ticket.getAffectedUsers() != null && ticket.getAffectedUsers().stream()
                .anyMatch(e -> e.equalsIgnoreCase(email));
    }

    private void requireSupportOrAdmin(ServDeskPrincipal principal) {
        if ("EMPLOYEE".equals(principal.getRole())) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Permission Denied: Corporate employees cannot modify triage status or queue state.");
        }
    }

    private String normalizeStatus(String status) {
        if (status == null) return "open";
        String clean = status.trim().toLowerCase();
        if (!List.of("open", "progress", "review", "resolved").contains(clean)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid ticket status: " + status);
        }
        return clean;
    }

    private String normalizePriority(String priority) {
        if (priority == null) return "medium";
        String clean = priority.trim().toLowerCase();
        if (!List.of("low", "medium", "high", "critical").contains(clean)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid ticket priority: " + priority);
        }
        return clean;
    }

    public TicketDto toDto(Ticket ticket, boolean hideInternalNotes, AuditVaultEntry vault) {
        TicketDto dto = new TicketDto();
        dto.setId(ticket.getTicketKey());
        dto.setTitle(ticket.getTitle());
        dto.setDescription(ticket.getDescription());
        dto.setStatus(ticket.getStatus());
        dto.setPriority(ticket.getPriority());
        dto.setCategory(ticket.getCategory());
        dto.setRequester(new PersonRefDto(ticket.getRequesterName(), ticket.getRequesterEmail(), ticket.getRequesterAvatar()));

        if (ticket.getAssigneeName() != null && !ticket.getAssigneeName().isBlank()) {
            dto.setAssignee(new PersonRefDto(ticket.getAssigneeName(), ticket.getAssigneeEmail(), ticket.getAssigneeAvatar()));
        } else {
            dto.setAssignee(null);
        }

        dto.setAffectedUsers(new ArrayList<>(ticket.getAffectedUsers()));
        dto.setBlastRadius(ticket.getBlastRadius());
        dto.setTags(new ArrayList<>(ticket.getTags()));
        dto.setSla(ticket.getSlaDisplay());
        dto.setSlaStatus(ticket.getSlaStatus());
        dto.setSlaTargetTime(ticket.getSlaTargetTime());
        dto.setCreatedAt(formatRelativeTime(ticket.getCreatedAt()));
        dto.setUpdatedAt(formatRelativeTime(ticket.getUpdatedAt()));

        List<AttachmentMetaDto> attDtos = ticket.getAttachments().stream()
                .map(att -> new AttachmentMetaDto(
                        att.getId(),
                        att.getFileName(),
                        att.getFileSizeDisplay(),
                        att.getContentType(),
                        att.isImage(),
                        "/api/tickets/" + ticket.getTicketKey() + "/attachments/" + att.getId()
                ))
                .collect(Collectors.toList());
        dto.setAttachments(attDtos);

        if (ticket.getCsatScore() != null) {
            dto.setCsat(new CsatDto(
                    ticket.getCsatScore(),
                    ticket.getCsatFeedback(),
                    formatRelativeTime(ticket.getCsatRatedAt()),
                    ticket.getCsatRatedBy()
            ));
        }

        List<TimelineItemDto> tlDtos = ticket.getTimeline().stream()
                .filter(item -> !(hideInternalNotes && "internal".equalsIgnoreCase(item.getType())))
                .map(item -> new TimelineItemDto(
                        item.getAuthor(),
                        item.getType(),
                        formatRelativeTime(item.getCreatedAt()),
                        item.getContent()
                ))
                .collect(Collectors.toList());
        dto.setTimeline(tlDtos);

        if (vault != null) {
            dto.setLastAction(vault.getLastAction());
            dto.setArchivedAt(VAULT_DATE_FMT.format(vault.getArchivedAt()));
        }

        return dto;
    }

    private String formatRelativeTime(Instant instant) {
        if (instant == null) return "Just now";
        Duration diff = Duration.between(instant, Instant.now());
        long secs = Math.max(0, diff.getSeconds());
        if (secs < 60) return "Just now";
        long mins = secs / 60;
        if (mins < 60) return mins + "m ago";
        long hours = mins / 60;
        if (hours < 24) return hours + "h ago";
        long days = hours / 24;
        return days + "d ago";
    }

    private String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
