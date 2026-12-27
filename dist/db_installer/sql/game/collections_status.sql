DROP TABLE IF EXISTS `collections_status`;
CREATE TABLE IF NOT EXISTS `collections_status` (
  `accountName` VARCHAR(45) NOT NULL DEFAULT '',
  `collectionId` int UNSIGNED NOT NULL DEFAULT 0,
  `expireTime` bigint UNSIGNED NOT NULL DEFAULT 0,
  `rewardClaimed` tinyint UNSIGNED NOT NULL DEFAULT 0,
  PRIMARY KEY (`accountName`,`collectionId`)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
