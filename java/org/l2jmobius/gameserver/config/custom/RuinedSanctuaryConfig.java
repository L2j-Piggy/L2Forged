package org.l2jmobius.gameserver.config.custom;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.logging.Logger;

import org.l2jmobius.commons.util.ConfigReader;

/**
 * Configuration loader for Ruined Sanctuary instance and Daily Mission 1558.
 */
public class RuinedSanctuaryConfig
{
	private static final Logger LOGGER = Logger.getLogger(RuinedSanctuaryConfig.class.getName());
	private static final String CONFIG_FILE = "./config/Custom/RuinedSanctuary.ini";
	private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
	
	public static boolean MISSION_ENABLED = true;
	public static boolean MISSION_USE_DATE_WINDOW = false;
	public static LocalDateTime MISSION_START_DATE = LocalDateTime.of(2026, 10, 21, 10, 0);
	public static LocalDateTime MISSION_END_DATE = LocalDateTime.of(2026, 11, 11, 10, 0);
	
	public static int COMBAT_POWER_THRESHOLD = 1400;
	public static int MAX_GROUP_SIZE = 9;
	
	public static int PURIFICATION_GAUGE_MAX = 100;
	public static int SOLDIER_GAUGE_GAIN = 8;
	public static int GUARDIAN_GAUGE_GAIN = 12;
	public static int MAGUEN_DEATH_GAUGE_PENALTY = 25;
	public static int PRIEST_FAST_KILL_SECONDS = 15;
	public static int PRIEST_FAST_GAUGE_BONUS = 25;
	public static int PRIEST_NORMAL_GAUGE_BONUS = 15;
	
	public static int LIFE_BINDER_SYNC_WINDOW_SECONDS = 3;
	
	public static int MINION_HEAL_ON_WRONG_TARGET_CHANCE = 50;
	public static int MINION_HEAL_PERCENT = 10;
	
	public static void load()
	{
		final ConfigReader config = new ConfigReader(CONFIG_FILE);
		MISSION_ENABLED = config.getBoolean("MissionEnabled", true);
		MISSION_USE_DATE_WINDOW = config.getBoolean("MissionUseDateWindow", false);
		MISSION_START_DATE = parseDate(config.getString("MissionStartDate", "2026-10-21 10:00"), LocalDateTime.of(2026, 10, 21, 10, 0));
		MISSION_END_DATE = parseDate(config.getString("MissionEndDate", "2026-11-11 10:00"), LocalDateTime.of(2026, 11, 11, 10, 0));
		COMBAT_POWER_THRESHOLD = Math.max(0, config.getInt("CombatPowerThreshold", 1400));
		MAX_GROUP_SIZE = Math.max(1, config.getInt("MaxGroupSize", 9));
		PURIFICATION_GAUGE_MAX = Math.max(10, config.getInt("PurificationGaugeMax", 100));
		SOLDIER_GAUGE_GAIN = Math.max(1, config.getInt("SoldierGaugeGain", 8));
		GUARDIAN_GAUGE_GAIN = Math.max(1, config.getInt("GuardianGaugeGain", 12));
		MAGUEN_DEATH_GAUGE_PENALTY = Math.max(0, config.getInt("MaguenDeathGaugePenalty", 25));
		PRIEST_FAST_KILL_SECONDS = Math.max(1, config.getInt("PriestFastKillSeconds", 15));
		PRIEST_FAST_GAUGE_BONUS = Math.max(1, config.getInt("PriestFastGaugeBonus", 25));
		PRIEST_NORMAL_GAUGE_BONUS = Math.max(1, config.getInt("PriestNormalGaugeBonus", 15));
		LIFE_BINDER_SYNC_WINDOW_SECONDS = Math.max(1, config.getInt("LifeBinderSyncWindowSeconds", 3));
		MINION_HEAL_ON_WRONG_TARGET_CHANCE = Math.max(0, Math.min(100, config.getInt("MinionHealOnWrongTargetChance", 50)));
		MINION_HEAL_PERCENT = Math.max(1, Math.min(100, config.getInt("MinionHealPercent", 10)));
	}
	
	private static LocalDateTime parseDate(String raw, LocalDateTime fallback)
	{
		try
		{
			return LocalDateTime.parse(raw.trim(), DATE_TIME_FORMATTER);
		}
		catch (DateTimeParseException e)
		{
			LOGGER.warning("RuinedSanctuaryConfig: Invalid date '" + raw + "', using default " + fallback);
			return fallback;
		}
	}
	
	public static boolean isMissionActiveNow()
	{
		if (!MISSION_ENABLED)
		{
			return false;
		}
		if (!MISSION_USE_DATE_WINDOW)
		{
			return true;
		}
		final LocalDateTime now = LocalDateTime.now();
		return !now.isBefore(MISSION_START_DATE) && !now.isAfter(MISSION_END_DATE);
	}
}