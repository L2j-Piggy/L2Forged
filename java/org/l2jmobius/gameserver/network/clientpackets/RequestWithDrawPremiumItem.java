/*
 * This file is part of the L2J Mobius project.
 * 
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * General Public License for more details.
 * 
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */
package org.l2jmobius.gameserver.network.clientpackets;

import org.l2jmobius.gameserver.entity.actor.Player;
import org.l2jmobius.gameserver.entity.actor.holders.player.PremiumItemList;
import org.l2jmobius.gameserver.entity.item.enums.ItemProcessType;
import org.l2jmobius.gameserver.entity.item.holders.PremiumItem;
import org.l2jmobius.gameserver.network.PacketLogger;
import org.l2jmobius.gameserver.network.SystemMessageId;
import org.l2jmobius.gameserver.network.serverpackets.ExGetPremiumItemList;

/**
 * Handles the client request to withdraw a premium item from the player's inventory.<br>
 * This packet triggers the logic for processing {@code PremiumItem} rewards.
 * @author Gnacik
 */
public class RequestWithDrawPremiumItem extends ClientPacket
{
	private int _itemNum;
	private long _itemCount;
	
	@Override
	protected void readImpl()
	{
		// Seen from the 591 client: 16 bytes, with no character id.
		_itemNum = (int) readLong(); // The number sent by ExGetPremiumItemList.
		_itemCount = readLong();
	}
	
	@Override
	protected void runImpl()
	{
		final Player player = getPlayer();
		if (player == null)
		{
			return;
		}
		else if (_itemCount < 1)
		{
			return;
		}
		else if (player.getPremiumItemList().getItems().isEmpty())
		{
			// A second click on the last item.
			player.sendPacket(SystemMessageId.THERE_ARE_NO_MORE_DIMENSIONAL_ITEMS_TO_BE_FOUND);
			return;
		}
		else if ((player.getWeightPenalty() >= 3) || !player.isInventoryUnder90(false))
		{
			player.sendPacket(SystemMessageId.YOU_CANNOT_GET_THE_SPECIAL_ITEM_AS_YOUR_INVENTORY_IS_FILLED_FOR_MORE_THAN_95);
			return;
		}
		else if (player.isProcessingTransaction())
		{
			player.sendPacket(SystemMessageId.ITEMS_FROM_GAME_ASSISTANTS_CANNOT_BE_EXCHANGED);
			return;
		}
		
		final PremiumItemList premiumItemList = player.getPremiumItemList();
		final PremiumItem item = premiumItemList.getItems().get(_itemNum);
		if (item == null)
		{
			PacketLogger.warning("RequestWithDrawPremiumItem: Player " + player.getName() + " asked for item number " + _itemNum + ", which is not in the list " + premiumItemList.getItems().keySet() + ".");
			return;
		}
		else if (item.getCount() < _itemCount)
		{
			return;
		}
		
		final long itemsLeft = (item.getCount() - _itemCount);
		player.addItem(ItemProcessType.TRANSFER, item.getItemId(), _itemCount, player.getTarget(), true);
		if (itemsLeft > 0)
		{
			item.updateCount(itemsLeft);
			premiumItemList.update(_itemNum, itemsLeft);
		}
		else
		{
			premiumItemList.getItems().remove(_itemNum);
			premiumItemList.delete(_itemNum);
		}
		
		if (premiumItemList.getItems().isEmpty())
		{
			player.sendPacket(SystemMessageId.THERE_ARE_NO_MORE_DIMENSIONAL_ITEMS_TO_BE_FOUND);
		}
		else
		{
			player.sendPacket(new ExGetPremiumItemList(player));
		}
	}
}
