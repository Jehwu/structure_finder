package dev.structurefinder;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import net.fabricmc.loader.api.FabricLoader;

/** 설정값 (config/structurefinder.properties 에 저장) */
public final class Config {
	public static final int[] SIZES = {64, 96, 128};
	public static final String[] SIZE_NAMES = {"작게", "보통", "크게"};
	public static final int[] RANGES = {128, 256, 512, 1024};

	public static boolean radarEnabled = true;
	public static boolean alertEnabled = true;
	/** 다이아/고대 잔해 표시 (기본 꺼짐) */
	public static boolean oresEnabled = false;
	public static boolean soundEnabled = true;
	/** 스포너 표시 (폐광·던전에 많아서 기본 꺼짐) */
	public static boolean spawnersEnabled = false;
	/** 내비 왼쪽 위 좌표 (GUI 좌표). -1 이면 기본 위치(오른쪽 위) */
	public static int radarX = -1;
	public static int radarY = -1;
	public static int sizeIndex = 1;
	public static int rangeIndex = 1;

	private Config() {}

	public static int size() { return SIZES[sizeIndex]; }
	public static int range() { return RANGES[rangeIndex]; }

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("structurefinder.properties");
	}

	public static void load() {
		Path f = file();
		if (!Files.exists(f)) return;
		Properties p = new Properties();
		try (Reader r = Files.newBufferedReader(f)) {
			p.load(r);
			radarEnabled = Boolean.parseBoolean(p.getProperty("radarEnabled", "true"));
			alertEnabled = Boolean.parseBoolean(p.getProperty("alertEnabled", "true"));
			oresEnabled = Boolean.parseBoolean(p.getProperty("oresEnabled", "false"));
			soundEnabled = Boolean.parseBoolean(p.getProperty("soundEnabled", "true"));
			spawnersEnabled = Boolean.parseBoolean(p.getProperty("spawnersEnabled", "false"));
			radarX = Integer.parseInt(p.getProperty("radarX", "-1"));
			radarY = Integer.parseInt(p.getProperty("radarY", "-1"));
			sizeIndex = clamp(Integer.parseInt(p.getProperty("sizeIndex", "1")), SIZES.length);
			rangeIndex = clamp(Integer.parseInt(p.getProperty("rangeIndex", "1")), RANGES.length);
		} catch (Exception e) {
			// 설정 파일이 깨졌으면 기본값 사용
		}
	}

	public static void save() {
		Properties p = new Properties();
		p.setProperty("radarEnabled", String.valueOf(radarEnabled));
		p.setProperty("alertEnabled", String.valueOf(alertEnabled));
		p.setProperty("oresEnabled", String.valueOf(oresEnabled));
		p.setProperty("soundEnabled", String.valueOf(soundEnabled));
		p.setProperty("spawnersEnabled", String.valueOf(spawnersEnabled));
		p.setProperty("radarX", String.valueOf(radarX));
		p.setProperty("radarY", String.valueOf(radarY));
		p.setProperty("sizeIndex", String.valueOf(sizeIndex));
		p.setProperty("rangeIndex", String.valueOf(rangeIndex));
		try {
			Files.createDirectories(file().getParent());
			try (Writer w = Files.newBufferedWriter(file())) {
				p.store(w, "Structure Finder settings");
			}
		} catch (Exception e) {
			// 저장 실패는 무시
		}
	}

	private static int clamp(int v, int len) {
		return Math.max(0, Math.min(len - 1, v));
	}
}
