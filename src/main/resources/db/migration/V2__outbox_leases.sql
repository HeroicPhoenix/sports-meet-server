ALTER TABLE outbox ADD COLUMN lease_owner VARCHAR(36) NULL,
 ADD COLUMN lease_until TIMESTAMP(6) NULL,
 ADD COLUMN delivered_at TIMESTAMP(6) NULL,
 ADD INDEX ix_outbox_lease(status,lease_until,id);
