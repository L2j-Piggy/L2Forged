DROP TABLE IF EXISTS `launcher_deliveries`;
CREATE TABLE IF NOT EXISTS `launcher_deliveries` (
  `num` INT NOT NULL AUTO_INCREMENT,
  `orderId` CHAR(36) NOT NULL,
  `line` TINYINT UNSIGNED NOT NULL,
  `login` VARCHAR(45) NOT NULL,
  `charId` INT UNSIGNED NOT NULL,
  `itemId` INT UNSIGNED NOT NULL,
  `itemCount` BIGINT UNSIGNED NOT NULL,
  `created` bigint(13) unsigned NOT NULL,
  PRIMARY KEY (`num`),
  UNIQUE KEY `order_line` (`orderId`,`line`),
  KEY `login` (`login`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
