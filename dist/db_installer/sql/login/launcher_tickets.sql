DROP TABLE IF EXISTS `launcher_tickets`;
CREATE TABLE IF NOT EXISTS `launcher_tickets` (
  `ticket` CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `login` VARCHAR(45) NOT NULL,
  `expires` bigint(13) unsigned NOT NULL,
  PRIMARY KEY (`ticket`)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
