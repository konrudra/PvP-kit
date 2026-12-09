package com.rudra.pvpkit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Random-skin pool (option A from the rebuild plan).
 *
 * <p>A bot's skin is a <b>pre-signed</b> Mojang texture property
 * ({@code value} + {@code signature} + slim/classic flag). The pool is
 * loaded from {@code config/pvpkit/skins.json}:</p>
 * <pre>
 * { "skins": [
 *   { "value": "&lt;base64 texture value&gt;", "signature": "&lt;Mojang signature&gt;", "slim": false }
 * ] }
 * </pre>
 * <p>Only real signed properties render on a vanilla client — a
 * signature cannot be fabricated, and a bundled PNG in the jar does
 * NOT work (the client ignores unsigned textures). To add a skin,
 * upload a PNG to <a href="https://mineskin.org">MineSkin</a> (it
 * signs the texture for you) and paste the returned {@code value}
 * and {@code signature} into this file, then restart the server.</p>
 *
 * <p>Current state: the pool shipped EMPTY — the attempt to seed it by
 * uploading the user's own skin to MineSkin failed (the MineSkin v2
 * upload endpoint returned 404 and the v1 endpoint did not respond),
 * so no signed property exists yet. Spawns therefore FALL BACK to
 * copying the spawner's skin, exactly as before, and a spawn NEVER
 * fails because the pool is empty. See {@code skins.json.example} in
 * the project root for the file format.</p>
 */
public final class DockSkinPool {
	private DockSkinPool() {
	}

	/** One pre-signed skin entry. */
	public record SkinEntry(String value, String signature, boolean slim) {
	}

	private static final String FILE_NAME = "skins.json";

	private static List<SkinEntry> cached = null;

	/** Config file path: {@code <run dir>/config/pvpkit/skins.json}. */
	public static Path filePath() {
		return FabricLoader.getInstance().getConfigDir()
				.resolve("pvpkit").resolve(FILE_NAME);
	}

	/** Load (or reload) the pool. Never throws; empty list on any error. */
	public static synchronized List<SkinEntry> load() {
		Path path = filePath();
		List<SkinEntry> out = new ArrayList<>();
		try {
			if (!Files.exists(path)) {
				Files.createDirectories(path.getParent());
				Files.writeString(path, template(), StandardCharsets.UTF_8);
				DockMod.LOGGER.info("[Dok] Created empty skin pool template at {}", path);
			} else {
				String json = Files.readString(path, StandardCharsets.UTF_8);
				out.addAll(parse(json));
			}
		} catch (IOException e) {
			DockMod.LOGGER.warn("[Dok] Could not load skin pool from {}: {}", path, e.toString());
		}
		cached = List.copyOf(out);
		DockMod.LOGGER.info("[Dok] Skin pool loaded: {} signed skin(s)", out.size());
		return cached;
	}

	/** Pick a random entry, or null when the pool is empty. */
	public static SkinEntry randomPick(Random random) {
		List<SkinEntry> pool = cached == null ? load() : cached;
		if (pool.isEmpty()) {
			return null;
		}
		return pool.get(random.nextInt(pool.size()));
	}

	/** Number of signed skins in the pool (0 = spawner-skin fallback). */
	public static int size() {
		return cached == null ? load().size() : cached.size();
	}

	private static String template() {
		return "{\n"
				+ "  \"_comment\": \"Pre-signed Mojang texture properties for random bot skins. \"\n"
				+ "Upload a skin PNG to https://mineskin.org and paste the returned value + signature here. \"\n"
				+ "Bundled PNGs do NOT work (no signature). Empty pool = bots copy the spawner's skin.\",\n"
				+ "  \"skins\": []\n"
				+ "}\n";
	}

	/** Minimal parser for the fixed {"skins": [{value, signature, slim}]} shape. */
	static List<SkinEntry> parse(String json) {
		List<SkinEntry> out = new ArrayList<>();
		int idx = 0;
		while (true) {
			int v = json.indexOf("\"value\"", idx);
			if (v < 0) {
				break;
			}
			String value = stringAfterColon(json, v);
			int s = json.indexOf("\"signature\"", v);
			String signature = s < 0 ? "" : stringAfterColon(json, s);
			int slimIdx = json.indexOf("\"slim\"", v);
			boolean slim = slimIdx >= 0 && json.substring(slimIdx, Math.min(json.length(), slimIdx + 20))
					.contains("true");
			if (value != null && !value.isEmpty() && signature != null && !signature.isEmpty()) {
				out.add(new SkinEntry(value, signature, slim));
			}
			idx = v + 7;
		}
		return out;
	}

	private static String stringAfterColon(String json, int keyIdx) {
		int colon = json.indexOf(':', keyIdx);
		if (colon < 0) {
			return null;
		}
		int start = json.indexOf('"', colon + 1);
		if (start < 0) {
			return null;
		}
		StringBuilder sb = new StringBuilder();
		for (int i = start + 1; i < json.length(); i++) {
			char c = json.charAt(i);
			if (c == '\\' && i + 1 < json.length()) {
				sb.append(json.charAt(i + 1));
				i++;
			} else if (c == '"') {
				return sb.toString();
			} else {
				sb.append(c);
			}
		}
		return null;
	}
}
