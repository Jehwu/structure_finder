package dev.structurefinder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * 정확도용 판별: "기준 블록"(덫 갈고리, 화분 버섯, 화로 등)을 찾으면
 * 그 주변 상자 범위를 직접 세어서 구조물 모양이 맞을 때만 인정.
 * 청크 하나만 보고 판단하던 예전 방식보다 훨씬 덜 틀림.
 */
public final class AnchorRules {
	static final class Rule {
		final StructureType type;
		final Set<Block> anchors;
		final int radius; // 가로 반경
		final int down, up; // 세로 범위
		final Map<Block, Integer> required = new HashMap<>();
		/** 위치는 이 블록들의 중심으로 계산 */
		final Block centerBlock;

		Rule(StructureType type, Set<Block> anchors, int radius, int down, int up, Block centerBlock) {
			this.type = type;
			this.anchors = anchors;
			this.radius = radius;
			this.down = down;
			this.up = up;
			this.centerBlock = centerBlock;
		}

		Rule need(Block b, int min) { required.put(b, min); return this; }
	}

	static final List<Rule> RULES = List.of(
			// 정글 사원: 덫/퍼즐 블록 주변에 이끼 낀 조약돌·조약돌이 잔뜩 + 끈끈이 피스톤 여러 개
			// (던전도 이끼 낀 조약돌이 있지만 끈끈이 피스톤이 없어서 걸러짐)
			new Rule(StructureType.JUNGLE_TEMPLE, Set.of(Blocks.TRIPWIRE_HOOK, Blocks.STICKY_PISTON), 12, 10, 10, Blocks.MOSSY_COBBLESTONE)
					.need(Blocks.MOSSY_COBBLESTONE, 40).need(Blocks.COBBLESTONE, 40).need(Blocks.STICKY_PISTON, 2),
			// 마녀 오두막: 화분 빨간 버섯 주변에 가마솥 + 가문비나무 판자 + 참나무 원목 기둥
			new Rule(StructureType.WITCH_HUT, Set.of(Blocks.POTTED_RED_MUSHROOM), 7, 7, 4, Blocks.SPRUCE_PLANKS)
					.need(Blocks.CAULDRON, 1).need(Blocks.SPRUCE_PLANKS, 20).need(Blocks.OAK_LOG, 4),
			// 이글루: 화로 바로 주변이 눈 블록 돔 + 제작대
			new Rule(StructureType.IGLOO, Set.of(Blocks.FURNACE), 5, 3, 4, Blocks.SNOW_BLOCK)
					.need(Blocks.SNOW_BLOCK, 40).need(Blocks.CRAFTING_TABLE, 1));

	/** 기준 블록 → 규칙 */
	static final Map<Block, Rule> BY_ANCHOR = new HashMap<>();

	static {
		for (Rule r : RULES) {
			for (Block b : r.anchors) {
				BY_ANCHOR.put(b, r);
			}
		}
	}

	private AnchorRules() {}

	/** 맞으면 구조물 중심 [x, y, z], 아니면 null */
	static int[] verify(ClientLevel level, Rule r, int ax, int ay, int az) {
		Map<Block, Integer> counts = new HashMap<>();
		long sx = 0, sy = 0, sz = 0;
		int n = 0;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = ax - r.radius; x <= ax + r.radius; x++) {
			for (int z = az - r.radius; z <= az + r.radius; z++) {
				for (int y = ay - r.down; y <= ay + r.up; y++) {
					pos.set(x, y, z);
					Block b = level.getBlockState(pos).getBlock();
					if (!r.required.containsKey(b)) continue;
					counts.merge(b, 1, Integer::sum);
					if (b == r.centerBlock) {
						sx += x;
						sy += y;
						sz += z;
						n++;
					}
				}
			}
		}
		for (Map.Entry<Block, Integer> e : r.required.entrySet()) {
			if (counts.getOrDefault(e.getKey(), 0) < e.getValue()) return null;
		}
		if (n == 0) return new int[] {ax, ay, az};
		return new int[] {(int) (sx / n), (int) (sy / n), (int) (sz / n)};
	}
}
