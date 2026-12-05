package dev.structurefinder;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * 구조물 종류와, 그 구조물에서만(거의) 나오는 "표시 블록" 목록.
 * minHits: 이 개수 이상 발견돼야 구조물로 인정 (플레이어 건축물 오탐 줄이기)
 * mergeRadius: 이 거리 안의 표시 블록은 같은 구조물로 묶음
 */
public enum StructureType {
	// 오버월드
	VILLAGE("마을", ChatFormatting.GREEN, Level.OVERWORLD, 1, 80, List.of(Blocks.BELL)),
	STRONGHOLD("요새", ChatFormatting.LIGHT_PURPLE, Level.OVERWORLD, 1, 64, List.of(Blocks.END_PORTAL_FRAME)),
	ANCIENT_CITY("고대 도시", ChatFormatting.DARK_AQUA, Level.OVERWORLD, 1, 96, List.of(Blocks.REINFORCED_DEEPSLATE)),
	TRIAL_CHAMBERS("시련의 회당", ChatFormatting.GOLD, Level.OVERWORLD, 1, 64, List.of(Blocks.TRIAL_SPAWNER, Blocks.VAULT)),
	OCEAN_MONUMENT("해저 신전", ChatFormatting.AQUA, Level.OVERWORLD, 20, 48, List.of(Blocks.DARK_PRISMARINE)),
	ARCHAEOLOGY("고고학 유적", ChatFormatting.YELLOW, Level.OVERWORLD, 1, 32, List.of(Blocks.SUSPICIOUS_SAND, Blocks.SUSPICIOUS_GRAVEL)),
	SPAWNER("스포너", ChatFormatting.RED, Level.OVERWORLD, 1, 8, List.of(Blocks.SPAWNER)),
	RUINED_PORTAL("폐허가 된 포탈", ChatFormatting.DARK_PURPLE, Level.OVERWORLD, 1, 16, List.of(Blocks.CRYING_OBSIDIAN)),
	// 블록 조합으로 찾는 구조물 (ComboRules 참고)
	MANSION("삼림 대저택", ChatFormatting.DARK_RED, Level.OVERWORLD, 1, 64, List.of()),
	OUTPOST("약탈자 전초기지", ChatFormatting.GRAY, Level.OVERWORLD, 1, 48, List.of()),
	JUNGLE_TEMPLE("정글 사원", ChatFormatting.DARK_GREEN, Level.OVERWORLD, 1, 24, List.of()),
	SHIPWRECK("난파선", ChatFormatting.BLUE, Level.OVERWORLD, 1, 32, List.of()),
	IGLOO("이글루", ChatFormatting.WHITE, Level.OVERWORLD, 1, 16, List.of()),
	WITCH_HUT("마녀 오두막", ChatFormatting.DARK_GRAY, Level.OVERWORLD, 1, 16, List.of()),
	// 묻힌 보물: 청크 안 (9, 9) 위치에 흙/모래에 파묻힌 상자 (StructureFinderClient에서 판별)
	BURIED_TREASURE("묻힌 보물", ChatFormatting.GOLD, Level.OVERWORLD, 1, 8, List.of()),

	// 네더
	FORTRESS("네더 요새", ChatFormatting.DARK_RED, Level.NETHER, 6, 96, List.of(Blocks.NETHER_BRICK_FENCE)),
	BASTION("피글린 보루", ChatFormatting.GOLD, Level.NETHER, 40, 64, List.of(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.GILDED_BLACKSTONE)),
	NETHER_SPAWNER("스포너", ChatFormatting.RED, Level.NETHER, 1, 8, List.of(Blocks.SPAWNER)),
	NETHER_RUINED_PORTAL("폐허가 된 포탈", ChatFormatting.DARK_PURPLE, Level.NETHER, 1, 16, List.of(Blocks.CRYING_OBSIDIAN)),

	// 광물 (설정에서 켜야 표시됨)
	DIAMOND("다이아", ChatFormatting.AQUA, Level.OVERWORLD, 1, 4, List.of(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE)),
	ANCIENT_DEBRIS("고대 잔해", ChatFormatting.GOLD, Level.NETHER, 1, 4, List.of(Blocks.ANCIENT_DEBRIS)),

	// 엔드
	END_CITY("엔드 도시", ChatFormatting.LIGHT_PURPLE, Level.END, 30, 64, List.of(Blocks.PURPUR_BLOCK, Blocks.PURPUR_PILLAR));

	public final String name;
	public final ChatFormatting color;
	public final ResourceKey<Level> dimension;
	public final int minHits;
	public final int mergeRadius;
	public final List<Block> blocks;

	StructureType(String name, ChatFormatting color, ResourceKey<Level> dimension, int minHits, int mergeRadius, List<Block> blocks) {
		this.name = name;
		this.color = color;
		this.dimension = dimension;
		this.minHits = minHits;
		this.mergeRadius = mergeRadius;
		this.blocks = blocks;
	}

	/** 광물인지 (광물은 설정에서 켰을 때만 표시, 발견 알림 없음) */
	public boolean isOre() {
		return this == DIAMOND || this == ANCIENT_DEBRIS;
	}

	/** 스포너 (설정에서 켰을 때만 표시, 발견 알림 없음) */
	public boolean isSpawner() {
		return this == SPAWNER || this == NETHER_SPAWNER;
	}

	/** 희귀 구조물 (발견하면 종소리 추가) */
	public boolean isRare() {
		return this == STRONGHOLD || this == ANCIENT_CITY || this == TRIAL_CHAMBERS || this == MANSION
				|| this == OCEAN_MONUMENT || this == BASTION || this == END_CITY || this == BURIED_TREASURE;
	}

	/** HUD 글자 색 (ARGB) */
	public int argb() {
		if (this == ANCIENT_DEBRIS) return 0xFF9A6B4F; // 갈색
		int rgb = switch (color) {
			case GREEN -> 0x55FF55;
			case LIGHT_PURPLE -> 0xFF55FF;
			case DARK_AQUA -> 0x00AAAA;
			case GOLD -> 0xFFAA00;
			case AQUA -> 0x55FFFF;
			case YELLOW -> 0xFFFF55;
			case RED -> 0xFF5555;
			case DARK_PURPLE -> 0xAA00AA;
			case DARK_RED -> 0xAA0000;
			case GRAY -> 0xAAAAAA;
			case DARK_GREEN -> 0x00AA00;
			case BLUE -> 0x5555FF;
			case DARK_GRAY -> 0x555555;
			default -> 0xFFFFFF;
		};
		return 0xFF000000 | rgb;
	}
}
