-- Track device session metadata on refresh_token so users can inspect and revoke individual sessions.
ALTER TABLE `refresh_token`
  ADD COLUMN `user_agent` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  ADD COLUMN `ip_address` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  ADD COLUMN `last_used_at` datetime DEFAULT NULL;
