/**
 * L2jMobius Project
 * 
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package org.l2jmobius.gameserver.network.serverpackets.huntingzones;

import org.l2jmobius.commons.network.buffer.WriteBuffer;
import org.l2jmobius.gameserver.network.GameClient;
import org.l2jmobius.gameserver.network.ServerPackets;
import org.l2jmobius.gameserver.network.serverpackets.ServerPacket;

public class ExTimeRestrictFieldCancelReservation extends ServerPacket {
    private final int _fieldId;
    private final boolean _success;

    public ExTimeRestrictFieldCancelReservation(int fieldId, boolean success) {
        _fieldId = fieldId;
        _success = success;
    }

    @Override
    public void writeImpl(GameClient client, WriteBuffer buffer) {
        ServerPackets.EX_TIME_RESTRICT_FIELD_CANCEL_RESERVATION.writeId(this, buffer);
        buffer.writeInt(_fieldId);
        buffer.writeByte(_success ? 1 : 0);
    }
}