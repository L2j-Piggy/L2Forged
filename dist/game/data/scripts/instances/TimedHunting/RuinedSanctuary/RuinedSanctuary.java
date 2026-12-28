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
package instances.TimedHunting.RuinedSanctuary;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

import org.l2jmobius.commons.threads.ThreadPool;
import org.l2jmobius.commons.util.Rnd;
import org.l2jmobius.gameserver.config.custom.RuinedSanctuaryConfig;
import org.l2jmobius.gameserver.data.xml.SkillData;
import org.l2jmobius.gameserver.entity.Location;
import org.l2jmobius.gameserver.entity.actor.Npc;
import org.l2jmobius.gameserver.entity.actor.Player;
import org.l2jmobius.gameserver.entity.groups.Party;
import org.l2jmobius.gameserver.entity.instancezone.Instance;
import org.l2jmobius.gameserver.entity.instancezone.InstanceReenterType;
import org.l2jmobius.gameserver.managers.InstanceManager;
import org.l2jmobius.gameserver.mechanics.script.InstanceScript;
import org.l2jmobius.gameserver.mechanics.skill.Skill;
import org.l2jmobius.gameserver.mechanics.skill.SkillCaster;
import org.l2jmobius.gameserver.mechanics.skill.enums.SkillFinishType;
import org.l2jmobius.gameserver.network.NpcStringId;
import org.l2jmobius.gameserver.network.serverpackets.ExSendUIEvent;
import org.l2jmobius.gameserver.network.serverpackets.ExShowScreenMessage;
import org.l2jmobius.gameserver.network.serverpackets.huntingzones.TimedHuntingZoneExit;

/**
 * Instance script for Ruined Sanctuary (Template 2053, Zones 130/131).
 */
public class RuinedSanctuary extends InstanceScript
{
	private static final int TEMPLATE_ID = 2053;
	private static final int ZONE_ID_NORMAL = 130;
	private static final int ZONE_ID_ELITE = 131;
	
	// NPCs
	private static final int KEKROPUS = 34690;
	
	// Tier 1 (CP 0-1399)
	private static final int MAGUEN_T1 = 19776;
	private static final int SOLDIER_T1 = 23377;
	private static final int GUARDIAN_T1 = 23378;
	private static final int PRIEST_T1 = 23379;
	private static final int BINDER_KASIEL_T1 = 23380;
	private static final int BINDER_RAPHIEL_T1 = 23381;
	private static final int BINDER_JAVIEL_T1 = 23391;
	private static final int BINDER_URIEL_T1 = 23392;
	private static final int SENTRY_T1 = 23382;
	private static final int FORESEER_T1 = 23383;
	private static final int VALLIAN_T1 = 26314;
	
	// Tier 2 (CP 1400+)
	private static final int MAGUEN_T2 = 19777;
	private static final int SOLDIER_T2 = 23384;
	private static final int GUARDIAN_T2 = 23385;
	private static final int PRIEST_T2 = 23386;
	private static final int BINDER_KASIEL_T2 = 23387;
	private static final int BINDER_RAPHIEL_T2 = 23388;
	private static final int BINDER_JAVIEL_T2 = 23393;
	private static final int BINDER_URIEL_T2 = 23394;
	private static final int SENTRY_T2 = 23389;
	private static final int FORESEER_T2 = 23390;
	private static final int VALLIAN_T2 = 26315;
	
	// Doors
	private static final int DOOR_1 = 18170002;
	private static final int DOOR_2 = 18170004;
	private static final int DOOR_3 = 18170006;
	private static final int DOOR_4 = 18170008;
	
	// Skills
	private static final int VALLIAN_INVINCIBILITY_SKILL_ID = 1048329;
	
	// Coordinates (verified on geodata 18_17.l2j)
	private static final Location KEKROPUS_SPAWN = new Location(-43800, -16240, -12217, 0);
	private static final Location MAGUEN_SPAWN = new Location(-45300, -16240, -11937, 0);
	private static final Location VALLIAN_SPAWN = new Location(-54000, -16240, -10993, 0);
	
	private static final Location[] AREA2_MOBS =
	{
		new Location(-44850, -16550, -11937, 0),
		new Location(-44850, -15930, -11937, 0),
		new Location(-45250, -16580, -11937, 0),
		new Location(-45250, -15900, -11937, 0),
		new Location(-45650, -16520, -11937, 0),
		new Location(-45650, -15960, -11937, 0),
		new Location(-45950, -16240, -11937, 0)
	};
	
	private static final Location[] AREA3_MOBS =
	{
		new Location(-47100, -16550, -11673, 0),
		new Location(-47100, -15930, -11673, 0),
		new Location(-47550, -16580, -11673, 0),
		new Location(-47550, -15900, -11673, 0),
		new Location(-47950, -16520, -11673, 0),
		new Location(-47950, -15960, -11673, 0),
		new Location(-48200, -16240, -11673, 0)
	};
	
	private static final Location[] AREA3_PRIESTS =
	{
		new Location(-47600, -16400, -11673, 0),
		new Location(-47600, -16080, -11673, 0)
	};
	
	private static final Location[] AREA4_BINDERS =
	{
		new Location(-49650, -16550, -11417, 0),
		new Location(-49650, -15930, -11417, 0),
		new Location(-50350, -16550, -11417, 0),
		new Location(-50350, -15930, -11417, 0)
	};
	
	private static class SanctuaryState
	{
		int tier = 1;
		int stage = 1;
		int gauge = 0;
		final Map<Integer, Long> priestSpawnTimes = new ConcurrentHashMap<>();
		final Set<Integer> deadBinders = ConcurrentHashMap.newKeySet();
		ScheduledFuture<?> binderResTask;
		boolean wave1Triggered = false;
		boolean wave2Triggered = false;
		final Set<Integer> activeMinions = ConcurrentHashMap.newKeySet();
		ScheduledFuture<?> gaugeUiTask;
		final Set<Npc> stageNpcs = ConcurrentHashMap.newKeySet();
	}
	
	public RuinedSanctuary()
	{
		super(TEMPLATE_ID);
		addInstanceCreatedId(TEMPLATE_ID);
		addInstanceEnterId(TEMPLATE_ID);
		addInstanceLeaveId(TEMPLATE_ID);
		addInstanceDestroyId(TEMPLATE_ID);
		
		addStartNpc(KEKROPUS);
		addFirstTalkId(KEKROPUS);
		addTalkId(KEKROPUS);
		
		addKillId(MAGUEN_T1, MAGUEN_T2, SOLDIER_T1, SOLDIER_T2, GUARDIAN_T1, GUARDIAN_T2, PRIEST_T1, PRIEST_T2,
			BINDER_KASIEL_T1, BINDER_RAPHIEL_T1, BINDER_JAVIEL_T1, BINDER_URIEL_T1,
			BINDER_KASIEL_T2, BINDER_RAPHIEL_T2, BINDER_JAVIEL_T2, BINDER_URIEL_T2,
			SENTRY_T1, FORESEER_T1, SENTRY_T2, FORESEER_T2, VALLIAN_T1, VALLIAN_T2);
		
		addAttackId(MAGUEN_T1, MAGUEN_T2, SENTRY_T1, FORESEER_T1, SENTRY_T2, FORESEER_T2, VALLIAN_T1, VALLIAN_T2);
	}
	
	private SanctuaryState getState(Instance world)
	{
		if (world == null)
		{
			return null;
		}
		SanctuaryState state = world.getParameters().getObject("RS_STATE", SanctuaryState.class);
		if (state == null)
		{
			state = new SanctuaryState();
			state.tier = world.getParameters().getInt("RUINED_TIER", 1);
			world.getParameters().set("RS_STATE", state);
		}
		return state;
	}
	
	@Override
	public void onInstanceCreated(Instance world, Player player)
	{
		final SanctuaryState state = new SanctuaryState();
		if (world.getParameters().contains("RUINED_TIER"))
		{
			state.tier = world.getParameters().getInt("RUINED_TIER", 1);
		}
		else if ((player != null) && (player.getCombatPower() != null) && (player.getCombatPower().getTotalCombatPower() >= RuinedSanctuaryConfig.COMBAT_POWER_THRESHOLD))
		{
			state.tier = 2;
			world.getParameters().set("RUINED_TIER", 2);
		}
		else
		{
			state.tier = 1;
			world.getParameters().set("RUINED_TIER", 1);
		}
		
		world.getParameters().set("RS_STATE", state);
		addSpawn(KEKROPUS, KEKROPUS_SPAWN.getX(), KEKROPUS_SPAWN.getY(), KEKROPUS_SPAWN.getZ(), KEKROPUS_SPAWN.getHeading(), false, 0, false, world.getId());
	}
	
	@Override
	public void onInstanceEnter(Player player, Instance world)
	{
		world.addAllowed(player);
		if ((world.getReenterType() == InstanceReenterType.ON_ENTER) && (InstanceManager.getInstance().getInstanceTime(player, TEMPLATE_ID) <= System.currentTimeMillis()))
		{
			world.setReenterTime(player);
		}
		
		final SanctuaryState state = getState(world);
		if ((state != null) && ((state.stage == 2) || (state.stage == 3)))
		{
			sendGaugePacket(player, world, state);
		}
		else if (world.getParameters().getBoolean("RUINED_FINISHED", false))
		{
			final int remainSec = (int) Math.max(0, world.getRemainingTime() / 1000);
			player.sendPacket(new ExSendUIEvent(player, false, false, remainSec, 0, NpcStringId.TIME_LEFT));
		}
	}
	
	@Override
	public void onInstanceLeave(Player player, Instance world)
	{
		final SanctuaryState state = getState(world);
		final int zoneId = ((state != null) && (state.tier == 2)) ? ZONE_ID_ELITE : ZONE_ID_NORMAL;
		player.sendPacket(new TimedHuntingZoneExit(zoneId));
		player.sendPacket(new ExSendUIEvent(player));
	}
	
	@Override
	public void onInstanceDestroy(Instance world)
	{
		final SanctuaryState state = world.getParameters().getObject("RS_STATE", SanctuaryState.class);
		if (state != null)
		{
			cancelGaugeTask(state);
			if ((state.binderResTask != null) && !state.binderResTask.isDone())
			{
				state.binderResTask.cancel(false);
			}
		}
	}
	
	@Override
	public String onFirstTalk(Npc npc, Player player)
	{
		final Instance world = npc.getInstanceWorld();
		final SanctuaryState state = getState(world);
		if ((state != null) && (state.stage > 1))
		{
			return "34690-started.htm";
		}
		return "34690.htm";
	}
	
	@Override
	public String onEvent(String event, Npc npc, Player player)
	{
		if ("START".equals(event) && (npc != null))
		{
			final Instance world = npc.getInstanceWorld();
			final SanctuaryState state = getState(world);
			if ((world == null) || (state == null))
			{
				return null;
			}
			
			synchronized (state)
			{
				if (state.stage != 1)
				{
					return "34690-started.htm";
				}
				state.stage = 2;
				state.gauge = 0;
				world.getParameters().set("RUINED_STARTED", true);
			}
			
			world.openCloseDoor(DOOR_1, true);
			spawnArea2(world, state);
			startGaugeTask(world, state);
			world.broadcastPacket(new ExShowScreenMessage(NpcStringId.PROTECT_MAGUEN_AND_KILL_MONSTERS, ExShowScreenMessage.TOP_CENTER, 7000, true));
			return "34690-started.htm";
		}
		return super.onEvent(event, npc, player);
	}
	
	private void spawnArea2(Instance world, SanctuaryState state)
	{
		spawnMaguen(world, state);
		for (int i = 0; i < AREA2_MOBS.length; i++)
		{
			final Location loc = AREA2_MOBS[i];
			final int npcId = (i % 2 == 0) ? ((state.tier == 2) ? SOLDIER_T2 : SOLDIER_T1) : ((state.tier == 2) ? GUARDIAN_T2 : GUARDIAN_T1);
			final Npc mob = addSpawn(npcId, loc.getX(), loc.getY(), loc.getZ(), loc.getHeading(), false, 0, false, world.getId());
			state.stageNpcs.add(mob);
		}
	}
	
	private void spawnMaguen(Instance world, SanctuaryState state)
	{
		final int maguenId = (state.tier == 2) ? MAGUEN_T2 : MAGUEN_T1;
		final Npc maguen = addSpawn(maguenId, MAGUEN_SPAWN.getX(), MAGUEN_SPAWN.getY(), MAGUEN_SPAWN.getZ(), MAGUEN_SPAWN.getHeading(), false, 0, false, world.getId());
		maguen.setRandomWalking(false);
		maguen.disableCoreAI(true);
		state.stageNpcs.add(maguen);
	}
	
	private void spawnArea3(Instance world, SanctuaryState state)
	{
		for (int i = 0; i < AREA3_MOBS.length; i++)
		{
			final Location loc = AREA3_MOBS[i];
			final int npcId = (i % 2 == 0) ? ((state.tier == 2) ? SOLDIER_T2 : SOLDIER_T1) : ((state.tier == 2) ? GUARDIAN_T2 : GUARDIAN_T1);
			final Npc mob = addSpawn(npcId, loc.getX(), loc.getY(), loc.getZ(), loc.getHeading(), false, 0, false, world.getId());
			state.stageNpcs.add(mob);
		}
		
		final int priestId = (state.tier == 2) ? PRIEST_T2 : PRIEST_T1;
		final long now = System.currentTimeMillis();
		for (Location loc : AREA3_PRIESTS)
		{
			final Npc priest = addSpawn(priestId, loc.getX(), loc.getY(), loc.getZ(), loc.getHeading(), false, 0, false, world.getId());
			state.priestSpawnTimes.put(priest.getObjectId(), now);
			state.stageNpcs.add(priest);
		}
	}
	
	private void spawnArea4(Instance world, SanctuaryState state)
	{
		final int[] binderIds = getBinderIds(state.tier);
		for (int i = 0; i < binderIds.length; i++)
		{
			final Location loc = AREA4_BINDERS[i];
			final Npc binder = addSpawn(binderIds[i], loc.getX(), loc.getY(), loc.getZ(), loc.getHeading(), false, 0, false, world.getId());
			state.stageNpcs.add(binder);
		}
	}
	
	private int[] getBinderIds(int tier)
	{
		return (tier == 2)
			? new int[] { BINDER_KASIEL_T2, BINDER_RAPHIEL_T2, BINDER_JAVIEL_T2, BINDER_URIEL_T2 }
			: new int[] { BINDER_KASIEL_T1, BINDER_RAPHIEL_T1, BINDER_JAVIEL_T1, BINDER_URIEL_T1 };
	}
	
	private void clearStageNpcs(SanctuaryState state)
	{
		for (Npc npc : state.stageNpcs)
		{
			if ((npc != null) && !npc.isDead())
			{
				npc.deleteMe();
			}
		}
		state.stageNpcs.clear();
		state.priestSpawnTimes.clear();
	}
	
	private void startGaugeTask(Instance world, SanctuaryState state)
	{
		cancelGaugeTask(state);
		state.gaugeUiTask = ThreadPool.scheduleAtFixedRate(() ->
		{
			if (InstanceManager.getInstance().getInstance(world.getId()) == null)
			{
				cancelGaugeTask(state);
				return;
			}
			if ((state.stage == 2) || (state.stage == 3))
			{
				broadcastGauge(world, state);
			}
		}, 0, 1000);
	}
	
	private void cancelGaugeTask(SanctuaryState state)
	{
		if ((state.gaugeUiTask != null) && !state.gaugeUiTask.isDone())
		{
			state.gaugeUiTask.cancel(false);
		}
		state.gaugeUiTask = null;
	}
	
	private void broadcastGauge(Instance world, SanctuaryState state)
	{
		for (Player player : world.getPlayers())
		{
			if ((player != null) && player.isOnline())
			{
				sendGaugePacket(player, world, state);
			}
		}
	}
	
	private void sendGaugePacket(Player player, Instance world, SanctuaryState state)
	{
		final int remainSec = (int) Math.max(0, world.getRemainingTime() / 1000);
		final int titleId = (state.tier == 2) ? NpcStringId.RUINED_SANCTUARY_ELITE.getId() : NpcStringId.RUINED_SANCTUARY.getId();
		player.sendPacket(ExSendUIEvent.destroyedSanctuaryGauge(player, true, remainSec, state.gauge, RuinedSanctuaryConfig.PURIFICATION_GAUGE_MAX, titleId));
	}
	
	private void hideGauge(Instance world)
	{
		for (Player player : world.getPlayers())
		{
			if ((player != null) && player.isOnline())
			{
				player.sendPacket(new ExSendUIEvent(player));
			}
		}
	}
	
	@Override
	public void onAttack(Npc npc, Player attacker, int damage, boolean isSummon, Skill skill)
	{
		final Instance world = npc.getInstanceWorld();
		final SanctuaryState state = getState(world);
		if ((world == null) || (state == null) || (attacker == null))
		{
			return;
		}
		
		final int npcId = npc.getId();
		if ((npcId == MAGUEN_T1) || (npcId == MAGUEN_T2))
		{
			final long now = System.currentTimeMillis();
			if (now - npc.getVariables().getLong("WARN_AT", 0) > 5000)
			{
				npc.getVariables().set("WARN_AT", now);
				attacker.sendPacket(new ExShowScreenMessage(NpcStringId.MAGUEN_IS_YOUR_ALLY_TRY_NOT_TO_HIT_HIM, ExShowScreenMessage.TOP_CENTER, 4000, true));
			}
			return;
		}
		
		if ((npcId == SENTRY_T1) || (npcId == SENTRY_T2) || (npcId == FORESEER_T1) || (npcId == FORESEER_T2))
		{
			final int targetObjId = npc.getVariables().getInt("TARGET_OBJ_ID", 0);
			if ((targetObjId > 0) && (attacker.getObjectId() != targetObjId))
			{
				final long now = System.currentTimeMillis();
				if (now - npc.getVariables().getLong("HEAL_WARN_AT", 0) > 4000)
				{
					npc.getVariables().set("HEAL_WARN_AT", now);
					attacker.sendPacket(new ExShowScreenMessage(NpcStringId.HERETIC_FORESEER_AND_SENTRY_RECOVER_THEIR_HEALTH_WHEN_HIT_BY_ANOTHER_TARGET_BE_CAREFUL, ExShowScreenMessage.TOP_CENTER, 4000, true));
				}
				if (Rnd.get(100) < RuinedSanctuaryConfig.MINION_HEAL_ON_WRONG_TARGET_CHANCE)
				{
					final double healAmount = npc.getMaxHp() * (RuinedSanctuaryConfig.MINION_HEAL_PERCENT / 100.0);
					npc.setCurrentHp(Math.min(npc.getMaxHp(), npc.getCurrentHp() + healAmount));
					npc.broadcastStatusUpdate();
				}
			}
			return;
		}
		
		if ((npcId == VALLIAN_T1) || (npcId == VALLIAN_T2))
		{
			final double hpRatio = npc.getCurrentHp() / npc.getMaxHp();
			boolean summonWave = false;
			synchronized (state)
			{
				if (!state.wave1Triggered && (hpRatio <= 0.66))
				{
					state.wave1Triggered = true;
					summonWave = true;
				}
				else if (!state.wave2Triggered && (hpRatio <= 0.33))
				{
					state.wave2Triggered = true;
					summonWave = true;
				}
			}
			if (summonWave)
			{
				summonVallianMinions(world, state, npc, attacker);
			}
		}
	}
	
	private void summonVallianMinions(Instance world, SanctuaryState state, Npc vallian, Player attacker)
	{
		final Skill invincibility = SkillData.getInstance().getSkill(VALLIAN_INVINCIBILITY_SKILL_ID, 1);
		if (invincibility != null)
		{
			SkillCaster.triggerCast(vallian, vallian, invincibility);
		}
		
		final List<Player> targets = new ArrayList<>();
		final Party party = attacker.getParty();
		if (party != null)
		{
			for (Player member : party.getMembers())
			{
				if ((member != null) && !member.isDead() && (member.getInstanceWorld() == world))
				{
					targets.add(member);
				}
			}
		}
		if (targets.isEmpty())
		{
			for (Player member : world.getPlayers())
			{
				if ((member != null) && !member.isDead())
				{
					targets.add(member);
				}
			}
		}
		if (targets.isEmpty())
		{
			return;
		}
		
		final int sentryId = (state.tier == 2) ? SENTRY_T2 : SENTRY_T1;
		final int foreseerId = (state.tier == 2) ? FORESEER_T2 : FORESEER_T1;
		final int count = Math.min(6, Math.max(2, targets.size()));
		for (int i = 0; i < count; i++)
		{
			final Player designated = targets.get(i % targets.size());
			final int minionId = (i % 2 == 0) ? sentryId : foreseerId;
			final int offsetX = Rnd.get(-250, 250);
			final int offsetY = Rnd.get(-250, 250);
			final Npc minion = addSpawn(minionId, VALLIAN_SPAWN.getX() + offsetX, VALLIAN_SPAWN.getY() + offsetY, VALLIAN_SPAWN.getZ(), 0, false, 0, false, world.getId());
			minion.getVariables().set("TARGET_OBJ_ID", designated.getObjectId());
			minion.setTitle(designated.getName());
			minion.broadcastInfo();
			addAttackPlayerDesire(minion, designated);
			state.activeMinions.add(minion.getObjectId());
			state.stageNpcs.add(minion);
		}
		
		world.broadcastPacket(new ExShowScreenMessage(NpcStringId.HERETIC_FORESEER_AND_SENTRY_ONLY_REACT_TO_A_SPECIFIC_TARGET_OTHER_CHARACTERS_MUST_AVOID_HITTING_THEM, ExShowScreenMessage.TOP_CENTER, 7000, true));
	}
	
	@Override
	public void onKill(Npc npc, Player killer, boolean isSummon)
	{
		final Instance world = npc.getInstanceWorld();
		final SanctuaryState state = getState(world);
		if ((world == null) || (state == null))
		{
			return;
		}
		
		state.stageNpcs.remove(npc);
		final int npcId = npc.getId();
		
		if (state.stage == 2)
		{
			handleArea2Kill(world, state, npc, npcId);
		}
		else if (state.stage == 3)
		{
			handleArea3Kill(world, state, npc, npcId);
		}
		else if (state.stage == 4)
		{
			handleArea4Kill(world, state, npcId);
		}
		else if (state.stage == 5)
		{
			handleArea5Kill(world, state, npc, npcId);
		}
	}
	
	private void handleArea2Kill(Instance world, SanctuaryState state, Npc npc, int npcId)
	{
		if ((npcId == MAGUEN_T1) || (npcId == MAGUEN_T2))
		{
			synchronized (state)
			{
				if (state.stage != 2)
				{
					return;
				}
				state.gauge = Math.max(0, state.gauge - RuinedSanctuaryConfig.MAGUEN_DEATH_GAUGE_PENALTY);
			}
			world.broadcastPacket(new ExShowScreenMessage(NpcStringId.MAGUEN_HAD_DIED_YOU_HAVE_FAILED_TO_PROTECT_HIM, ExShowScreenMessage.TOP_CENTER, 6000, true));
			broadcastGauge(world, state);
			ThreadPool.schedule(() ->
			{
				synchronized (state)
				{
					if ((state.stage == 2) && (InstanceManager.getInstance().getInstance(world.getId()) != null))
					{
						spawnMaguen(world, state);
					}
				}
			}, 5000);
			return;
		}
		
		final int delta = ((npcId == GUARDIAN_T1) || (npcId == GUARDIAN_T2)) ? RuinedSanctuaryConfig.GUARDIAN_GAUGE_GAIN : RuinedSanctuaryConfig.SOLDIER_GAUGE_GAIN;
		boolean completed = false;
		synchronized (state)
		{
			if (state.stage != 2)
			{
				return;
			}
			state.gauge = Math.min(RuinedSanctuaryConfig.PURIFICATION_GAUGE_MAX, state.gauge + delta);
			if (state.gauge >= RuinedSanctuaryConfig.PURIFICATION_GAUGE_MAX)
			{
				state.stage = 3;
				state.gauge = 0;
				completed = true;
			}
		}
		
		if (completed)
		{
			clearStageNpcs(state);
			world.openCloseDoor(DOOR_2, true);
			spawnArea3(world, state);
			broadcastGauge(world, state);
			world.broadcastPacket(new ExShowScreenMessage(NpcStringId.TO_SPEED_UP_THE_PURIFICATION_YOU_MUST_KILL_HERETIC_PRIEST_FIRST, ExShowScreenMessage.TOP_CENTER, 7000, true));
		}
		else
		{
			broadcastGauge(world, state);
			final int x = npc.getX();
			final int y = npc.getY();
			final int z = npc.getZ();
			ThreadPool.schedule(() ->
			{
				synchronized (state)
				{
					if ((state.stage == 2) && (InstanceManager.getInstance().getInstance(world.getId()) != null))
					{
						state.stageNpcs.add(addSpawn(npcId, x, y, z, 0, false, 0, false, world.getId()));
					}
				}
			}, 4000);
		}
	}
	
	private void handleArea3Kill(Instance world, SanctuaryState state, Npc npc, int npcId)
	{
		final int delta;
		if ((npcId == PRIEST_T1) || (npcId == PRIEST_T2))
		{
			final Long spawnedAt = state.priestSpawnTimes.remove(npc.getObjectId());
			if (spawnedAt != null)
			{
				final long elapsedSec = Math.max(0, (System.currentTimeMillis() - spawnedAt) / 1000);
				final int fastWindow = RuinedSanctuaryConfig.PRIEST_FAST_KILL_SECONDS;
				if (elapsedSec <= fastWindow)
				{
					final double ratio = (double) (fastWindow - elapsedSec) / fastWindow;
					delta = RuinedSanctuaryConfig.PRIEST_NORMAL_GAUGE_BONUS + (int) Math.round(ratio * (RuinedSanctuaryConfig.PRIEST_FAST_GAUGE_BONUS - RuinedSanctuaryConfig.PRIEST_NORMAL_GAUGE_BONUS));
				}
				else
				{
					delta = RuinedSanctuaryConfig.PRIEST_NORMAL_GAUGE_BONUS;
				}
			}
			else
			{
				delta = RuinedSanctuaryConfig.PRIEST_NORMAL_GAUGE_BONUS;
			}
		}
		else
		{
			delta = ((npcId == GUARDIAN_T1) || (npcId == GUARDIAN_T2)) ? RuinedSanctuaryConfig.GUARDIAN_GAUGE_GAIN : RuinedSanctuaryConfig.SOLDIER_GAUGE_GAIN;
		}
		
		boolean completed = false;
		synchronized (state)
		{
			if (state.stage != 3)
			{
				return;
			}
			state.gauge = Math.min(RuinedSanctuaryConfig.PURIFICATION_GAUGE_MAX, state.gauge + delta);
			if (state.gauge >= RuinedSanctuaryConfig.PURIFICATION_GAUGE_MAX)
			{
				state.stage = 4;
				completed = true;
			}
		}
		
		if (completed)
		{
			cancelGaugeTask(state);
			hideGauge(world);
			clearStageNpcs(state);
			world.openCloseDoor(DOOR_3, true);
			spawnArea4(world, state);
			world.broadcastPacket(new ExShowScreenMessage(NpcStringId.DEFEAT_ALL_LIFE_BINDERS_AT_THE_SAME_TIME, ExShowScreenMessage.TOP_CENTER, 7000, true));
		}
		else
		{
			broadcastGauge(world, state);
			final int x = npc.getX();
			final int y = npc.getY();
			final int z = npc.getZ();
			ThreadPool.schedule(() ->
			{
				synchronized (state)
				{
					if ((state.stage == 3) && (InstanceManager.getInstance().getInstance(world.getId()) != null))
					{
						final Npc respawned = addSpawn(npcId, x, y, z, 0, false, 0, false, world.getId());
						if ((npcId == PRIEST_T1) || (npcId == PRIEST_T2))
						{
							state.priestSpawnTimes.put(respawned.getObjectId(), System.currentTimeMillis());
						}
						state.stageNpcs.add(respawned);
					}
				}
			}, 5000);
		}
	}
	
	private void handleArea4Kill(Instance world, SanctuaryState state, int npcId)
	{
		boolean completed = false;
		synchronized (state)
		{
			if (state.stage != 4)
			{
				return;
			}
			state.deadBinders.add(npcId);
			if (state.deadBinders.size() >= 4)
			{
				if ((state.binderResTask != null) && !state.binderResTask.isDone())
				{
					state.binderResTask.cancel(false);
				}
				state.binderResTask = null;
				state.stage = 5;
				completed = true;
			}
			else if ((state.binderResTask == null) || state.binderResTask.isDone())
			{
				world.broadcastPacket(new ExShowScreenMessage(NpcStringId.DEFEAT_THE_LIFE_BINDER_ENEMIES_AS_SOON_AS_POSSIBLE, ExShowScreenMessage.TOP_CENTER, 4000, true));
				state.binderResTask = ThreadPool.schedule(() ->
				{
					synchronized (state)
					{
						if ((state.stage != 4) || (InstanceManager.getInstance().getInstance(world.getId()) == null))
						{
							return;
						}
						if (state.deadBinders.size() < 4)
						{
							final int[] binderIds = getBinderIds(state.tier);
							for (int i = 0; i < binderIds.length; i++)
							{
								if (state.deadBinders.contains(binderIds[i]))
								{
									final Location loc = AREA4_BINDERS[i];
									state.stageNpcs.add(addSpawn(binderIds[i], loc.getX(), loc.getY(), loc.getZ(), loc.getHeading(), false, 0, false, world.getId()));
								}
							}
							state.deadBinders.clear();
							world.broadcastPacket(new ExShowScreenMessage(NpcStringId.DEFEAT_ALL_LIFE_BINDERS_AT_THE_SAME_TIME, ExShowScreenMessage.TOP_CENTER, 5000, true));
						}
					}
				}, RuinedSanctuaryConfig.LIFE_BINDER_SYNC_WINDOW_SECONDS * 1000L);
			}
		}
		
		if (completed)
		{
			clearStageNpcs(state);
			world.openCloseDoor(DOOR_4, true);
			final int vallianId = (state.tier == 2) ? VALLIAN_T2 : VALLIAN_T1;
			addSpawn(vallianId, VALLIAN_SPAWN.getX(), VALLIAN_SPAWN.getY(), VALLIAN_SPAWN.getZ(), VALLIAN_SPAWN.getHeading(), false, 0, false, world.getId());
		}
	}
	
	private void handleArea5Kill(Instance world, SanctuaryState state, Npc npc, int npcId)
	{
		if ((npcId == SENTRY_T1) || (npcId == SENTRY_T2) || (npcId == FORESEER_T1) || (npcId == FORESEER_T2))
		{
			state.activeMinions.remove(npc.getObjectId());
			if (state.activeMinions.isEmpty())
			{
				final int vallianId = (state.tier == 2) ? VALLIAN_T2 : VALLIAN_T1;
				final Npc vallian = world.getNpc(vallianId);
				if ((vallian != null) && !vallian.isDead())
				{
					vallian.getEffectList().stopSkillEffects(SkillFinishType.REMOVED, VALLIAN_INVINCIBILITY_SKILL_ID);
				}
			}
			return;
		}
		
		if ((npcId == VALLIAN_T1) || (npcId == VALLIAN_T2))
		{
			synchronized (state)
			{
				if (state.stage == 6)
				{
					return;
				}
				state.stage = 6;
			}
			world.getParameters().set("RUINED_FINISHED", true);
			cancelGaugeTask(state);
			clearStageNpcs(state);
			world.finishInstance(3);
			for (Player player : world.getPlayers())
			{
				if ((player != null) && player.isOnline())
				{
					player.sendPacket(new ExSendUIEvent(player, false, false, 180, 0, NpcStringId.TIME_LEFT));
				}
			}
		}
	}
	
	public static void main(String[] args)
	{
		new RuinedSanctuary();
	}
} 
