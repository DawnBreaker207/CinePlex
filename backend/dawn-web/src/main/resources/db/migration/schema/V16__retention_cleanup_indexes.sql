-- V16__retention_cleanup_indexes.sql: Composite/range indexes for chunked nightly retention deletes
CREATE INDEX `idx_outbox_status_updated` ON `outbox` (`status`, `updated_at`);
CREATE INDEX `idx_processed_events_at` ON `processed_events` (`processed_at`);
CREATE INDEX `idx_refresh_token_created_expiry` ON `refresh_token` (`created_at`, `expiry_date`);
