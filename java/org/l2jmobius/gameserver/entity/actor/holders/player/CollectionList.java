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
package org.l2jmobius.gameserver.entity.actor.holders.player;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledFuture;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.l2jmobius.commons.database.DatabaseFactory;
import org.l2jmobius.commons.threads.ThreadPool;
import org.l2jmobius.gameserver.data.holders.CollectionDataHolder;
import org.l2jmobius.gameserver.data.xml.CollectionData;
import org.l2jmobius.gameserver.data.xml.OptionData;
import org.l2jmobius.gameserver.entity.actor.Player;
import org.l2jmobius.gameserver.mechanics.options.Options;
import org.l2jmobius.gameserver.network.SystemMessageId;
import org.l2jmobius.gameserver.network.serverpackets.SystemMessage;
import org.l2jmobius.gameserver.network.serverpackets.collection.ExCollectionReset;
import org.l2jmobius.gameserver.network.serverpackets.collection.ExCollectionSummary;

/**
 * Manages the collections of a {@code Player}.<br>
 * It handles the registered collection entries, their bonuses, expiration timers, claimed rewards, and the favourite list.<br>
 * The rows are keyed by account name, so the data is shared across the account.
 * @author L2jMobius
 */
public class CollectionList
{
	private static final Logger LOGGER = Logger.getLogger(CollectionList.class.getName());
	
	private static final String CREATE_STATUS_TABLE = "CREATE TABLE IF NOT EXISTS `collections_status` (`accountName` VARCHAR(45) NOT NULL DEFAULT '', `collectionId` int UNSIGNED NOT NULL DEFAULT 0, `expireTime` bigint UNSIGNED NOT NULL DEFAULT 0, `rewardClaimed` tinyint UNSIGNED NOT NULL DEFAULT 0, PRIMARY KEY (`accountName`,`collectionId`)) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci";
	private static final String INSERT_COLLECTION = "REPLACE INTO collections (`accountName`, `itemId`, `collectionId`, `index`) VALUES (?, ?, ?, ?)";
	private static final String DELETE_COLLECTION = "DELETE FROM collections WHERE accountName=? AND collectionId=?";
	private static final String RESTORE_COLLECTION = "SELECT * FROM collections WHERE accountName=? ORDER BY `index`";
	private static final String RESTORE_COLLECTION_STATUS = "SELECT collectionId, expireTime, rewardClaimed FROM collections_status WHERE accountName=?";
	private static final String UPSERT_COLLECTION_STATUS = "REPLACE INTO collections_status (`accountName`, `collectionId`, `expireTime`, `rewardClaimed`) VALUES (?, ?, ?, ?)";
	private static final String DELETE_COLLECTION_FAVORITE = "DELETE FROM collection_favorites WHERE accountName=?";
	private static final String INSERT_COLLECTION_FAVORITE = "REPLACE INTO collection_favorites (`accountName`, `collectionId`) VALUES (?, ?)";
	private static final String RESTORE_COLLECTION_FAVORITE = "SELECT * FROM collection_favorites WHERE accountName=?";
	
	private static volatile boolean _statusTableEnsured = false;
	
	private final Player _player;
	private final List<PlayerCollectionData> _entries = new CopyOnWriteArrayList<>();
	private final List<Integer> _favorites = new CopyOnWriteArrayList<>();
	private final Map<Integer, Long> _expireTimes = new ConcurrentHashMap<>();
	private final Set<Integer> _claimedRewards = ConcurrentHashMap.newKeySet();
	private final Map<Integer, ScheduledFuture<?>> _expirationTasks = new ConcurrentHashMap<>();
	
	private static void ensureStatusTable(Connection con)
	{
		if (_statusTableEnsured)
		{
			return;
		}
		
		synchronized (CollectionList.class)
		{
			if (_statusTableEnsured)
			{
				return;
			}
			
			try (Statement st = con.createStatement())
			{
				st.execute(CREATE_STATUS_TABLE);
				_statusTableEnsured = true;
			}
			catch (Exception e)
			{
				LOGGER.log(Level.WARNING, "Could not ensure collections_status table exists.", e);
			}
		}
	}
	
	/**
	 * Creates a new {@code CollectionList} for a specific player.
	 * @param player The {@code Player} object associated with this instance.
	 */
	public CollectionList(Player player)
	{
		_player = player;
	}
	
	/**
	 * This method restores the player's collection data from the database.<br>
	 * It clears existing entries and purges any expired time-limited collections.
	 */
	public void restore()
	{
		stopTasks();
		_entries.clear();
		_expireTimes.clear();
		_claimedRewards.clear();
		
		final List<Integer> expiredCollections = new ArrayList<>();
		final long now = System.currentTimeMillis();
		
		try (Connection con = DatabaseFactory.getConnection())
		{
			ensureStatusTable(con);
			
			try (PreparedStatement statement = con.prepareStatement(RESTORE_COLLECTION_STATUS))
			{
				statement.setString(1, _player.getAccountName());
				try (ResultSet rset = statement.executeQuery())
				{
					while (rset.next())
					{
						final int collectionId = rset.getInt("collectionId");
						final long expireTime = rset.getLong("expireTime");
						if (rset.getInt("rewardClaimed") > 0)
						{
							_claimedRewards.add(collectionId);
						}
						
						if (expireTime > 0)
						{
							if (expireTime <= now)
							{
								expiredCollections.add(collectionId);
							}
							else
							{
								_expireTimes.put(collectionId, expireTime);
							}
						}
					}
				}
			}
			
			try (PreparedStatement statement = con.prepareStatement(RESTORE_COLLECTION))
			{
				statement.setString(1, _player.getAccountName());
				try (ResultSet rset = statement.executeQuery())
				{
					while (rset.next())
					{
						final int collectionId = rset.getInt("collectionId");
						if (expiredCollections.contains(collectionId))
						{
							continue;
						}
						
						if (CollectionData.getInstance().getCollection(collectionId) != null)
						{
							_entries.add(new PlayerCollectionData(collectionId, rset.getInt("itemId"), rset.getInt("index")));
						}
					}
				}
			}
			
			for (int expiredId : expiredCollections)
			{
				deleteCollectionRows(con, expiredId);
				storeStatusRow(con, expiredId, 0L, _claimedRewards.contains(expiredId));
			}
		}
		catch (Exception e)
		{
			LOGGER.log(Level.SEVERE, "Could not restore collection list data for playerId: " + _player.getObjectId(), e);
		}
	}
	
	/**
	 * This method updates the player's bonuses based on completed collections.<br>
	 * It also schedules expiration tasks for active time-limited collections.
	 */
	public void restoreBonuses()
	{
		final Set<Integer> collectionIds = new HashSet<>();
		for (PlayerCollectionData collection : _entries)
		{
			collectionIds.add(collection.getCollectionId());
		}
		
		final long now = System.currentTimeMillis();
		for (int collectionId : collectionIds)
		{
			final CollectionDataHolder collection = CollectionData.getInstance().getCollection(collectionId);
			if (collection == null)
			{
				continue;
			}
			
			if (getRegisteredSlotCount(collectionId) >= collection.getCompleteCount())
			{
				if (collection.getPeriod() > 0)
				{
					long expireTime = _expireTimes.getOrDefault(collectionId, 0L);
					if (expireTime <= 0L)
					{
						// Initialize expiration timer for legacy rows completed before collections_status tracking existed.
						expireTime = now + (collection.getPeriod() * 1000L);
						_expireTimes.put(collectionId, expireTime);
						persistStatus(collectionId);
					}
					else if (expireTime <= now)
					{
						expireCollection(collectionId, false);
						continue;
					}
					
					scheduleExpiration(collectionId, expireTime);
				}
				
				final Options options = OptionData.getInstance().getOptions(collection.getOptionId());
				if (options != null)
				{
					options.apply(_player);
				}
			}
		}
	}
	
	/**
	 * Loads the player's favorite collections from the database.<br>
	 * This method clears the current {@code _favorites} list before populating it.<br>
	 * It uses the account name to fetch data from the database.
	 */
	public void restoreFavorites()
	{
		_favorites.clear();
		
		try (Connection con = DatabaseFactory.getConnection();
			PreparedStatement statement = con.prepareStatement(RESTORE_COLLECTION_FAVORITE))
		{
			statement.setString(1, _player.getAccountName());
			try (ResultSet rset = statement.executeQuery())
			{
				while (rset.next())
				{
					final int collectionId = rset.getInt("collectionId");
					if ((CollectionData.getInstance().getCollection(collectionId) != null) && !_favorites.contains(collectionId))
					{
						_favorites.add(collectionId);
					}
				}
			}
		}
		catch (Exception e)
		{
			LOGGER.log(Level.SEVERE, "Could not restore collection favorite list data for playerId: " + _player.getObjectId(), e);
		}
	}
	
	/**
	 * Saves the player's collection data to the database.<br>
	 * This method checks if any collections exist before starting the save process.<br>
	 * It uses a batch statement to insert all collection items for the current account.
	 */
	public void store()
	{
		if (_entries.isEmpty())
		{
			return;
		}
		
		try (Connection con = DatabaseFactory.getConnection();
			PreparedStatement st = con.prepareStatement(INSERT_COLLECTION))
		{
			_entries.forEach(data ->
			{
				try
				{
					st.setString(1, _player.getAccountName());
					st.setInt(2, data.getItemId());
					st.setInt(3, data.getCollectionId());
					st.setInt(4, data.getIndex());
					st.addBatch();
				}
				catch (Exception e)
				{
					LOGGER.log(Level.SEVERE, "Could not store collection for playerId " + _player.getObjectId() + ": ", e);
				}
			});
			st.executeBatch();
			// No need to call con.commit() as HikariCP autocommit is true.
		}
		catch (Exception e)
		{
			LOGGER.log(Level.SEVERE, "Could not store collection for playerId " + _player.getObjectId() + ": ", e);
		}
	}
	
	/**
	 * Saves the current collection favorites to the database.<br>
	 * This method deletes existing records for the account and inserts new ones.<br>
	 * It iterates through the {@code _favorites} collection to perform a batch update.
	 */
	public void storeFavorites()
	{
		try (Connection con = DatabaseFactory.getConnection())
		{
			try (PreparedStatement st = con.prepareStatement(DELETE_COLLECTION_FAVORITE))
			{
				st.setString(1, _player.getAccountName());
				st.execute();
			}
			
			try (PreparedStatement st = con.prepareStatement(INSERT_COLLECTION_FAVORITE))
			{
				_favorites.forEach(data ->
				{
					try
					{
						st.setString(1, _player.getAccountName());
						st.setInt(2, data);
						st.addBatch();
					}
					catch (Exception e)
					{
						LOGGER.log(Level.SEVERE, "Could not store collection favorite for playerId " + _player.getObjectId() + ": ", e);
					}
				});
				st.executeBatch();
				// No need to call con.commit() as HikariCP autocommit is true.
			}
		}
		catch (Exception e)
		{
			LOGGER.log(Level.SEVERE, "Could not store collection favorite for playerId " + _player.getObjectId() + ": ", e);
		}
	}
	
	/**
	 * Retrieves the list of collections for the player.
	 * @return a {@code List} of {@code PlayerCollectionData} objects.
	 */
	public List<PlayerCollectionData> getCollections()
	{
		return Collections.unmodifiableList(_entries);
	}
	
	/**
	 * Retrieves the list of favorite collections for the player.
	 * @return a {@code List<Integer>} containing the IDs of the favorite collections.
	 */
	public List<Integer> getFavorites()
	{
		return Collections.unmodifiableList(_favorites);
	}
	
	/**
	 * Adds a specific collection to the player's favorites.<br>
	 * This method updates the internal list of favorite IDs.
	 * @param id The unique identifier of the collection to add.
	 */
	public void addFavorite(Integer id)
	{
		if ((id != null) && (CollectionData.getInstance().getCollection(id) != null) && !_favorites.contains(id))
		{
			_favorites.add(id);
		}
	}
	
	/**
	 * Removes a specific collection from the favorites list.<br>
	 * This method updates the internal favorite collection by removing the entry with the given {@code id}.
	 * @param id The unique identifier of the collection to remove.
	 */
	public void removeFavorite(Integer id)
	{
		_favorites.remove(id);
	}
	
	/**
	 * Checks whether a specific slot in a collection is already registered.
	 * @param collectionId The unique identifier of the collection.
	 * @param index The slot index within the collection.
	 * @return {@code true} if the slot is registered, {@code false} otherwise.
	 */
	public boolean hasRegistered(int collectionId, int index)
	{
		for (PlayerCollectionData data : _entries)
		{
			if ((data.getCollectionId() == collectionId) && (data.getIndex() == index))
			{
				return true;
			}
		}
		return false;
	}
	
	/**
	 * Counts the number of distinct registered slots for a collection.
	 * @param collectionId The unique identifier of the collection.
	 * @return the distinct registered slot count.
	 */
	public int getRegisteredSlotCount(int collectionId)
	{
		final Set<Integer> slots = new HashSet<>();
		for (PlayerCollectionData data : _entries)
		{
			if (data.getCollectionId() == collectionId)
			{
				slots.add(data.getIndex());
			}
		}
		return slots.size();
	}
	
	/**
	 * Checks if a specific collection is finished.<br>
	 * It compares the number of items collected against the required amount.
	 * @param collectionId The unique identifier for the collection to check.
	 * @return {@code true} if the collection is complete, otherwise {@code false}.
	 */
	public boolean isComplete(int collectionId)
	{
		final CollectionDataHolder collectionHolder = CollectionData.getInstance().getCollection(collectionId);
		return (collectionHolder != null) && (getRegisteredSlotCount(collectionId) >= collectionHolder.getCompleteCount());
	}
	
	/**
	 * Adds an entry to the collection list if the slot is not yet registered.
	 * @param entry The {@code PlayerCollectionData} to add.
	 * @return {@code true} if the entry was added, {@code false} if the slot was already registered.
	 */
	public synchronized boolean add(PlayerCollectionData entry)
	{
		if (hasRegistered(entry.getCollectionId(), entry.getIndex()))
		{
			return false;
		}
		
		_entries.add(entry);
		return true;
	}
	
	/**
	 * Immediately persists a newly registered collection entry to the database so progress is never lost after item consumption.
	 * @param data The {@code PlayerCollectionData} entry to persist.
	 */
	public void storeEntry(PlayerCollectionData data)
	{
		try (Connection con = DatabaseFactory.getConnection();
			PreparedStatement st = con.prepareStatement(INSERT_COLLECTION))
		{
			st.setString(1, _player.getAccountName());
			st.setInt(2, data.getItemId());
			st.setInt(3, data.getCollectionId());
			st.setInt(4, data.getIndex());
			st.executeUpdate();
		}
		catch (Exception e)
		{
			LOGGER.log(Level.SEVERE, "Could not store collection entry for playerId " + _player.getObjectId() + ": ", e);
		}
	}
	
	/**
	 * Removes every entry belonging to a collection.
	 * @param collectionId The identifier of the collection to clear.
	 */
	public void removeById(int collectionId)
	{
		_entries.removeIf(entry -> entry.getCollectionId() == collectionId);
	}
	
	/**
	 * Handles completion state for time-limited collections.
	 * @param collection The completed {@code CollectionDataHolder}.
	 */
	public void onCompleted(CollectionDataHolder collection)
	{
		if ((collection != null) && (collection.getPeriod() > 0))
		{
			final long expireTime = System.currentTimeMillis() + (collection.getPeriod() * 1000L);
			_expireTimes.put(collection.getCollectionId(), expireTime);
			persistStatus(collection.getCollectionId());
			scheduleExpiration(collection.getCollectionId(), expireTime);
		}
	}
	
	/**
	 * Returns remaining active seconds for a time-limited collection, or {@code 0} for permanent/inactive ones.
	 * @param collectionId The unique identifier of the collection.
	 * @return Remaining time in seconds.
	 */
	public int getRemainingTimeSeconds(int collectionId)
	{
		final Long expireTime = _expireTimes.get(collectionId);
		if ((expireTime == null) || (expireTime <= 0L))
		{
			return 0;
		}
		
		final long remainMillis = expireTime - System.currentTimeMillis();
		if (remainMillis <= 0L)
		{
			return 0;
		}
		
		return (int) Math.min(Integer.MAX_VALUE, (remainMillis + 999L) / 1000L);
	}
	
	/**
	 * @return Unmodifiable set of collection IDs whose completion rewards have already been claimed.
	 */
	public Set<Integer> getClaimedRewards()
	{
		return Collections.unmodifiableSet(_claimedRewards);
	}
	
	/**
	 * @param collectionId The unique identifier of the collection.
	 * @return {@code true} if the completion reward for {@code collectionId} has been claimed.
	 */
	public boolean hasClaimedReward(int collectionId)
	{
		return _claimedRewards.contains(collectionId);
	}
	
	/**
	 * Marks a collection's completion reward as claimed and persists it.
	 * @param collectionId The unique identifier of the collection.
	 */
	public void markRewardClaimed(int collectionId)
	{
		_claimedRewards.add(collectionId);
		persistStatus(collectionId);
	}
	
	/**
	 * Cancels all scheduled time-limited collection expiration tasks.
	 */
	public void stopTasks()
	{
		for (ScheduledFuture<?> task : _expirationTasks.values())
		{
			if (task != null)
			{
				task.cancel(false);
			}
		}
		_expirationTasks.clear();
	}
	
	private void scheduleExpiration(int collectionId, long expireTime)
	{
		final ScheduledFuture<?> prev = _expirationTasks.remove(collectionId);
		if (prev != null)
		{
			prev.cancel(false);
		}
		
		final long delay = Math.max(1000L, expireTime - System.currentTimeMillis());
		_expirationTasks.put(collectionId, ThreadPool.schedule(() -> expireCollection(collectionId, true), delay));
	}
	
	private void expireCollection(int collectionId, boolean notifyClient)
	{
		final ScheduledFuture<?> task = _expirationTasks.remove(collectionId);
		if (task != null)
		{
			task.cancel(false);
		}
		
		_expireTimes.remove(collectionId);
		final List<Integer> slots = new ArrayList<>();
		for (PlayerCollectionData data : _entries)
		{
			if (data.getCollectionId() == collectionId)
			{
				slots.add(data.getIndex());
			}
		}
		
		removeById(collectionId);
		
		try (Connection con = DatabaseFactory.getConnection())
		{
			ensureStatusTable(con);
			deleteCollectionRows(con, collectionId);
			storeStatusRow(con, collectionId, 0L, _claimedRewards.contains(collectionId));
		}
		catch (Exception e)
		{
			LOGGER.log(Level.SEVERE, "Could not expire collection " + collectionId + " for playerId: " + _player.getObjectId(), e);
		}
		
		final CollectionDataHolder collection = CollectionData.getInstance().getCollection(collectionId);
		if (collection != null)
		{
			final Options options = OptionData.getInstance().getOptions(collection.getOptionId());
			if (options != null)
			{
				options.remove(_player);
			}
			
			if (notifyClient && _player.isOnline())
			{
				_player.sendPacket(new ExCollectionReset(collectionId, slots));
				_player.sendPacket(new ExCollectionSummary(_player));
				_player.sendPacket(new SystemMessage(SystemMessageId.THE_S1_COLLECTION_TIME_HAS_EXPIRED_ITS_EFFECT_IS_DISABLED).addString(collection.getName()));
			}
		}
	}
	
	private void persistStatus(int collectionId)
	{
		try (Connection con = DatabaseFactory.getConnection())
		{
			ensureStatusTable(con);
			storeStatusRow(con, collectionId, _expireTimes.getOrDefault(collectionId, 0L), _claimedRewards.contains(collectionId));
		}
		catch (Exception e)
		{
			LOGGER.log(Level.SEVERE, "Could not persist collection status " + collectionId + " for playerId: " + _player.getObjectId(), e);
		}
	}
	
	private void storeStatusRow(Connection con, int collectionId, long expireTime, boolean rewardClaimed) throws Exception
	{
		try (PreparedStatement st = con.prepareStatement(UPSERT_COLLECTION_STATUS))
		{
			st.setString(1, _player.getAccountName());
			st.setInt(2, collectionId);
			st.setLong(3, expireTime);
			st.setInt(4, rewardClaimed ? 1 : 0);
			st.executeUpdate();
		}
	}
	
	private void deleteCollectionRows(Connection con, int collectionId) throws Exception
	{
		try (PreparedStatement st = con.prepareStatement(DELETE_COLLECTION))
		{
			st.setString(1, _player.getAccountName());
			st.setInt(2, collectionId);
			st.executeUpdate();
		}
	}
}
