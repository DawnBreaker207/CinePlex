-- V11__combo_orders_version.sql: Optimistic locking version column for concurrent combo pickup safety
ALTER TABLE `combo_orders`
  ADD COLUMN `version` bigint NOT NULL DEFAULT 0;
