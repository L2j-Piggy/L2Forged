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
package org.l2jmobius.loginserver;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.l2jmobius.commons.database.DatabaseFactory;
import org.l2jmobius.loginserver.config.LoginConfig;

/**
 * Account service for PiggyLauncher, a small HTTP API that starts with the login server.<br>
 * The launcher signs in here and gets a single use ticket, which the client sends in place of the password.<br>
 * It can add accounts, but never change one. It speaks plain HTTP: online it must sit behind an HTTPS proxy.
 */
public class LauncherService
{
	private static final Logger LOGGER = Logger.getLogger(LauncherService.class.getName());
	
	private static final Path KEY_FILE = Path.of("launcher-session.key");
	private static final int MAX_BODY = 4096;
	private static final long DAY = 86400;
	private static final long SESSION_DAYS = 30;
	private static final long TICKET_MINUTES = 10;
	private static final long LIMIT_WAIT = 15 * 60;
	// 32 letters, without the ones that look alike.
	private static final String TICKET_LETTERS = "abcdefghijkmnpqrstuvwxyz23456789";
	
	// Same tables as dist/db_installer/sql, for a database that was installed before them.
	private static final String[] TABLES =
	{
		"CREATE TABLE IF NOT EXISTS `launcher_tickets` (`ticket` CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL, `login` VARCHAR(45) NOT NULL, `expires` bigint(13) unsigned NOT NULL, PRIMARY KEY (`ticket`)) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
		"CREATE TABLE IF NOT EXISTS `launcher_deliveries` (`num` INT NOT NULL AUTO_INCREMENT, `orderId` CHAR(36) NOT NULL, `line` TINYINT UNSIGNED NOT NULL, `login` VARCHAR(45) NOT NULL, `charId` INT UNSIGNED NOT NULL, `itemId` INT UNSIGNED NOT NULL, `itemCount` BIGINT UNSIGNED NOT NULL, `created` bigint(13) unsigned NOT NULL, PRIMARY KEY (`num`), UNIQUE KEY `order_line` (`orderId`,`line`), KEY `login` (`login`)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"
	};
	
	private static final String ACCOUNT_SELECT = "SELECT login, password, accessLevel FROM accounts WHERE login = ?";
	private static final String BAN_SELECT = "SELECT value FROM account_data WHERE account_name = ? AND var = 'ban_temp'";
	private static final String ACCOUNT_INSERT = "INSERT INTO accounts (login, password, lastactive, lastIP) VALUES (?, ?, ?, ?)";
	private static final String TICKET_INSERT = "INSERT INTO launcher_tickets (ticket, login, expires) VALUES (?, ?, ?)";
	private static final String CHARACTERS_SELECT = "SELECT charId, char_name, level FROM characters WHERE account_name = ? AND deletetime = 0 AND accesslevel >= 0 ORDER BY createDate, charId";
	private static final String OWNER_SELECT = "SELECT charId FROM characters WHERE charId = ? AND account_name = ? AND deletetime = 0 AND accesslevel >= 0";
	private static final String DELIVERY_INSERT = "INSERT INTO launcher_deliveries (orderId, line, login, charId, itemId, itemCount, created) VALUES (?, ?, ?, ?, ?, ?, ?)";
	private static final String DELIVERY_OWNER = "SELECT login FROM launcher_deliveries WHERE orderId = ? LIMIT 1";
	private static final String PREMIUM_INSERT = "INSERT INTO character_premium_items (charId, itemNum, itemId, itemCount, itemSender) VALUES (?, ?, ?, ?, 'PiggyLauncher')";
	private static final String WAITING_SELECT = "SELECT DISTINCT d.orderId FROM launcher_deliveries d JOIN character_premium_items p ON p.charId = d.charId AND p.itemNum = d.num WHERE d.login = ?";
	
	private final SecureRandom _random = new SecureRandom();
	private final Map<String, long[]> _limits = new HashMap<>();
	private final byte[] _key;
	private final boolean _testShop;
	
	private record Account(String login, String hash, boolean banned)
	{
	}
	
	private record Session(Account account, long ends)
	{
	}
	
	private interface Handler
	{
		Object handle(HttpExchange exchange) throws Exception;
	}
	
	/** An answer the launcher knows how to show. */
	private static class Fail extends Exception
	{
		private static final long serialVersionUID = 1L;
		
		private final int _status;
		
		Fail(int status, String code)
		{
			super(code, null, false, false);
			_status = status;
		}
	}
	
	private LauncherService(InetSocketAddress address) throws Exception
	{
		_key = sessionKey();
		
		// The test shop hands out items without a payment, so it never opens to other computers.
		final boolean local = address.getAddress().isLoopbackAddress();
		_testShop = local && !LoginConfig.LAUNCHER_TEST_SHOP_ITEMS.isEmpty();
		if (!local && !LoginConfig.LAUNCHER_TEST_SHOP_ITEMS.isEmpty())
		{
			LOGGER.warning("LauncherService: test shop stays off, LauncherHostname is not this computer.");
		}
		
		final HttpServer server = HttpServer.create(address, 0);
		try (Connection con = DatabaseFactory.getConnection();
			Statement statement = con.createStatement())
		{
			for (String table : TABLES)
			{
				statement.execute(table);
			}
		}
		
		add(server, "POST", "/v1/login", this::login);
		add(server, "POST", "/v1/register", this::register);
		add(server, "POST", "/v1/ticket", this::ticket);
		add(server, "GET", "/v1/me", this::me);
		add(server, "GET", "/v1/orders", exchange -> waiting(session(exchange).account().login()));
		add(server, "POST", "/v1/test-order", this::testOrder);
		server.setExecutor(Executors.newFixedThreadPool(4, Thread.ofPlatform().name("LauncherService-", 0).daemon().factory()));
		server.start();
	}
	
	/**
	 * Starts the service. The login server goes on without it when it can not start.
	 */
	public static void start()
	{
		if (LoginConfig.LAUNCHER_PORT <= 0)
		{
			return;
		}
		
		final String address = LoginConfig.LAUNCHER_HOST + ":" + LoginConfig.LAUNCHER_PORT;
		try
		{
			final LauncherService service = new LauncherService(new InetSocketAddress(InetAddress.getByName(LoginConfig.LAUNCHER_HOST), LoginConfig.LAUNCHER_PORT));
			LOGGER.info("LauncherService: Listening on " + address + (service._testShop ? ". TEST SHOP IS ON, items are delivered without a payment." : "."));
		}
		catch (Exception e)
		{
			LOGGER.log(Level.WARNING, "LauncherService: Could not start on " + address + ", the launcher can not log in. Reason: " + e.getMessage(), e);
		}
	}
	
	private static void add(HttpServer server, String method, String path, Handler handler)
	{
		server.createContext(path, exchange ->
		{
			int status = 200;
			Object answer;
			try
			{
				if (!exchange.getRequestURI().getPath().equals(path))
				{
					throw new Fail(404, "path");
				}
				if (!exchange.getRequestMethod().equals(method))
				{
					throw new Fail(405, "method");
				}
				answer = handler.handle(exchange);
			}
			catch (Fail e)
			{
				status = e._status;
				answer = Map.of("code", e.getMessage());
			}
			catch (Exception e)
			{
				LOGGER.log(Level.WARNING, "LauncherService: " + path + " failed.", e);
				status = 500;
				answer = Map.of("code", "server");
			}
			
			try (exchange)
			{
				final byte[] body = Json.write(answer).getBytes(StandardCharsets.UTF_8);
				exchange.getResponseHeaders().set("Content-Type", "application/json");
				exchange.sendResponseHeaders(status, body.length);
				exchange.getResponseBody().write(body);
			}
		});
	}
	
	private Object login(HttpExchange exchange) throws Exception
	{
		final Map<?, ?> form = body(exchange);
		final String name = text(form, "login").trim();
		final String password = text(form, "password");
		if (name.isEmpty() || (name.length() > 45) || password.isEmpty() || (password.length() > 64))
		{
			throw new Fail(401, "login");
		}
		
		// Tries count before the password is checked, so tries sent at once can not slip through.
		final String ip = ip(exchange);
		final String pair = ip + " " + name.toLowerCase();
		if (!take(pair, 5) || !take(ip, 20))
		{
			throw new Fail(429, "wait");
		}
		
		// One answer for a bad name and a bad password.
		final Account account = account(name);
		if ((account == null) || !same(account.hash(), gameHash(password)))
		{
			throw new Fail(401, "login");
		}
		
		synchronized (_limits)
		{
			_limits.remove(pair);
			final long[] slot = _limits.get(ip);
			if ((slot != null) && (slot[0] > 0))
			{
				slot[0]--;
			}
		}
		
		if (account.banned())
		{
			throw new Fail(403, "banned");
		}
		return Map.of("login", account.login(), "token", issue(account.login(), account.hash()));
	}
	
	private Object register(HttpExchange exchange) throws Exception
	{
		final Map<?, ?> form = body(exchange);
		final String name = text(form, "login").trim();
		final String password = text(form, "password");
		
		// The client sends 14 letters of the name and 16 of the password, more would make an account that can not enter.
		if (!name.matches("[A-Za-z0-9]{1,14}"))
		{
			throw new Fail(400, "name");
		}
		if (!password.matches("[!-~]{1,16}"))
		{
			throw new Fail(400, "password");
		}
		
		final String ip = ip(exchange);
		if (!take("new " + ip, 5))
		{
			throw new Fail(429, "wait");
		}
		
		final String hash = gameHash(password);
		try (Connection con = DatabaseFactory.getConnection();
			PreparedStatement ps = con.prepareStatement(ACCOUNT_INSERT))
		{
			ps.setString(1, name);
			ps.setString(2, hash);
			ps.setLong(3, System.currentTimeMillis());
			ps.setString(4, ip.length() <= 15 ? ip : null);
			ps.executeUpdate();
		}
		catch (SQLIntegrityConstraintViolationException e)
		{
			throw new Fail(409, "taken");
		}
		return Map.of("login", name, "token", issue(name, hash));
	}
	
	private Object me(HttpExchange exchange) throws Exception
	{
		final Session session = session(exchange);
		final String login = session.account().login();
		final List<Object> characters = new ArrayList<>();
		try (Connection con = DatabaseFactory.getConnection();
			PreparedStatement ps = con.prepareStatement(CHARACTERS_SELECT))
		{
			ps.setString(1, login);
			try (ResultSet rset = ps.executeQuery())
			{
				while (rset.next())
				{
					characters.add(Map.of("id", rset.getLong("charId"), "name", rset.getString("char_name"), "level", rset.getInt("level")));
				}
			}
		}
		
		final Map<String, Object> answer = new LinkedHashMap<>();
		answer.put("login", login);
		answer.put("characters", characters);
		// A fresh session, once the old one is a day old.
		if (session.ends() < (now() + ((SESSION_DAYS - 1) * DAY)))
		{
			answer.put("token", issue(login, session.account().hash()));
		}
		return answer;
	}
	
	/**
	 * Pass for one entry to the game. Other programs can see it in the command line of the client, so it works once and briefly.
	 */
	private Object ticket(HttpExchange exchange) throws Exception
	{
		final String login = session(exchange).account().login();
		if (!take("ticket " + login.toLowerCase(), 60))
		{
			throw new Fail(429, "wait");
		}
		
		// 16 letters, all that fits in the password field of the client.
		final StringBuilder ticket = new StringBuilder();
		for (int i = 0; i < 16; i++)
		{
			ticket.append(TICKET_LETTERS.charAt(_random.nextInt(TICKET_LETTERS.length())));
		}
		
		final byte[] hash = MessageDigest.getInstance("SHA-256").digest(ticket.toString().getBytes(StandardCharsets.UTF_8));
		try (Connection con = DatabaseFactory.getConnection();
			PreparedStatement ps = con.prepareStatement(TICKET_INSERT))
		{
			ps.setString(1, HexFormat.of().formatHex(hash));
			ps.setString(2, login);
			ps.setLong(3, System.currentTimeMillis() + (TICKET_MINUTES * 60000));
			ps.executeUpdate();
		}
		return Map.of("login", login, "ticket", ticket.toString());
	}
	
	/**
	 * Delivers an order without a payment. With real payments, the signed notice of the payment service must deliver, never the launcher.
	 */
	private Object testOrder(HttpExchange exchange) throws Exception
	{
		if (!_testShop)
		{
			throw new Fail(404, "noshop");
		}
		
		final String login = session(exchange).account().login();
		final Map<?, ?> order = body(exchange);
		final String id = text(order, "id");
		final long character = number(order, "character");
		if (!id.matches("[0-9A-Fa-f-]{36}") || !(order.get("items") instanceof List<?> items) || items.isEmpty() || (items.size() > 50))
		{
			throw new Fail(400, "order");
		}
		
		final List<long[]> lines = new ArrayList<>();
		for (Object item : items)
		{
			if (!(item instanceof Map<?, ?> line))
			{
				throw new Fail(400, "order");
			}
			final long itemId = number(line, "id");
			final long count = number(line, "count");
			if ((count < 1) || (count > 99) || !LoginConfig.LAUNCHER_TEST_SHOP_ITEMS.contains(itemId))
			{
				throw new Fail(400, "order");
			}
			lines.add(new long[]
			{
				itemId,
				count
			});
		}
		
		if (!take("order " + login.toLowerCase(), 60))
		{
			throw new Fail(429, "wait");
		}
		deliver(login, id, character, lines);
		return waiting(login);
	}
	
	/** All lines or none, and each order once. */
	private static void deliver(String login, String orderId, long charId, List<long[]> lines) throws Exception
	{
		try (Connection con = DatabaseFactory.getConnection())
		{
			try (PreparedStatement ps = con.prepareStatement(OWNER_SELECT))
			{
				ps.setLong(1, charId);
				ps.setString(2, login);
				try (ResultSet rset = ps.executeQuery())
				{
					if (!rset.next())
					{
						throw new Fail(400, "order");
					}
				}
			}
			
			con.setAutoCommit(false);
			try (PreparedStatement delivery = con.prepareStatement(DELIVERY_INSERT, Statement.RETURN_GENERATED_KEYS);
				PreparedStatement premium = con.prepareStatement(PREMIUM_INSERT))
			{
				for (int i = 0; i < lines.size(); i++)
				{
					final long[] line = lines.get(i);
					delivery.setString(1, orderId);
					delivery.setInt(2, i);
					delivery.setString(3, login);
					delivery.setLong(4, charId);
					delivery.setLong(5, line[0]);
					delivery.setLong(6, line[1]);
					delivery.setLong(7, System.currentTimeMillis());
					delivery.executeUpdate();
					try (ResultSet keys = delivery.getGeneratedKeys())
					{
						keys.next();
						premium.setLong(1, charId);
						premium.setLong(2, keys.getLong(1));
						premium.setLong(3, line[0]);
						premium.setLong(4, line[1]);
						premium.executeUpdate();
					}
				}
				con.commit();
			}
			catch (SQLIntegrityConstraintViolationException e)
			{
				con.rollback();
				try (PreparedStatement ps = con.prepareStatement(DELIVERY_OWNER))
				{
					ps.setString(1, orderId);
					try (ResultSet rset = ps.executeQuery())
					{
						// Fine when it is a retry of an order that was delivered before.
						if (!rset.next() || !rset.getString(1).equals(login))
						{
							throw new Fail(400, "order");
						}
					}
				}
			}
			catch (SQLException e)
			{
				con.rollback();
				throw e;
			}
			finally
			{
				con.setAutoCommit(true);
			}
		}
	}
	
	/** Orders with items the player has not taken yet. The game deletes a row once all of it was taken. */
	private static Object waiting(String login) throws SQLException
	{
		final List<Object> orders = new ArrayList<>();
		try (Connection con = DatabaseFactory.getConnection();
			PreparedStatement ps = con.prepareStatement(WAITING_SELECT))
		{
			ps.setString(1, login);
			try (ResultSet rset = ps.executeQuery())
			{
				while (rset.next())
				{
					orders.add(rset.getString(1));
				}
			}
		}
		return Map.of("waiting", orders);
	}
	
	private static Account account(String name) throws SQLException
	{
		try (Connection con = DatabaseFactory.getConnection())
		{
			final String login;
			final String hash;
			boolean banned;
			try (PreparedStatement ps = con.prepareStatement(ACCOUNT_SELECT))
			{
				ps.setString(1, name);
				try (ResultSet rset = ps.executeQuery())
				{
					if (!rset.next())
					{
						return null;
					}
					login = rset.getString("login");
					hash = rset.getString("password") == null ? "" : rset.getString("password");
					banned = rset.getInt("accessLevel") < 0;
				}
			}
			
			try (PreparedStatement ps = con.prepareStatement(BAN_SELECT))
			{
				ps.setString(1, login);
				try (ResultSet rset = ps.executeQuery())
				{
					final String until = rset.next() ? rset.getString(1) : null;
					banned |= (until != null) && until.matches("\\d{1,18}") && (Long.parseLong(until) > System.currentTimeMillis());
				}
			}
			return new Account(login, hash, banned);
		}
	}
	
	/** The account of a good session. A session is signed text, tied to the password: changing it ends them all. */
	private Session session(HttpExchange exchange) throws Exception
	{
		final String header = exchange.getRequestHeaders().getFirst("Authorization");
		final String[] parts = (header != null) && header.startsWith("Bearer ") ? header.substring(7).split("\\.") : new String[0];
		if ((parts.length != 4) || !same(parts[3], sign("session", parts[0] + "." + parts[1] + "." + parts[2])))
		{
			throw new Fail(401, "session");
		}
		
		// Signed by us, so the parts are well formed.
		final String login = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
		final long ends = Long.parseLong(parts[1]);
		final Account account = ends > now() ? account(login) : null;
		if ((account == null) || !same(parts[2], sign("tie", account.login() + "\0" + account.hash())))
		{
			throw new Fail(401, "session");
		}
		if (account.banned())
		{
			throw new Fail(403, "banned");
		}
		return new Session(account, ends);
	}
	
	private String issue(String login, String hash) throws GeneralSecurityException
	{
		final String name = Base64.getUrlEncoder().withoutPadding().encodeToString(login.getBytes(StandardCharsets.UTF_8));
		final String body = name + "." + (now() + (SESSION_DAYS * DAY)) + "." + sign("tie", login + "\0" + hash);
		return body + "." + sign("session", body);
	}
	
	private String sign(String purpose, String data) throws GeneralSecurityException
	{
		final Mac mac = Mac.getInstance("HmacSHA256");
		mac.init(new SecretKeySpec(_key, "HmacSHA256"));
		return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal((purpose + "\0" + data).getBytes(StandardCharsets.UTF_8)));
	}
	
	/** Made on first run. Deleting the file closes every session. */
	private byte[] sessionKey() throws IOException
	{
		if (Files.exists(KEY_FILE))
		{
			final byte[] key = Files.readAllBytes(KEY_FILE);
			if (key.length < 32)
			{
				throw new IOException(KEY_FILE + " is damaged, delete it.");
			}
			return key;
		}
		
		final byte[] key = new byte[32];
		_random.nextBytes(key);
		Files.write(KEY_FILE, key);
		return key;
	}
	
	/** Counts a try. False when there were too many in the last minutes. */
	private boolean take(String key, int max)
	{
		final long now = now();
		synchronized (_limits)
		{
			if (_limits.size() > 10000)
			{
				_limits.values().removeIf(slot -> slot[1] <= now);
			}
			final long[] slot = _limits.computeIfAbsent(key, k -> new long[2]);
			if (slot[1] <= now)
			{
				slot[0] = 0;
				slot[1] = now + LIMIT_WAIT;
			}
			if (slot[0] >= max)
			{
				return false;
			}
			slot[0]++;
			return true;
		}
	}
	
	private static String ip(HttpExchange exchange)
	{
		return exchange.getRemoteAddress().getAddress().getHostAddress();
	}
	
	private static long now()
	{
		return System.currentTimeMillis() / 1000;
	}
	
	private static boolean same(String a, String b)
	{
		return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
	}
	
	/** The hash LoginController uses. */
	private static String gameHash(String password) throws GeneralSecurityException
	{
		return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA").digest(password.getBytes(StandardCharsets.UTF_8)));
	}
	
	private static Map<?, ?> body(HttpExchange exchange) throws IOException, Fail
	{
		final byte[] raw = exchange.getRequestBody().readNBytes(MAX_BODY + 1);
		if (raw.length > MAX_BODY)
		{
			throw new Fail(413, "size");
		}
		try
		{
			if (new Json(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(raw)).toString()).read() instanceof Map<?, ?> map)
			{
				return map;
			}
		}
		catch (CharacterCodingException | RuntimeException e)
		{
			// Not JSON.
		}
		throw new Fail(400, "json");
	}
	
	private static String text(Map<?, ?> map, String key) throws Fail
	{
		if (map.get(key) instanceof String value)
		{
			return value;
		}
		throw new Fail(400, "json");
	}
	
	private static long number(Map<?, ?> map, String key) throws Fail
	{
		if (map.get(key) instanceof Long value)
		{
			return value;
		}
		throw new Fail(400, "json");
	}
	
	/** The little JSON this service needs: whole numbers only. */
	private static class Json
	{
		private static final int MAX_DEPTH = 8;
		
		private final String _text;
		private int _at;
		private int _depth;
		
		Json(String text)
		{
			_text = text;
		}
		
		Object read()
		{
			final Object value = value();
			if (peek() != 0)
			{
				throw new IllegalArgumentException();
			}
			return value;
		}
		
		/** Next letter after the spaces, 0 at the end. */
		private char peek()
		{
			while ((_at < _text.length()) && (" \t\r\n".indexOf(_text.charAt(_at)) >= 0))
			{
				_at++;
			}
			return _at < _text.length() ? _text.charAt(_at) : 0;
		}
		
		private boolean skip(char letter)
		{
			if (peek() != letter)
			{
				return false;
			}
			_at++;
			return true;
		}
		
		private void need(char letter)
		{
			if (!skip(letter))
			{
				throw new IllegalArgumentException();
			}
		}
		
		private Object value()
		{
			if (++_depth > MAX_DEPTH)
			{
				throw new IllegalArgumentException();
			}
			
			final Object value;
			final char first = peek();
			if (first == '"')
			{
				value = string();
			}
			else if (skip('{'))
			{
				final Map<String, Object> map = new HashMap<>();
				if (!skip('}'))
				{
					do
					{
						peek();
						final String key = string();
						need(':');
						map.put(key, value());
					}
					while (skip(','));
					need('}');
				}
				value = map;
			}
			else if (skip('['))
			{
				final List<Object> list = new ArrayList<>();
				if (!skip(']'))
				{
					do
					{
						list.add(value());
					}
					while (skip(','));
					need(']');
				}
				value = list;
			}
			else
			{
				final int start = _at;
				while ((_at < _text.length()) && (",]} \t\r\n".indexOf(_text.charAt(_at)) < 0))
				{
					_at++;
				}
				final String word = _text.substring(start, _at);
				value = switch (word)
				{
					case "true" -> Boolean.TRUE;
					case "false" -> Boolean.FALSE;
					case "null" -> null;
					default -> Long.valueOf(word);
				};
			}
			_depth--;
			return value;
		}
		
		private String string()
		{
			need('"');
			final StringBuilder out = new StringBuilder();
			while (true)
			{
				char letter = _text.charAt(_at++);
				if (letter == '"')
				{
					return out.toString();
				}
				if (letter == '\\')
				{
					letter = _text.charAt(_at++);
					switch (letter)
					{
						case 'n' -> letter = '\n';
						case 't' -> letter = '\t';
						case 'r' -> letter = '\r';
						case 'b' -> letter = '\b';
						case 'f' -> letter = '\f';
						case 'u' ->
						{
							letter = (char) Integer.parseInt(_text.substring(_at, _at + 4), 16);
							_at += 4;
						}
						default ->
						{
							// A quote or a slash stands for itself.
						}
					}
				}
				out.append(letter);
			}
		}
		
		static String write(Object value)
		{
			final StringBuilder out = new StringBuilder();
			write(out, value);
			return out.toString();
		}
		
		private static void write(StringBuilder out, Object value)
		{
			if (value instanceof Map<?, ?> map)
			{
				char mark = '{';
				for (Map.Entry<?, ?> entry : map.entrySet())
				{
					out.append(mark);
					write(out, entry.getKey());
					out.append(':');
					write(out, entry.getValue());
					mark = ',';
				}
				out.append(mark == '{' ? "{}" : "}");
			}
			else if (value instanceof List<?> list)
			{
				out.append('[');
				for (int i = 0; i < list.size(); i++)
				{
					if (i > 0)
					{
						out.append(',');
					}
					write(out, list.get(i));
				}
				out.append(']');
			}
			else if (value instanceof String text)
			{
				out.append('"');
				for (char letter : text.toCharArray())
				{
					if ((letter == '"') || (letter == '\\'))
					{
						out.append('\\').append(letter);
					}
					else if (letter < ' ')
					{
						out.append(String.format("\\u%04x", (int) letter));
					}
					else
					{
						out.append(letter);
					}
				}
				out.append('"');
			}
			else
			{
				out.append(value);
			}
		}
	}
}
