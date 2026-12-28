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
package org.l2jmobius.gameserver.network.serverpackets;

import java.util.Arrays;
import java.util.List;

import org.l2jmobius.commons.network.buffer.WriteBuffer;
import org.l2jmobius.gameserver.entity.actor.Player;
import org.l2jmobius.gameserver.network.GameClient;
import org.l2jmobius.gameserver.network.NpcStringId;
import org.l2jmobius.gameserver.network.ServerPackets;

/**
 * This packet is used to send UI events from the server to the client.<br>
 * It allows the game server to trigger specific interface actions or updates for a {@code Player}.
 */
public class ExSendUIEvent extends ServerPacket
{
	// UI Types
	public static final int TYPE_COUNT_DOWN = 0;
	public static final int TYPE_REMOVE = 1;
	public static final int TYPE_ISTINA = 2;
	public static final int TYPE_COUNTER = 3;
	public static final int TYPE_GP_TIMER = 4;
	public static final int TYPE_NORNIL = 5;
	public static final int TYPE_DRACO_INCUBATION_1 = 6;
	public static final int TYPE_DRACO_INCUBATION_2 = 7;
	public static final int TYPE_CLAN_PROGRESS_BAR = 8;
	public static final int TYPE_RUINED_SANCTUARY = 14;
	public static final int TYPE_RUINED_SANCTUARY_TIMER = 15;
	
	private final int _objectId;
	private final int _type;
	private final int _ask;
	private final int _reply;
	private final String _param1;
	private final String _param2;
	private final String _param3;
	private final String _param4;
	private final String _param5;
	private final int _npcstringId;
	private List<String> _params = null;
	
	/**
	 * Creates a new {@code ExSendUIEvent} to remove an existing UI element.<br>
	 * This constructor uses the default values for all internal fields.
	 * @param player The {@code Player} who will receive this event.
	 */
	public ExSendUIEvent(Player player)
	{
		this(player, TYPE_REMOVE, 0, 0, 0, 0, 0, -1);
	}
	
	/**
	 * Sends a UI event to a specific player.<br>
	 * This method handles various UI types like progress bars or timers.<br>
	 * It uses the provided {@code NpcStringId} and optional parameters to configure the display.
	 * @param player The {@code Player} who will receive the packet.
	 * @param uiType The integer type of the UI event to send.
	 * @param currentPoints The current value for the progress or counter.
	 * @param maxPoints The maximum possible value for the progress or counter.
	 * @param npcString The {@code NpcStringId} associated with this UI element.
	 * @param params Variable arguments for additional configuration data.
	 */
	public ExSendUIEvent(Player player, int uiType, int currentPoints, int maxPoints, NpcStringId npcString, String... params)
	{
		this(player, uiType, -1, currentPoints, maxPoints, -1, -1, npcString.getId(), params);
	}
	
	/**
	 * Creates a new UI event for a specific player.<br>
	 * This constructor handles the conversion of time values into minutes and seconds.
	 * @param player The {@code Player} who will receive the event.
	 * @param hide Set to {@code true} if the UI should be hidden.
	 * @param countUp Set to {@code true} if the timer counts upwards.
	 * @param startTime The starting time in seconds.
	 * @param endTime The ending time in seconds.
	 * @param text The display text for the UI event.
	 */
	public ExSendUIEvent(Player player, boolean hide, boolean countUp, int startTime, int endTime, String text)
	{
		this(player, hide ? 1 : 0, countUp ? 1 : 0, startTime / 60, startTime % 60, endTime / 60, endTime % 60, -1, text);
	}
	
	/**
	 * Creates a new UI event packet for a specific player.<br>
	 * This constructor handles the conversion of time values into minutes and seconds.
	 * @param player The {@code Player} who will receive the packet.
	 * @param hide Whether to hide the UI element when it is sent.
	 * @param countUp Whether the timer should count upwards.
	 * @param startTime The total start time in seconds.
	 * @param endTime The total end time in seconds.
	 * @param npcString The {@code NpcStringId} associated with the event.
	 * @param params Additional string parameters for the UI event.
	 */
	public ExSendUIEvent(Player player, boolean hide, boolean countUp, int startTime, int endTime, NpcStringId npcString, String... params)
	{
		this(player, hide ? 1 : 0, countUp ? 1 : 0, startTime / 60, startTime % 60, endTime / 60, endTime % 60, npcString.getId(), params);
	}
	
	/**
	 * Sends a UI event packet to a specific player.<br>
	 * This constructor initializes all necessary fields for the UI event.
	 * @param player The {@code Player} receiving the packet.
	 * @param type The type of UI event to display.
	 * @param countUp Whether the counter should increment.
	 * @param startTime The first start time value.
	 * @param startTime2 The second start time value.
	 * @param endTime The first end time value.
	 * @param endTime2 The second end time value.
	 * @param npcstringId The {@code NpcStringId} for the UI text.
	 * @param params Additional string parameters for the event.
	 */
	public ExSendUIEvent(Player player, int type, int countUp, int startTime, int startTime2, int endTime, int endTime2, int npcstringId, String... params)
	{
		this(player, type, 0, 0, String.valueOf(countUp), String.valueOf(startTime), String.valueOf(startTime2), String.valueOf(endTime), String.valueOf(endTime2), npcstringId, params);
	}
	
	/**
	 * Creates a custom UI event packet with raw Ask/Reply and string parameters.
	 */
	public ExSendUIEvent(Player player, int type, int ask, int reply, String param1, String param2, String param3, String param4, String param5, int npcstringId, String... params)
	{
		_objectId = player.getObjectId();
		_type = type;
		_ask = ask;
		_reply = reply;
		_param1 = param1;
		_param2 = param2;
		_param3 = param3;
		_param4 = param4;
		_param5 = param5;
		_npcstringId = npcstringId;
		_params = Arrays.asList(params);
	}
	
	/**
	 * Builds a Ruined Sanctuary purification gauge update packet ({@code DestroyedSanctuaryGauge}).
	 * @param player The recipient player.
	 * @param showTimer {@code true} to include remaining time in the gauge header (EventID 15).
	 * @param remainingSeconds Remaining seconds displayed when {@code showTimer} is {@code true}.
	 * @param currentPoints Current purification gauge value.
	 * @param maxPoints Maximum purification gauge value.
	 * @param titleNpcStringId NpcStringId for the gauge title (e.g., 1806417 or 1806416).
	 * @return A configured {@code ExSendUIEvent} packet.
	 */
	public static ExSendUIEvent destroyedSanctuaryGauge(Player player, boolean showTimer, int remainingSeconds, int currentPoints, int maxPoints, int titleNpcStringId)
	{
		final int eventId = showTimer ? TYPE_RUINED_SANCTUARY_TIMER : TYPE_RUINED_SANCTUARY;
		return new ExSendUIEvent(player, eventId, Math.max(0, remainingSeconds), 0, "0", String.valueOf(Math.max(0, currentPoints)), "0", String.valueOf(Math.max(1, maxPoints)), "#" + titleNpcStringId, -1);
	}
	
	@Override
	public void writeImpl(GameClient client, WriteBuffer buffer)
	{
		ServerPackets.EX_SEND_UI_EVENT.writeId(this, buffer);
		buffer.writeInt(_objectId);
		buffer.writeInt(_type); // 0 = show, 1 = hide (there is 2 = pause and 3 = resume also but they don't work well you can only pause count down and you cannot resume it because resume hides the counter).
		buffer.writeInt(_ask);
		buffer.writeInt(_reply);
		buffer.writeString(_param1); // 0 = count down, 1 = count up timer always disappears 10 seconds before end
		buffer.writeString(_param2);
		buffer.writeString(_param3);
		buffer.writeString(_param4);
		buffer.writeString(_param5);
		buffer.writeInt(_npcstringId);
		if (_params != null)
		{
			for (String param : _params)
			{
				buffer.writeString(param);
			}
		}
	}
}
