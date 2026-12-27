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
package org.l2jmobius.gameserver.network.serverpackets.collection;

import java.util.ArrayList;
import java.util.List;

import org.l2jmobius.commons.network.buffer.WriteBuffer;
import org.l2jmobius.gameserver.data.holders.CollectionDataHolder;
import org.l2jmobius.gameserver.data.xml.CollectionData;
import org.l2jmobius.gameserver.entity.actor.Player;
import org.l2jmobius.gameserver.network.GameClient;
import org.l2jmobius.gameserver.network.ServerPackets;
import org.l2jmobius.gameserver.network.serverpackets.ServerPacket;

/**
 * This class represents a server packet used to send a list of collections to the client.<br>
 * It handles the serialization of collection period data for display in the user interface.
 * @author Berezkin Nikolay
 */
public class ExCollectionList extends ServerPacket
{
	private final int _category;
	private final List<int[]> _periodEntries = new ArrayList<>();
	
	/**
	 * Creates a new {@code ExCollectionList} instance.
	 * @param player The {@code Player} requesting the category list.
	 * @param category The unique identifier for the collection category.
	 */
	public ExCollectionList(Player player, int category)
	{
		_category = category;
		for (CollectionDataHolder collection : CollectionData.getInstance().getCollectionsByTabId(category))
		{
			final int remain = player.getCollectionList().getRemainingTimeSeconds(collection.getCollectionId());
			if (remain > 0)
			{
				_periodEntries.add(new int[]
				{
					collection.getCollectionId(),
					remain
				});
			}
		}
	}
	
	/**
	 * Creates a new {@code ExCollectionList} instance without player timer state.
	 * @param category The unique identifier for the collection category.
	 */
	public ExCollectionList(int category)
	{
		_category = category;
	}
	
	@Override
	public void writeImpl(GameClient client, WriteBuffer buffer)
	{
		ServerPackets.EX_COLLECTION_LIST.writeId(this, buffer);
		buffer.writeByte(_category);
		buffer.writeInt(_periodEntries.size());
		for (int[] entry : _periodEntries)
		{
			buffer.writeShort(entry[0]);
			buffer.writeInt(entry[1]);
		}
		buffer.writeInt(0); // nRemainTime
	}
}
