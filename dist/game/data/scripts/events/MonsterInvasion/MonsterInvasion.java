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
package events.MonsterInvasion;

import java.io.File;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
import org.l2jmobius.gameserver.entity.item.enums.ItemProcessType;
import org.l2jmobius.gameserver.entity.spawns.NpcSpawnTemplate;
import org.l2jmobius.gameserver.entity.spawns.SpawnGroup;
import org.l2jmobius.gameserver.entity.spawns.SpawnTemplate;
import org.l2jmobius.gameserver.handler.AdminCommandHandler;
import org.l2jmobius.gameserver.handler.IAdminCommandHandler;
import org.l2jmobius.gameserver.mechanics.events.EventType;
import org.l2jmobius.gameserver.mechanics.events.ListenerRegisterType;
import org.l2jmobius.gameserver.mechanics.events.annotations.RegisterEvent;
import org.l2jmobius.gameserver.mechanics.events.annotations.RegisterType;
import org.l2jmobius.gameserver.mechanics.events.holders.actor.player.OnPlayerLogin;
import org.l2jmobius.gameserver.mechanics.script.Script;
import org.l2jmobius.gameserver.network.NpcStringId;
import org.l2jmobius.gameserver.network.serverpackets.ExShowScreenMessage;
import org.l2jmobius.gameserver.network.serverpackets.PopupEventHud;

/**
 * Monster Invasion event covering Abandoned Coal Mines, Tayga Camp, Shifting Mirage, and Legion of Darkness invasions.<br>
 * Configured via {@code ./config/Eventos/MonsterInvasion.ini}.
 */
public class MonsterInvasion extends Script implements IAdminCommandHandler
{
	private static final Logger LOGGER = Logger.getLogger(MonsterInvasion.class.getName());
	private static final String CONFIG_FILE = "./config/Eventos/MonsterInvasion.ini";
	private static final String[] ADMIN_COMMANDS =
	{
		"admin_monster_invasion"
	};
	
	// Invader's Supply Pack NPCs
	private static final int[] SUPPLY_PACK_NPCS =
	{
		34438,
		34439,
		34440
	};
	
	// Legion of Darkness (Lv. 90-92)
	private static final int[] LOD_MINIONS =
	{
		26252, // Legion of Darkness' Warrior
		26253, // Legion of Darkness' Knight
		26254 // Legion of Darkness' Sniper
	};
	private static final int[] LOD_MID_BOSSES =
	{
		26243, // Destroyer
		26244, // Watcher
		26245, // Commandant
		26246 // Mighty Warrior
	};
	private static final int LOD_WARCHIEF = 26247; // Enraged Archlord
	
	// Trophy reward item IDs (Sealed)
	private static final int TROPHY_ELITE_CMD_1 = 107035;
	private static final int TROPHY_ELITE_CMD_2 = 107036;
	private static final int TROPHY_ELITE_CMD_3 = 107037;
	private static final int TROPHY_AWAKENED_HEAD_1 = 107038;
	private static final int TROPHY_AWAKENED_HEAD_2 = 107039;
	private static final int TROPHY_AWAKENED_HEAD_3 = 107040;
	private static final int TROPHY_AWAKENED_HEAD_4 = 107041;
	private static final int TROPHY_AWAKENED_HEAD_5 = 107042;
	private static final int TROPHY_AWAKENED_HEAD_6 = 107043;
	
	// Abandoned Coal Mines NPCs
	private static final int[] COAL_MINES_MINIONS =
	{
		23410, // Broken Hammer's Guide
		23411, // Broken Hammer's Bomber
		23416, // Broken Hammer's Scavenger
		23418 // Broken Hammer's Doombringer
	};
	private static final int[] COAL_MINES_MID_BOSSES =
	{
		26316, // Giant Grima
		26317, // Structure Scarab
		26321, // Mithril Golem
		26322, // Soul Harvester
		26326, // Ash Golem
		26327, // Work Commandant
		26328, // Watcher
		26331, // Giant Grinder
		26332, // Punitive Squad Leader
		26333 // Foreman
	};
	private static final int[] COAL_MINES_FINAL_BOSSES =
	{
		26318, // Huge Scarab
		26319, // Sand Worm
		26320, // Teredor
		26323, // Brimstone Golem
		26324, // Soultaker
		26325, // Teracab
		26329, // Giant Crusher
		26330, // Sparkling Golem
		26334, // Depth Drill
		26335 // Abyss Conqueror
	};
	
	// Tayga Camp NPCs
	private static final int[] TAYGA_MINIONS =
	{
		26064, 26065, 26066, 26067, 26068, 26069, 26070,
		26071, 26072, 26073, 26074, 26075, 26076, 26077,
		26078, 26079, 26080, 26081, 26082
	};
	private static final int[] TAYGA_MID_BOSSES =
	{
		26052, 26053, 26054, // Ol Mahum Mercenary (I, II, III)
		26056, 26057, 26058, // Oel Mahum Special Squad Warrior (I, II, III)
		26060, 26061, 26062 // Sel Mahum Praetorian (I, II, III)
	};
	private static final int[] TAYGA_FINAL_BOSSES =
	{
		26046, 26047, 26048, 26049, 26050, 26051, // Named bosses (Trophy I-VI)
		26055, 26059, 26063 // Lv. 91 captains
	};
	
	// Shifting Mirage NPCs
	private static final int[] MIRAGE_MINIONS =
	{
		26271, 26272, 26273, 26274, 26275, 26276,
		26277, 26278, 26279, 26280, 26281
	};
	private static final int[] MIRAGE_MID_BOSSES =
	{
		26263, 26264, 26265, 26266, 26267, 26268, 26269, 26270
	};
	private static final int[] MIRAGE_FINAL_BOSSES =
	{
		26255, 26256, 26257, 26258, 26259, 26260, 26261, 26262
	};
	
	// Last-hit trophy reward map (boss NPC ID -> trophy item ID)
	private static final Map<Integer, Integer> BOSS_TROPHY_REWARDS = new HashMap<>();
	static
	{
		// Abandoned Coal Mines intermediate bosses
		BOSS_TROPHY_REWARDS.put(26316, TROPHY_ELITE_CMD_1); // Giant Grima
		BOSS_TROPHY_REWARDS.put(26317, TROPHY_ELITE_CMD_1); // Structure Scarab
		BOSS_TROPHY_REWARDS.put(26321, TROPHY_ELITE_CMD_1); // Mithril Golem
		BOSS_TROPHY_REWARDS.put(26322, TROPHY_ELITE_CMD_2); // Soul Harvester
		BOSS_TROPHY_REWARDS.put(26326, TROPHY_ELITE_CMD_2); // Ash Golem
		BOSS_TROPHY_REWARDS.put(26327, TROPHY_ELITE_CMD_2); // Work Commandant
		BOSS_TROPHY_REWARDS.put(26328, TROPHY_ELITE_CMD_3); // Watcher
		BOSS_TROPHY_REWARDS.put(26331, TROPHY_ELITE_CMD_3); // Giant Grinder
		BOSS_TROPHY_REWARDS.put(26332, TROPHY_ELITE_CMD_3); // Punitive Squad Leader
		BOSS_TROPHY_REWARDS.put(26333, TROPHY_ELITE_CMD_3); // Foreman
		
		// Abandoned Coal Mines final bosses
		BOSS_TROPHY_REWARDS.put(26318, TROPHY_AWAKENED_HEAD_1); // Huge Scarab
		BOSS_TROPHY_REWARDS.put(26319, TROPHY_AWAKENED_HEAD_2); // Sand Worm
		BOSS_TROPHY_REWARDS.put(26320, TROPHY_AWAKENED_HEAD_3); // Teredor
		BOSS_TROPHY_REWARDS.put(26323, TROPHY_AWAKENED_HEAD_3); // Brimstone Golem
		BOSS_TROPHY_REWARDS.put(26324, TROPHY_AWAKENED_HEAD_4); // Soultaker
		BOSS_TROPHY_REWARDS.put(26325, TROPHY_AWAKENED_HEAD_4); // Teracab
		BOSS_TROPHY_REWARDS.put(26329, TROPHY_AWAKENED_HEAD_5); // Giant Crusher
		BOSS_TROPHY_REWARDS.put(26330, TROPHY_AWAKENED_HEAD_5); // Sparkling Golem
		BOSS_TROPHY_REWARDS.put(26334, TROPHY_AWAKENED_HEAD_6); // Depth Drill
		BOSS_TROPHY_REWARDS.put(26335, TROPHY_AWAKENED_HEAD_6); // Abyss Conqueror
		
		// Tayga Camp intermediate bosses (replaces Monster Commander Trophy I-III)
		BOSS_TROPHY_REWARDS.put(26052, TROPHY_ELITE_CMD_1);
		BOSS_TROPHY_REWARDS.put(26056, TROPHY_ELITE_CMD_1);
		BOSS_TROPHY_REWARDS.put(26060, TROPHY_ELITE_CMD_1);
		BOSS_TROPHY_REWARDS.put(26053, TROPHY_ELITE_CMD_2);
		BOSS_TROPHY_REWARDS.put(26057, TROPHY_ELITE_CMD_2);
		BOSS_TROPHY_REWARDS.put(26061, TROPHY_ELITE_CMD_2);
		BOSS_TROPHY_REWARDS.put(26054, TROPHY_ELITE_CMD_3);
		BOSS_TROPHY_REWARDS.put(26058, TROPHY_ELITE_CMD_3);
		BOSS_TROPHY_REWARDS.put(26062, TROPHY_ELITE_CMD_3);
		
		// Tayga Camp final bosses (replaces Monster Lord Trophy I-VI)
		BOSS_TROPHY_REWARDS.put(26046, TROPHY_AWAKENED_HEAD_1);
		BOSS_TROPHY_REWARDS.put(26047, TROPHY_AWAKENED_HEAD_2);
		BOSS_TROPHY_REWARDS.put(26048, TROPHY_AWAKENED_HEAD_3);
		BOSS_TROPHY_REWARDS.put(26049, TROPHY_AWAKENED_HEAD_4);
		BOSS_TROPHY_REWARDS.put(26055, TROPHY_AWAKENED_HEAD_4);
		BOSS_TROPHY_REWARDS.put(26050, TROPHY_AWAKENED_HEAD_5);
		BOSS_TROPHY_REWARDS.put(26059, TROPHY_AWAKENED_HEAD_5);
		BOSS_TROPHY_REWARDS.put(26051, TROPHY_AWAKENED_HEAD_6);
		BOSS_TROPHY_REWARDS.put(26063, TROPHY_AWAKENED_HEAD_6);
		
		// Legion of Darkness Warchief
		BOSS_TROPHY_REWARDS.put(LOD_WARCHIEF, TROPHY_AWAKENED_HEAD_6);
	}
	
	private enum InvasionZone
	{
		COAL_MINES(
			"Abandoned Coal Mines",
			PopupEventHud.MONSTER_INVASION_ABANDONED_COAL_MINES,
			PopupEventHud.LEGION_OF_DARKNESS_INVASION_ABANDONED_COAL_MINES,
			NpcStringId.BROKEN_HAMMER_S_VANGUARD_HAS_INVADED_THE_ABANDONED_COAL_MINES,
			NpcStringId.THE_LEGION_OF_DARKNESS_HAS_APPEARED_IN_THE_ABANDONED_COAL_MINES,
			new Location(148866, -175827, -1520),
			"AbandonedCoalMinesDepths.xml",
			"AbandonedCoalMinesDepths_npcs",
			COAL_MINES_MINIONS,
			COAL_MINES_MID_BOSSES,
			COAL_MINES_FINAL_BOSSES),
		TAYGA_CAMP(
			"Tayga Camp",
			PopupEventHud.MONSTER_INVASION_OL_MAHUM_ALLIANCE,
			PopupEventHud.LEGION_OF_DARKNESS_INVASION_TAYGA_CAMP,
			NpcStringId.THE_VALIANT_OL_MAHUM_S_ALLIANCE_HAS_INVADED_THE_TAYGA_CAMP,
			NpcStringId.THE_LEGION_OF_DARKNESS_HAS_APPEARED_IN_THE_TAYGA_CAMP,
			new Location(-53536, 140535, -2856),
			"TaygaCamp.xml",
			null,
			TAYGA_MINIONS,
			TAYGA_MID_BOSSES,
			TAYGA_FINAL_BOSSES),
		SHIFTING_MIRAGE(
			"Shifting Mirage",
			PopupEventHud.MONSTER_INVASION_SHIFTING_MIRAGE,
			0,
			NpcStringId.THE_MONSTER_INVASION_STARTS_IN_THE_SHIFTING_MIRAGE,
			null,
			new Location(-36037, 184767, -3936),
			"ShiftingMirage.xml",
			null,
			MIRAGE_MINIONS,
			MIRAGE_MID_BOSSES,
			MIRAGE_FINAL_BOSSES);
		
		final String displayName;
		final int hudId;
		final int lodHudId;
		final NpcStringId startMessage;
		final NpcStringId lodMessage;
		final Location anchor;
		final String spawnFileName;
		final String excludedSpawnName;
		final int[] minions;
		final int[] midBosses;
		final int[] finalBosses;
		
		InvasionZone(String displayName, int hudId, int lodHudId, NpcStringId startMessage, NpcStringId lodMessage, Location anchor, String spawnFileName, String excludedSpawnName, int[] minions, int[] midBosses, int[] finalBosses)
		{
			this.displayName = displayName;
			this.hudId = hudId;
			this.lodHudId = lodHudId;
			this.startMessage = startMessage;
			this.lodMessage = lodMessage;
			this.anchor = anchor;
			this.spawnFileName = spawnFileName;
			this.excludedSpawnName = excludedSpawnName;
			this.minions = minions;
			this.midBosses = midBosses;
			this.finalBosses = finalBosses;
		}
	}
	
	private record SpawnPoint(NpcSpawnTemplate territoryEntry, Location fixedLocation)
	{
		Location nextLocation()
		{
			return (territoryEntry != null) ? territoryEntry.getSpawnLocation() : fixedLocation;
		}
	}
	
	private enum InvasionPhase
	{
		IDLE,
		WAVES,
		MID_BOSS,
		FINAL_BOSS,
		LEGION_OF_DARKNESS
	}
	
	// Runtime config
	private boolean _enabled = true;
	private final Set<Integer> _scheduleHours = new HashSet<>();
	private final List<InvasionZone> _rotation = new ArrayList<>();
	private int _durationMinutes = 30;
	private int _minionWaveSize = 18;
	private int _killsForMidBoss = 20;
	private int _midBossKillsForFinalBoss = 2;
	private int _trophyRewardChance = 100;
	private int _lodChanceCoalMines = 30;
	private int _lodChanceTaygaCamp = 0;
	private int _lodDurationMinutes = 20;
	private int _supplyPackCount = 4;
	private int _supplyPackDurationMinutes = 5;
	private int _supplyBoxItemId = 105986;
	private int _minionRespawnSeconds = 25;
	
	// Active state
	private volatile InvasionPhase _phase = InvasionPhase.IDLE;
	private volatile InvasionZone _currentZone = null;
	private int _rotationIndex = 0;
	private int _minionKillsSinceMidBoss = 0;
	private int _midBossKills = 0;
	private int _midBossesSpawned = 0;
	private LocalDate _lastTriggerDate = null;
	private int _lastTriggerHour = -1;
	
	private final Set<Npc> _activeMinions = ConcurrentHashMap.newKeySet();
	private final Set<Npc> _activeMidBosses = ConcurrentHashMap.newKeySet();
	private final Set<Npc> _activeFinalBosses = ConcurrentHashMap.newKeySet();
	private final Set<Npc> _activeLoDMinions = ConcurrentHashMap.newKeySet();
	private final Set<Npc> _activeLoDBosses = ConcurrentHashMap.newKeySet();
	private final Set<Npc> _activeSupplies = ConcurrentHashMap.newKeySet();
	private final Set<Integer> _claimedSupplyPlayers = ConcurrentHashMap.newKeySet();
	private final Map<InvasionZone, List<SpawnPoint>> _zoneSpawnCache = new EnumMap<>(InvasionZone.class);
	private final Map<InvasionZone, List<SpawnPoint>> _zoneSpawnDeck = new EnumMap<>(InvasionZone.class);
	
	private ScheduledFuture<?> _schedulerTask;
	private ScheduledFuture<?> _endTask;
	private ScheduledFuture<?> _respawnTask;
	
	private MonsterInvasion()
	{
		addStartNpc(SUPPLY_PACK_NPCS);
		addFirstTalkId(SUPPLY_PACK_NPCS);
		addTalkId(SUPPLY_PACK_NPCS);
		
		addKillId(COAL_MINES_MINIONS);
		addKillId(COAL_MINES_MID_BOSSES);
		addKillId(COAL_MINES_FINAL_BOSSES);
		addKillId(TAYGA_MINIONS);
		addKillId(TAYGA_MID_BOSSES);
		addKillId(TAYGA_FINAL_BOSSES);
		addKillId(MIRAGE_MINIONS);
		addKillId(MIRAGE_MID_BOSSES);
		addKillId(MIRAGE_FINAL_BOSSES);
		addKillId(LOD_MINIONS);
		addKillId(LOD_MID_BOSSES);
		addKillId(LOD_WARCHIEF);
		
		AdminCommandHandler.getInstance().registerHandler(this);
		loadConfig();
		_schedulerTask = ThreadPool.scheduleAtFixedRate(this::tickSchedule, 10000, 30000);
		LOGGER.info("MonsterInvasion: Loaded (enabled=" + _enabled + ", hours=" + _scheduleHours + ", rotation=" + _rotation + ").");
	}
	
	private void loadConfig()
	{
		final ConfigReader config = new ConfigReader(CONFIG_FILE);
		_enabled = config.getBoolean("Enabled", true);
		_durationMinutes = Math.max(5, config.getInt("DurationMinutes", 30));
		_minionWaveSize = Math.max(4, config.getInt("MinionWaveSize", 18));
		_killsForMidBoss = Math.max(1, config.getInt("KillsForMidBoss", 20));
		_midBossKillsForFinalBoss = Math.max(1, config.getInt("MidBossKillsForFinalBoss", 2));
		_trophyRewardChance = Math.max(0, Math.min(100, config.getInt("TrophyRewardChance", 100)));
		_lodChanceCoalMines = Math.max(0, Math.min(100, config.getInt("LegionOfDarknessChanceCoalMines", 30)));
		_lodChanceTaygaCamp = Math.max(0, Math.min(100, config.getInt("LegionOfDarknessChanceTaygaCamp", 0)));
		_lodDurationMinutes = Math.max(5, config.getInt("LegionOfDarknessDurationMinutes", 20));
		_supplyPackCount = Math.max(0, config.getInt("SupplyPackCount", 4));
		_supplyPackDurationMinutes = Math.max(1, config.getInt("SupplyPackDurationMinutes", 5));
		_supplyBoxItemId = config.getInt("SupplyBoxItemId", 105986);
		_minionRespawnSeconds = Math.max(5, config.getInt("MinionRespawnSeconds", 25));
		
		_scheduleHours.clear();
		for (String part : config.getString("ScheduleHours", "0,4,8,12,16,20").split(","))
		{
			final String trimmed = part.trim();
			if (!trimmed.isEmpty())
			{
				try
				{
					final int h = Integer.parseInt(trimmed);
					if ((h >= 0) && (h <= 23))
					{
						_scheduleHours.add(h);
					}
				}
				catch (NumberFormatException ignored)
				{
					LOGGER.warning("MonsterInvasion: Invalid ScheduleHours entry: " + trimmed);
				}
			}
		}
		
		_rotation.clear();
		for (String part : config.getString("Rotation", "COAL_MINES,TAYGA_CAMP,SHIFTING_MIRAGE").split(","))
		{
			final String trimmed = part.trim().toUpperCase();
			if (!trimmed.isEmpty())
			{
				try
				{
					_rotation.add(InvasionZone.valueOf(trimmed));
				}
				catch (IllegalArgumentException ignored)
				{
					LOGGER.warning("MonsterInvasion: Unknown Rotation zone: " + trimmed);
				}
			}
		}
		if (_rotation.isEmpty())
		{
			_rotation.add(InvasionZone.COAL_MINES);
			_rotation.add(InvasionZone.TAYGA_CAMP);
			_rotation.add(InvasionZone.SHIFTING_MIRAGE);
		}
	}
	
	private synchronized void tickSchedule()
	{
		if (!_enabled || (_phase != InvasionPhase.IDLE))
		{
			return;
		}
		
		final LocalDate today = LocalDate.now();
		final LocalTime now = LocalTime.now();
		final int hour = now.getHour();
		if (!_scheduleHours.contains(hour) || (now.getMinute() > 2))
		{
			return;
		}
		if (today.equals(_lastTriggerDate) && (hour == _lastTriggerHour))
		{
			return;
		}
		
		_lastTriggerDate = today;
		_lastTriggerHour = hour;
		startNextRotationInvasion();
	}
	
	private synchronized void startNextRotationInvasion()
	{
		final InvasionZone zone = _rotation.get(_rotationIndex % _rotation.size());
		_rotationIndex = (_rotationIndex + 1) % _rotation.size();
		startInvasion(zone);
	}
	
	private synchronized void startInvasion(InvasionZone zone)
	{
		stopInvasion(true);
		
		_currentZone = zone;
		_phase = InvasionPhase.WAVES;
		_minionKillsSinceMidBoss = 0;
		_midBossKills = 0;
		_midBossesSpawned = 0;
		_claimedSupplyPlayers.clear();
		_zoneSpawnDeck.remove(zone);
		
		World.broadcastToAllOnlinePlayers(new PopupEventHud(zone.hudId, true));
		World.broadcastToAllOnlinePlayers(new ExShowScreenMessage(zone.startMessage, ExShowScreenMessage.TOP_CENTER, 10000, true));
		
		spawnMinionWave(zone);
		_respawnTask = ThreadPool.scheduleAtFixedRate(this::maintainMinionWave, _minionRespawnSeconds * 1000L, _minionRespawnSeconds * 1000L);
		_endTask = ThreadPool.schedule(() -> onTimeout(), _durationMinutes * 60_000L);
		
		LOGGER.info("MonsterInvasion: Started invasion in " + zone.displayName + " for " + _durationMinutes + " min.");
	}
	
	private synchronized void startLegionOfDarkness(InvasionZone zone)
	{
		if (zone.lodHudId == 0)
		{
			LOGGER.warning("MonsterInvasion: Legion of Darkness is not configured for " + zone.displayName + ".");
			return;
		}
		
		cancelTimer(_respawnTask);
		_respawnTask = null;
		cancelTimer(_endTask);
		_endTask = null;
		
		clearNpcSet(_activeMinions);
		clearNpcSet(_activeMidBosses);
		clearNpcSet(_activeFinalBosses);
		clearNpcSet(_activeLoDMinions);
		clearNpcSet(_activeLoDBosses);
		
		if ((_currentZone != null) && (_currentZone != zone))
		{
			World.broadcastToAllOnlinePlayers(new PopupEventHud(_currentZone.hudId, false));
			if (_currentZone.lodHudId != 0)
			{
				World.broadcastToAllOnlinePlayers(new PopupEventHud(_currentZone.lodHudId, false));
			}
		}
		else
		{
			World.broadcastToAllOnlinePlayers(new PopupEventHud(zone.hudId, false));
		}
		
		_currentZone = zone;
		_phase = InvasionPhase.LEGION_OF_DARKNESS;
		
		World.broadcastToAllOnlinePlayers(new PopupEventHud(zone.lodHudId, true));
		World.broadcastToAllOnlinePlayers(new ExShowScreenMessage(zone.lodMessage, ExShowScreenMessage.TOP_CENTER, 10000, true));
		
		_zoneSpawnDeck.remove(zone);
		for (int i = 0; i < Math.min(12, _minionWaveSize); i++)
		{
			final int minionId = LOD_MINIONS[Rnd.get(LOD_MINIONS.length)];
			final Npc npc = spawnInZone(minionId, zone, 0);
			if (npc != null)
			{
				_activeLoDMinions.add(npc);
			}
		}
		
		final int midBossId = LOD_MID_BOSSES[Rnd.get(LOD_MID_BOSSES.length)];
		final Npc midBoss = spawnInZone(midBossId, zone, 0);
		if (midBoss != null)
		{
			_activeLoDBosses.add(midBoss);
			LOGGER.info("MonsterInvasion: Spawned LoD mid-boss " + midBoss.getName() + " at " + midBoss.getX() + "," + midBoss.getY() + "," + midBoss.getZ() + ".");
		}
		
		final Npc warchief = spawnInZone(LOD_WARCHIEF, zone, 0);
		if (warchief != null)
		{
			_activeLoDBosses.add(warchief);
			LOGGER.info("MonsterInvasion: Spawned LoD Warchief " + warchief.getName() + " at " + warchief.getX() + "," + warchief.getY() + "," + warchief.getZ() + ".");
			World.broadcastToAllOnlinePlayers(new ExShowScreenMessage(NpcStringId.THE_LEGION_OF_DARKNESS_WARCHIEF_HAS_APPEARED, ExShowScreenMessage.TOP_CENTER, 8000, true));
		}
		
		_endTask = ThreadPool.schedule(() -> onTimeout(), _lodDurationMinutes * 60_000L);
		LOGGER.info("MonsterInvasion: Triggered Legion of Darkness Invasion in " + zone.displayName + " for " + _lodDurationMinutes + " min.");
	}
	
	private synchronized void onTimeout()
	{
		if (_phase == InvasionPhase.IDLE)
		{
			return;
		}
		
		if (_phase == InvasionPhase.LEGION_OF_DARKNESS)
		{
			World.broadcastToAllOnlinePlayers(new ExShowScreenMessage(NpcStringId.THE_LEGION_OF_DARKNESS_WARCHIEF_IS_SLOWLY_DISAPPEARING, ExShowScreenMessage.TOP_CENTER, 8000, true));
		}
		else if (_currentZone != null)
		{
			World.broadcastToAllOnlinePlayers(new ExShowScreenMessage("The Monster Invasion in " + _currentZone.displayName + " has ended.", ExShowScreenMessage.TOP_CENTER, 8000, 0));
		}
		
		stopInvasion(false);
	}
	
	private synchronized void stopInvasion(boolean despawnSupplies)
	{
		cancelTimer(_respawnTask);
		_respawnTask = null;
		cancelTimer(_endTask);
		_endTask = null;
		
		clearNpcSet(_activeMinions);
		clearNpcSet(_activeMidBosses);
		clearNpcSet(_activeFinalBosses);
		clearNpcSet(_activeLoDMinions);
		clearNpcSet(_activeLoDBosses);
		if (despawnSupplies)
		{
			clearNpcSet(_activeSupplies);
		}
		
		final InvasionZone zone = _currentZone;
		_phase = InvasionPhase.IDLE;
		_currentZone = null;
		if (zone != null)
		{
			World.broadcastToAllOnlinePlayers(new PopupEventHud(zone.hudId, false));
			if (zone.lodHudId != 0)
			{
				World.broadcastToAllOnlinePlayers(new PopupEventHud(zone.lodHudId, false));
			}
		}
	}
	
	private void spawnMinionWave(InvasionZone zone)
	{
		final int toSpawn = Math.max(0, _minionWaveSize - countAlive(_activeMinions));
		for (int i = 0; i < toSpawn; i++)
		{
			final int minionId = zone.minions[Rnd.get(zone.minions.length)];
			final Npc npc = spawnInZone(minionId, zone, 0);
			if (npc != null)
			{
				_activeMinions.add(npc);
			}
		}
	}
	
	private synchronized void maintainMinionWave()
	{
		if (((_phase != InvasionPhase.WAVES) && (_phase != InvasionPhase.MID_BOSS)) || (_currentZone == null))
		{
			return;
		}
		spawnMinionWave(_currentZone);
	}
	
	private synchronized List<SpawnPoint> getZoneSpawnPoints(InvasionZone zone)
	{
		final List<SpawnPoint> cached = _zoneSpawnCache.get(zone);
		if (cached != null)
		{
			return cached;
		}
		
		final List<SpawnPoint> points = new ArrayList<>();
		final Set<String> seenFixed = new HashSet<>();
		for (SpawnTemplate template : SpawnData.getInstance().getSpawns())
		{
			final File file = template.getFile();
			if ((file == null) || !file.getName().equalsIgnoreCase(zone.spawnFileName))
			{
				continue;
			}
			if ((zone.excludedSpawnName != null) && zone.excludedSpawnName.equalsIgnoreCase(template.getName()))
			{
				continue;
			}
			
			final boolean templateHasTerritories = !template.getTerritories().isEmpty();
			for (SpawnGroup group : template.getGroups())
			{
				final List<NpcSpawnTemplate> spawns = group.getSpawns();
				if (spawns.isEmpty())
				{
					continue;
				}
				
				if (!group.getTerritories().isEmpty() || templateHasTerritories)
				{
					points.add(new SpawnPoint(spawns.get(0), null));
				}
				else
				{
					for (NpcSpawnTemplate entry : spawns)
					{
						final Location loc = entry.getSpawnLocation();
						if ((loc == null) || ((loc.getX() == 0) && (loc.getY() == 0)))
						{
							continue;
						}
						
						final String key = loc.getX() + "," + loc.getY() + "," + loc.getZ();
						if (seenFixed.add(key))
						{
							points.add(new SpawnPoint(null, new Location(loc.getX(), loc.getY(), loc.getZ(), -1)));
						}
					}
				}
			}
		}
		
		LOGGER.info("MonsterInvasion: Loaded " + points.size() + " spawn points for " + zone.displayName + " (" + zone.spawnFileName + ").");
		_zoneSpawnCache.put(zone, points);
		return points;
	}
	
	private synchronized Location pickZoneLocation(InvasionZone zone)
	{
		final List<SpawnPoint> points = getZoneSpawnPoints(zone);
		if (points.isEmpty())
		{
			return null;
		}
		
		List<SpawnPoint> deck = _zoneSpawnDeck.get(zone);
		if ((deck == null) || deck.isEmpty())
		{
			deck = new ArrayList<>(points);
			Collections.shuffle(deck);
			_zoneSpawnDeck.put(zone, deck);
		}
		
		final SpawnPoint point = deck.remove(deck.size() - 1);
		final Location loc = point.nextLocation();
		if ((loc == null) || ((loc.getX() == 0) && (loc.getY() == 0)))
		{
			return null;
		}
		return loc;
	}
	
	private synchronized void clearSpawnCache()
	{
		_zoneSpawnCache.clear();
		_zoneSpawnDeck.clear();
	}
	
	private Npc spawnInZone(int npcId, InvasionZone zone, long despawnMs)
	{
		final Location loc = pickZoneLocation(zone);
		if (loc == null)
		{
			LOGGER.warning("MonsterInvasion: Falling back to anchor spawn for " + zone.displayName + " (npcId=" + npcId + ").");
			return spawnNear(npcId, zone.anchor, 350, despawnMs);
		}
		
		final int heading = (loc.getHeading() >= 0) ? loc.getHeading() : Rnd.get(65536);
		return addSpawn(npcId, loc.getX(), loc.getY(), loc.getZ(), heading, false, despawnMs);
	}
	
	private Npc spawnNear(int npcId, Location anchor, int radius, long despawnMs)
	{
		final int x = anchor.getX() + Rnd.get(-radius, radius);
		final int y = anchor.getY() + Rnd.get(-radius, radius);
		return addSpawn(npcId, x, y, anchor.getZ(), Rnd.get(65536), false, despawnMs);
	}
	
	private void spawnSupplyPacks(Location center)
	{
		if (_supplyPackCount <= 0)
		{
			return;
		}
		
		final long despawnMs = _supplyPackDurationMinutes * 60_000L;
		for (int i = 0; i < _supplyPackCount; i++)
		{
			final int packId = SUPPLY_PACK_NPCS[Rnd.get(SUPPLY_PACK_NPCS.length)];
			final Npc pack = spawnNear(packId, center, 160, despawnMs);
			if (pack != null)
			{
				_activeSupplies.add(pack);
				ThreadPool.schedule(() -> _activeSupplies.remove(pack), despawnMs + 1000L);
			}
		}
	}
	
	private void grantTrophyReward(Npc npc, Player killer)
	{
		if (killer == null)
		{
			return;
		}
		
		final Integer trophyId = BOSS_TROPHY_REWARDS.get(npc.getId());
		if ((trophyId == null) || (Rnd.get(100) >= _trophyRewardChance))
		{
			return;
		}
		
		killer.addItem(ItemProcessType.REWARD, trophyId, 1, npc, true);
		final String zoneName = (_currentZone != null) ? _currentZone.displayName : "Invasion Zone";
		final String msg = killer.getName() + " defeated " + npc.getName() + " in " + zoneName + " and earned a trophy!";
		World.broadcastToAllOnlinePlayers(new ExShowScreenMessage(msg, ExShowScreenMessage.TOP_CENTER, 7000, 0));
	}
	
	@Override
	public void onKill(Npc npc, Player killer, boolean isSummon)
	{
		if (npc == null)
		{
			return;
		}
		
		if (_activeMinions.remove(npc))
		{
			handleMinionKill();
			return;
		}
		if (_activeMidBosses.remove(npc))
		{
			grantTrophyReward(npc, killer);
			handleMidBossKill();
			return;
		}
		if (_activeFinalBosses.remove(npc))
		{
			grantTrophyReward(npc, killer);
			handleFinalBossKill(npc);
			return;
		}
		if (_activeLoDMinions.remove(npc))
		{
			return;
		}
		if (_activeLoDBosses.remove(npc))
		{
			if (npc.getId() == LOD_WARCHIEF)
			{
				grantTrophyReward(npc, killer);
				spawnSupplyPacks(npc.getLocation());
				World.broadcastToAllOnlinePlayers(new ExShowScreenMessage(NpcStringId.THE_LEGION_OF_DARKNESS_WARCHIEF_HAS_BEEN_DEFEATED, ExShowScreenMessage.TOP_CENTER, 9000, true));
				stopInvasion(false);
			}
		}
	}
	
	private synchronized void handleMinionKill()
	{
		final InvasionZone zone = _currentZone;
		if ((zone == null) || ((_phase != InvasionPhase.WAVES) && (_phase != InvasionPhase.MID_BOSS)))
		{
			return;
		}
		
		if (_midBossesSpawned >= _midBossKillsForFinalBoss)
		{
			return;
		}
		
		_minionKillsSinceMidBoss++;
		if (_minionKillsSinceMidBoss >= _killsForMidBoss)
		{
			_minionKillsSinceMidBoss = 0;
			_midBossesSpawned++;
			_phase = InvasionPhase.MID_BOSS;
			
			final int midBossId = zone.midBosses[Rnd.get(zone.midBosses.length)];
			final Npc midBoss = spawnInZone(midBossId, zone, 0);
			if (midBoss != null)
			{
				_activeMidBosses.add(midBoss);
				LOGGER.info("MonsterInvasion: Spawned mid-boss " + midBoss.getName() + " at " + midBoss.getX() + "," + midBoss.getY() + "," + midBoss.getZ() + ".");
				World.broadcastToAllOnlinePlayers(new ExShowScreenMessage(midBoss.getName() + " has appeared in " + zone.displayName + "!", ExShowScreenMessage.TOP_CENTER, 8000, 0));
			}
		}
	}
	
	private synchronized void handleMidBossKill()
	{
		final InvasionZone zone = _currentZone;
		if ((zone == null) || (_phase != InvasionPhase.MID_BOSS))
		{
			return;
		}
		
		_midBossKills++;
		if (_midBossKills >= _midBossKillsForFinalBoss)
		{
			_phase = InvasionPhase.FINAL_BOSS;
			cancelTimer(_respawnTask);
			_respawnTask = null;
			
			final int finalBossId = zone.finalBosses[Rnd.get(zone.finalBosses.length)];
			final Npc finalBoss = spawnInZone(finalBossId, zone, 0);
			if (finalBoss != null)
			{
				_activeFinalBosses.add(finalBoss);
				LOGGER.info("MonsterInvasion: Spawned final boss " + finalBoss.getName() + " at " + finalBoss.getX() + "," + finalBoss.getY() + "," + finalBoss.getZ() + ".");
				World.broadcastToAllOnlinePlayers(new ExShowScreenMessage("Final Boss " + finalBoss.getName() + " has appeared in " + zone.displayName + "!", ExShowScreenMessage.TOP_CENTER, 9000, 0));
			}
		}
	}
	
	private synchronized void handleFinalBossKill(Npc npc)
	{
		final InvasionZone zone = _currentZone;
		if (zone == null)
		{
			return;
		}
		
		spawnSupplyPacks(npc.getLocation());
		
		final int lodChance = switch (zone)
		{
			case COAL_MINES -> _lodChanceCoalMines;
			case TAYGA_CAMP -> _lodChanceTaygaCamp;
			default -> 0;
		};
		
		if ((lodChance > 0) && (zone.lodHudId != 0) && (Rnd.get(100) < lodChance))
		{
			startLegionOfDarkness(zone);
			return;
		}
		
		World.broadcastToAllOnlinePlayers(new ExShowScreenMessage("The Monster Invasion in " + zone.displayName + " has been repelled!", ExShowScreenMessage.TOP_CENTER, 9000, 0));
		stopInvasion(false);
	}
	
	@Override
	public String onFirstTalk(Npc npc, Player player)
	{
		return "34438.html";
	}
	
	@Override
	public String onEvent(String event, Npc npc, Player player)
	{
		if (!"CLAIM_SUPPLY".equals(event) || (npc == null) || (player == null))
		{
			return null;
		}
		
		if (!_activeSupplies.contains(npc))
		{
			player.sendMessage("This Invader's Supply Pack is no longer available.");
			return null;
		}
		
		if (!_claimedSupplyPlayers.add(player.getObjectId()))
		{
			player.sendMessage("You have already claimed an Invader's Supply Pack for this invasion.");
			return null;
		}
		
		if (!player.isInventoryUnder80(false))
		{
			_claimedSupplyPlayers.remove(player.getObjectId());
			player.sendMessage("Your inventory is too full to receive the Invader's Supply Box.");
			return null;
		}
		
		player.addItem(ItemProcessType.REWARD, _supplyBoxItemId, 1, npc, true);
		return null;
	}
	
	@RegisterEvent(EventType.ON_PLAYER_LOGIN)
	@RegisterType(ListenerRegisterType.GLOBAL_PLAYERS)
	public void onPlayerLogin(OnPlayerLogin event)
	{
		final InvasionZone zone = _currentZone;
		final Player player = event.getPlayer();
		if ((zone == null) || (player == null) || (_phase == InvasionPhase.IDLE))
		{
			return;
		}
		
		final int activeHudId = (_phase == InvasionPhase.LEGION_OF_DARKNESS) ? zone.lodHudId : zone.hudId;
		if (activeHudId != 0)
		{
			player.sendPacket(new PopupEventHud(activeHudId, true));
		}
	}
	
	@Override
	public boolean onCommand(String command, Player player)
	{
		if (player == null)
		{
			return false;
		}
		
		final String[] parts = command.trim().split("\\s+");
		final String sub = (parts.length > 1) ? parts[1].toLowerCase() : "status";
		
		switch (sub)
		{
			case "start":
			{
				final String target = (parts.length > 2) ? parts[2].toLowerCase() : "rotate";
				switch (target)
				{
					case "coal":
					case "coal_mines":
					{
						startInvasion(InvasionZone.COAL_MINES);
						break;
					}
					case "tayga":
					case "tayga_camp":
					{
						startInvasion(InvasionZone.TAYGA_CAMP);
						break;
					}
					case "mirage":
					case "shifting_mirage":
					{
						startInvasion(InvasionZone.SHIFTING_MIRAGE);
						break;
					}
					case "rotate":
					{
						startNextRotationInvasion();
						break;
					}
					default:
					{
						player.sendMessage("Usage: //monster_invasion start <coal|tayga|mirage|rotate>");
						return false;
					}
				}
				player.sendMessage("MonsterInvasion started: " + (_currentZone != null ? _currentZone.displayName : "none"));
				return true;
			}
			case "lod":
			{
				final InvasionZone zone = (_currentZone != null && _currentZone.lodHudId != 0) ? _currentZone : InvasionZone.COAL_MINES;
				startLegionOfDarkness(zone);
				player.sendMessage("Legion of Darkness triggered in " + zone.displayName + ".");
				return true;
			}
			case "stop":
			{
				stopInvasion(true);
				player.sendMessage("MonsterInvasion stopped and despawned.");
				return true;
			}
			case "reload":
			{
				loadConfig();
				clearSpawnCache();
				player.sendMessage("MonsterInvasion config and spawn cache reloaded (enabled=" + _enabled + ", hours=" + _scheduleHours + ").");
				return true;
			}
			default:
			{
				final InvasionZone zone = _currentZone;
				final int spotCount = (zone != null) ? getZoneSpawnPoints(zone).size() : 0;
				player.sendMessage("MonsterInvasion: enabled=" + _enabled + ", phase=" + _phase + ", zone=" + (zone != null ? zone.displayName : "NONE") + ", spots=" + spotCount + ", minions=" + countAlive(_activeMinions) + ", midKills=" + _midBossKills + "/" + _midBossKillsForFinalBoss);
				player.sendMessage("Usage: //monster_invasion <status|start coal|tayga|mirage|rotate|lod|stop|reload>");
				return true;
			}
		}
	}
	
	@Override
	public String[] getCommandList()
	{
		return ADMIN_COMMANDS;
	}
	
	private int countAlive(Set<Npc> npcs)
	{
		int count = 0;
		for (Npc npc : npcs)
		{
			if ((npc != null) && !npc.isDead() && !npc.isDecayed())
			{
				count++;
			}
		}
		return count;
	}
	
	private void clearNpcSet(Set<Npc> npcs)
	{
		for (Npc npc : npcs)
		{
			if ((npc != null) && !npc.isDecayed())
			{
				npc.deleteMe();
			}
		}
		npcs.clear();
	}
	
	private void cancelTimer(ScheduledFuture<?> task)
	{
		if (task != null)
		{
			task.cancel(false);
		}
	}
	
	@Override
	public void unload()
	{
		cancelTimer(_schedulerTask);
		_schedulerTask = null;
		stopInvasion(true);
		clearSpawnCache();
		AdminCommandHandler.getInstance().removeHandler(this);
		super.unload();
	}
	
	public static void main(String[] args)
	{
		new MonsterInvasion();
	}
}