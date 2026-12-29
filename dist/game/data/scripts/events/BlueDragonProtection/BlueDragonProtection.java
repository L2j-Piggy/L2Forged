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
package events.BlueDragonProtection;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.logging.Logger;

import org.l2jmobius.commons.database.DatabaseFactory;

import org.l2jmobius.commons.threads.ThreadPool;
import org.l2jmobius.commons.util.ConfigReader;
import org.l2jmobius.commons.util.Rnd;
import org.l2jmobius.gameserver.data.xml.LimitShopCraftData;
import org.l2jmobius.gameserver.data.xml.LimitShopData;
import org.l2jmobius.gameserver.data.xml.SkillData;
import org.l2jmobius.gameserver.entity.Location;
import org.l2jmobius.gameserver.entity.World;
import org.l2jmobius.gameserver.entity.actor.Npc;
import org.l2jmobius.gameserver.entity.actor.Player;
import org.l2jmobius.gameserver.entity.groups.Party;
import org.l2jmobius.gameserver.entity.instancezone.Instance;
import org.l2jmobius.gameserver.entity.item.enums.ItemProcessType;
import org.l2jmobius.gameserver.handler.AbstractDailyMissionHandler;
import org.l2jmobius.gameserver.handler.AdminCommandHandler;
import org.l2jmobius.gameserver.handler.IAdminCommandHandler;
import org.l2jmobius.gameserver.mechanics.events.Containers;
import org.l2jmobius.gameserver.mechanics.events.EventType;
import org.l2jmobius.gameserver.mechanics.events.holders.actor.creature.OnCreatureSkillFinishCast;
import org.l2jmobius.gameserver.mechanics.events.holders.actor.player.OnPlayerLogin;
import org.l2jmobius.gameserver.mechanics.events.listeners.ConsumerEventListener;
import org.l2jmobius.gameserver.mechanics.script.InstanceScript;
import org.l2jmobius.gameserver.mechanics.skill.Skill;
import org.l2jmobius.gameserver.mechanics.skill.enums.SkillFinishType;
import org.l2jmobius.gameserver.network.serverpackets.Earthquake;
import org.l2jmobius.gameserver.network.serverpackets.ExShowScreenMessage;
import org.l2jmobius.gameserver.network.serverpackets.MagicSkillUse;
import org.l2jmobius.gameserver.network.serverpackets.dailymission.ExConnectedTimeAndGettableReward;
import org.l2jmobius.gameserver.network.serverpackets.dailymission.ExOneDayReceiveRewardList;

/**
 * Blue Dragon's Protection (Dandy's Windup) event for L2 Essence 591.<br>
 * Source: https://l2wiki.com/essence/events_and_promos/2705.html<br>
 * Configured via {@code ./config/Eventos/BlueDragonProtection.ini}.<br>
 * Admin command: {@code //bluedragon <status|start|spawn_boss|finish|stop|reload>}.
 */
public class BlueDragonProtection extends InstanceScript implements IAdminCommandHandler
{
	private static final Logger LOGGER = Logger.getLogger(BlueDragonProtection.class.getName());
	private static final String CONFIG_FILE = "./config/Eventos/BlueDragonProtection/BlueDragonProtection.ini";
	private static final String CRAFT_FILE = "config/Eventos/BlueDragonProtection/craft.xml";
	private static final String SHOP_FILE = "config/Eventos/BlueDragonProtection/shop.xml";
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
	private static final String[] ADMIN_COMMANDS =
	{
		"admin_bluedragon"
	};
	
	// Instance template ID
	private static final int TEMPLATE_ID = 2054;
	
	// NPCs
	private static final int NPC_MINON = 34487;
	private static final int NPC_STATUE = 34488;
	private static final int NPC_DANDY = 19141;
	private static final int NPC_WRATHFUL_DRAGON = 19142;
	private static final int NPC_GREEDY_DRAGON = 19143;
	private static final int NPC_BLACK_FLAME_DRAGON = 19144;
	private static final int NPC_EGG = 19148;
	
	// Items
	private static final int ITEM_STATUE_FRAGMENT = 101532; // Blue Dragon's Statue Fragment (Time-limited)
	private static final int ITEM_WINDUP_SCROLL = 101533; // Dandy's Windup Pitch Scroll (Time-limited)
	
	// Skills
	private static final int SKILL_PROTECTION_ITEM_LEGACY = 40546;
	private static final int SKILL_PROTECTION_ITEM = 40549;
	private static final int SKILL_PROTECTION_HIGH = 40550; // Lv. 92+
	private static final int SKILL_PROTECTION_LOW = 40551; // Lv. 1-91
	private static final int SKILL_BLUE_DRAGON_ENERGY = 48992;
	private static final int SKILL_WINDUP_SCROLL = 49614;
	private static final int SKILL_DANDY_SWING = 49615;
	private static final int SKILL_DRAGON_TRAMPLE = 49618;
	private static final int SKILL_MAGIC_RECOVERY = 49621;
	private static final int SKILL_MAGIC_DEFENSE = 49623;
	private static final int SKILL_MAGIC_ATTACK = 49625;
	private static final int SKILL_DANDY_BARRIER = 49628;
	
	// Town pedestal spawns (Giran & Aden)
	private static final Location[] MINON_LOCATIONS =
	{
		new Location(83365, 149161, -3384, 49151), // Giran
		new Location(147820, 25627, -1996, 28180) // Aden
	};
	private static final Location[] TOWN_STATUE_LOCATIONS =
	{
		new Location(83420, 149161, -3384, 49151), // Giran
		new Location(147875, 25627, -1996, 28180) // Aden
	};
	
	// Config
	private volatile boolean _enabled = false;
	private LocalDateTime _startDate;
	private LocalDateTime _endDate;
	private int _minLevel = 80;
	private int _minPartySize = 5;
	private int _maxPartySize = 5;
	private int _instanceDurationMinutes = 10;
	private int _scrollsPerPlayer = 5;
	private int _bossSpawnSeconds = 420;
	private int _waveIntervalSeconds = 60;
	private int _wrathfulPerWave = 6;
	private int _greedyPerWave = 2;
	private int _barrierChancePercent = 35;
	private Location _arenaCenter = new Location(12842, 183674, -3717);
	private boolean _destroyItemsOnEndEnabled = false;
	private final List<Integer> _destroyItemsOnEnd = new ArrayList<>();
	
	// Runtime state
	private final Set<Npc> _townSpawns = ConcurrentHashMap.newKeySet();
	private final Set<Player> _hookedPlayers = ConcurrentHashMap.newKeySet();
	private volatile boolean _eventActive = false;
	private ScheduledFuture<?> _scheduleTask;
	
	public BlueDragonProtection()
	{
		super(TEMPLATE_ID);
		addStartNpc(NPC_MINON, NPC_STATUE);
		addTalkId(NPC_MINON, NPC_STATUE);
		addFirstTalkId(NPC_MINON, NPC_STATUE);
		addKillId(NPC_WRATHFUL_DRAGON, NPC_GREEDY_DRAGON, NPC_BLACK_FLAME_DRAGON);
		addInstanceCreatedId(TEMPLATE_ID);
		addInstanceEnterId(TEMPLATE_ID);
		addInstanceLeaveId(TEMPLATE_ID);
		
		Containers.Players().addListener(new ConsumerEventListener(Containers.Players(), EventType.ON_PLAYER_LOGIN, (OnPlayerLogin event) -> onPlayerLogin(event.getPlayer()), this));
		AdminCommandHandler.getInstance().registerHandler(this);
		
		loadConfig();
		evaluateEventState(true);
		_scheduleTask = ThreadPool.scheduleAtFixedRate(() -> evaluateEventState(false), 60000L, 60000L);
	}
	
	private void loadConfig()
	{
		final File file = new File(CONFIG_FILE);
		if (!file.exists())
		{
			LOGGER.warning(getClass().getSimpleName() + ": Config file not found: " + CONFIG_FILE);
			_enabled = false;
			return;
		}
		
		final ConfigReader config = new ConfigReader(CONFIG_FILE);
		_enabled = config.getBoolean("Enabled", false);
		_startDate = parseDate(config.getString("StartDate", ""));
		_endDate = parseDate(config.getString("EndDate", ""));
		_minLevel = Math.max(1, config.getInt("MinLevel", 80));
		_minPartySize = Math.max(1, config.getInt("MinPartySize", 5));
		_maxPartySize = Math.max(_minPartySize, config.getInt("MaxPartySize", 5));
		_instanceDurationMinutes = Math.max(3, config.getInt("InstanceDurationMinutes", 10));
		_scrollsPerPlayer = Math.max(1, config.getInt("ScrollsPerPlayer", 5));
		_bossSpawnSeconds = Math.max(30, config.getInt("BossSpawnSeconds", 420));
		_waveIntervalSeconds = Math.max(15, config.getInt("WaveIntervalSeconds", 60));
		_wrathfulPerWave = Math.max(1, config.getInt("WrathfulPerWave", 6));
		_greedyPerWave = Math.max(0, config.getInt("GreedyPerWave", 2));
		_barrierChancePercent = Math.max(0, Math.min(100, config.getInt("BarrierChancePercent", 35)));
		_arenaCenter = parseLocation(config.getString("ArenaCenter", "12842,183674,-3717"), _arenaCenter);
		_destroyItemsOnEndEnabled = config.getBoolean("DestroyItemsOnEnd", false);
		_destroyItemsOnEnd.clear();
		for (String idStr : config.getString("DestroyItemsList", "101532,101533,101564,101565").split(","))
		{
			final String trimmed = idStr.trim();
			if (!trimmed.isEmpty())
			{
				try
				{
					_destroyItemsOnEnd.add(Integer.parseInt(trimmed));
				}
				catch (NumberFormatException e)
				{
					LOGGER.warning(getClass().getSimpleName() + ": Invalid item ID in DestroyItemsList: " + trimmed);
				}
			}
		}
	}
	
	private static LocalDateTime parseDate(String value)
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
			LOGGER.warning(BlueDragonProtection.class.getSimpleName() + ": Invalid date format '" + value + "', expected yyyy-MM-dd HH:mm");
			return null;
		}
	}
	
	private static Location parseLocation(String value, Location fallback)
	{
		if ((value == null) || value.trim().isEmpty())
		{
			return fallback;
		}
		final String[] parts = value.split(",");
		if (parts.length < 3)
		{
			return fallback;
		}
		try
		{
			return new Location(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()), Integer.parseInt(parts[2].trim()));
		}
		catch (NumberFormatException e)
		{
			return fallback;
		}
	}
	
	private boolean shouldBeActive()
	{
		if (!_enabled)
		{
			return false;
		}
		final LocalDateTime now = LocalDateTime.now();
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
	
	private synchronized void evaluateEventState(boolean forceSync)
	{
		final boolean targetActive = shouldBeActive();
		if (forceSync || (targetActive != _eventActive))
		{
			_eventActive = targetActive;
			AbstractDailyMissionHandler.setBlueDragonEventEnabled(targetActive);
			if (targetActive)
			{
				spawnTownNpcs();
				LimitShopCraftData.getInstance().registerEventCrafts("BlueDragonProtection", CRAFT_FILE);
				LimitShopData.getInstance().registerEventProducts("BlueDragonProtection", SHOP_FILE);
				LOGGER.info(getClass().getSimpleName() + ": Event ACTIVE (craft.xml & shop.xml registered).");
			}
			else
			{
				despawnTownNpcs();
				LimitShopCraftData.getInstance().unregisterEventCrafts("BlueDragonProtection");
				LimitShopData.getInstance().unregisterEventProducts("BlueDragonProtection");
				if (_destroyItemsOnEndEnabled)
				{
					destroyItemsOnEnd();
				}
				LOGGER.info(getClass().getSimpleName() + ": Event INACTIVE (craft.xml & shop.xml unregistered).");
			}
			
			for (Player player : World.getPlayers())
			{
				if ((player != null) && player.isOnline())
				{
					player.sendPacket(new ExOneDayReceiveRewardList(player, true));
					player.sendPacket(new ExConnectedTimeAndGettableReward(player));
				}
			}
		}
	}
	
	private void destroyItemsOnEnd()
	{
		if (_destroyItemsOnEnd.isEmpty())
		{
			return;
		}
		
		for (int itemId : _destroyItemsOnEnd)
		{
			// Remove item from online players.
			for (Player player : World.getPlayers())
			{
				if (player != null)
				{
					player.destroyItemByItemId(ItemProcessType.DESTROY, itemId, -1, player, true);
				}
			}
			
			// Update database for offline players.
			try (Connection con = DatabaseFactory.getConnection();
				PreparedStatement statement = con.prepareStatement("DELETE FROM items WHERE item_id=?"))
			{
				statement.setInt(1, itemId);
				statement.execute();
			}
			catch (SQLException e)
			{
				LOGGER.warning(getClass().getSimpleName() + ": Could not delete event item " + itemId + " from DB: " + e.getMessage());
			}
		}
		LOGGER.info(getClass().getSimpleName() + ": Destroyed event items on end: " + _destroyItemsOnEnd);
	}
	
	private void spawnTownNpcs()
	{
		if (!_townSpawns.isEmpty())
		{
			return;
		}
		for (Location loc : MINON_LOCATIONS)
		{
			final Npc npc = addSpawn(NPC_MINON, loc, false, 0);
			if (npc != null)
			{
				_townSpawns.add(npc);
			}
		}
		for (Location loc : TOWN_STATUE_LOCATIONS)
		{
			final Npc npc = addSpawn(NPC_STATUE, loc, false, 0);
			if (npc != null)
			{
				_townSpawns.add(npc);
			}
		}
	}
	
	private void despawnTownNpcs()
	{
		for (Npc npc : _townSpawns)
		{
			if (npc != null)
			{
				npc.deleteMe();
			}
		}
		_townSpawns.clear();
	}
	
	private void onPlayerLogin(Player player)
	{
		if (player == null)
		{
			return;
		}
		if (_hookedPlayers.add(player))
		{
			player.addListener(new ConsumerEventListener(player, EventType.ON_CREATURE_SKILL_FINISH_CAST, (OnCreatureSkillFinishCast event) -> onSkillFinished(event), this));
		}
	}
	
	private void onSkillFinished(OnCreatureSkillFinishCast event)
	{
		if ((event.getCaster() == null) || !event.getCaster().isPlayer() || (event.getSkill() == null))
		{
			return;
		}
		
		final Player player = event.getCaster().asPlayer();
		final int skillId = event.getSkill().getId();
		
		// Handle Blue Dragon's Protection potion (101564 -> 40549 / 40546) level scaling
		if ((skillId == SKILL_PROTECTION_ITEM) || (skillId == SKILL_PROTECTION_ITEM_LEGACY))
		{
			final int buffSkillId = player.getLevel() >= 92 ? SKILL_PROTECTION_HIGH : SKILL_PROTECTION_LOW;
			final Skill buffSkill = SkillData.getInstance().getSkill(buffSkillId, 2);
			if (buffSkill != null)
			{
				buffSkill.applyEffects(player, player);
			}
			return;
		}
		
		// Handle Dandy's Windup Pitch Scroll (101533 -> 49614) removing Dandy's Barrier (49628)
		if (skillId == SKILL_WINDUP_SCROLL)
		{
			final Instance world = player.getInstanceWorld();
			if ((world == null) || (world.getTemplateId() != TEMPLATE_ID))
			{
				return;
			}
			
			int broken = 0;
			for (Npc npc : world.getNpcs())
			{
				if ((npc != null) && !npc.isDead() && npc.isAffectedBySkill(SKILL_DANDY_BARRIER) && (npc.calculateDistance3D(player) <= 900))
				{
					npc.getEffectList().stopSkillEffects(SkillFinishType.REMOVED, SKILL_DANDY_BARRIER);
					npc.broadcastPacket(new MagicSkillUse(player, npc, SKILL_DANDY_SWING, 1, 500, 0));
					broken++;
				}
			}
			
			if (broken > 0)
			{
				world.broadcastPacket(new ExShowScreenMessage("Dandy's windup pitch shattered " + broken + " dragon barrier(s)!", 4000));
			}
			else
			{
				player.sendMessage("No dragon barriers were found nearby.");
			}
		}
	}
	
	@Override
	public String onFirstTalk(Npc npc, Player player)
	{
		if (npc.getId() == NPC_MINON)
		{
			return "34487.html";
		}
		if (npc.getId() == NPC_STATUE)
		{
			return "34488.html";
		}
		return super.onFirstTalk(npc, player);
	}
	
	@Override
	public String onEvent(String event, Npc npc, Player player)
	{
		if (player == null)
		{
			return null;
		}
		
		switch (event)
		{
			case "enter":
			{
				if (!_eventActive)
				{
					player.sendMessage("The Blue Dragon's Protection event is currently inactive.");
					return null;
				}
				if (!player.isGM())
				{
					final Party party = player.getParty();
					if (party == null)
					{
						player.sendMessage("You need a party of " + _minPartySize + " characters (Lv. " + _minLevel + "+) to enter Dandy's Windup.");
						return "34487.html";
					}
					if (!party.isLeader(player))
					{
						player.sendMessage("Only the party leader can request entry.");
						return "34487.html";
					}
					if ((party.getMemberCount() < _minPartySize) || (party.getMemberCount() > _maxPartySize))
					{
						player.sendMessage("Your party must have between " + _minPartySize + " and " + _maxPartySize + " members.");
						return "34487.html";
					}
					for (Player member : party.getMembers())
					{
						if (member.getLevel() < _minLevel)
						{
							player.sendMessage(member.getName() + " must be Lv. " + _minLevel + " or higher.");
							return "34487.html";
						}
					}
				}
				enterInstance(player, npc, TEMPLATE_ID);
				return null;
			}
			case "info":
			{
				return "34487-info.html";
			}
			case "back_minon":
			{
				return "34487.html";
			}
			case "buff_menu":
			{
				return "34488-buff.html";
			}
			case "back_statue":
			{
				return "34488.html";
			}
			case "start_defense":
			{
				final Instance world = player.getInstanceWorld();
				if ((world == null) || (world.getTemplateId() != TEMPLATE_ID))
				{
					player.sendMessage("Speak to the Blue Dragon's Statue inside Dandy's Windup to begin.");
					return null;
				}
				if (world.getParameters().getBoolean("started", false))
				{
					player.sendMessage("The defense has already started!");
					return null;
				}
				startDefense(world);
				return null;
			}
			case "get_scrolls":
			{
				final Instance world = player.getInstanceWorld();
				if ((world == null) || (world.getTemplateId() != TEMPLATE_ID))
				{
					return null;
				}
				final String key = "scrolls_" + player.getObjectId();
				if (world.getParameters().getBoolean(key, false))
				{
					player.sendMessage("You have already received your Dandy's Windup Pitch Scrolls.");
					return null;
				}
				world.getParameters().set(key, true);
				player.addItem(ItemProcessType.REWARD, ITEM_WINDUP_SCROLL, _scrollsPerPlayer, npc, true);
				return null;
			}
			case "buff_recovery":
			{
				return applyMagicEnergyBuff(player, npc, SKILL_MAGIC_RECOVERY, "Blue Dragon's Magic Energy - Recovery");
			}
			case "buff_defense":
			{
				return applyMagicEnergyBuff(player, npc, SKILL_MAGIC_DEFENSE, "Blue Dragon's Magic Energy - Defense");
			}
			case "buff_attack":
			{
				return applyMagicEnergyBuff(player, npc, SKILL_MAGIC_ATTACK, "Blue Dragon's Magic Energy - Attack");
			}
		}
		return super.onEvent(event, npc, player);
	}
	
	private String applyMagicEnergyBuff(Player player, Npc npc, int skillId, String label)
	{
		if (player.isAffectedBySkill(SKILL_MAGIC_RECOVERY) || player.isAffectedBySkill(SKILL_MAGIC_DEFENSE) || player.isAffectedBySkill(SKILL_MAGIC_ATTACK))
		{
			player.sendMessage("You already have a Blue Dragon's Magic Energy buff active.");
			return null;
		}
		if (!player.destroyItemByItemId(ItemProcessType.FEE, ITEM_STATUE_FRAGMENT, 1, npc, true))
		{
			player.sendMessage("You need a Blue Dragon's Statue Fragment (101532) to receive this blessing.");
			return null;
		}
		final Skill buff = SkillData.getInstance().getSkill(skillId, 1);
		if (buff != null)
		{
			buff.applyEffects(npc, player);
			player.sendMessage("You received " + label + "!");
		}
		return null;
	}
	
	@Override
	public void onInstanceCreated(Instance instance, Player player)
	{
		final int cx = _arenaCenter.getX();
		final int cy = _arenaCenter.getY();
		final int cz = _arenaCenter.getZ();
		
		// Center Egg + Statue
		addSpawn(NPC_EGG, cx, cy, cz, 0, false, 0, false, instance.getId());
		addSpawn(NPC_STATUE, cx - 180, cy, cz, 0, false, 0, false, instance.getId());
		
		// 4 defending Blue Dragons (Dandy)
		final int[][] offsets =
		{
			{ 180, 180 },
			{ 180, -180 },
			{ -180, 180 },
			{ -180, -180 }
		};
		for (int[] off : offsets)
		{
			final Npc dandy = addSpawn(NPC_DANDY, cx + off[0], cy + off[1], cz, 0, false, 0, false, instance.getId());
			if (dandy != null)
			{
				dandy.setInvul(true);
				dandy.setRunning();
			}
		}
		
		instance.setDuration(_instanceDurationMinutes);
		instance.getParameters().set("started", false);
		instance.getParameters().set("bossSpawned", false);
		instance.getParameters().set("finished", false);
	}
	
	@Override
	public void onInstanceEnter(Player player, Instance instance)
	{
		onPlayerLogin(player);
		if (!instance.getParameters().getBoolean("started", false))
		{
			player.sendPacket(new ExShowScreenMessage("Talk to the Blue Dragon's Statue to begin the defense!", 5000));
		}
	}
	
	@Override
	public void onInstanceLeave(Player player, Instance instance)
	{
		if (instance.getPlayers().isEmpty())
		{
			cancelWorldTasks(instance);
		}
	}
	
	private void startDefense(Instance world)
	{
		world.getParameters().set("started", true);
		world.broadcastPacket(new ExShowScreenMessage("Defend the Full Blue Energy Egg! Evil Dragons are approaching!", 5000));
		
		for (Player member : world.getPlayers())
		{
			if ((member != null) && member.isOnline())
			{
				final String key = "scrolls_" + member.getObjectId();
				if (!world.getParameters().getBoolean(key, false))
				{
					world.getParameters().set(key, true);
					member.addItem(ItemProcessType.REWARD, ITEM_WINDUP_SCROLL, _scrollsPerPlayer, null, true);
				}
			}
		}
		
		// Spawn wave 1 immediately and schedule subsequent waves
		spawnWave(world);
		final long intervalMs = _waveIntervalSeconds * 1000L;
		
		final ScheduledFuture<?> waveTask = ThreadPool.scheduleAtFixedRate(() ->
		{
			if (!world.getParameters().getBoolean("finished", false) && !world.getPlayers().isEmpty())
			{
				spawnWave(world);
			}
		}, intervalMs, intervalMs);
		world.getParameters().set("waveTask", waveTask);
		
		final ScheduledFuture<?> bossTask = ThreadPool.schedule(() ->
		{
			if (!world.getParameters().getBoolean("finished", false) && !world.getParameters().getBoolean("bossSpawned", false) && !world.getPlayers().isEmpty())
			{
				spawnBoss(world);
			}
		}, _bossSpawnSeconds * 1000L);
		world.getParameters().set("bossTask", bossTask);
		
		final ScheduledFuture<?> dandyTask = ThreadPool.scheduleAtFixedRate(() ->
		{
			if (!world.getParameters().getBoolean("finished", false) && !world.getPlayers().isEmpty())
			{
				runDandyDefense(world);
			}
		}, 1500L, 3000L);
		world.getParameters().set("dandyTask", dandyTask);
	}
	
	private void runDandyDefense(Instance world)
	{
		final Skill swing = SkillData.getInstance().getSkill(SKILL_DANDY_SWING, 1);
		final Skill trample = SkillData.getInstance().getSkill(SKILL_DRAGON_TRAMPLE, 1);
		Npc egg = null;
		for (Npc npc : world.getNpcs())
		{
			if ((npc != null) && !npc.isDead() && (npc.getId() == NPC_EGG))
			{
				egg = npc;
				break;
			}
		}
		final Location eggLoc = (egg != null) ? egg.getLocation() : _arenaCenter;
		
		for (Npc actor : world.getNpcs())
		{
			if ((actor == null) || actor.isDead())
			{
				continue;
			}
			final int actorId = actor.getId();
			
			// Wave dragons and boss advance toward the Egg when not engaged with players
			if ((actorId == NPC_WRATHFUL_DRAGON) || (actorId == NPC_GREEDY_DRAGON) || (actorId == NPC_BLACK_FLAME_DRAGON))
			{
				if (!actor.isInCombat() && !actor.isCastingNow() && (actor.calculateDistance3D(eggLoc) > 150.0))
				{
					actor.setRunning();
					actor.getAI().setIntentionMoveTo(eggLoc);
				}
				continue;
			}
			
			if ((actorId != NPC_DANDY) || actor.isCastingNow())
			{
				continue;
			}
			
			final Npc dandy = actor;
			
			Npc nearest = null;
			double bestDist = 800.0;
			for (Npc mob : world.getNpcs())
			{
				if ((mob == null) || mob.isDead())
				{
					continue;
				}
				final int mobId = mob.getId();
				if ((mobId != NPC_WRATHFUL_DRAGON) && (mobId != NPC_GREEDY_DRAGON) && (mobId != NPC_BLACK_FLAME_DRAGON))
				{
					continue;
				}
				final double dist = dandy.calculateDistance3D(mob);
				if (dist < bestDist)
				{
					bestDist = dist;
					nearest = mob;
				}
			}
			
			if (nearest != null)
			{
				dandy.setTarget(nearest);
				if (bestDist <= 220.0)
				{
					if ((trample != null) && (Rnd.get(100) < 25))
					{
						dandy.doCast(trample);
					}
					else if (swing != null)
					{
						dandy.doCast(swing);
					}
				}
				else
				{
					dandy.getAI().setIntentionMoveTo(nearest.getLocation());
				}
			}
		}
	}
	
	private void spawnWave(Instance world)
	{
		final int cx = _arenaCenter.getX();
		final int cy = _arenaCenter.getY();
		final int cz = _arenaCenter.getZ();
		final Skill barrier = SkillData.getInstance().getSkill(SKILL_DANDY_BARRIER, 1);
		
		for (int i = 0; i < _wrathfulPerWave; i++)
		{
			final Npc mob = addSpawn(NPC_WRATHFUL_DRAGON, cx + Rnd.get(-420, 420), cy + Rnd.get(-420, 420), cz, 0, false, 0, false, world.getId());
			if (mob != null)
			{
				if ((barrier != null) && (Rnd.get(100) < _barrierChancePercent))
				{
					barrier.applyEffects(mob, mob);
				}
				mob.setRunning();
				mob.getAI().setIntentionMoveTo(_arenaCenter);
			}
		}
		for (int i = 0; i < _greedyPerWave; i++)
		{
			final Npc mob = addSpawn(NPC_GREEDY_DRAGON, cx + Rnd.get(-420, 420), cy + Rnd.get(-420, 420), cz, 0, false, 0, false, world.getId());
			if (mob != null)
			{
				if ((barrier != null) && (Rnd.get(100) < _barrierChancePercent))
				{
					barrier.applyEffects(mob, mob);
				}
				mob.setRunning();
				mob.getAI().setIntentionMoveTo(_arenaCenter);
			}
		}
		world.broadcastPacket(new ExShowScreenMessage("A wave of Evil Dragons has appeared! Use Dandy's Windup Pitch Scroll to break barriers!", 4500));
	}
	
	private void spawnBoss(Instance world)
	{
		world.getParameters().set("bossSpawned", true);
		final Npc boss = addSpawn(NPC_BLACK_FLAME_DRAGON, _arenaCenter.getX() + 260, _arenaCenter.getY(), _arenaCenter.getZ(), 32767, false, 0, false, world.getId());
		if (boss != null)
		{
			final Skill barrier = SkillData.getInstance().getSkill(SKILL_DANDY_BARRIER, 1);
			if (barrier != null)
			{
				barrier.applyEffects(boss, boss);
			}
			boss.setRunning();
			boss.getAI().setIntentionMoveTo(_arenaCenter);
		}
		world.broadcastPacket(new Earthquake(_arenaCenter.getX(), _arenaCenter.getY(), _arenaCenter.getZ(), 40, 5));
		world.broadcastPacket(new ExShowScreenMessage("Black Flame Dragon of Calamity has appeared!", 6000));
	}
	
	private void finishInstance(Instance world)
	{
		if (world.getParameters().getBoolean("finished", false))
		{
			return;
		}
		world.getParameters().set("finished", true);
		cancelWorldTasks(world);
		
		for (Npc npc : world.getNpcs())
		{
			if ((npc != null) && ((npc.getId() == NPC_WRATHFUL_DRAGON) || (npc.getId() == NPC_GREEDY_DRAGON)))
			{
				npc.deleteMe();
			}
		}
		
		final Skill energyBuff = SkillData.getInstance().getSkill(SKILL_BLUE_DRAGON_ENERGY, 1);
		for (Player member : world.getPlayers())
		{
			if ((member != null) && member.isOnline() && !member.isDead())
			{
				member.addItem(ItemProcessType.REWARD, ITEM_STATUE_FRAGMENT, 1, null, true);
				if ((energyBuff != null) && !member.isAffectedBySkill(SKILL_MAGIC_RECOVERY) && !member.isAffectedBySkill(SKILL_MAGIC_DEFENSE) && !member.isAffectedBySkill(SKILL_MAGIC_ATTACK))
				{
					energyBuff.applyEffects(member, member);
				}
			}
		}
		
		world.broadcastPacket(new ExShowScreenMessage("Victory! Blue Dragon's Statue has granted you Blue Dragon's Energy!", 6000));
		world.finishInstance(1);
	}
	
	private void cancelWorldTasks(Instance world)
	{
		final ScheduledFuture<?> waveTask = world.getParameters().getObject("waveTask", ScheduledFuture.class, null);
		if (waveTask != null)
		{
			waveTask.cancel(false);
		}
		final ScheduledFuture<?> bossTask = world.getParameters().getObject("bossTask", ScheduledFuture.class, null);
		if (bossTask != null)
		{
			bossTask.cancel(false);
		}
		final ScheduledFuture<?> dandyTask = world.getParameters().getObject("dandyTask", ScheduledFuture.class, null);
		if (dandyTask != null)
		{
			dandyTask.cancel(false);
		}
	}
	
	@Override
	public void onKill(Npc npc, Player killer, boolean isSummon)
	{
		final Instance world = npc.getInstanceWorld();
		if ((world == null) || (world.getTemplateId() != TEMPLATE_ID))
		{
			return;
		}
		if (npc.getId() == NPC_BLACK_FLAME_DRAGON)
		{
			finishInstance(world);
		}
		else if (((npc.getId() == NPC_WRATHFUL_DRAGON) || (npc.getId() == NPC_GREEDY_DRAGON)) && (killer != null) && (Rnd.get(100) < 25))
		{
			killer.addItem(ItemProcessType.REWARD, ITEM_STATUE_FRAGMENT, 1, npc, true);
		}
	}
	
	@Override
	public boolean onCommand(String command, Player activeChar)
	{
		final String[] parts = command.trim().split("\\s+");
		final String action = parts.length > 1 ? parts[1].toLowerCase() : "status";
		switch (action)
		{
			case "start":
			{
				_enabled = true;
				evaluateEventState(true);
				activeChar.sendMessage("Blue Dragon's Protection event ENABLED.");
				break;
			}
			case "stop":
			{
				_enabled = false;
				evaluateEventState(true);
				activeChar.sendMessage("Blue Dragon's Protection event DISABLED.");
				break;
			}
			case "reload":
			{
				loadConfig();
				evaluateEventState(true);
				activeChar.sendMessage("Blue Dragon's Protection config reloaded. Active=" + _eventActive);
				break;
			}
			case "spawn_boss":
			{
				final Instance world = activeChar.getInstanceWorld();
				if ((world != null) && (world.getTemplateId() == TEMPLATE_ID))
				{
					spawnBoss(world);
					activeChar.sendMessage("Spawned Black Flame Dragon.");
				}
				else
				{
					activeChar.sendMessage("You must be inside Dandy's Windup (instance 2054).");
				}
				break;
			}
			case "finish":
			{
				final Instance world = activeChar.getInstanceWorld();
				if ((world != null) && (world.getTemplateId() == TEMPLATE_ID))
				{
					finishInstance(world);
					activeChar.sendMessage("Finished Dandy's Windup instance.");
				}
				else
				{
					activeChar.sendMessage("You must be inside Dandy's Windup (instance 2054).");
				}
				break;
			}
			default:
			{
				activeChar.sendMessage("Blue Dragon's Protection | Enabled=" + _enabled + " | Active=" + _eventActive + " | TownNPCs=" + _townSpawns.size() + " | MinParty=" + _minPartySize + " | MinLv=" + _minLevel);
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
		if (_scheduleTask != null)
		{
			_scheduleTask.cancel(false);
		}
		despawnTownNpcs();
		LimitShopCraftData.getInstance().unregisterEventCrafts("BlueDragonProtection");
		LimitShopData.getInstance().unregisterEventProducts("BlueDragonProtection");
		AbstractDailyMissionHandler.setBlueDragonEventEnabled(false);
		AdminCommandHandler.getInstance().removeHandler(this);
		super.unload(removeFromList);
	}
	
	public static void main(String[] args)
	{
		new BlueDragonProtection();
	}
}
