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
package events.ChristmasGiftBox;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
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
import org.l2jmobius.gameserver.config.AttendanceRewardsConfig;
import org.l2jmobius.gameserver.data.xml.AttendanceRewardData;
import org.l2jmobius.gameserver.entity.Location;
import org.l2jmobius.gameserver.entity.World;
import org.l2jmobius.gameserver.entity.actor.Npc;
import org.l2jmobius.gameserver.entity.actor.Player;
import org.l2jmobius.gameserver.entity.item.enums.ItemProcessType;
import org.l2jmobius.gameserver.handler.AbstractDailyMissionHandler;
import org.l2jmobius.gameserver.mechanics.script.Script;
import org.l2jmobius.gameserver.mechanics.skill.BuffInfo;
import org.l2jmobius.gameserver.mechanics.skill.holders.SkillHolder;
import org.l2jmobius.gameserver.network.serverpackets.ExShowScreenMessage;
import org.l2jmobius.gameserver.network.serverpackets.MagicSkillUse;
import org.l2jmobius.gameserver.network.serverpackets.attendance.ExVipAttendanceItemList;
import org.l2jmobius.gameserver.network.serverpackets.attendance.ExVipAttendanceList;
import org.l2jmobius.gameserver.network.serverpackets.dailymission.ExConnectedTimeAndGettableReward;
import org.l2jmobius.gameserver.network.serverpackets.dailymission.ExOneDayReceiveRewardList;

/**
 * Christmas Gift Box & Santa's Sleigh event.<br>
 * Configured via {@code ./config/Eventos/ChristmasGiftBox.ini} with enable flag and phase dates.
 */
public class ChristmasGiftBox extends Script
{
	private static final Logger LOGGER = Logger.getLogger(ChristmasGiftBox.class.getName());
	private static final String CONFIG_FILE = "./config/Eventos/ChristmasGiftBox.ini";
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
	
	// NPCs
	private static final int SANTA_CLAUS_NPC_ID = 34480;
	private static final int SLEIGH_NPC_ID = 34481;
	private static final int SMALL_BOX_NPC_ID = 34482;
	private static final int COMMON_BOX_NPC_ID = 34483;
	private static final int LARGE_BOX_NPC_ID = 34484;
	
	// Skills
	private static final SkillHolder CHRISTMAS_GIFT_LV1 = new SkillHolder(49928, 1);
	private static final SkillHolder CHRISTMAS_GIFT_LV2 = new SkillHolder(49928, 2);
	private static final int FIREWORK_NORMAL = 2024;
	private static final int FIREWORK_LARGE = 2025;
	
	// Common pouch rewards (all 3 phases)
	private static final int RUDOLPH_GROWTH_POUCH = 103442;
	private static final int SANTA_BATTLE_POUCH = 103443;
	
	// Phase-specific rewards
	private static final int[] SMALL_REWARDS =
	{
		RUDOLPH_GROWTH_POUCH,
		SANTA_BATTLE_POUCH,
		103445, // Santa's Gift Box (Time-limited)
		103448 // Christmas Gift Box (Time-limited)
	};
	private static final int[] COMMON_REWARDS =
	{
		RUDOLPH_GROWTH_POUCH,
		SANTA_BATTLE_POUCH,
		103446, // Santa's Generous Gift Box (Time-limited)
		103449 // Precious Christmas Gift Box (Time-limited)
	};
	private static final int[] LARGE_REWARDS =
	{
		RUDOLPH_GROWTH_POUCH,
		SANTA_BATTLE_POUCH,
		103447, // Santa's Superior Gift Box (Time-limited)
		103450 // Marvelous Christmas Gift Box (Time-limited)
	};
	
	// Announced rare rewards
	private static final int PRECIOUS_CHRISTMAS_GIFT_BOX = 103449;
	private static final int MARVELOUS_CHRISTMAS_GIFT_BOX = 103450;
	
	// Gift Box locations: 8 in Giran, 8 in Crow Village
	private static final Location[] BOX_LOCATIONS =
	{
		// Giran (square + NE temple garden)
		new Location(83204, 148096, -3404, 0),
		new Location(83684, 148202, -3404, 0),
		new Location(83192, 149124, -3404, 0),
		new Location(83760, 149124, -3404, 0),
		new Location(84420, 147320, -3404, 0),
		new Location(84600, 147500, -3404, 0),
		new Location(84780, 147680, -3404, 0),
		new Location(84960, 147860, -3404, 0),
		// Crow Village (around central path, grocer, warehouse, gatekeeper)
		new Location(148080, 212100, -2048, 0),
		new Location(148240, 212000, -2048, 0),
		new Location(148420, 211920, -2048, 0),
		new Location(148620, 211950, -2048, 0),
		new Location(148840, 212020, -2048, 0),
		new Location(148960, 212180, -2048, 0),
		new Location(148520, 212260, -2048, 0),
		new Location(148300, 212200, -2048, 0)
	};
	
	// Santa's Sleigh patrol corners around Giran town square
	private static final Location[] GIRAN_SLEIGH_ROUTE =
	{
		new Location(83050, 148250, -3404, 0),
		new Location(83800, 148250, -3404, 0),
		new Location(83800, 148980, -3404, 0),
		new Location(83050, 148980, -3404, 0)
	};
	
	private enum BoxPhase
	{
		NONE,
		SMALL,
		COMMON,
		LARGE
	}
	
	// Configuration fields
	private boolean _enabled;
	private LocalDateTime _startDate;
	private LocalDateTime _commonBoxDate;
	private LocalDateTime _largeBoxDate;
	private LocalDateTime _endDate;
	private String _forceBoxSize;
	private int _goldenKeyItemId;
	private int _keyCooldownSeconds;
	private final Set<Integer> _sleighHours = new HashSet<>();
	private int _sleighDurationMinutes;
	private int _santaSpawnDurationMinutes;
	private int _santaBuffIntervalSeconds;
	private int _santaBuffRange;
	private final List<Integer> _bossIds = new ArrayList<>();
	
	// Runtime state
	private BoxPhase _currentPhase = BoxPhase.NONE;
	private final List<Npc> _spawnedBoxes = new ArrayList<>();
	private final Map<Integer, Long> _boxCooldowns = new ConcurrentHashMap<>();
	private Npc _sleighNpc;
	private ScheduledFuture<?> _sleighTask;
	private ScheduledFuture<?> _schedulerTask;
	private int _sleighCornerIndex = 0;
	private int _lastSleighHourKey = -1;
	
	private ChristmasGiftBox()
	{
		loadConfig();
		
		addStartNpc(SMALL_BOX_NPC_ID, COMMON_BOX_NPC_ID, LARGE_BOX_NPC_ID);
		addFirstTalkId(SMALL_BOX_NPC_ID, COMMON_BOX_NPC_ID, LARGE_BOX_NPC_ID);
		addTalkId(SMALL_BOX_NPC_ID, COMMON_BOX_NPC_ID, LARGE_BOX_NPC_ID);
		
		if (!_bossIds.isEmpty())
		{
			addKillId(_bossIds);
		}
		
		if (_enabled)
		{
			_schedulerTask = ThreadPool.scheduleAtFixedRate(this::tickSchedule, 5000, 60000);
			LOGGER.info("ChristmasGiftBox: Loaded (enabled=true, " + _startDate + " -> " + _endDate + ", force=" + _forceBoxSize + ").");
		}
		else
		{
			LOGGER.info("ChristmasGiftBox: Disabled via " + CONFIG_FILE);
		}
	}
	
	private void loadConfig()
	{
		final ConfigReader config = new ConfigReader(CONFIG_FILE);
		_enabled = config.getBoolean("Enabled", false);
		_startDate = parseDate(config.getString("StartDate", "2026-12-16 10:00"), LocalDateTime.of(2026, 12, 16, 10, 0));
		_commonBoxDate = parseDate(config.getString("CommonBoxDate", "2026-12-23 10:00"), LocalDateTime.of(2026, 12, 23, 10, 0));
		_largeBoxDate = parseDate(config.getString("LargeBoxDate", "2026-12-30 10:00"), LocalDateTime.of(2026, 12, 30, 10, 0));
		_endDate = parseDate(config.getString("EndDate", "2027-01-13 10:00"), LocalDateTime.of(2027, 1, 13, 10, 0));
		_forceBoxSize = config.getString("ForceBoxSize", "AUTO").trim().toUpperCase();
		_goldenKeyItemId = config.getInt("GoldenKeyItemId", 103330);
		_keyCooldownSeconds = Math.max(1, config.getInt("KeyCooldownSeconds", 2));
		_sleighDurationMinutes = Math.max(1, config.getInt("SleighDurationMinutes", 60));
		_santaSpawnDurationMinutes = Math.max(1, config.getInt("SantaSpawnDurationMinutes", 30));
		_santaBuffIntervalSeconds = Math.max(2, config.getInt("SantaBuffIntervalSeconds", 10));
		_santaBuffRange = Math.max(100, config.getInt("SantaBuffRange", 500));
		
		_sleighHours.clear();
		final String hoursStr = config.getString("SleighHours", "0,8,12,20");
		for (String part : hoursStr.split(","))
		{
			final String trimmed = part.trim();
			if (!trimmed.isEmpty())
			{
				try
				{
					final int h = Integer.parseInt(trimmed);
					if ((h >= 0) && (h <= 23))
					{
						_sleighHours.add(h);
					}
				}
				catch (NumberFormatException ignored)
				{
					LOGGER.warning("ChristmasGiftBox: Invalid SleighHours entry: " + trimmed);
				}
			}
		}
		
		_bossIds.clear();
		final String bossStr = config.getString("InvasionAndOrcBossIds", "");
		for (String part : bossStr.split(","))
		{
			final String trimmed = part.trim();
			if (!trimmed.isEmpty())
			{
				try
				{
					_bossIds.add(Integer.parseInt(trimmed));
				}
				catch (NumberFormatException ignored)
				{
					LOGGER.warning("ChristmasGiftBox: Invalid InvasionAndOrcBossIds entry: " + trimmed);
				}
			}
		}
	}
	
	private LocalDateTime parseDate(String raw, LocalDateTime fallback)
	{
		try
		{
			return LocalDateTime.parse(raw.trim(), DATE_FORMAT);
		}
		catch (DateTimeParseException e)
		{
			LOGGER.warning("ChristmasGiftBox: Invalid date '" + raw + "', using default " + fallback);
			return fallback;
		}
	}
	
	private BoxPhase resolvePhase(LocalDateTime now)
	{
		if (!_enabled)
		{
			return BoxPhase.NONE;
		}
		
		if (!"AUTO".equals(_forceBoxSize))
		{
			switch (_forceBoxSize)
			{
				case "SMALL":
					return BoxPhase.SMALL;
				case "COMMON":
					return BoxPhase.COMMON;
				case "LARGE":
					return BoxPhase.LARGE;
				default:
					LOGGER.warning("ChristmasGiftBox: Unknown ForceBoxSize '" + _forceBoxSize + "', falling back to AUTO.");
					break;
			}
		}
		
		if (now.isBefore(_startDate) || !now.isBefore(_endDate))
		{
			return BoxPhase.NONE;
		}
		if (!now.isBefore(_largeBoxDate))
		{
			return BoxPhase.LARGE;
		}
		if (!now.isBefore(_commonBoxDate))
		{
			return BoxPhase.COMMON;
		}
		return BoxPhase.SMALL;
	}
	
	private synchronized void tickSchedule()
	{
		final LocalDateTime now = LocalDateTime.now();
		final BoxPhase desiredPhase = resolvePhase(now);
		
		if (desiredPhase != _currentPhase)
		{
			despawnBoxes();
			_currentPhase = desiredPhase;
			if (desiredPhase != BoxPhase.NONE)
			{
				AbstractDailyMissionHandler.setChristmasGoldenKeyEnabled(true);
				AttendanceRewardData.getInstance().setChristmasMode(true);
				spawnBoxes(desiredPhase);
				refreshOnlineDailyMissions();
				refreshOnlineAttendance();
				LOGGER.info("ChristmasGiftBox: Spawned " + _spawnedBoxes.size() + " Gift Boxes for phase " + desiredPhase + ".");
			}
			else
			{
				AbstractDailyMissionHandler.setChristmasGoldenKeyEnabled(false);
				AttendanceRewardData.getInstance().setChristmasMode(false);
				despawnSleigh();
				refreshOnlineDailyMissions();
				refreshOnlineAttendance();
				LOGGER.info("ChristmasGiftBox: Event window ended; despawned Gift Boxes and Sleigh.");
			}
		}
		
		// Trigger Santa's Sleigh at configured hours
		if ((_currentPhase != BoxPhase.NONE) && _sleighHours.contains(now.getHour()))
		{
			final int hourKey = (now.getYear() * 100000) + (now.getDayOfYear() * 100) + now.getHour();
			if ((_lastSleighHourKey != hourKey) && (_sleighNpc == null))
			{
				_lastSleighHourKey = hourKey;
				startSleigh();
			}
		}
	}
	
	private void refreshOnlineDailyMissions()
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
	
	private void refreshOnlineAttendance()
	{
		if (!AttendanceRewardsConfig.ENABLE_ATTENDANCE_REWARDS)
		{
			return;
		}
		
		for (Player player : World.getPlayers())
		{
			if ((player != null) && player.isOnline() && (player.getLevel() >= 76))
			{
				player.sendPacket(new ExVipAttendanceItemList());
				player.sendPacket(new ExVipAttendanceList(player));
			}
		}
	}
	
	private void spawnBoxes(BoxPhase phase)
	{
		final int npcId = switch (phase)
		{
			case SMALL -> SMALL_BOX_NPC_ID;
			case COMMON -> COMMON_BOX_NPC_ID;
			case LARGE -> LARGE_BOX_NPC_ID;
			default -> 0;
		};
		if (npcId == 0)
		{
			return;
		}
		
		for (Location loc : BOX_LOCATIONS)
		{
			final Npc box = addSpawn(npcId, loc.getX(), loc.getY(), loc.getZ(), loc.getHeading(), false, 0);
			if (box != null)
			{
				box.setTitle("Available");
				box.broadcastInfo();
				_spawnedBoxes.add(box);
			}
		}
	}
	
	private void despawnBoxes()
	{
		for (Npc box : _spawnedBoxes)
		{
			if ((box != null) && !box.isDecayed())
			{
				box.deleteMe();
			}
		}
		_spawnedBoxes.clear();
		_boxCooldowns.clear();
	}
	
	private void startSleigh()
	{
		final Location start = GIRAN_SLEIGH_ROUTE[0];
		_sleighNpc = addSpawn(SLEIGH_NPC_ID, start.getX(), start.getY(), start.getZ(), start.getHeading(), false, _sleighDurationMinutes * 60000L);
		if (_sleighNpc == null)
		{
			return;
		}
		
		_sleighCornerIndex = 0;
		_sleighTask = ThreadPool.scheduleAtFixedRate(this::tickSleigh, 2000, 12000);
		ThreadPool.schedule(this::despawnSleigh, _sleighDurationMinutes * 60000L);
		LOGGER.info("ChristmasGiftBox: Santa's Sleigh appeared in Giran for " + _sleighDurationMinutes + " minutes.");
	}
	
	private void tickSleigh()
	{
		final Npc sleigh = _sleighNpc;
		if ((sleigh == null) || sleigh.isDecayed())
		{
			despawnSleigh();
			return;
		}
		
		// Grant Level 2 buff to players near the sleigh
		applyAreaBuff(sleigh, CHRISTMAS_GIFT_LV2);
		
		// Move to the next corner of Giran square (pause ~2s then walk)
		_sleighCornerIndex = (_sleighCornerIndex + 1) % GIRAN_SLEIGH_ROUTE.length;
		final Location next = GIRAN_SLEIGH_ROUTE[_sleighCornerIndex];
		ThreadPool.schedule(() ->
		{
			if ((_sleighNpc != null) && !_sleighNpc.isDecayed())
			{
				addMoveToDesire(_sleighNpc, next, 23);
			}
		}, 2000);
	}
	
	private synchronized void despawnSleigh()
	{
		if (_sleighTask != null)
		{
			_sleighTask.cancel(false);
			_sleighTask = null;
		}
		if ((_sleighNpc != null) && !_sleighNpc.isDecayed())
		{
			_sleighNpc.deleteMe();
		}
		_sleighNpc = null;
	}
	
	private void applyAreaBuff(Npc source, SkillHolder skillHolder)
	{
		for (Player player : World.getVisibleObjectsInRange(source, Player.class, _santaBuffRange))
		{
			if ((player == null) || player.isDead() || !player.isOnline())
			{
				continue;
			}
			
			// Level 2 replaces Level 1; do not downgrade Level 2 to Level 1
			if (skillHolder.getSkillLevel() == 1)
			{
				final BuffInfo existing = player.getEffectList().getBuffInfoBySkillId(CHRISTMAS_GIFT_LV1.getSkillId());
				if ((existing != null) && (existing.getSkill().getLevel() >= 2))
				{
					continue;
				}
			}
			
			skillHolder.getSkill().applyEffects(source, player);
		}
	}
	
	@Override
	public void onKill(Npc npc, Player killer, boolean isSummon)
	{
		if ((_currentPhase == BoxPhase.NONE) || (npc == null))
		{
			return;
		}
		
		final long despawnMs = _santaSpawnDurationMinutes * 60000L;
		final Npc santa = addSpawn(SANTA_CLAUS_NPC_ID, npc.getX(), npc.getY(), npc.getZ(), npc.getHeading(), false, despawnMs);
		if (santa == null)
		{
			return;
		}
		
		final long intervalMs = _santaBuffIntervalSeconds * 1000L;
		final ScheduledFuture<?> buffTask = ThreadPool.scheduleAtFixedRate(() ->
		{
			if (!santa.isDecayed())
			{
				applyAreaBuff(santa, CHRISTMAS_GIFT_LV1);
			}
		}, 1000, intervalMs);
		
		ThreadPool.schedule(() -> buffTask.cancel(false), despawnMs);
		LOGGER.info("ChristmasGiftBox: Santa Claus spawned at boss " + npc.getId() + " death location for " + _santaSpawnDurationMinutes + " minutes.");
	}
	
	@Override
	public String onFirstTalk(Npc npc, Player player)
	{
		return "34482.html";
	}
	
	@Override
	public String onEvent(String event, Npc npc, Player player)
	{
		if (!"OPEN_BOX".equals(event) || (npc == null) || (player == null))
		{
			return null;
		}
		
		if (_currentPhase == BoxPhase.NONE)
		{
			player.sendMessage("The Christmas Gift Box event is currently closed.");
			return null;
		}
		
		final long now = System.currentTimeMillis();
		final long readyAt = _boxCooldowns.getOrDefault(npc.getObjectId(), 0L);
		if (now < readyAt)
		{
			player.sendMessage("This Gift Box is currently in use. Please wait a moment.");
			return null;
		}
		
		if (getQuestItemsCount(player, _goldenKeyItemId) < 1)
		{
			player.sendMessage("You need a Golden Key to open this Gift Box.");
			return null;
		}
		
		if (!player.isInventoryUnder80(false))
		{
			player.sendMessage("Your inventory is too full to receive a gift.");
			return null;
		}
		
		takeItems(player, _goldenKeyItemId, 1);
		_boxCooldowns.put(npc.getObjectId(), now + (_keyCooldownSeconds * 1000L));
		npc.setTitle("In Use");
		npc.broadcastInfo();
		
		ThreadPool.schedule(() ->
		{
			if (!npc.isDecayed())
			{
				npc.setTitle("Available");
				npc.broadcastInfo();
			}
		}, _keyCooldownSeconds * 1000L);
		
		final int[] pool = switch (_currentPhase)
		{
			case SMALL -> SMALL_REWARDS;
			case COMMON -> COMMON_REWARDS;
			case LARGE -> LARGE_REWARDS;
			default -> SMALL_REWARDS;
		};
		final int rewardItemId = pool[Rnd.get(pool.length)];
		player.addItem(ItemProcessType.REWARD, rewardItemId, 1, npc, true);
		
		final boolean isRare = (rewardItemId == PRECIOUS_CHRISTMAS_GIFT_BOX) || (rewardItemId == MARVELOUS_CHRISTMAS_GIFT_BOX);
		final int fireworkId = isRare ? FIREWORK_LARGE : FIREWORK_NORMAL;
		npc.broadcastPacket(new MagicSkillUse(npc, npc, fireworkId, 1, 1000, 0));
		
		if (isRare)
		{
			final String giftName = (rewardItemId == PRECIOUS_CHRISTMAS_GIFT_BOX) ? "Precious Christmas Gift Box" : "Marvelous Christmas Gift Box";
			final String msg = "Congratulations! " + player.getName() + " obtained a " + giftName + "!";
			final ExShowScreenMessage packet = new ExShowScreenMessage(msg, ExShowScreenMessage.TOP_CENTER, 7000, 0);
			World.getPlayers().forEach(p -> p.sendPacket(packet));
		}
		
		return null;
	}
	
	@Override
	public void unload()
	{
		if (_schedulerTask != null)
		{
			_schedulerTask.cancel(false);
			_schedulerTask = null;
		}
		despawnBoxes();
		despawnSleigh();
		AbstractDailyMissionHandler.setChristmasGoldenKeyEnabled(false);
		AttendanceRewardData.getInstance().setChristmasMode(false);
		super.unload();
	}
	
	public static void main(String[] args)
	{
		new ChristmasGiftBox();
	}
}
