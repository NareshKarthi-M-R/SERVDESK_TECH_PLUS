-- Optional manual SQL setup script (Hibernate ddl-auto=update also creates tables automatically)
CREATE DATABASE IF NOT EXISTS servdesk_tech
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE servdesk_tech;

CREATE TABLE IF NOT EXISTS employees (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    email VARCHAR(180) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(32) NOT NULL,
    dept VARCHAR(120) NOT NULL,
    avatar VARCHAR(10) NOT NULL,
    password_changed BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS tickets (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ticket_key VARCHAR(32) NOT NULL UNIQUE,
    title VARCHAR(255) NOT NULL,
    description TEXT,
    status VARCHAR(32) NOT NULL,
    priority VARCHAR(32) NOT NULL,
    category VARCHAR(100) NOT NULL,
    requester_name VARCHAR(150) NOT NULL,
    requester_email VARCHAR(180) NOT NULL,
    requester_avatar VARCHAR(10) NOT NULL,
    assignee_name VARCHAR(150),
    assignee_email VARCHAR(180),
    assignee_avatar VARCHAR(10),
    blast_radius INT NOT NULL DEFAULT 1,
    sla_target_time BIGINT,
    sla_display VARCHAR(64),
    sla_status VARCHAR(32) NOT NULL DEFAULT 'ok',
    active_in_queue BOOLEAN NOT NULL DEFAULT TRUE,
    csat_score INT,
    csat_feedback VARCHAR(500),
    csat_rated_at TIMESTAMP NULL,
    csat_rated_by VARCHAR(150),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ticket_affected_users (
    ticket_id BIGINT NOT NULL,
    user_email VARCHAR(180) NOT NULL,
    CONSTRAINT fk_affected_ticket FOREIGN KEY (ticket_id) REFERENCES tickets(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS ticket_tags (
    ticket_id BIGINT NOT NULL,
    tag_name VARCHAR(80) NOT NULL,
    CONSTRAINT fk_tags_ticket FOREIGN KEY (ticket_id) REFERENCES tickets(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS ticket_timeline (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ticket_id BIGINT NOT NULL,
    author VARCHAR(180) NOT NULL,
    entry_type VARCHAR(32) NOT NULL,
    content TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_timeline_ticket FOREIGN KEY (ticket_id) REFERENCES tickets(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS ticket_attachments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ticket_id BIGINT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    file_size_display VARCHAR(40) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    is_image BOOLEAN NOT NULL DEFAULT FALSE,
    data LONGBLOB NOT NULL,
    uploaded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_attachment_ticket FOREIGN KEY (ticket_id) REFERENCES tickets(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS audit_vault (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ticket_key VARCHAR(32) NOT NULL,
    last_action VARCHAR(64) NOT NULL,
    actor_email VARCHAR(180) NOT NULL,
    snapshot_title VARCHAR(255) NOT NULL,
    snapshot_category VARCHAR(100) NOT NULL,
    snapshot_status VARCHAR(32) NOT NULL,
    snapshot_priority VARCHAR(32) NOT NULL,
    requester_name VARCHAR(150) NOT NULL,
    requester_email VARCHAR(180) NOT NULL,
    assignee_name VARCHAR(150),
    assignee_email VARCHAR(180),
    assignee_avatar VARCHAR(10),
    archived_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
