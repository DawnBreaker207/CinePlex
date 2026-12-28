-- Align admin_permissions table with AbstractMappedEntity (updated_at column)
ALTER TABLE admin_permissions
    ADD COLUMN updated_at DATETIME NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP;
