package com.rudra.pvpkit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Bot persistence — the living-bot list survives a server restart.
 *
 * <p>File: {@code <run dir>/config/pvpkit/bots.json}, written on every
 * spawn / remove, format:</p>
 * <pre>
 * { "bots": [
 *   { "name": "Dok", "main": true, "world": "minecraft:overworld",
 *     "x": 12.5, "y": 64.0, "z": -30.5 }
 * ] }
 * </pre>
 * <p>On server start {@link DockBot} restores the list after a short
 * delay, retrying a few times if the world is not ready yet. A
 * restored main bot keeps the name "Dok" (and its shining name);
 * other bots keep their random names. Skins on restore come from the
 * skin pool, or the default Steve skin when the pool is empty — there
 * is no spawner to copy from at restore time. A bot whose world no
 * longer exists is skipped, never fatal.</p>
 */
public final class DockPersistence {
	private DockPersistence() {
	}

	/** One persisted bot. */
	public record BotRecord(String name, boolean main, String world,
			double x, double y, double z) {
	}

	private static final String FILE_NAME = "bots.json";

	/** Config file path: {@code <run dir>/config/pvpkit/bots.json}. */
	public static Path filePath() {
		return FabricLoader.getInstance().getConfigDir()
				.resolve("pvpkit").resolve(FILE_NAME);
	}

	/** Write the living-bot list. Never throws. */
	public static synchronized void save(List<BotRecord> bots) {
		Path path = filePath();
		StringBuilder sb = new StringBuilder("{\n  \"bots\": [\n");
		for (int i = 0; i < bots.size(); i++) {
			BotRecord b = bots.get(i);
			sb.append("    { \"name\": \"").append(escape(b.name()))
					.append("\", \"main\": ").append(b.main())
					.append(", \"world\": \"").append(escape(b.world()))
					.append("\", \"x\": ").append(b.x())
					.append(", \"y\": ").append(b.y())
					.append(", \"z\": ").append(b.z()).append(" }");
			if (i + 1 < bots.size()) {
				sb.append(",");
			}
			sb.append('\n');
		}
		sb.append("  ]\n}\n");
		try {
			Files.createDirectories(path.getParent());
			Files.writeString(path, sb.toString(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			DockMod.LOGGER.warn("[Dok] Could not save bot list to {}: {}", path, e.toString());
		}
	}

	/** Read the persisted bot list. Empty list when missing/unreadable. */
	public static synchronized List<BotRecord> load() {
		Path path = filePath();
		if (!Files.exists(path)) {
			return List.of();
		}
		try {
			return parse(Files.readString(path, StandardCharsets.UTF_8));
		} catch (IOException e) {
			DockMod.LOGGER.warn("[Dok] Could not load bot list from {}: {}", path, e.toString());
			return List.of();
		}
	}

	private static String escape(String s) {
		return s.replace("\\", "\\\\").replace("\"", "\\\"");
	}

	/** Minimal parser for the fixed bots.json shape written by {@link #save}. */
	static List<BotRecord> parse(String json) {
		List<BotRecord> out = new ArrayList<>();
		int idx = 0;
		while (true) {
			int n = json.indexOf("\"name\"", idx);
			if (n < 0) {
				break;
			}
			String name = stringAfterColon(json, n);
			int m = json.indexOf("\"main\"", n);
			boolean main = m >= 0 && json.substring(m, Math.min(json.length(), m + 20)).contains("true");
			int w = json.indexOf("\"world\"", n);
			String world = w < 0 ? "minecraft:overworld" : stringAfterColon(json, w);
			double x = numberAfter(json, json.indexOf("\"x\"", n));
			double y = numberAfter(json, json.indexOf("\"y\"", n));
			double z = numberAfter(json, json.indexOf("\"z\"", n));
			if (name != null && !name.isEmpty() && world != null) {
				out.add(new BotRecord(name, main, world, x, y, z));
			}
			idx = n + 6;
		}
		return out;
	}

	private static String stringAfterColon(String json, int keyIdx) {
		if (keyIdx < 0) {
			return null;
		}
		int colon = json.indexOf(':', keyIdx);
		if (colon < 0) {
			return null;
		}
		int start = json.indexOf('"', colon + 1);
		if (start < 0) {
			return null;
		}
		int end = json.indexOf('"', start + 1);
		return end < 0 ? null : json.substring(start + 1, end);
	}

	private static double numberAfter(String json, int keyIdx) {
		if (keyIdx < 0) {
			return 0.0;
		}
		int colon = json.indexOf(':', keyIdx);
		if (colon < 0) {
			return 0.0;
		}
		int i = colon + 1;
		while (i < json.length() && (json.charAt(i) == ' ' || json.charAt(i) == '\t')) {
			i++;
		}
		int j = i;
		while (j < json.length() && "-+.0123456789eE".indexOf(json.charAt(j)) >= 0) {
			j++;
		}
		try {
			return Double.parseDouble(json.substring(i, j));
		} catch (NumberFormatException e) {
			return 0.0;
		}
	}
}
