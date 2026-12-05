package dev.structurefinder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 그 구조물에만 있는 블록이 없는 구조물은 "한 청크 안에 이 블록들이 같이 있으면" 으로 판별.
 * 플레이어 건축물이 비슷하면 잘못 잡을 수 있음.
 */
public final class ComboRules {
	/** 한 청크 안에서 만족해야 하는 조건 */
	static final class Rule {
		final StructureType type;
		/** 전부 최소 개수 이상 있어야 함 */
		final Map<Block, Integer> required = new HashMap<>();
		/** 이 중 하나라도 있어야 함 (비어 있으면 검사 안 함) */
		final Set<Block> anyOf = new HashSet<>();
		/** 이 개수를 넘으면 안 됨 (비슷한 다른 구조물과 구분용) */
		final Map<Block, Integer> maxCount = new HashMap<>();

		Rule(StructureType type) {
			this.type = type;
		}

		Rule need(Block b, int min) { required.put(b, min); return this; }
		Rule any(Block... bs) { anyOf.addAll(List.of(bs)); return this; }
		Rule max(Block b, int max) { maxCount.put(b, max); return this; }
	}

	/** 난파선: 물에 잠긴 나무 계단/반블록/울타리/다락문 */
	private static final Set<Block> SHIP_WOOD = new HashSet<>(List.of(
			Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.OAK_FENCE, Blocks.OAK_TRAPDOOR,
			Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_TRAPDOOR,
			Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.DARK_OAK_FENCE, Blocks.DARK_OAK_TRAPDOOR,
			Blocks.BIRCH_STAIRS, Blocks.BIRCH_SLAB, Blocks.BIRCH_FENCE, Blocks.BIRCH_TRAPDOOR,
			Blocks.JUNGLE_STAIRS, Blocks.JUNGLE_SLAB, Blocks.JUNGLE_FENCE, Blocks.JUNGLE_TRAPDOOR,
			Blocks.ACACIA_STAIRS, Blocks.ACACIA_SLAB, Blocks.ACACIA_FENCE, Blocks.ACACIA_TRAPDOOR));
	private static final int SHIPWRECK_MIN = 12;

	/** 오버월드 규칙 (순서 중요: 대저택을 전초기지보다 먼저 검사)
	 *  정글 사원 / 마녀 오두막 / 이글루는 AnchorRules에서 주변을 직접 세서 더 정확하게 판별 */
	static final List<Rule> OVERWORLD = List.of(
			new Rule(StructureType.MANSION)
					.need(Blocks.DARK_OAK_PLANKS, 120).need(Blocks.COBBLESTONE, 40).need(Blocks.BIRCH_PLANKS, 20).need(Blocks.DARK_OAK_LOG, 10),
			new Rule(StructureType.OUTPOST)
					.need(Blocks.DARK_OAK_LOG, 12).need(Blocks.BIRCH_PLANKS, 30).need(Blocks.COBBLESTONE, 15).need(Blocks.DARK_OAK_FENCE, 6)
					.max(Blocks.DARK_OAK_PLANKS, 40));

	/** 규칙에 나오는 모든 블록 (빠른 건너뛰기용) */
	static final Set<Block> ALL_BLOCKS = new HashSet<>();

	static {
		for (Rule r : OVERWORLD) {
			ALL_BLOCKS.addAll(r.required.keySet());
			ALL_BLOCKS.addAll(r.anyOf);
			ALL_BLOCKS.addAll(r.maxCount.keySet());
		}
		ALL_BLOCKS.addAll(SHIP_WOOD);
	}

	private ComboRules() {}

	static boolean isShipWood(BlockState state) {
		return SHIP_WOOD.contains(state.getBlock()) && !state.getFluidState().isEmpty();
	}

	/** 청크 하나를 검사하는 동안 블록 개수를 세는 계산기 */
	static final class Counter {
		final Map<Block, Integer> counts = new HashMap<>();
		/** 블록 종류별 좌표 합 [x, y, z] */
		final Map<Block, long[]> sums = new HashMap<>();
		int shipCount;
		long shipX, shipY, shipZ;

		void add(BlockState state, int x, int y, int z) {
			Block b = state.getBlock();
			if (!ALL_BLOCKS.contains(b)) return;
			counts.merge(b, 1, Integer::sum);
			long[] sum = sums.computeIfAbsent(b, k -> new long[3]);
			sum[0] += x;
			sum[1] += y;
			sum[2] += z;
			if (isShipWood(state)) {
				shipCount++;
				shipX += x;
				shipY += y;
				shipZ += z;
			}
		}

		/** 만족한 구조물과 위치 [x, y, z] 목록. 위치는 그 규칙에 쓰인 블록들의 중심 */
		List<Object[]> results() {
			List<Object[]> out = new ArrayList<>();
			for (Rule r : OVERWORLD) {
				if (matches(r)) {
					long sx = 0, sy = 0, sz = 0;
					int n = 0;
					for (Block b : r.required.keySet()) {
						long[] sum = sums.get(b);
						sx += sum[0];
						sy += sum[1];
						sz += sum[2];
						n += counts.get(b);
					}
					out.add(new Object[] {r.type, (int) (sx / n), (int) (sy / n), (int) (sz / n)});
					break; // 한 청크엔 한 구조물만
				}
			}
			if (shipCount >= SHIPWRECK_MIN) {
				out.add(new Object[] {StructureType.SHIPWRECK, (int) (shipX / shipCount), (int) (shipY / shipCount), (int) (shipZ / shipCount)});
			}
			return out;
		}

		private boolean matches(Rule r) {
			for (Map.Entry<Block, Integer> e : r.required.entrySet()) {
				if (counts.getOrDefault(e.getKey(), 0) < e.getValue()) return false;
			}
			for (Map.Entry<Block, Integer> e : r.maxCount.entrySet()) {
				if (counts.getOrDefault(e.getKey(), 0) > e.getValue()) return false;
			}
			if (!r.anyOf.isEmpty()) {
				boolean found = false;
				for (Block b : r.anyOf) {
					if (counts.getOrDefault(b, 0) > 0) {
						found = true;
						break;
					}
				}
				if (!found) return false;
			}
			return true;
		}
	}
}
