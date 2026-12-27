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
package org.l2jmobius.gameserver.network.clientpackets.collection;

import org.l2jmobius.gameserver.data.holders.CollectionDataHolder;
import org.l2jmobius.gameserver.data.xml.CollectionData;
import org.l2jmobius.gameserver.data.xml.OptionData;
import org.l2jmobius.gameserver.entity.actor.Player;
import org.l2jmobius.gameserver.entity.actor.holders.player.CollectionList;
import org.l2jmobius.gameserver.entity.actor.holders.player.PlayerCollectionData;
import org.l2jmobius.gameserver.entity.item.enums.ItemProcessType;
import org.l2jmobius.gameserver.entity.item.holders.ItemEnchantHolder;
import org.l2jmobius.gameserver.entity.item.instance.Item;
import org.l2jmobius.gameserver.mechanics.options.Options;
import org.l2jmobius.gameserver.network.SystemMessageId;
import org.l2jmobius.gameserver.network.clientpackets.ClientPacket;
import org.l2jmobius.gameserver.network.serverpackets.SystemMessage;
import org.l2jmobius.gameserver.network.serverpackets.collection.ExCollectionComplete;
import org.l2jmobius.gameserver.network.serverpackets.collection.ExCollectionRegister;

/**
 * Handles the client request to register a completed collection.<br>
 * This packet is sent when a player finishes all requirements for a specific collection.<br>
 * It triggers the server to validate the completion and send back the appropriate response.
 * @author Berezkin Nikolay, L2jMobius
 */
public class RequestCollectionRegister extends ClientPacket
{
	private int _collectionId;
	private int _index;
	private int _itemObjId;
	
	@Override
	protected void readImpl()
	{
		_collectionId = readShort();
		_index = readInt();
		_itemObjId = readInt();
	}
	
	@Override
	protected void runImpl()
	{
		final Player player = getPlayer();
		if ((player == null) || player.isProcessingTransaction() || player.isInStoreMode() || player.hasItemRequest())
		{
			return;
		}
		
		final Item item = player.getInventory().getItemByObjectId(_itemObjId);
		if (item == null)
		{
			player.sendMessage("Item not found.");
			return;
		}
		
		final CollectionDataHolder collection = CollectionData.getInstance().getCollection(_collectionId);
		if (collection == null)
		{
			player.sendMessage("Could not find collection.");
			return;
		}
		
		ItemEnchantHolder matchedData = null;
		for (ItemEnchantHolder data : collection.getItems())
		{
			if ((data.getIndex() == _index) && (data.getId() == item.getId()) && (item.getEnchantLevel() >= data.getEnchantLevel()))
			{
				matchedData = data;
				break;
			}
		}
		
		if ((matchedData == null) || (item.getCount() < matchedData.getCount()) || item.isEquipped())
		{
			player.sendPacket(SystemMessageId.THIS_ITEM_CANNOT_BE_ADDED_TO_YOUR_COLLECTION);
			return;
		}
		
		final long count = matchedData.getCount();
		final int displayEnchantLevel = matchedData.getEnchantLevel();
		final CollectionList collectionList = player.getCollectionList();
		if (collectionList.hasRegistered(_collectionId, _index))
		{
			player.sendPacket(new ExCollectionRegister(false, _collectionId, _index, new ItemEnchantHolder(item.getId(), count, displayEnchantLevel)));
			player.sendPacket(SystemMessageId.THIS_ITEM_CANNOT_BE_ADDED_TO_YOUR_COLLECTION);
			return;
		}
		
		final boolean wasComplete = collectionList.isComplete(_collectionId);
		if (!player.destroyItem(ItemProcessType.FEE, item, count, player, true))
		{
			player.sendPacket(new ExCollectionRegister(false, _collectionId, _index, new ItemEnchantHolder(item.getId(), count, displayEnchantLevel)));
			player.sendPacket(SystemMessageId.THIS_ITEM_CANNOT_BE_ADDED_TO_YOUR_COLLECTION);
			return;
		}
		
		final PlayerCollectionData entry = new PlayerCollectionData(_collectionId, item.getId(), _index);
		collectionList.add(entry);
		collectionList.storeEntry(entry);
		
		final boolean completedNow = !wasComplete && collectionList.isComplete(_collectionId);
		final boolean recursiveReward = completedNow && !collection.getRewardItems().isEmpty() && !collectionList.hasClaimedReward(_collectionId);
		
		// Send collection registration response AFTER inventory updates.
		player.sendPacket(new ExCollectionRegister(true, _collectionId, _index, new ItemEnchantHolder(item.getId(), count, displayEnchantLevel), recursiveReward));
		
		if (completedNow)
		{
			collectionList.onCompleted(collection);
			player.sendPacket(new ExCollectionComplete(_collectionId, collectionList.getRemainingTimeSeconds(_collectionId)));
			player.sendPacket(new SystemMessage(SystemMessageId.S1_COLLECTION_IS_COMPLETE).addString(collection.getName()));
			
			// Apply collection option if all requirements are met.
			final Options options = OptionData.getInstance().getOptions(collection.getOptionId());
			if (options != null)
			{
				options.apply(player);
			}
		}
	}
}
