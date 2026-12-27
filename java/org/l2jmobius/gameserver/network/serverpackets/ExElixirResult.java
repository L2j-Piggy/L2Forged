/*
 * This program is part of the L2JMobius project. Copyright (C) 2021-2022 L2JMobius
 * Authors: L2JMobius Dev Team
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with this program. If not, see <http://www.gnu.org/licenses/>.
 */
package org.l2jmobius.gameserver.network.serverpackets;

import org.l2jmobius.commons.network.buffer.WriteBuffer;
import org.l2jmobius.gameserver.network.GameClient;
import org.l2jmobius.gameserver.network.ServerPackets;

public class ExElixirResult extends ServerPacket {
    private final boolean _success;
    private final int _elixirCount;

    public ExElixirResult(boolean success, int elixirCount) {
        _success = success;
        _elixirCount = elixirCount;
    }

    @Override
    public void writeImpl(GameClient client, WriteBuffer buffer) {
        ServerPackets.EX_ELIXIR_RESULT.writeId(this, buffer);
        buffer.writeByte(_success);
        buffer.writeInt(_elixirCount);
    }
}
