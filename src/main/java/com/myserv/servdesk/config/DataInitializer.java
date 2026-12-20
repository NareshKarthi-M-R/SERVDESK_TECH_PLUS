package com.myserv.servdesk.config;

import com.myserv.servdesk.model.*;
import com.myserv.servdesk.repository.AuditVaultRepository;
import com.myserv.servdesk.repository.EmployeeRepository;
import com.myserv.servdesk.repository.TicketRepository;
import com.myserv.servdesk.service.TicketService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
public class DataInitializer implements CommandLineRunner {

    private final EmployeeRepository employeeRepository;
    private final TicketRepository ticketRepository;
    private final AuditVaultRepository vaultRepository;
    private final PasswordEncoder passwordEncoder;
    private final TicketService ticketService;

    public DataInitializer(EmployeeRepository employeeRepository,
                           TicketRepository ticketRepository,
                           AuditVaultRepository vaultRepository,
                           PasswordEncoder passwordEncoder,
                           TicketService ticketService) {
        this.employeeRepository = employeeRepository;
        this.ticketRepository = ticketRepository;
        this.vaultRepository = vaultRepository;
        this.passwordEncoder = passwordEncoder;
        this.ticketService = ticketService;
    }

    @Override
    @Transactional
    public void run(String... args) {
        seedEmployeesIfEmpty();
        seedTicketsIfEmpty();
    }

    private void seedEmployeesIfEmpty() {
        if (employeeRepository.count() > 0) return;

        employeeRepository.saveAll(List.of(
                new Employee("David Vance", "admin@myserv.com",
                        passwordEncoder.encode("admin123"), Role.ADMIN,
                        "Engineering & Governance", "DV", false),
                new Employee("Alex Rivera", "alex.rivera@myserv.com",
                        passwordEncoder.encode("alex."), Role.SERVICE_PROVIDER,
                        "IT Support Tier", "AR", false),
                new Employee("Sarah Jenkins", "sarah.jenkins@myserv.com",
                        passwordEncoder.encode("sarah"), Role.EMPLOYEE,
                        "Marketing & Sales", "SJ", false)
        ));
    }

    private void seedTicketsIfEmpty() {
        if (ticketRepository.count() > 0) return;

        Instant now = Instant.now();

        // TCK-1001: Active VPN Outage with 42m live timer & Blast Radius 3
        Ticket t1 = new Ticket();
        t1.setTicketKey("TCK-1001");
        t1.setTitle("VPN Gateway Connection Failure (Dallas DC)");
        t1.setDescription("Multiple staff reporting Cisco AnyConnect drops with code 403. Primary gateway routing unreachable.");
        t1.setStatus("progress");
        t1.setPriority("critical");
        t1.setCategory("Security / Auth");
        t1.setRequesterName("Sarah Jenkins");
        t1.setRequesterEmail("sarah.jenkins@myserv.com");
        t1.setRequesterAvatar("SJ");
        t1.setAssigneeName("Alex Rivera");
        t1.setAssigneeEmail("alex.rivera@myserv.com");
        t1.setAssigneeAvatar("AR");
        t1.setAffectedUsers(List.of("sarah.jenkins@myserv.com", "marcus.chen@myserv.com", "elena.rostova@myserv.com"));
        t1.setBlastRadius(3);
        t1.setTags(List.of("VPN", "Security / Auth", "Infrastructure"));
        t1.setSlaTargetTime(now.plus(42, ChronoUnit.MINUTES).toEpochMilli());
        t1.setSlaDisplay("42m left");
        t1.setSlaStatus("warning");
        t1.setCreatedAt(now.minus(25, ChronoUnit.MINUTES));
        t1.setUpdatedAt(now);
        t1.addTimelineEntry(new TicketTimelineEntry("Sarah Jenkins", "customer",
                "VPN gateway fails when authenticating with corporate credentials.", now.minus(25, ChronoUnit.MINUTES)));
        t1.addTimelineEntry(new TicketTimelineEntry("Alex Rivera (IT Support Tier)", "internal",
                "Identified tunnel interface flap on Cisco router. Resetting daemon.", now.minus(18, ChronoUnit.MINUTES)));
        t1.addTimelineEntry(new TicketTimelineEntry("Marcus Chen (Corporate Employee)", "customer",
                "Confirmed affected by this incident (+1 Impacted User). Subscribed to resolution alerts.", now.minus(12, ChronoUnit.MINUTES)));

        // TCK-1002: Open ticket for Kanban drag-and-drop
        Ticket t2 = new Ticket();
        t2.setTicketKey("TCK-1002");
        t2.setTitle("Figma Enterprise SSO License Access Provisioning");
        t2.setDescription("Requesting Enterprise design seat assignment for Q4 design sprint.");
        t2.setStatus("open");
        t2.setPriority("medium");
        t2.setCategory("Frontend UI");
        t2.setRequesterName("Alex Rivera");
        t2.setRequesterEmail("alex.rivera@myserv.com");
        t2.setRequesterAvatar("AR");
        t2.setAffectedUsers(List.of("alex.rivera@myserv.com"));
        t2.setBlastRadius(1);
        t2.setTags(List.of("Frontend UI", "SSO"));
        t2.setSlaTargetTime(now.plus(18, ChronoUnit.HOURS).toEpochMilli());
        t2.setSlaDisplay("18h left");
        t2.setSlaStatus("ok");
        t2.setCreatedAt(now.minus(1, ChronoUnit.HOURS));
        t2.setUpdatedAt(now.minus(1, ChronoUnit.HOURS));
        t2.addTimelineEntry(new TicketTimelineEntry("Alex Rivera", "customer",
                "Figma seat invite needed for product design sprint.", now.minus(1, ChronoUnit.HOURS)));

        // TCK-1003: Review ticket with diagnostic log attachment
        Ticket t3 = new Ticket();
        t3.setTicketKey("TCK-1003");
        t3.setTitle("MacBook Pro M3 Thermal Throttling & Battery Drain");
        t3.setDescription("Battery health dropped below 80% with kernel task cpu spike above 300%. Hardware diagnostic required.");
        t3.setStatus("review");
        t3.setPriority("high");
        t3.setCategory("IT Equipment");
        t3.setRequesterName("David Vance");
        t3.setRequesterEmail("admin@myserv.com");
        t3.setRequesterAvatar("DV");
        t3.setAssigneeName("Alex Rivera");
        t3.setAssigneeEmail("alex.rivera@myserv.com");
        t3.setAssigneeAvatar("AR");
        t3.setAffectedUsers(List.of("admin@myserv.com"));
        t3.setBlastRadius(1);
        t3.setTags(List.of("IT Equipment", "Hardware"));
        t3.setSlaTargetTime(now.plus(2, ChronoUnit.HOURS).toEpochMilli());
        t3.setSlaDisplay("2h left");
        t3.setSlaStatus("ok");
        t3.setCreatedAt(now.minus(3, ChronoUnit.HOURS));
        t3.setUpdatedAt(now.minus(30, ChronoUnit.MINUTES));
        t3.addAttachment(new TicketAttachment(
                "kernel_task_diagnostic.log",
                "14.2 KB",
                "text/plain",
                false,
                "CPU Usage: 320% kernel_task\nThermal Pressure: Heavy\nBattery Cycle Count: 412\nCondition: Service Recommended"
                        .getBytes(StandardCharsets.UTF_8)
        ));
        t3.addTimelineEntry(new TicketTimelineEntry("David Vance", "customer",
                "High kernel_task battery drain under normal load.", now.minus(3, ChronoUnit.HOURS)));

        // TCK-1000: Resolved ticket with 5-star CSAT feedback
        Ticket t4 = new Ticket();
        t4.setTicketKey("TCK-1000");
        t4.setTitle("Corporate Slack Multi-Factor Auth Key Reset");
        t4.setDescription("New corporate phone provisioned, need MFA token re-sync for internal Slack workspace.");
        t4.setStatus("resolved");
        t4.setPriority("medium");
        t4.setCategory("Security / Auth");
        t4.setRequesterName("Sarah Jenkins");
        t4.setRequesterEmail("sarah.jenkins@myserv.com");
        t4.setRequesterAvatar("SJ");
        t4.setAssigneeName("Alex Rivera");
        t4.setAssigneeEmail("alex.rivera@myserv.com");
        t4.setAssigneeAvatar("AR");
        t4.setAffectedUsers(List.of("sarah.jenkins@myserv.com"));
        t4.setBlastRadius(1);
        t4.setTags(List.of("Security / Auth", "MFA"));
        t4.setSlaDisplay("Resolved");
        t4.setSlaStatus("ok");
        t4.setCreatedAt(now.minus(5, ChronoUnit.HOURS));
        t4.setUpdatedAt(now.minus(2, ChronoUnit.HOURS));
        t4.setCsatScore(5);
        t4.setCsatFeedback("Instant unlock by Alex Rivera in 8 mins! Great support.");
        t4.setCsatRatedAt(now.minus(2, ChronoUnit.HOURS));
        t4.setCsatRatedBy("Sarah Jenkins");
        t4.addTimelineEntry(new TicketTimelineEntry("Sarah Jenkins", "customer",
                "Need MFA seed reset for Slack.", now.minus(5, ChronoUnit.HOURS)));
        t4.addTimelineEntry(new TicketTimelineEntry("Alex Rivera (IT Support Tier)", "customer",
                "MFA seed re-generated and sent via secure corporate SMS. Issue resolved.", now.minus(2, ChronoUnit.HOURS)));

        List<Ticket> saved = ticketRepository.saveAll(List.of(t1, t2, t3, t4));
        if (vaultRepository.count() == 0) {
            for (Ticket t : saved) {
                ticketService.recordVaultAction(t, "SEEDED", "system@myserv.com");
            }
        }
    }
}
