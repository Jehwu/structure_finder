package dev.structurefinder;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

public class StructureFinderClient implements ClientModInitializer {
	public static StructureFinderClient INSTANCE;

	/** 한 틱에 검사할 청크 수. 들어온 청크를 최대한 빨리 전부 검사 */
	private static final int CHUNKS_PER_TICK = 16;
	/** 발견 알림이 떠 있는 시간 (틱, 20틱 = 1초) */
	private static final int POPUP_TICKS = 60;

	private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

	/** 발견한 구조물 하나 */
	static final class Found {
		final StructureType type;
		long sumX, sumY, sumZ;
		int hits;
		boolean announced;
		/** 구조물로 확정된 시각 (내비에서 퍼지는 원 효과용) */
		long foundAt;
		/** 처음 찾은 블록 위치 (광물을 캤는지 확인용) */
		int firstX, firstY, firstZ;

		Found(StructureType type) {
			this.type = type;
		}

		int x() { return (int) (sumX / hits); }
		int y() { return (int) (sumY / hits); }
		int z() { return (int) (sumZ / hits); }
		boolean confirmed() { return hits >= type.minHits; }
	}

	/** 차원별 데이터 */
	static final class DimData {
		final List<Found> found = new ArrayList<>();
		final Set<Long> scannedChunks = new HashSet<>();
	}

	private record Pending(ClientLevel level, LevelChunk chunk) {}

	/** 기준 블록을 찾아서 주변 확인을 기다리는 후보 */
	private static final class Candidate {
		final ClientLevel level;
		final AnchorRules.Rule rule;
		final int x, y, z;
		int tries;
		int wait;

		Candidate(ClientLevel level, AnchorRules.Rule rule, int x, int y, int z) {
			this.level = level;
			this.rule = rule;
			this.x = x;
			this.y = y;
			this.z = z;
		}
	}

	private final List<Candidate> candidates = new ArrayList<>();

	private final Map<ResourceKey<Level>, DimData> data = new HashMap<>();
	private final ArrayDeque<Pending> queue = new ArrayDeque<>();
	private final Map<ResourceKey<Level>, Map<Block, StructureType>> signatures = new HashMap<>();

	/** 체력바 위에 띄울 발견 알림 대기열 */
	private final ArrayDeque<Found> popups = new ArrayDeque<>();
	private int popupTimer = 0;

	private boolean openSettingsNextTick = false;
	private int oreCheckTimer = 0;
	/** 지금 떠 있는 알림이 뜬 시각 (부드러운 애니메이션용) */
	private long popupStart = 0;
	/** 발견 효과음 진행 단계 (-1 = 재생 안 함) */
	private int soundStep = -1;
	private boolean soundRare = false;

	@Override
	public void onInitializeClient() {
		INSTANCE = this;
		Config.load();

		for (StructureType type : StructureType.values()) {
			Map<Block, StructureType> map = signatures.computeIfAbsent(type.dimension, k -> new HashMap<>());
			for (Block b : type.blocks) {
				map.put(b, type);
			}
		}

		ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> queue.add(new Pending(level, chunk)));

		ClientTickEvents.END_CLIENT_TICK.register(this::onTick);

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("structurefinder", "hud"), (graphics, deltaTracker) -> renderHud(graphics));

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
			dispatcher.register(ClientCommands.literal("sf")
					.executes(ctx -> listAll(ctx.getSource()))
					.then(ClientCommands.literal("config").executes(ctx -> openSettings()))
					.then(ClientCommands.literal("설정").executes(ctx -> openSettings()))
					.then(ClientCommands.literal("clear").executes(ctx -> {
						data.clear();
						ctx.getSource().sendFeedback(prefix().append(Component.literal("기록을 지웠어요. 이제부터 새로 로드되는 청크만 검사해요.")));
						return 1;
					})));
		});
	}

	private int openSettings() {
		// 채팅창이 닫힌 다음 틱에 설정 화면을 열어야 바로 안 닫힘
		openSettingsNextTick = true;
		return 1;
	}

	// ───────── 청크 검사 ─────────

	private void onTick(Minecraft mc) {
		if (openSettingsNextTick) {
			openSettingsNextTick = false;
			mc.gui.setScreen(new SettingsScreen());
		}

		if (popupTimer > 0) popupTimer--;
		if (popupTimer == 0 && !popups.isEmpty()) {
			popups.poll();
			if (!popups.isEmpty()) {
				popupTimer = POPUP_TICKS;
				popupStart = System.currentTimeMillis();
			}
		}
		tickSound(mc);

		ClientLevel level = mc.level;
		if (level == null) {
			// 서버에서 나가면 기록 초기화
			data.clear();
			queue.clear();
			candidates.clear();
			popups.clear();
			popupTimer = 0;
			return;
		}

		if (++oreCheckTimer >= 20) {
			oreCheckTimer = 0;
			removeMinedOres(mc, level);
		}

		verifyCandidates(level);

		for (int i = 0; i < CHUNKS_PER_TICK && !queue.isEmpty(); i++) {
			Pending p = queue.poll();
			if (p.level() != level) continue; // 이미 다른 차원/월드로 이동함
			scanChunk(level, p.chunk());
		}
	}

	/** 발견 효과음: 띠-리-링 (희귀 구조물은 마지막에 종소리) */
	private void tickSound(Minecraft mc) {
		if (soundStep < 0) return;
		float pitch = switch (soundStep) {
			case 0 -> 1.0F;
			case 3 -> 1.26F;
			case 6 -> 1.5F;
			default -> 0F;
		};
		if (pitch > 0) {
			mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), pitch, 0.6F));
		}
		if (soundStep == 6 && soundRare) {
			mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, 0.5F));
		}
		soundStep++;
		if (soundStep > 6) soundStep = -1;
	}

	/** 내 근처(64칸)에 있는 광물이 캐져서 없어졌으면 목록에서 지움 */
	private void removeMinedOres(Minecraft mc, ClientLevel level) {
		DimData dd = data.get(level.dimension());
		if (dd == null || mc.player == null) return;
		double px = mc.player.getX();
		double pz = mc.player.getZ();
		dd.found.removeIf(f -> {
			if (!f.type.isOre()) return false;
			double dx = f.firstX - px;
			double dz = f.firstZ - pz;
			if (dx * dx + dz * dz > 64 * 64) return false; // 멀면 청크가 안 불러와졌을 수 있어서 확인 안 함
			Block b = level.getBlockState(new BlockPos(f.firstX, f.firstY, f.firstZ)).getBlock();
			return !f.type.blocks.contains(b);
		});
	}

	private void scanChunk(ClientLevel level, LevelChunk chunk) {
		ResourceKey<Level> dim = level.dimension();
		Map<Block, StructureType> sig = signatures.get(dim);
		if (sig == null) return; // 모드/커스텀 차원은 무시

		DimData dd = data.computeIfAbsent(dim, k -> new DimData());
		int cx = chunk.getPos().x();
		int cz = chunk.getPos().z();
		long key = ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
		if (!dd.scannedChunks.add(key)) return; // 이미 검사한 청크

		int baseX = cx << 4;
		int baseZ = cz << 4;
		LevelChunkSection[] sections = chunk.getSections();
		// 오버월드는 블록 조합 구조물도 같이 검사
		ComboRules.Counter combo = dim == Level.OVERWORLD ? new ComboRules.Counter() : null;

		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection section = sections[i];
			if (section == null || section.hasOnlyAir()) continue;
			// 팔레트로 빠르게 건너뛰기: 표시 블록이 하나도 없으면 패스
			if (!section.maybeHas(state -> sig.containsKey(state.getBlock())
					|| (combo != null && (ComboRules.ALL_BLOCKS.contains(state.getBlock()) || state.getBlock() == Blocks.CHEST
							|| AnchorRules.BY_ANCHOR.containsKey(state.getBlock()))))) continue;

			int baseY = chunk.getSectionYFromSectionIndex(i) << 4;
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						BlockState state = section.getBlockState(x, y, z);
						StructureType type = sig.get(state.getBlock());
						if (type != null) {
							record(dd, type, baseX + x, baseY + y, baseZ + z);
						}
						if (combo != null) {
							combo.add(state, baseX + x, baseY + y, baseZ + z);
						}
						// 정확도용: 기준 블록이면 주변을 직접 세는 후보로 등록
						if (combo != null) {
							AnchorRules.Rule ar = AnchorRules.BY_ANCHOR.get(state.getBlock());
							if (ar != null) addCandidate(level, dd, ar, baseX + x, baseY + y, baseZ + z);
						}
						// 묻힌 보물: 항상 청크 안 (9, 9)에 생기고, 주변이 막혀 있음
						if (combo != null && x == 9 && z == 9 && state.getBlock() == Blocks.CHEST
								&& isBuried(chunk, baseX + x, baseY + y, baseZ + z)) {
							record(dd, StructureType.BURIED_TREASURE, baseX + x, baseY + y, baseZ + z);
						}
					}
				}
			}
		}

		if (combo != null) {
			for (Object[] r : combo.results()) {
				record(dd, (StructureType) r[0], (int) r[1], (int) r[2], (int) r[3]);
			}
		}
	}

	private void addCandidate(ClientLevel level, DimData dd, AnchorRules.Rule r, int x, int y, int z) {
		// 이미 찾은 같은 구조물 근처거나, 비슷한 후보가 이미 있으면 건너뜀
		long r2 = (long) r.type.mergeRadius * r.type.mergeRadius;
		for (Found f : dd.found) {
			if (f.type != r.type) continue;
			long dx = f.x() - x;
			long dz = f.z() - z;
			if (dx * dx + dz * dz <= r2) return;
		}
		for (Candidate c : candidates) {
			if (c.rule == r && Math.abs(c.x - x) <= 6 && Math.abs(c.z - z) <= 6 && Math.abs(c.y - y) <= 6) return;
		}
		candidates.add(new Candidate(level, r, x, y, z));
	}

	/** 후보 몇 개씩 주변을 세어서 확인. 주변 청크가 아직 안 왔을 수 있어서 실패하면 2초 뒤 다시 (최대 10번) */
	private void verifyCandidates(ClientLevel level) {
		int budget = 3;
		for (int i = 0; i < candidates.size() && budget > 0; i++) {
			Candidate c = candidates.get(i);
			if (c.level != level) {
				candidates.remove(i--);
				continue;
			}
			if (c.wait > 0) {
				c.wait--;
				continue;
			}
			budget--;
			int[] center = AnchorRules.verify(level, c.rule, c.x, c.y, c.z);
			if (center != null) {
				DimData dd = data.computeIfAbsent(level.dimension(), k -> new DimData());
				record(dd, c.rule.type, center[0], center[1], center[2]);
				candidates.remove(i--);
			} else if (++c.tries >= 10) {
				candidates.remove(i--);
			} else {
				c.wait = 40;
			}
		}
	}

	/** 상자 위아래·사방이 전부 흙/모래/돌 같은 단단한 블록이면 묻힌 것 (공기·물·다른 상자 없음) */
	private static boolean isBuried(LevelChunk chunk, int x, int y, int z) {
		int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
		int solid = 0;
		for (int[] d : dirs) {
			Block b = chunk.getBlockState(new BlockPos(x + d[0], y + d[1], z + d[2])).getBlock();
			if (b == Blocks.SAND || b == Blocks.SANDSTONE || b == Blocks.GRAVEL || b == Blocks.STONE
					|| b == Blocks.DIRT || b == Blocks.RED_SAND || b == Blocks.CLAY || b == Blocks.DEEPSLATE
					|| b == Blocks.TUFF || b == Blocks.GRANITE || b == Blocks.DIORITE || b == Blocks.ANDESITE) {
				solid++;
			}
		}
		return solid >= 5;
	}

	private void record(DimData dd, StructureType type, int x, int y, int z) {
		Found target = null;
		long r2 = (long) type.mergeRadius * type.mergeRadius;
		for (Found f : dd.found) {
			if (f.type != type) continue;
			long dx = f.x() - x;
			long dz = f.z() - z;
			if (dx * dx + dz * dz <= r2) {
				target = f;
				break;
			}
		}
		if (target == null) {
			target = new Found(type);
			target.firstX = x;
			target.firstY = y;
			target.firstZ = z;
			dd.found.add(target);
		}
		target.sumX += x;
		target.sumY += y;
		target.sumZ += z;
		target.hits++;

		if (target.confirmed() && !target.announced) {
			target.announced = true;
			target.foundAt = System.currentTimeMillis();
			if (Config.alertEnabled && !type.isOre() && !type.isSpawner()) {
				popups.add(target);
				if (popups.size() == 1) {
					popupTimer = POPUP_TICKS;
					popupStart = target.foundAt;
				}
			}
			if (Config.soundEnabled && !type.isOre() && !type.isSpawner()) {
				soundStep = 0;
				soundRare = type.isRare();
			}
		}
	}

	// ───────── 화면 표시 ─────────

	private List<Found> nearby(Minecraft mc) {
		if (mc.level == null || mc.player == null) return List.of();
		DimData dd = data.get(mc.level.dimension());
		if (dd == null) return List.of();
		LocalPlayer player = mc.player;
		List<Found> list = new ArrayList<>();
		for (Found f : dd.found) {
			if (!f.confirmed()) continue;
			if (f.type.isOre() && !Config.oresEnabled) continue;
			if (f.type.isSpawner() && !Config.spawnersEnabled) continue;
			list.add(f);
		}
		list.sort(Comparator.comparingInt(f -> distance(player, f)));
		return list;
	}

	private void renderHud(GuiGraphicsExtractor graphics) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		// 설정 화면에서는 설정 화면이 직접 내비를 그림
		if (mc.gui.screen() instanceof SettingsScreen) return;

		if (Config.radarEnabled) {
			int size = Config.size();
			int[] pos = radarPos(graphics.guiWidth(), graphics.guiHeight());
			renderRadar(graphics, pos[0], pos[1], size);
		}
		renderPopup(graphics);
	}

	/** 저장된 위치를 화면 안으로 맞춘 내비 위치 (아래 글자 두 줄 자리까지 포함) */
	public static int[] radarPos(int screenW, int screenH) {
		int size = Config.size();
		int x = Config.radarX < 0 ? screenW - size - 6 : Config.radarX;
		int y = Config.radarY < 0 ? 6 : Config.radarY;
		x = Math.max(2, Math.min(screenW - size - 2, x));
		y = Math.max(2, Math.min(screenH - size - 54, y));
		return new int[] {x, y};
	}

	/** 그림자 있는 가운데 정렬 글씨 (바닐라 HUD 글씨처럼) */
	private static void shadowText(GuiGraphicsExtractor g, Font font, String text, int cx, int y, int color) {
		g.text(font, text, cx - font.width(text) / 2, y, color, true);
	}

	/** 내비: 마크 툴팁 스타일 네모 창, 내가 보는 방향이 위쪽, 구조물은 고유 색 점 */
	public void renderRadar(GuiGraphicsExtractor g, int x, int y, int size) {
		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;
		LocalPlayer player = mc.player;

		int cx = x + size / 2;
		int cy = y + size / 2;
		int radius = size / 2;

		// 바닐라 툴팁 느낌: 짙은 남보라 배경 + 보라 테두리
		g.fill(x - 1, y, x + size + 1, y + size, 0xF8100010);
		g.fill(x, y - 1, x + size, y + size + 1, 0xF8100010);
		g.fill(x, y, x + size, y + 1, 0x805000FF);
		g.fill(x, y + size - 1, x + size, y + size, 0x8028007F);
		g.fill(x, y + 1, x + 1, y + size - 1, 0x803C00BF);
		g.fill(x + size - 1, y + 1, x + size, y + size - 1, 0x803C00BF);
		// 옅은 십자선
		g.fill(cx, y + 3, cx + 1, y + size - 3, 0x18FFFFFF);
		g.fill(x + 3, cy, x + size - 3, cy + 1, 0x18FFFFFF);

		if (player == null) {
			shadowText(g, font, "내비", cx, cy - 4, 0xFFFFFFFF);
			return;
		}

		double yaw = Math.toRadians(player.getYRot());
		double sin = Math.sin(yaw);
		double cos = Math.cos(yaw);
		double half = radius - 6;
		double scale = half / Config.range();

		List<Found> list = nearby(mc);

		// 광물: 너무 많으면 안 보이니까 가장 가까운 5곳만, 작고 흐린 점으로
		int oreShown = 0;
		int oreTotal = 0;
		Found nearestOre = null;
		List<Found> structures = new ArrayList<>();
		for (Found f : list) {
			if (f.type.isOre()) {
				oreTotal++;
				if (nearestOre == null) nearestOre = f;
				if (oreShown < 5) {
					oreShown++;
					int[] p = dotPos(player, f, cx, cy, half, scale, sin, cos);
					Icons.drawCentered(g, f.type, p[0], p[1]);
				}
			} else {
				structures.add(f);
			}
		}

		// 구조물: 크게, 검은 테두리. 가장 가까운 3개에는 번호(1,2,3)를 붙여서 아래 목록과 연결
		for (int i = structures.size() - 1; i >= 0; i--) {
			Found f = structures.get(i);
			int[] p = dotPos(player, f, cx, cy, half, scale, sin, cos);
			Icons.drawCentered(g, f.type, p[0], p[1]);
			if (i < 3) {
				g.text(font, String.valueOf(i + 1), p[0] + 5, p[1] - 9, 0xFFFFFFFF, true);
			}
		}

		// 북쪽(N)만 표시
		double[] v = toScreen(0, -1, sin, cos);
		double edgeN = Math.max(Math.abs(v[0]), Math.abs(v[1]));
		shadowText(g, font, "N", (int) Math.round(cx + v[0] / edgeN * (radius - 6)), (int) Math.round(cy + v[1] / edgeN * (radius - 6)) - 4, 0xFFFF5555);

		// 가운데 = 나 (위를 가리키는 화살표)
		g.fill(cx, cy - 3, cx + 1, cy - 2, 0xFFFFFFFF);
		g.fill(cx - 1, cy - 2, cx + 2, cy, 0xFFFFFFFF);
		g.fill(cx - 2, cy, cx + 3, cy + 2, 0xFFFFFFFF);

		// 아래 목록: 번호 + 색 네모 + 이름 + 방향 + 거리 (점이 뭔지 바로 알 수 있게)
		int lineY = y + size + 4;
		int listX = x;
		for (int i = 0; i < Math.min(3, structures.size()); i++) {
			Found f = structures.get(i);
			String line = (i + 1) + " " + f.type.name + " " + arrow(player, f) + " " + distance(player, f) + "m" + height(player, f);
			g.fill(listX - 1, lineY - 1, listX + font.width(line) + 13, lineY + 10, 0x90000000);
			Icons.draw(g, f.type, listX, lineY);
			g.text(font, line, listX + 12, lineY + 1, f.type.argb(), true);
			lineY += 12;
		}
		if (nearestOre != null) {
			String line = nearestOre.type.name + " " + oreTotal + "곳 · 가까운 곳 " + arrow(player, nearestOre) + " " + distance(player, nearestOre) + "m" + height(player, nearestOre);
			g.fill(listX - 1, lineY - 1, listX + font.width(line) + 13, lineY + 10, 0x90000000);
			Icons.draw(g, nearestOre.type, listX, lineY);
			g.text(font, line, listX + 12, lineY + 1, 0xFFDDDDDD, true);
		}
	}

	/** 구조물/광물의 내비 위 좌표 [x, y, 범위밖이면 1] */
	private static int[] dotPos(LocalPlayer player, Found f, int cx, int cy, double half, double scale, double sin, double cos) {
		double dx = f.x() + 0.5 - player.getX();
		double dz = f.z() + 0.5 - player.getZ();
		double[] s = toScreen(dx, dz, sin, cos);
		double px = s[0] * scale;
		double py = s[1] * scale;
		double edge = Math.max(Math.abs(px), Math.abs(py));
		boolean outside = edge > half;
		if (outside) {
			px = px / edge * half;
			py = py / edge * half;
		}
		return new int[] {(int) Math.round(cx + px), (int) Math.round(cy + py), outside ? 1 : 0};
	}

	/** 월드 방향(dx, dz) → 내비 화면 방향. 플레이어가 보는 쪽이 위 */
	private static double[] toScreen(double dx, double dz, double sin, double cos) {
		// forward = (-sin, cos), right = (-cos, -sin)
		double right = dx * -cos + dz * -sin;
		double forward = dx * -sin + dz * cos;
		return new double[] {right, -forward};
	}

	/** 체력바 위에 "OO 발견!" (바닐라 타이틀처럼 그림자 글씨, 서서히 나타났다 사라짐) */
	private void renderPopup(GuiGraphicsExtractor g) {
		Found f = popups.peek();
		if (f == null || popupTimer <= 0) return;
		Minecraft mc = Minecraft.getInstance();

		long shownMs = System.currentTimeMillis() - popupStart;
		long totalMs = POPUP_TICKS * 50L;
		double in = Math.min(1.0, shownMs / 200.0);
		double out = Math.min(1.0, (totalMs - shownMs) / 500.0);
		int alpha = (int) (Math.max(0.03, Math.min(in, out)) * 255);

		String title = f.type.name + " 발견!";
		String sub = mc.player == null ? "" : arrow(mc.player, f) + " " + distance(mc.player, f) + "m" + height(mc.player, f);
		int midX = g.guiWidth() / 2;
		int topY = g.guiHeight() - 100;

		// 왼쪽에 2배 크기 아이콘
		int titleHalf = (int) (mc.font.width(title) * 1.5F / 2);
		g.pose().pushMatrix();
		g.pose().translate((float) (midX - titleHalf - 22), (float) (topY - 3));
		g.pose().scale(2.0F);
		Icons.draw(g, f.type, 0, 0);
		g.pose().popMatrix();

		g.pose().pushMatrix();
		g.pose().translate((float) midX, (float) topY);
		g.pose().scale(1.5F);
		g.text(mc.font, title, -mc.font.width(title) / 2, 0, (alpha << 24) | (f.type.argb() & 0xFFFFFF), true);
		g.pose().popMatrix();
		if (!sub.isEmpty()) {
			shadowText(g, mc.font, sub, midX, topY + 16, (alpha << 24) | 0xFFFFFF);
		}
	}

	private int listAll(FabricClientCommandSource src) {
		Minecraft mc = src.getClient();
		List<Found> list = nearby(mc);
		if (list.isEmpty()) {
			src.sendFeedback(prefix().append(Component.literal("아직 이 차원에서 찾은 게 없어요. 돌아다니면 자동으로 찾아요.")));
			return 1;
		}
		LocalPlayer player = mc.player;
		List<Found> structures = new ArrayList<>();
		List<Found> ores = new ArrayList<>();
		for (Found f : list) {
			(f.type.isOre() ? ores : structures).add(f);
		}

		if (!structures.isEmpty()) {
			src.sendFeedback(prefix().append(Component.literal("찾은 구조물 " + structures.size() + "개 (가까운 순)")));
			for (Found f : structures) {
				src.sendFeedback(listLine(player, f));
			}
		}
		if (!ores.isEmpty()) {
			int shown = Math.min(5, ores.size());
			src.sendFeedback(prefix().append(Component.literal("찾은 광물 " + ores.size() + "곳 (가까운 " + shown + "곳만 표시)")));
			for (int i = 0; i < shown; i++) {
				src.sendFeedback(listLine(player, ores.get(i)));
			}
		}
		return 1;
	}

	private static Component listLine(LocalPlayer player, Found f) {
		return Component.literal(" • ")
				.append(Component.literal(f.type.name).withStyle(f.type.color))
				.append(Component.literal(" (" + f.x() + ", " + f.y() + ", " + f.z() + ") " + arrow(player, f) + " " + distance(player, f) + "m" + height(player, f)).withStyle(ChatFormatting.WHITE));
	}

	// ───────── 계산 ─────────

	private static int distance(LocalPlayer p, Found f) {
		double dx = f.x() + 0.5 - p.getX();
		double dz = f.z() + 0.5 - p.getZ();
		return (int) Math.round(Math.sqrt(dx * dx + dz * dz));
	}

	/** 높이 차이: 구조물이 위면 ▲, 아래면 ▼ (3칸 이내면 표시 안 함) */
	private static String height(LocalPlayer p, Found f) {
		int dy = f.y() - (int) Math.floor(p.getY());
		if (Math.abs(dy) < 3) return "";
		return dy > 0 ? " ▲" + dy : " ▼" + (-dy);
	}

	/** 플레이어가 보는 방향 기준으로 구조물이 있는 쪽 화살표 */
	private static String arrow(LocalPlayer p, Found f) {
		double dx = f.x() + 0.5 - p.getX();
		double dz = f.z() + 0.5 - p.getZ();
		double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
		double rel = targetYaw - p.getYRot();
		rel = ((rel % 360) + 360 + 22.5) % 360;
		return ARROWS[(int) (rel / 45) % 8];
	}

	private static MutableComponent prefix() {
		return Component.literal("[구조물] ").withStyle(ChatFormatting.GOLD);
	}
}
