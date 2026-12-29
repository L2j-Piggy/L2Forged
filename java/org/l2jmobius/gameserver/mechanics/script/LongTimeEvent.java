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
package org.l2jmobius.gameserver.mechanics.script;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import org.l2jmobius.commons.database.DatabaseFactory;
import org.l2jmobius.commons.threads.ThreadPool;
import org.l2jmobius.commons.time.TimeUtil;
import org.l2jmobius.commons.util.ConfigReader;
import org.l2jmobius.commons.util.IXmlReader;
import org.l2jmobius.gameserver.data.sql.AnnouncementsTable;
import org.l2jmobius.gameserver.data.xml.ItemData;
import org.l2jmobius.gameserver.data.xml.LimitShopCraftData;
import org.l2jmobius.gameserver.data.xml.NpcData;
import org.l2jmobius.gameserver.entity.Location;
import org.l2jmobius.gameserver.entity.World;
import org.l2jmobius.gameserver.entity.actor.Npc;
import org.l2jmobius.gameserver.entity.actor.Player;
import org.l2jmobius.gameserver.entity.actor.holders.npc.EventDropHolder;
import org.l2jmobius.gameserver.entity.item.enums.ItemProcessType;
import org.l2jmobius.gameserver.entity.spawns.Spawn;
import org.l2jmobius.gameserver.managers.events.EventDropManager;
import org.l2jmobius.gameserver.managers.events.EventShrineManager;
import org.l2jmobius.gameserver.managers.events.ItemDeletionInfoManager;
import org.l2jmobius.gameserver.mechanics.announce.EventAnnouncement;
import org.l2jmobius.gameserver.mechanics.events.Containers;
import org.l2jmobius.gameserver.mechanics.events.EventType;
import org.l2jmobius.gameserver.mechanics.events.holders.OnServerStart;
import org.l2jmobius.gameserver.mechanics.events.listeners.ConsumerEventListener;

/**
 * Base class for long-running game events handling configuration, NPC spawning and event drops.
 * @author GKR, Mobius
 */
public class LongTimeEvent extends Script
{
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd MM yyyy", Locale.US);
	private static final DateTimeFormatter INI_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
	private static final String EVENT_CONFIG_DIR = "./config/Eventos/";
	
	protected String _eventName;
	protected Date _startDate = null;
	protected Date _endDate = null;
	protected Date _dropStartDate = null;
	protected Date _dropEndDate = null;
	protected boolean _initialized = false;
	protected boolean _active = false;
	protected boolean _enableShrines = false;
	protected boolean _hasIniOverride = false;
	protected boolean _iniEnabled = false;
	protected boolean _iniUseDateWindow = false;
	protected boolean _disabledByIni = false;
	protected boolean _destroyItemsOnEndEnabled = true;
	protected Boolean _iniEnableShrines = null;
	protected Date _iniStartDate = null;
	protected Date _iniEndDate = null;
	protected String _iniMessageOnEnter = null;
	protected String _iniMessageOnEnd = null;
	
	// Messages
	protected String _onEnterMsg = "";
	protected String _endMsg = "";
	protected int _enterAnnounceId = -1;
	
	// NPCs to spawn and their spawn points.
	protected final List<NpcSpawn> _spawnList = new ArrayList<>();
	
	// Drop data for event.
	protected final List<EventDropHolder> _dropList = new ArrayList<>();
	
	// Items to destroy when event ends.
	protected final List<Integer> _destroyItemsOnEnd = new ArrayList<>();
	
	// Player variables to clear when event ends, so they don't persist into the next occurrence.
	protected final Set<String> _clearVariablesOnEnd = new HashSet<>();
	
	protected class NpcSpawn
	{
		protected final int npcId;
		protected final Location loc;
		protected final Duration respawnTime;
		
		protected NpcSpawn(int spawnNpcId, Location spawnLoc, Duration spawnRespawnTime)
		{
			npcId = spawnNpcId;
			loc = spawnLoc;
			respawnTime = spawnRespawnTime;
		}
	}
	
	/**
	 * Loads the event configuration and starts, schedules or expires the event based on its active period.
	 */
	public LongTimeEvent()
	{
		loadConfig();
		
		if (_disabledByIni)
		{
			if (_destroyItemsOnEndEnabled)
			{
				destroyItemsOnEnd();
				clearVariablesOnEnd();
			}
			LOGGER.info("Event " + _eventName + " disabled via config/Eventos/" + getName() + ".ini");
		}
		else if ((_startDate != null) && (_endDate != null))
		{
			final Date now = new Date();
			if (isWithinRange(now))
			{
				startEvent();
				LOGGER.info("Event " + _eventName + " active till " + _endDate);
			}
			else if (_startDate.after(now))
			{
				final long delay = _startDate.getTime() - System.currentTimeMillis();
				ThreadPool.schedule(new ScheduleStart(), delay);
				LOGGER.info("Event " + _eventName + " will be started at " + _startDate);
			}
			else
			{
				// Destroy items that must exist only on event period.
				if (_destroyItemsOnEndEnabled)
				{
					destroyItemsOnEnd();
				}
				// Clear leftover player variables from a previous run of this event.
				clearVariablesOnEnd();
				LOGGER.info("Event " + _eventName + " has passed... Ignored ");
			}
		}
		
		_initialized = true;
	}
	
	/**
	 * Registers one or more player variable names to be cleared automatically when this event ends,<br>
	 * so they don't persist into the next occurrence of the same event (e.g. months later).<br>
	 * Call this from the event subclass constructor, before or after {@code addStartNpc}/{@code addTalkId}.
	 * @param variableNames the variable keys set by this event via {@code player.getVariables()}.
	 */
	protected void addVariableToClear(String... variableNames)
	{
		for (String variableName : variableNames)
		{
			_clearVariablesOnEnd.add(variableName);
		}
	}
	
	/**
	 * Tests whether a date falls inclusively between the event start and end dates.
	 * @param date The date to check.
	 * @return {@code true} if within range, {@code false} otherwise.
	 */
	private boolean isWithinRange(Date date)
	{
		return (date.equals(_startDate) || date.after(_startDate)) && (date.equals(_endDate) || date.before(_endDate));
	}
	
	/**
	 * Tests whether a date falls inclusively within the drop period.
	 * @param date The date to check.
	 * @return {@code true} if within the drop period, {@code false} otherwise.
	 */
	private boolean isWithinDropPeriod(Date date)
	{
		return (date.equals(_dropStartDate) || date.after(_dropStartDate)) && (date.equals(_dropEndDate) || date.before(_dropEndDate));
	}
	
	/**
	 * Tests whether both dates are set and the start precedes the end.
	 * @return {@code true} if the period is valid, {@code false} otherwise.
	 */
	private boolean isValidPeriod()
	{
		return (_startDate != null) && (_endDate != null) && _startDate.before(_endDate);
	}
	
	/**
	 * Parses a hyphen-separated date range into a start and end date array.
	 * @param dateRange The string holding the start and end dates.
	 * @param format The formatter used to parse each date.
	 * @return A two-element {@code Date} array, or {@code null} if invalid.
	 */
	private Date[] parseDateRange(String dateRange, DateTimeFormatter format)
	{
		final String[] dates = dateRange.split("-");
		if (dates.length == 2)
		{
			try
			{
				final Date start = Date.from(LocalDate.parse(dates[0].trim(), format).atStartOfDay(ZoneId.systemDefault()).toInstant());
				final Date end = Date.from(LocalDate.parse(dates[1].trim(), format).atStartOfDay(ZoneId.systemDefault()).toInstant());
				return new Date[]
				{
					start,
					end
				};
			}
			catch (Exception e)
			{
				LOGGER.warning("Invalid Date Format: " + e.getMessage());
			}
		}
		
		return null;
	}
	
	/**
	 * Loads optional per-event overrides from {@code ./config/Eventos/<EventName>/<EventName>.ini}
	 * or {@code ./config/Eventos/<EventName>.ini}.
	 */
	private void loadIniConfig()
	{
		File iniFile = new File(EVENT_CONFIG_DIR + getName() + "/" + getName() + ".ini");
		if (!iniFile.exists())
		{
			iniFile = new File(EVENT_CONFIG_DIR + getName() + ".ini");
		}
		if (!iniFile.exists())
		{
			return;
		}
		
		final ConfigReader config = new ConfigReader(iniFile.getPath());
		_hasIniOverride = true;
		_iniEnabled = config.getBoolean("Enabled", false);
		_iniUseDateWindow = config.getBoolean("UseDateWindow", false);
		_destroyItemsOnEndEnabled = config.getBoolean("DestroyItemsOnEnd", false);
		
		final String shrinesValue = config.getString("EnableShrines", "").trim();
		if (!shrinesValue.isEmpty())
		{
			_iniEnableShrines = Boolean.parseBoolean(shrinesValue);
		}
		
		final String enterMsg = config.getString("MessageOnEnter", "").trim();
		if (!enterMsg.isEmpty())
		{
			_iniMessageOnEnter = enterMsg;
		}
		
		final String endMsg = config.getString("MessageOnEnd", "").trim();
		if (!endMsg.isEmpty())
		{
			_iniMessageOnEnd = endMsg;
		}
		
		if (_iniEnabled && _iniUseDateWindow)
		{
			final String startStr = config.getString("StartDate", "").trim();
			final String endStr = config.getString("EndDate", "").trim();
			try
			{
				if (!startStr.isEmpty() && !endStr.isEmpty())
				{
					final LocalDateTime startLdt = LocalDateTime.parse(startStr, INI_DATE_FORMAT);
					final LocalDateTime endLdt = LocalDateTime.parse(endStr, INI_DATE_FORMAT);
					final Date start = Date.from(startLdt.atZone(ZoneId.systemDefault()).toInstant());
					final Date end = Date.from(endLdt.atZone(ZoneId.systemDefault()).toInstant());
					if (start.before(end))
					{
						_iniStartDate = start;
						_iniEndDate = end;
					}
					else
					{
						LOGGER.warning(getName() + " event: StartDate must be before EndDate in " + iniFile.getPath());
					}
				}
			}
			catch (DateTimeParseException e)
			{
				LOGGER.warning(getName() + " event: Invalid StartDate/EndDate format in " + iniFile.getPath() + " (expected yyyy-MM-dd HH:mm): " + e.getMessage());
			}
		}
	}
	
	/**
	 * Loads the active and drop periods, shrine settings, drops, spawns, messages and destroy-on-end items from the XML config.
	 */
	private void loadConfig()
	{
		loadIniConfig();
		new IXmlReader()
		{
			@Override
			public void load()
			{
				parseDatapackFile("data/scripts/events/" + getName() + "/config.xml");
			}
			
			@Override
			public void parseDocument(Document document, File file)
			{
				final Node root = document.getDocumentElement();
				if (!root.getNodeName().equalsIgnoreCase("event"))
				{
					throw new NullPointerException("WARNING!!! " + getName() + " event: bad config file!");
				}
				
				final NamedNodeMap rootAttrs = root.getAttributes();
				_eventName = rootAttrs.getNamedItem("name").getNodeValue();
				final String currentYear = String.valueOf(Calendar.getInstance().get(Calendar.YEAR));
				final String period = rootAttrs.getNamedItem("active").getNodeValue();
				final Node dropPeriodNode = rootAttrs.getNamedItem("dropPeriod");
				String dropPeriod = dropPeriodNode != null ? dropPeriodNode.getNodeValue() : null;
				final Node enableShrinesNode = rootAttrs.getNamedItem("enableShrines");
				if ((enableShrinesNode != null) && enableShrinesNode.getNodeValue().equalsIgnoreCase("true"))
				{
					_enableShrines = true;
				}
				
				// If no drop period is defined, use the active period as the drop period.
				if ((dropPeriod == null) || dropPeriod.isEmpty())
				{
					dropPeriod = period; // Use the same period as the active period.
				}
				
				// Handle active period
				if (period.length() == 21)
				{
					final Date[] range = parseDateRange(period, DATE_FORMAT);
					if (range != null)
					{
						_startDate = range[0];
						_endDate = range[1];
					}
				}
				else if (period.length() == 11)
				{
					final String[] parts = period.split("-");
					final String start = parts[0] + " " + currentYear;
					final String end = parts[1] + " " + currentYear;
					final Date[] range = parseDateRange(start + "-" + end, DATE_FORMAT);
					if (range != null)
					{
						_startDate = range[0];
						_endDate = range[1];
					}
				}
				
				// Handle drop period (may be different from event period).
				if (dropPeriod.length() == 21)
				{
					final Date[] dropRange = parseDateRange(dropPeriod, DATE_FORMAT);
					if (dropRange != null)
					{
						_dropStartDate = dropRange[0];
						_dropEndDate = dropRange[1];
					}
				}
				else if (dropPeriod.length() == 11)
				{
					final String[] parts = dropPeriod.split("-");
					final String start = parts[0] + " " + currentYear;
					final String end = parts[1] + " " + currentYear;
					final Date[] dropRange = parseDateRange(start + "-" + end, DATE_FORMAT);
					if (dropRange != null)
					{
						_dropStartDate = dropRange[0];
						_dropEndDate = dropRange[1];
					}
				}
				
				// Check that drop period is inside active period.
				if (!_hasIniOverride)
				{
					if (((_dropStartDate != null) && _dropStartDate.before(_startDate)) || ((_dropEndDate != null) && _dropEndDate.after(_endDate)))
					{
						throw new NullPointerException("WARNING!!! " + getName() + " event: drop period must be within the active period");
					}
					
					if (!isValidPeriod())
					{
						throw new NullPointerException("WARNING!!! " + getName() + " event: illegal event period");
					}
				}
				else
				{
					if (!_iniEnabled)
					{
						_disabledByIni = true;
						_startDate = null;
						_endDate = null;
						_dropStartDate = null;
						_dropEndDate = null;
						if (_destroyItemsOnEndEnabled)
						{
							for (Node n = document.getDocumentElement().getFirstChild(); n != null; n = n.getNextSibling())
							{
								if (n.getNodeName().equalsIgnoreCase("destroyItemsOnEnd"))
								{
									for (Node d = n.getFirstChild(); d != null; d = d.getNextSibling())
									{
										if (d.getNodeName().equalsIgnoreCase("item"))
										{
											try
											{
												final int itemId = Integer.parseInt(d.getAttributes().getNamedItem("id").getNodeValue());
												if (ItemData.getInstance().getTemplate(itemId) != null)
												{
													_destroyItemsOnEnd.add(itemId);
												}
											}
											catch (NumberFormatException nfe)
											{
												LOGGER.warning("Wrong number format in config.xml destroyItemsOnEnd block for " + getName() + " event");
											}
										}
									}
								}
							}
						}
						return;
					}
					
					if (_iniUseDateWindow && (_iniStartDate != null) && (_iniEndDate != null))
					{
						_startDate = _iniStartDate;
						_endDate = _iniEndDate;
						_dropStartDate = _startDate;
						_dropEndDate = _endDate;
					}
					else if (!_iniUseDateWindow)
					{
						final long nowMs = System.currentTimeMillis();
						_startDate = new Date(nowMs - 1000L);
						_endDate = new Date(nowMs + 315360000000L);
						_dropStartDate = _startDate;
						_dropEndDate = _endDate;
					}
					
					if (_iniEnableShrines != null)
					{
						_enableShrines = _iniEnableShrines;
					}
					
					if (!isValidPeriod())
					{
						throw new NullPointerException("WARNING!!! " + getName() + " event: illegal event period");
					}
				}
				
				final Date today = new Date();
				
				if (_startDate.after(today) || isWithinRange(today))
				{
					for (Node n = document.getDocumentElement().getFirstChild(); n != null; n = n.getNextSibling())
					{
						// Loading droplist
						if (n.getNodeName().equalsIgnoreCase("droplist"))
						{
							for (Node d = n.getFirstChild(); d != null; d = d.getNextSibling())
							{
								if (d.getNodeName().equalsIgnoreCase("add"))
								{
									try
									{
										final NamedNodeMap dAttrs = d.getAttributes();
										final int itemId = Integer.parseInt(dAttrs.getNamedItem("item").getNodeValue());
										final int minCount = Integer.parseInt(dAttrs.getNamedItem("min").getNodeValue());
										final int maxCount = Integer.parseInt(dAttrs.getNamedItem("max").getNodeValue());
										final String chance = dAttrs.getNamedItem("chance").getNodeValue();
										final double finalChance = !chance.isEmpty() && chance.endsWith("%") ? Double.parseDouble(chance.substring(0, chance.length() - 1)) : 0;
										final Node minLevelNode = dAttrs.getNamedItem("minLevel");
										final int minLevel = minLevelNode == null ? 1 : Integer.parseInt(minLevelNode.getNodeValue());
										final Node maxLevelNode = dAttrs.getNamedItem("maxLevel");
										final int maxLevel = maxLevelNode == null ? Integer.MAX_VALUE : Integer.parseInt(maxLevelNode.getNodeValue());
										final Node monsterIdsNode = dAttrs.getNamedItem("monsterIds");
										final Set<Integer> monsterIds = new HashSet<>();
										if (monsterIdsNode != null)
										{
											for (String id : monsterIdsNode.getNodeValue().split(","))
											{
												monsterIds.add(Integer.parseInt(id));
											}
										}
										
										if (ItemData.getInstance().getTemplate(itemId) == null)
										{
											LOGGER.warning(getName() + " event: " + itemId + " is wrong item id, item was not added in droplist");
											continue;
										}
										
										if (minCount > maxCount)
										{
											LOGGER.warning(getName() + " event: item " + itemId + " - min greater than max, item was not added in droplist");
											continue;
										}
										
										if ((finalChance < 0) || (finalChance > 100))
										{
											LOGGER.warning(getName() + " event: item " + itemId + " - incorrect drop chance, item was not added in droplist");
											continue;
										}
										
										_dropList.add(new EventDropHolder(itemId, minCount, maxCount, finalChance, minLevel, maxLevel, monsterIds));
									}
									catch (NumberFormatException nfe)
									{
										LOGGER.warning("Wrong number format in config.xml droplist block for " + getName() + " event");
									}
								}
							}
						}
						else if (n.getNodeName().equalsIgnoreCase("spawnlist"))
						{
							// Loading spawnlist
							for (Node d = n.getFirstChild(); d != null; d = d.getNextSibling())
							{
								if (d.getNodeName().equalsIgnoreCase("add"))
								{
									try
									{
										final NamedNodeMap dAttrs = d.getAttributes();
										final int npcId = Integer.parseInt(dAttrs.getNamedItem("npc").getNodeValue());
										if (NpcData.getInstance().getTemplate(npcId) == null)
										{
											LOGGER.warning(getName() + " event: " + npcId + " is wrong NPC id, NPC was not added in spawnlist");
											continue;
										}
										
										final int xPos = Integer.parseInt(dAttrs.getNamedItem("x").getNodeValue());
										final int yPos = Integer.parseInt(dAttrs.getNamedItem("y").getNodeValue());
										final int zPos = Integer.parseInt(dAttrs.getNamedItem("z").getNodeValue());
										final Node headingNode = dAttrs.getNamedItem("heading");
										final String headingValue = headingNode == null ? null : headingNode.getNodeValue();
										final int heading = headingValue != null ? Integer.parseInt(headingValue) : 0;
										final Node respawnTimeNode = dAttrs.getNamedItem("respawnTime");
										final String respawnTimeValue = respawnTimeNode == null ? null : respawnTimeNode.getNodeValue();
										final Duration respawnTime = TimeUtil.parseDuration(respawnTimeValue != null ? respawnTimeValue : "0sec");
										_spawnList.add(new NpcSpawn(npcId, new Location(xPos, yPos, zPos, heading), respawnTime));
									}
									catch (NumberFormatException nfe)
									{
										LOGGER.warning("Wrong number format in config.xml spawnlist block for " + getName() + " event");
									}
								}
							}
						}
						else if (n.getNodeName().equalsIgnoreCase("messages"))
						{
							// Loading Messages
							for (Node d = n.getFirstChild(); d != null; d = d.getNextSibling())
							{
								if (d.getNodeName().equalsIgnoreCase("add"))
								{
									final NamedNodeMap dAttrs = d.getAttributes();
									final String msgType = dAttrs.getNamedItem("type").getNodeValue();
									final String msgText = dAttrs.getNamedItem("text").getNodeValue();
									if ((msgType != null) && (msgText != null))
									{
										if (msgType.equalsIgnoreCase("onEnd"))
										{
											_endMsg = msgText;
										}
										else if (msgType.equalsIgnoreCase("onEnter"))
										{
											_onEnterMsg = msgText;
										}
									}
								}
							}
						}
					}
				}
				
				// Apply optional message overrides from config/Eventos/<EventName>.ini.
				if (_iniMessageOnEnter != null)
				{
					_onEnterMsg = _iniMessageOnEnter;
				}
				if (_iniMessageOnEnd != null)
				{
					_endMsg = _iniMessageOnEnd;
				}
				
				// Load destroy item list at all times (unless disabled via .ini).
				if (_destroyItemsOnEndEnabled)
				{
					for (Node n = document.getDocumentElement().getFirstChild(); n != null; n = n.getNextSibling())
					{
						if (n.getNodeName().equalsIgnoreCase("destroyItemsOnEnd"))
						{
							final long endtime = _endDate.getTime();
							for (Node d = n.getFirstChild(); d != null; d = d.getNextSibling())
							{
								if (d.getNodeName().equalsIgnoreCase("item"))
								{
									try
									{
										final int itemId = Integer.parseInt(d.getAttributes().getNamedItem("id").getNodeValue());
										if (ItemData.getInstance().getTemplate(itemId) == null)
										{
											LOGGER.warning(getName() + " event: Item " + itemId + " does not exist.");
											continue;
										}
										
										_destroyItemsOnEnd.add(itemId);
										
										// Add item deletion info to manager.
										if (endtime > System.currentTimeMillis())
										{
											ItemDeletionInfoManager.getInstance().addItemDate(itemId, (int) (endtime / 1000));
										}
									}
									catch (NumberFormatException nfe)
									{
										LOGGER.warning("Wrong number format in config.xml destroyItemsOnEnd block for " + getName() + " event");
									}
								}
							}
						}
					}
				}
			}
		}.load();
	}
	
	protected class ScheduleStart implements Runnable
	{
		@Override
		public void run()
		{
			startEvent();
		}
	}
	
	/**
	 * Activates the event, registering drops, spawning NPCs, enabling shrines, announcing entry and scheduling the end.
	 */
	protected void startEvent()
	{
		// Set Active.
		_active = true;
		
		// Add event drops if within the drop period.
		if ((_dropStartDate != null) && (_dropEndDate != null) && isWithinDropPeriod(new Date()))
		{
			EventDropManager.getInstance().addDrops(this, _dropList);
		}
		
		if (!_spawnList.isEmpty())
		{
			if (_initialized)
			{
				// Add spawns on event start.
				spawnNpcs();
			}
			else // Add spawns on server start.
			{
				Containers.Global().addListener(new ConsumerEventListener(Containers.Global(), EventType.ON_SERVER_START, _spawnNpcs, this));
			}
		}
		
		// Enable town shrines.
		if (_enableShrines)
		{
			EventShrineManager.getInstance().setEnabled(true);
		}
		
		// Register optional event-specific Special Craft recipes.
		LimitShopCraftData.getInstance().registerEventCrafts(getName(), "config/Eventos/" + getName() + "/craft.xml");
		
		// Event enter announcement.
		if (!_onEnterMsg.isEmpty())
		{
			// Send message on begin.
			World.broadcastToAllOnlinePlayers(_onEnterMsg);
			
			// Add announce for entering players.
			final EventAnnouncement announce = new EventAnnouncement(_startDate, _endDate, _onEnterMsg);
			AnnouncementsTable.getInstance().addAnnouncement(announce);
			_enterAnnounceId = announce.getId();
		}
		
		// Schedule event end.
		final Long millisToEventEnd = _endDate.getTime() - System.currentTimeMillis();
		ThreadPool.schedule(new ScheduleEnd(), millisToEventEnd);
	}
	
	/**
	 * Event spawns must initialize after server loads scripts.
	 */
	private final Consumer<OnServerStart> _spawnNpcs = _ ->
	{
		spawnNpcs();
		Containers.Global().removeListenerIf(EventType.ON_SERVER_START, listener -> listener.getOwner() == this);
	};
	
	/**
	 * Spawns all configured event NPCs and starts their respawn handling until the event ends.
	 */
	protected void spawnNpcs()
	{
		final Long millisToEventEnd = _endDate.getTime() - System.currentTimeMillis();
		for (NpcSpawn npcSpawn : _spawnList)
		{
			final Npc npc = addSpawn(npcSpawn.npcId, npcSpawn.loc.getX(), npcSpawn.loc.getY(), npcSpawn.loc.getZ(), npcSpawn.loc.getHeading(), false, millisToEventEnd, false);
			final int respawnDelay = (int) npcSpawn.respawnTime.toMillis();
			if (respawnDelay > 0)
			{
				final Spawn spawn = npc.getSpawn();
				spawn.setRespawnDelay(respawnDelay);
				spawn.startRespawn();
				ThreadPool.schedule(spawn::stopRespawn, millisToEventEnd - respawnDelay);
			}
		}
	}
	
	protected class ScheduleEnd implements Runnable
	{
		@Override
		public void run()
		{
			stopEvent();
		}
	}
	
	/**
	 * Deactivates the event, removing drops, disabling shrines, destroying items and clearing announcements.
	 */
	protected void stopEvent()
	{
		// Set Active.
		_active = false;
		
		// Stop event drops.
		EventDropManager.getInstance().removeDrops(this);
		
		// Unregister optional event-specific Special Craft recipes.
		LimitShopCraftData.getInstance().unregisterEventCrafts(getName());
		
		// Disable town shrines.
		if (_enableShrines)
		{
			EventShrineManager.getInstance().setEnabled(false);
		}
		
		// Destroy items that must exist only on event period.
		if (_destroyItemsOnEndEnabled)
		{
			destroyItemsOnEnd();
		}
		
		// Clear player variables set during this event, so they don't carry over to the next run.
		clearVariablesOnEnd();
		
		// Send message on end.
		if (!_endMsg.isEmpty())
		{
			World.broadcastToAllOnlinePlayers(_endMsg);
		}
		
		// Remove announce for entering players.
		if (_enterAnnounceId != -1)
		{
			AnnouncementsTable.getInstance().deleteAnnouncement(_enterAnnounceId);
		}
	}
	
	/**
	 * Destroys the configured event items from online players and the database.
	 */
	protected void destroyItemsOnEnd()
	{
		if (!_destroyItemsOnEnd.isEmpty())
		{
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
				
				// Update database.
				try (Connection con = DatabaseFactory.getConnection();
					PreparedStatement statement = con.prepareStatement("DELETE FROM items WHERE item_id=?"))
				{
					statement.setInt(1, itemId);
					statement.execute();
				}
				catch (SQLException e)
				{
					LOGGER.warning(e.toString());
				}
			}
		}
	}
	
	/**
	 * Clears all variable names registered via {@link #addVariableToClear(String...)} for every player,<br>
	 * both online (memory + persisted) and offline (direct database delete), so leftover event state<br>
	 * doesn't persist into the next occurrence of this event.
	 */
	protected void clearVariablesOnEnd()
	{
		if (_clearVariablesOnEnd.isEmpty())
		{
			return;
		}
		
		// Remove from online players.
		for (Player player : World.getPlayers())
		{
			if (player != null)
			{
				for (String variableName : _clearVariablesOnEnd)
				{
					player.getVariables().remove(variableName);
				}
				player.getVariables().storeMe();
			}
		}
		
		// Remove from database, covering offline players.
		try (Connection con = DatabaseFactory.getConnection();
			PreparedStatement statement = con.prepareStatement("DELETE FROM character_variables WHERE var=?"))
		{
			for (String variableName : _clearVariablesOnEnd)
			{
				statement.setString(1, variableName);
				statement.addBatch();
			}
			statement.executeBatch();
			LOGGER.info("Event " + _eventName + " cleared " + _clearVariablesOnEnd.size() + " player variable(s) on end.");
		}
		catch (SQLException e)
		{
			LOGGER.warning(e.toString());
		}
	}
	
	/**
	 * Retrieves the event start date.
	 * @return The start {@code Date}.
	 */
	public Date getStartDate()
	{
		return _startDate;
	}
	
	/**
	 * Retrieves the event end date.
	 * @return The end {@code Date}.
	 */
	public Date getEndDate()
	{
		return _endDate;
	}
	
	/**
	 * Indicates whether the event is currently active.
	 * @return {@code true} if active, {@code false} otherwise.
	 */
	public boolean isEventPeriod()
	{
		return _active;
	}
}
