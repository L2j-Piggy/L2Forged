/**
 * L2jMobius Project
 * 
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */

package org.l2jmobius.gameserver.network.clientpackets.huntingzones;

import org.l2jmobius.gameserver.entity.actor.Player;
import org.l2jmobius.gameserver.network.clientpackets.ClientPacket;
import org.l2jmobius.gameserver.network.serverpackets.huntingzones.ExTimeRestrictFieldCancelReservation;

public class RequestTimeRestrictFieldCancelReservation extends ClientPacket {
    private int _fieldId;

    @Override
    public void readImpl() {
        _fieldId = readInt();
    }

    @Override
    public void runImpl() {
        final Player player = getPlayer();
        if (player == null) {
            return;
        }
        player.sendPacket(new ExTimeRestrictFieldCancelReservation(_fieldId, true));
    }
}