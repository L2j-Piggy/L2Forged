/*
 * Copyright (c) 2013 L2jMobius
 * 
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 * 
 * The above copyright notice and this permission notice shall be
 * included in all copies or substantial portions of the Software.
 * 
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR
 * IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */
package events.FireLord;

import java.io.File;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.logging.Logger;

import org.l2jmobius.commons.threads.ThreadPool;
import org.l2jmobius.commons.util.ConfigReader;
import org.l2jmobius.commons.util.Rnd;
import org.l2jmobius.gameserver.data.xml.SpawnData;
import org.l2jmobius.gameserver.entity.Location;
import org.l2jmobius.gameserver.entity.World;
import org.l2jmobius.gameserver.entity.actor.Npc;
import org.l2jmobius.gameserver.entity.actor.Player;
import org.l2jmobius.gameserver.entity.clan.Clan;
import org.l2jmobius.gameserver.entity.item.enums.ItemProcessType;
import org.l2jmobius.gameserver.entity.spawns.NpcSpawnTemplate;
import org.l2jmobius.gameserver.entity.spawns.SpawnGroup;
import org.l2jmobius.gameserver.entity.spawns.SpawnTemplate;
import org.l2jmobius.gameserver.handler.AbstractDailyMissionHandler;
import org.l2jmobius.gameserver.handler.AdminCommandHandler;
import org.l2jmobius.gameserver.handler.IAdminCommandHandler;
import org.l2jmobius.gameserver.mechanics.script.Script;
import org.l2jmobius.gameserver.network.serverpackets.Earthquake;
import org.l2jmobius.gameserver.network.serverpackets.ExShowScreenMessage;
import org.l2jmobius.gameserver.network.serverpackets.MagicSkillUse;
import org.l2jmobius.gameserver.network.serverpackets.dailymission.ExConnectedTimeAndGettableReward;
import org.l2jmobius.gameserver.network.serverpackets.dailymission.ExOneDayReceiveRewardList;

/**
 * Fire Lord (Blaze) open-world raid event in Blazing Swamp.<br>
 * Configured via {@code ./config/Eventos/FireLord.ini}.<br>
 * Controlled by {@code Enabled}, optional {@code StartDate}/{@code EndDate}, and admin command {@code //firelord}.
 */
public class FireLord extends Script implements IAdminCommandHandler
{
	private static final Logger LOGGER = Logger.getLogger(FireLord.class.getName());
	private static final String CONFIG_FILE = "./config/Eventos/FireLord.ini";
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
	private static final String[] ADMIN_COMMANDS =
	{
		"admin_firelord"
	};
	
	// NPCs
	private static final int NPC_CLAYE = 34208;
	private static final int NPC_BLAZE = 18530;
	private static final int NPC_LAVASAURUS = 18531;
	private static final int NPC_SCARLET_WORKER = 18532;
	private static final int NPC_FOLLOWER_LAVA = 18533;
	private static final int NPC_SCARLET_STAKATO = 18534;
	private static final int NPC_EVIL_WIZARD = 18535;
	private static final int NPC_RED_LANTERN = 18529;
	private static final int NPC_SKY_LANTERN = 18536;
	
	private static final int[] SUBORDINATE_IDS =
	{
		NPC_LAVASAURUS,
		NPC_SCARLET_WORKER,
		NPC_FOLLOWER_LAVA,
		NPC_SCARLET_STAKATO,
		NPC_EVIL_WIZARD
	};
	private static final int[] REINFORCEMENT_IDS =
	{
		NPC_LAVASAURUS,
		NPC_SCARLET_WORKER,
		NPC_SCARLET_STAKATO,
		NPC_EVIL_WIZARD
	};
	
	// Items
	private static final int ITEM_PURE_FLAME_CUBE = 95426;
	private static final int ITEM_RED_LANTERN = 93068;
	private static final int ITEM_TRANSFORMATION_SCROLL = 94814;
	private static final int ITEM_ENCHANT_WEAPON_A = 93268;
	private static final int ITEM_ENCHANT_ARMOR_A = 93269;
	private static final int ITEM_LEATHER_SCRAPS = 92911;
	private static final int ITEM_SOULSHOT_TICKET = 90907;
	private static final int ITEM_BEAN_SWEETS = 93689;
	
	// Town event pedestal coordinates (verified against BattleWithKeber / DefeatTheQueen)
	private static final Location[] CLAYE_PEDESTALS =
	{
		new Location(83332, 149161, -3384, 49151), // Giran
		new Location(147783, 25627, -1996, 28180), // Aden
		new Location(-14789, 123676, -3121, 7037) // Gludio
	};
	
	// Config
	private volatile boolean _enabled = false;
	private LocalDateTime _startDate;
	private LocalDateTime _endDate;
	private final List<Integer> _scheduleHours = new ArrayList<>();
	private int _teleportOpenMinutesBefore = 10;
	private int _teleportDurationMinutes = 70;
	private int _cleanupMinutesBeforeNext = 60;
	private int _minLevel = 76;
	private int _followerLavaCount = 100;
	private int _lavasaurusCount = 40;
	private int _scarletWorkerCount = 40;
	private int _scarletStakatoCount = 40;
	private int _evilWizardCount = 40;
	private int _blazeSummonKillPercent = 70;
	private int _reinforcementCountPerPhase = 25;
	private int _redLanternCount = 300;
	private int _skyLanternCount = 100;
	private double _lanternWeaponScrollChance = 5.0;
	private double _lanternArmorScrollChance = 5.0;
	private int _dailyClanXpReward = 10;
	private int _dailyResetHour = 6;
	private int _dailyResetMinute = 30;
	private Location _teleportLoc = new Location(140332, -24550, -1920);
	private Location _blazeSpawnLoc = new Location(142500, -25100, -2050);
	
	// Runtime state
	private final Set<Npc> _clayeSpawns = ConcurrentHashMap.newKeySet();
	private final Set<Npc> _activeMinions = ConcurrentHashMap.newKeySet();
	private final Set<Npc> _activeLanterns = ConcurrentHashMap.newKeySet();
	private volatile Npc _activeBlaze;
	private volatile boolean _eventActive;
	private volatile boolean _teleportOpen;
	private volatile boolean _raidRunning;
	private volatile boolean _blazeSummoned;
	private volatile boolean _blazeDefeated;
	private volatile boolean _phase80Triggered;
	private volatile boolean _phase60Triggered;
	private volatile int _followerLavaKilled;
	private volatile String _lastRaidKey = "";
	private volatile String _lastCleanupKey = "";
	private volatile LocalDate _lastMissionResetDate;
	
	// Daily mission tracking (reset at DailyResetHour:DailyResetMinute)
	private final Set<String> _blazeHitAccounts = ConcurrentHashMap.newKeySet();
	private final Set<String> _blazeClaimedAccounts = ConcurrentHashMap.newKeySet();
	private final Set<Integer> _swampHitPlayers = ConcurrentHashMap.newKeySet();
	private final Set<Integer> _swampClaimedPlayers = ConcurrentHashMap.newKeySet();
	private final Set<Integer> _clanLavaCompletedPlayers = ConcurrentHashMap.newKeySet();
	
	// Spawn cache from BlazingSwamp.xml
	private final List<Location> _swampSpawnPoints = new ArrayList<>();
	private ScheduledFuture<?> _schedulerTask;
	
	public FireLord()
	{
		loadConfig();
		
		addStartNpc(NPC_CLAYE);
		addFirstTalkId(NPC_CLAYE);
		addTalkId(NPC_CLAYE);
		
		addAttackId(NPC_BLAZE);
		addKillId(NPC_BLAZE);
		for (int id : SUBORDINATE_IDS)
		{
			addAttackId(id);
			addKillId(id);
		}
		addKillId(NPC_RED_LANTERN, NPC_SKY_LANTERN);
		
		AdminCommandHandler.getInstance().registerHandler(this);
		
		_lastMissionResetDate = computeMissionCycleDate(LocalDateTime.now());
		_schedulerTask = ThreadPool.scheduleAtFixedRate(this::onSchedulerTick, 5000, 30000);
		syncEventState(LocalDateTime.now());
		
		LOGGER.info("FireLord: Loaded (enabled=" + _enabled + ", active=" + _eventActive + ", hours=" + _scheduleHours + ").");
	}
	
	private void loadConfig()
	{
		final ConfigReader config = new ConfigReader(CONFIG_FILE);
		_enabled = config.getBoolean("Enabled", false);
		_startDate = parseDate(config.getString("StartDate", ""));
		_endDate = parseDate(config.getString("EndDate", ""));
		
		_scheduleHours.clear();
		final String hoursStr = config.getString("ScheduleHours", "11,21").trim();
		for (String part : hoursStr.split(","))
		{
			final String trimmed = part.trim();
			if (trimmed.isEmpty())
			{
				continue;
			}
			try
			{
				final int hour = Integer.parseInt(trimmed);
				if ((hour >= 0) && (hour <= 23) && !_scheduleHours.contains(hour))
				{
					_scheduleHours.add(hour);
				}
			}
			catch (NumberFormatException ignored)
			{
				LOGGER.warning("FireLord: Invalid hour in ScheduleHours: " + trimmed);
			}
		}
		Collections.sort(_scheduleHours);
		
		_teleportOpenMinutesBefore = Math.max(1, config.getInt("TeleportOpenMinutesBefore", 10));
		_teleportDurationMinutes = Math.max(1, config.getInt("TeleportDurationMinutes", 70));
		_cleanupMinutesBeforeNext = Math.max(1, config.getInt("CleanupMinutesBeforeNext", 60));
		_minLevel = Math.max(1, config.getInt("MinLevel", 76));
		
		_followerLavaCount = Math.max(1, config.getInt("FollowerLavaCount", 100));
		_lavasaurusCount = Math.max(0, config.getInt("LavasaurusCount", 40));
		_scarletWorkerCount = Math.max(0, config.getInt("ScarletWorkerCount", 40));
		_scarletStakatoCount = Math.max(0, config.getInt("ScarletStakatoCount", 40));
		_evilWizardCount = Math.max(0, config.getInt("EvilWizardCount", 40));
		_blazeSummonKillPercent = Math.max(1, Math.min(100, config.getInt("BlazeSummonKillPercent", 70)));
		_reinforcementCountPerPhase = Math.max(0, config.getInt("ReinforcementCountPerPhase", 25));
		
		_redLanternCount = Math.max(0, config.getInt("RedLanternCount", 300));
		_skyLanternCount = Math.max(0, config.getInt("SkyLanternCount", 100));
		_lanternWeaponScrollChance = Math.max(0.0, Math.min(100.0, config.getDouble("LanternWeaponScrollChance", 5.0)));
		_lanternArmorScrollChance = Math.max(0.0, Math.min(100.0, config.getDouble("LanternArmorScrollChance", 5.0)));
		
		_dailyClanXpReward = Math.max(0, config.getInt("DailyClanXpReward", 10));
		_dailyResetHour = Math.max(0, Math.min(23, config.getInt("DailyResetHour", 6)));
		_dailyResetMinute = Math.max(0, Math.min(59, config.getInt("DailyResetMinute", 30)));
		
		_teleportLoc = new Location(
			config.getInt("BlazingSwampTeleportX", 140332),
			config.getInt("BlazingSwampTeleportY", -24550),
			config.getInt("BlazingSwampTeleportZ", -1920));
		_blazeSpawnLoc = new Location(
			config.getInt("BlazeSpawnX", 142500),
			config.getInt("BlazeSpawnY", -25100),
			config.getInt("BlazeSpawnZ", -2050));
	}
	
	private LocalDateTime parseDate(String value)
	{
		if ((value == null) || value.trim().isEmpty())
		{
			return null;
		}
		try
		{
			return LocalDateTime.parse(value.trim(), DATE_FORMAT);
		}
		catch (DateTimeParseException e)
		{
			LOGGER.warning("FireLord: Invalid date format '" + value + "' (expected yyyy-MM-dd HH:mm).");
			return null;
		}
	}
	
	private boolean isEventActive(LocalDateTime now)
	{
		if (!_enabled)
		{
			return false;
		}
		if ((_startDate != null) && now.isBefore(_startDate))
		{
			return false;
		}
		if ((_endDate != null) && now.isAfter(_endDate))
		{
			return false;
		}
		return true;
	}
	
	private LocalDate computeMissionCycleDate(LocalDateTime now)
	{
		final LocalTime resetTime = LocalTime.of(_dailyResetHour, _dailyResetMinute);
		return now.toLocalTime().isBefore(resetTime) ? now.toLocalDate().minusDays(1) : now.toLocalDate();
	}
	
	private void checkDailyMissionReset(LocalDateTime now)
	{
		final LocalDate cycleDate = computeMissionCycleDate(now);
		if (!cycleDate.equals(_lastMissionResetDate))
		{
			_lastMissionResetDate = cycleDate;
			_blazeHitAccounts.clear();
			_blazeClaimedAccounts.clear();
			_swampHitPlayers.clear();
			_swampClaimedPlayers.clear();
			_clanLavaCompletedPlayers.clear();
			LOGGER.info("FireLord: Daily event missions reset for cycle " + cycleDate + ".");
		}
	}
	
	private void onSchedulerTick()
	{
		try
		{
			final LocalDateTime now = LocalDateTime.now();
			checkDailyMissionReset(now);
			syncEventState(now);
			
			if (!_eventActive || _scheduleHours.isEmpty())
			{
				_teleportOpen = false;
				return;
			}
			
			// Check teleport window across schedule hours
			boolean shouldTeleportOpen = false;
			for (int hour : _scheduleHours)
			{
				final LocalDateTime raidStart = now.toLocalDate().atTime(hour, 0);
				final LocalDateTime tpOpen = raidStart.minusMinutes(_teleportOpenMinutesBefore);
				final LocalDateTime tpClose = tpOpen.plusMinutes(_teleportDurationMinutes);
				if (!now.isBefore(tpOpen) && now.isBefore(tpClose))
				{
					shouldTeleportOpen = true;
				}
				
				// Check cleanup window (before next raid)
				final LocalDateTime cleanupAt = raidStart.minusMinutes(_cleanupMinutesBeforeNext);
				final String cleanupKey = now.toLocalDate() + "@" + hour + ":cleanup";
				if (!now.isBefore(cleanupAt) && now.isBefore(raidStart) && !cleanupKey.equals(_lastCleanupKey))
				{
					if (_raidRunning || (_activeBlaze != null) || !_activeMinions.isEmpty() || !_activeLanterns.isEmpty())
					{
						_lastCleanupKey = cleanupKey;
						cleanupRaid(true);
					}
				}
				
				// Check raid start trigger
				final String raidKey = now.toLocalDate() + "@" + hour;
				if ((now.getHour() == hour) && (now.getMinute() == 0) && !raidKey.equals(_lastRaidKey))
				{
					_lastRaidKey = raidKey;
					startRaid();
				}
			}
			
			if (shouldTeleportOpen && !_teleportOpen)
			{
				_teleportOpen = true;
				broadcastScreenMessage("Event Manager Claye has opened the path to the Blazing Swamp! Fire Lord Blaze approaches!", 8000);
			}
			else if (!shouldTeleportOpen && _teleportOpen)
			{
				_teleportOpen = false;
			}
		}
		catch (Exception e)
		{
			LOGGER.warning("FireLord: Error in scheduler tick: " + e.getMessage());
		}
	}
	
	private synchronized void syncEventState(LocalDateTime now)
	{
		final boolean shouldBeActive = isEventActive(now);
		if (shouldBeActive && !_eventActive)
		{
			_eventActive = true;
			AbstractDailyMissionHandler.setFireLordEventEnabled(true);
			refreshDailyMissionsForOnlinePlayers();
			spawnClaye();
		}
		else if (!shouldBeActive && _eventActive)
		{
			_eventActive = false;
			_teleportOpen = false;
			AbstractDailyMissionHandler.setFireLordEventEnabled(false);
			refreshDailyMissionsForOnlinePlayers();
			despawnClaye();
			cleanupRaid(false);
		}
	}
	
	private void refreshDailyMissionsForOnlinePlayers()
	{
		for (Player player : World.getPlayers())
		{
			if ((player != null) && player.isOnline())
			{
				player.sendPacket(new ExOneDayReceiveRewardList(player, true));
				player.sendPacket(new ExConnectedTimeAndGettableReward(player));
			}
		}
	}
	
	private void spawnClaye()
	{
		despawnClaye();
		for (Location loc : CLAYE_PEDESTALS)
		{
			final Npc npc = addSpawn(NPC_CLAYE, loc.getX(), loc.getY(), loc.getZ(), loc.getHeading(), false, 0);
			if (npc != null)
			{
				_clayeSpawns.add(npc);
			}
		}
		LOGGER.info("FireLord: Spawned " + _clayeSpawns.size() + " Event Manager Claye NPCs on town pedestals.");
	}
	
	private void despawnClaye()
	{
		for (Npc npc : _clayeSpawns)
		{
			if (npc != null)
			{
				npc.deleteMe();
			}
		}
		_clayeSpawns.clear();
	}
	
	private void ensureSwampSpawnPointsLoaded()
	{
		if (!_swampSpawnPoints.isEmpty())
		{
			return;
		}
		try
		{
			for (SpawnTemplate template : SpawnData.getInstance().getSpawns())
			{
				final File file = template.getFile();
				if ((file != null) && file.getName().equalsIgnoreCase("BlazingSwamp.xml"))
				{
					for (SpawnGroup group : template.getGroups())
					{
						for (NpcSpawnTemplate spawn : group.getSpawns())
						{
							if (spawn.getId() != 34393) // skip Lana NPC
							{
								final Location loc = spawn.getSpawnLocation();
								if (loc != null)
								{
									_swampSpawnPoints.add(loc);
								}
							}
						}
					}
				}
			}
		}
		catch (Exception e)
		{
			LOGGER.warning("FireLord: Failed to load BlazingSwamp.xml spawn points: " + e.getMessage());
		}
		if (_swampSpawnPoints.isEmpty())
		{
			_swampSpawnPoints.add(_blazeSpawnLoc);
		}
	}
	
	private Location getRandomSwampLocation()
	{
		ensureSwampSpawnPointsLoaded();
		final Location base = _swampSpawnPoints.get(Rnd.get(_swampSpawnPoints.size()));
		return new Location(base.getX() + Rnd.get(-450, 450), base.getY() + Rnd.get(-450, 450), base.getZ());
	}
	
	public synchronized void startRaid()
	{
		cleanupRaid(false);
		_raidRunning = true;
		_teleportOpen = true;
		_blazeSummoned = false;
		_blazeDefeated = false;
		_phase80Triggered = false;
		_phase60Triggered = false;
		_followerLavaKilled = 0;
		
		spawnMinions(NPC_FOLLOWER_LAVA, _followerLavaCount);
		spawnMinions(NPC_LAVASAURUS, _lavasaurusCount);
		spawnMinions(NPC_SCARLET_WORKER, _scarletWorkerCount);
		spawnMinions(NPC_SCARLET_STAKATO, _scarletStakatoCount);
		spawnMinions(NPC_EVIL_WIZARD, _evilWizardCount);
		
		broadcastScreenMessage("Fire Lord Blaze's subordinates have invaded the Blazing Swamp! Defeat Blaze's Follower Lava!", 10000);
		LOGGER.info("FireLord: Raid started. Spawned " + _activeMinions.size() + " subordinates.");
	}
	
	private void spawnMinions(int npcId, int count)
	{
		for (int i = 0; i < count; i++)
		{
			final Location loc = getRandomSwampLocation();
			final Npc npc = addSpawn(npcId, loc.getX(), loc.getY(), loc.getZ(), Rnd.get(65536), false, 0);
			if (npc != null)
			{
				_activeMinions.add(npc);
			}
		}
	}
	
	public synchronized void spawnBlaze()
	{
		if (_activeBlaze != null)
		{
			return;
		}
		_blazeSummoned = true;
		final Npc blaze = addSpawn(NPC_BLAZE, _blazeSpawnLoc.getX(), _blazeSpawnLoc.getY(), _blazeSpawnLoc.getZ(), 0, false, 0);
		if (blaze != null)
		{
			_activeBlaze = blaze;
			final Earthquake eq = new Earthquake(_blazeSpawnLoc, 40, 10);
			for (Player player : World.getPlayers())
			{
				if (player.isOnline() && (player.calculateDistance2D(_blazeSpawnLoc) <= 5000))
				{
					player.sendPacket(eq);
				}
			}
			broadcastScreenMessage("Fire Lord Blaze has appeared in the Blazing Swamp!", 10000);
			LOGGER.info("FireLord: Blaze (" + NPC_BLAZE + ") spawned at " + _blazeSpawnLoc + ".");
		}
	}
	
	public synchronized void spawnLanterns()
	{
		for (int i = 0; i < _redLanternCount; i++)
		{
			final Location loc = getRandomSwampLocation();
			final Npc npc = addSpawn(NPC_RED_LANTERN, loc.getX(), loc.getY(), loc.getZ(), Rnd.get(65536), false, 0);
			if (npc != null)
			{
				_activeLanterns.add(npc);
			}
		}
		for (int i = 0; i < _skyLanternCount; i++)
		{
			final Location loc = getRandomSwampLocation();
			final Npc npc = addSpawn(NPC_SKY_LANTERN, loc.getX(), loc.getY(), loc.getZ(), Rnd.get(65536), false, 0);
			if (npc != null)
			{
				_activeLanterns.add(npc);
			}
		}
		broadcastScreenMessage("Fire Lord Blaze has been defeated! Shoot down the Red and Sky Lanterns for rewards!", 10000);
		LOGGER.info("FireLord: Spawned " + _activeLanterns.size() + " lanterns.");
	}
	
	public synchronized void cleanupRaid(boolean announce)
	{
		if (_activeBlaze != null)
		{
			_activeBlaze.deleteMe();
			_activeBlaze = null;
		}
		for (Npc npc : _activeMinions)
		{
			if (npc != null)
			{
				npc.deleteMe();
			}
		}
		_activeMinions.clear();
		for (Npc npc : _activeLanterns)
		{
			if (npc != null)
			{
				npc.deleteMe();
			}
		}
		_activeLanterns.clear();
		
		_raidRunning = false;
		_blazeSummoned = false;
		_phase80Triggered = false;
		_phase60Triggered = false;
		_followerLavaKilled = 0;
		
		if (announce)
		{
			broadcastScreenMessage("Fire Lord Blaze's remaining forces have retreated from the Blazing Swamp.", 7000);
		}
	}
	
	@Override
	public void onAttack(Npc npc, Player attacker, int damage, boolean isSummon)
	{
		if ((attacker == null) || (npc == null))
		{
			return;
		}
		
		final int npcId = npc.getId();
		if ((npcId == NPC_BLAZE) && (npc == _activeBlaze))
		{
			if (attacker.getLevel() >= _minLevel)
			{
				_blazeHitAccounts.add(attacker.getAccountName());
			}
			
			final double hpPercent = (npc.getCurrentHp() / npc.getMaxHp()) * 100.0;
			if (!_phase80Triggered && (hpPercent <= 80.0))
			{
				_phase80Triggered = true;
				spawnReinforcementsNear(npc);
				broadcastScreenMessage("Fire Lord Blaze calls for reinforcements! (80% HP)", 7000);
			}
			else if (!_phase60Triggered && (hpPercent <= 60.0))
			{
				_phase60Triggered = true;
				spawnReinforcementsNear(npc);
				broadcastScreenMessage("Fire Lord Blaze calls for reinforcements! (60% HP)", 7000);
			}
			return;
		}
		
		if (_activeMinions.contains(npc) && (attacker.getLevel() >= _minLevel))
		{
			_swampHitPlayers.add(attacker.getObjectId());
		}
	}
	
	private void spawnReinforcementsNear(Npc blaze)
	{
		for (int i = 0; i < _reinforcementCountPerPhase; i++)
		{
			final int npcId = REINFORCEMENT_IDS[Rnd.get(REINFORCEMENT_IDS.length)];
			final Npc minion = addSpawn(npcId, blaze.getX() + Rnd.get(-350, 350), blaze.getY() + Rnd.get(-350, 350), blaze.getZ(), Rnd.get(65536), false, 0);
			if (minion != null)
			{
				_activeMinions.add(minion);
			}
		}
	}
	
	@Override
	public void onKill(Npc npc, Player killer, boolean isSummon)
	{
		if (npc == null)
		{
			return;
		}
		
		final int npcId = npc.getId();
		
		// 1. Fire Lord Blaze defeated
		if ((npcId == NPC_BLAZE) && (npc == _activeBlaze))
		{
			_activeBlaze = null;
			_blazeDefeated = true;
			if ((killer != null) && (killer.getLevel() >= _minLevel))
			{
				_blazeHitAccounts.add(killer.getAccountName());
			}
			spawnLanterns();
			return;
		}
		
		// 2. Subordinate defeated
		if (_activeMinions.remove(npc))
		{
			// Wiki mechanic: some subordinates explode on death causing AoE fire damage.
			if ((npcId == NPC_SCARLET_WORKER) || (npcId == NPC_SCARLET_STAKATO) || (npcId == NPC_EVIL_WIZARD))
			{
				if (Rnd.get(100) < 15)
				{
					npc.broadcastPacket(new MagicSkillUse(npc, npc, 4078, 9, 500, 0));
					for (Player nearby : World.getPlayers())
					{
						if (nearby.isOnline() && !nearby.isDead() && (nearby.calculateDistance2D(npc) <= 200))
						{
							final double dmg = Math.min(800.0, Math.max(100.0, nearby.getMaxHp() * 0.08));
							nearby.reduceCurrentHp(dmg, npc, null);
						}
					}
				}
			}
			
			if (npcId == NPC_FOLLOWER_LAVA)
			{
				_followerLavaKilled++;
				
				final int threshold = (int) Math.ceil(_followerLavaCount * (_blazeSummonKillPercent / 100.0));
				if (!_blazeSummoned && (_followerLavaKilled >= threshold))
				{
					spawnBlaze();
				}
			}
			return;
		}
		
		// 3. Lantern defeated
		if (_activeLanterns.remove(npc) && (killer != null))
		{
			if (npcId == NPC_RED_LANTERN)
			{
				killer.addItem(ItemProcessType.REWARD, ITEM_TRANSFORMATION_SCROLL, 1, npc, true);
				if (Rnd.get(100.0) < _lanternWeaponScrollChance)
				{
					killer.addItem(ItemProcessType.REWARD, ITEM_ENCHANT_WEAPON_A, 1, npc, true);
				}
				if (Rnd.get(100.0) < _lanternArmorScrollChance)
				{
					killer.addItem(ItemProcessType.REWARD, ITEM_ENCHANT_ARMOR_A, 1, npc, true);
				}
			}
			else if (npcId == NPC_SKY_LANTERN)
			{
				// Ground drops (no auto-loot, pickable by anyone)
				if (npc.isMonster())
				{
					npc.asMonster().dropItem(killer, ITEM_LEATHER_SCRAPS, 17);
					npc.asMonster().dropItem(killer, ITEM_SOULSHOT_TICKET, 5);
					npc.asMonster().dropItem(killer, ITEM_BEAN_SWEETS, 3);
				}
				// Inventory rate drops
				if (Rnd.get(100.0) < _lanternWeaponScrollChance)
				{
					killer.addItem(ItemProcessType.REWARD, ITEM_ENCHANT_WEAPON_A, 1, npc, true);
				}
				if (Rnd.get(100.0) < _lanternArmorScrollChance)
				{
					killer.addItem(ItemProcessType.REWARD, ITEM_ENCHANT_ARMOR_A, 1, npc, true);
				}
			}
		}
	}
	
	@Override
	public String onFirstTalk(Npc npc, Player player)
	{
		if ((npc == null) || (npc.getId() != NPC_CLAYE))
		{
			return null;
		}
		final String html = getHtm(player, "34208.html");
		return (html != null) ? html.replace("%minLevel%", String.valueOf(_minLevel)) : null;
	}
	
	@Override
	public String onEvent(String event, Npc npc, Player player)
	{
		if ((player == null) || (npc == null) || (npc.getId() != NPC_CLAYE))
		{
			return null;
		}
		
		switch (event)
		{
			case "34208.html":
			{
				final String html = getHtm(player, "34208.html");
				return (html != null) ? html.replace("%minLevel%", String.valueOf(_minLevel)) : null;
			}
			case "34208-info.html":
			{
				final String html = getHtm(player, "34208-info.html");
				if (html == null)
				{
					return null;
				}
				return html.replace("%minLevel%", String.valueOf(_minLevel)).replace("%hours%", formatScheduleHours());
			}
			case "teleport":
			{
				if (!_eventActive || !_teleportOpen)
				{
					final String html = getHtm(player, "34208-closed.html");
					return (html != null) ? html.replace("%hours%", formatScheduleHours()) : null;
				}
				if (player.getLevel() < _minLevel)
				{
					final String html = getHtm(player, "34208-level.html");
					return (html != null) ? html.replace("%minLevel%", String.valueOf(_minLevel)) : null;
				}
				player.teleToLocation(_teleportLoc);
				return null;
			}
			case "missions":
			{
				return buildMissionsHtml(player);
			}
			case "claim_blaze":
			{
				if (player.getLevel() < _minLevel)
				{
					player.sendMessage("Fire Lord Event: Requires Lv. " + _minLevel + "+.");
				}
				else if (!_blazeDefeated || !_blazeHitAccounts.contains(player.getAccountName()))
				{
					player.sendMessage("Fire Lord Event: You must hit Fire Lord Blaze before he is defeated today.");
				}
				else if (!_blazeClaimedAccounts.add(player.getAccountName()))
				{
					player.sendMessage("Fire Lord Event: Already claimed on this account today.");
				}
				else
				{
					player.addItem(ItemProcessType.REWARD, ITEM_PURE_FLAME_CUBE, 1, npc, true);
				}
				return buildMissionsHtml(player);
			}
			case "claim_swamp":
			{
				if (player.getLevel() < _minLevel)
				{
					player.sendMessage("Fire Lord Event: Requires Lv. " + _minLevel + "+.");
				}
				else if (!_swampHitPlayers.contains(player.getObjectId()))
				{
					player.sendMessage("Fire Lord Event: You must hit a Fire Lord subordinate in Blazing Swamp today.");
				}
				else if (!_swampClaimedPlayers.add(player.getObjectId()))
				{
					player.sendMessage("Fire Lord Event: Already claimed on this character today.");
				}
				else
				{
					player.addItem(ItemProcessType.REWARD, ITEM_RED_LANTERN, 1, npc, true);
					player.addItem(ItemProcessType.REWARD, ITEM_TRANSFORMATION_SCROLL, 1, npc, true);
				}
				return buildMissionsHtml(player);
			}
			default:
			{
				return null;
			}
		}
	}
	
	private String buildMissionsHtml(Player player)
	{
		final StringBuilder sb = new StringBuilder();
		sb.append("<html><body>Event Manager Claye:<br>");
		sb.append("<font color=\"LEVEL\">Fire Lord Daily Missions</font> (Reset ").append(String.format("%02d:%02d", _dailyResetHour, _dailyResetMinute)).append(")<br>");
		sb.append("All event missions are tracked and claimed in the native <font color=\"LEVEL\">Daily Missions</font> window while the event is active:<br>");
		sb.append("<font color=\"LEVEL\">1. Kill Fire Lord Blaze</font> (Account, #9550)<br1>");
		sb.append("Reward: Pure Flame Cube x1<br>");
		sb.append("<font color=\"LEVEL\">2. Battle in the Blazing Swamp</font> (Character, #9551)<br1>");
		sb.append("Reward: Red Lantern x1, Random Transformation Scroll x1<br>");
		sb.append("<font color=\"LEVEL\">3. Kill Blaze's Follower Lava</font> (Clan, #9552)<br1>");
		sb.append("Reward: Clan XP +").append(_dailyClanXpReward).append("<br>");
		sb.append("<Button ALIGN=LEFT ICON=\"RETURN\" action=\"bypass Script FireLord 34208.html\">Back</Button>");
		sb.append("</body></html>");
		return sb.toString();
	}
	
	private String formatScheduleHours()
	{
		if (_scheduleHours.isEmpty())
		{
			return "Disabled";
		}
		final StringBuilder sb = new StringBuilder();
		for (int i = 0; i < _scheduleHours.size(); i++)
		{
			if (i > 0)
			{
				sb.append(", ");
			}
			sb.append(String.format("%02d:00", _scheduleHours.get(i)));
		}
		return sb.toString();
	}
	
	private void broadcastScreenMessage(String message, int durationMs)
	{
		final ExShowScreenMessage packet = new ExShowScreenMessage(message, durationMs);
		for (Player player : World.getPlayers())
		{
			if (player.isOnline())
			{
				player.sendPacket(packet);
			}
		}
	}
	
	@Override
	public boolean onCommand(String command, Player activeChar)
	{
		final String[] parts = command.trim().split("\\s+");
		final String action = (parts.length > 1) ? parts[1].toLowerCase() : "status";
		switch (action)
		{
			case "start":
			{
				startRaid();
				activeChar.sendMessage("FireLord: Raid started manually.");
				break;
			}
			case "spawn_blaze":
			{
				spawnBlaze();
				activeChar.sendMessage("FireLord: Spawned Blaze.");
				break;
			}
			case "spawn_lanterns":
			{
				spawnLanterns();
				activeChar.sendMessage("FireLord: Spawned lanterns.");
				break;
			}
			case "stop":
			{
				cleanupRaid(true);
				_teleportOpen = false;
				activeChar.sendMessage("FireLord: Raid stopped and cleaned up.");
				break;
			}
			case "reload":
			{
				loadConfig();
				_swampSpawnPoints.clear();
				syncEventState(LocalDateTime.now());
				activeChar.sendMessage("FireLord: Config reloaded (enabled=" + _enabled + ", active=" + _eventActive + ").");
				break;
			}
			default:
			{
				activeChar.sendMessage("FireLord: enabled=" + _enabled
					+ " active=" + _eventActive
					+ " tpOpen=" + _teleportOpen
					+ " raidRunning=" + _raidRunning
					+ " minions=" + _activeMinions.size()
					+ " lavaKilled=" + _followerLavaKilled + "/" + _followerLavaCount
					+ " blazeAlive=" + (_activeBlaze != null)
					+ " lanterns=" + _activeLanterns.size());
				break;
			}
		}
		return true;
	}
	
	@Override
	public String[] getCommandList()
	{
		return ADMIN_COMMANDS;
	}
	
	@Override
	public void unload(boolean removeFromList)
	{
		if (_schedulerTask != null)
		{
			_schedulerTask.cancel(false);
			_schedulerTask = null;
		}
		AdminCommandHandler.getInstance().removeHandler(this);
		AbstractDailyMissionHandler.setFireLordEventEnabled(false);
		refreshDailyMissionsForOnlinePlayers();
		despawnClaye();
		cleanupRaid(false);
		super.unload(removeFromList);
	}
	
	public static void main(String[] args)
	{
		new FireLord();
	}
}
