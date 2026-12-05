package dev.structurefinder;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 구조물별 9x9 도트 아이콘. 글자 하나 = 픽셀 하나, '.' = 투명.
 * 텍스처 파일 없이 fill로 한 칸씩 찍어서 그림.
 */
public final class Icons {
	public static final int SIZE = 9;

	private static final Map<Character, Integer> PALETTE = new HashMap<>();

	static {
		PALETTE.put('K', 0xFF1A1A1A); // 테두리 검정
		PALETTE.put('W', 0xFFFFFFFF); // 흰색
		PALETTE.put('w', 0xFFC8C8C8); // 밝은 회색
		PALETTE.put('g', 0xFF8A8A8A); // 회색
		PALETTE.put('d', 0xFF4A4A4A); // 진회색
		PALETTE.put('Y', 0xFFFFD83D); // 금색
		PALETTE.put('y', 0xFFC79A1E); // 진한 금색
		PALETTE.put('o', 0xFFE07B22); // 주황
		PALETTE.put('B', 0xFF9C6630); // 갈색
		PALETTE.put('b', 0xFF5C3A1A); // 진갈색
		PALETTE.put('G', 0xFF5DBB3F); // 초록
		PALETTE.put('n', 0xFF2E6B1F); // 진초록
		PALETTE.put('m', 0xFF6E8B3D); // 이끼색
		PALETTE.put('C', 0xFF4FE0E0); // 하늘색
		PALETTE.put('c', 0xFF1F8A8A); // 청록
		PALETTE.put('T', 0xFF0F4F55); // 짙은 청록
		PALETTE.put('P', 0xFFB04FE0); // 보라
		PALETTE.put('p', 0xFF5A1E80); // 진보라
		PALETTE.put('L', 0xFFE0A8FF); // 연보라
		PALETTE.put('R', 0xFFD93030); // 빨강
		PALETTE.put('r', 0xFF7A1A1A); // 진빨강
		PALETTE.put('S', 0xFFE3D59A); // 모래
	}

	private static String[] pixels(StructureType type) {
		return switch (type) {
			case VILLAGE -> new String[] { // 종
					"....K....",
					"...KYK...",
					"..KYYYK..",
					"..KYYyK..",
					"..KYYyK..",
					".KYYYYyK.",
					"KYYYYYYyK",
					"KKKKKKKKK",
					"....y...."};
			case STRONGHOLD -> new String[] { // 엔더의 눈
					".KKKKKKK.",
					"KnGGGGGnK",
					"KGGCCCGGK",
					"KGCKKKCGK",
					"KGCKKKCGK",
					"KGCKKKCGK",
					"KGGCCCGGK",
					"KnGGGGGnK",
					".KKKKKKK."};
			case ANCIENT_CITY -> new String[] { // 스컬크 + 영혼
					"KKKKKKKKK",
					"KTTTTTTTK",
					"KTcCCCcTK",
					"KTCKTKCTK",
					"KTcCCCcTK",
					"KTTcCcTTK",
					"KTTTcTTTK",
					"KTTTTTTTK",
					"KKKKKKKKK"};
			case TRIAL_CHAMBERS -> new String[] { // 시련의 열쇠
					"...KKK...",
					"..KoYoK..",
					"..KY.YK..",
					"..KoYoK..",
					"...KYK...",
					"...KYK...",
					"...KYYK..",
					"...KYK...",
					"...KYYK.."};
			case OCEAN_MONUMENT -> new String[] { // 가디언 눈
					"KKKKKKKKK",
					"KcCcCcCcK",
					"KCcccccCK",
					"KcCWWWCcK",
					"KCcWoWcCK",
					"KcCWWWCcK",
					"KCcccccCK",
					"KcCcCcCcK",
					"KKKKKKKKK"};
			case ARCHAEOLOGY -> new String[] { // 솔
					"......KK.",
					".....KBBK",
					"....KBBK.",
					"...KBBK..",
					"..KwwK...",
					".KwwwK...",
					"KSwwK....",
					"KSSK.....",
					".KK......"};
			case SPAWNER, NETHER_SPAWNER -> new String[] { // 철창 + 불꽃
					"KKKKKKKKK",
					"Kd.d.d.dK",
					"KKKKKKKKK",
					"Kd.RoR.dK",
					"KK.oYo.KK",
					"Kd.RoR.dK",
					"KKKKKKKKK",
					"Kd.d.d.dK",
					"KKKKKKKKK"};
			case RUINED_PORTAL, NETHER_RUINED_PORTAL -> new String[] { // 부서진 포탈
					"KKKKK.KKK",
					"KdPPP.PdK",
					"KdPLPPPdK",
					"K.PPLPPdK",
					"KdPPPLP.K",
					"KdPPPPPdK",
					"KdPLPPPdK",
					"KdPPPPPdK",
					"KKK.KKKKK"};
			case MANSION -> new String[] { // 저택
					"....K....",
					"...KrK...",
					"..KrrrK..",
					".KrrrrrK.",
					"KrrrrrrrK",
					".KBBBBBK.",
					".KBYBYBK.",
					".KBBbBBK.",
					".KKKKKKK."};
			case OUTPOST -> new String[] { // 불길한 깃발
					"KKKKKKKKK",
					".KWWWWWK.",
					".KWdddWK.",
					".KWdWdWK.",
					".KWWdWWK.",
					".KWdddWK.",
					".KWWWWWK.",
					"..KWWWK..",
					"...KKK..."};
			case JUNGLE_TEMPLE -> new String[] { // 이끼 낀 계단 피라미드
					"...KKK...",
					"...KmK...",
					"..KmGmK..",
					"..KGmGK..",
					".KmGmGmK.",
					".KGmKmGK.",
					"KmGmKmGmK",
					"KGmGKGmGK",
					"KKKKKKKKK"};
			case SHIPWRECK -> new String[] { // 돛단배
					"....K....",
					"...KWK...",
					"..KWWK...",
					".KWWWK...",
					"....K....",
					"KKKKKKKKK",
					"KBBBBBBBK",
					".KBBBBBK.",
					"..KKKKK.."};
			case IGLOO -> new String[] { // 이글루
					".........",
					"...KKK...",
					"..KWWWK..",
					".KWwWwWK.",
					"KWWWWWWWK",
					"KwWWKWWwK",
					"KWWKdKWWK",
					"KWWKdKWWK",
					"KKKKKKKKK"};
			case WITCH_HUT -> new String[] { // 마녀 모자
					"....K....",
					"...KpK...",
					"...KpK...",
					"..KpPpK..",
					"..KpppK..",
					".KpGGGpK.",
					"KpppppppK",
					"KKKKKKKKK",
					"........."};
			case FORTRESS -> new String[] { // 네더 벽돌 탑
					"K.K.K.K.K",
					"KrKrKrKrK",
					"KrrrrrrrK",
					"KrRrrrRrK",
					"KrrrrrrrK",
					"KrrrKrrrK",
					"KrrKKKrrK",
					"KrrKKKrrK",
					"KKKKKKKKK"};
			case BASTION -> new String[] { // 흑암 + 금
					"KKKKKKKKK",
					"KdddddddK",
					"KdYYYYYdK",
					"KdYyYyYdK",
					"KdYYYYYdK",
					"KdYyYyYdK",
					"KdYYYYYdK",
					"KdddddddK",
					"KKKKKKKKK"};
			case END_CITY -> new String[] { // 퍼퍼 탑
					"...KKK...",
					"..KPLPK..",
					"..KPPPK..",
					".KPPLPPK.",
					".KPPPPPK.",
					"..KPPPK..",
					"..KPLPK..",
					"..KPPPK..",
					".KKKKKKK."};
			case DIAMOND -> new String[] { // 다이아
					"...KKK...",
					"..KCWCK..",
					".KCWCCCK.",
					"KCCCCCCcK",
					".KCCCCcK.",
					"..KCCcK..",
					"...KcK...",
					"....K....",
					"........."};
			case ANCIENT_DEBRIS -> new String[] { // 고대 잔해
					"KKKKKKKKK",
					"KbBbbBbbK",
					"KBbBbbBbK",
					"KbbBbBbbK",
					"KbBbbbBbK",
					"KBbbBbbBK",
					"KbbBbBbbK",
					"KbBbbbBbK",
					"KKKKKKKKK"};
			case BURIED_TREASURE -> new String[] { // 보물 상자
					".........",
					"KKKKKKKKK",
					"KBBBBBBBK",
					"KBBBBBBBK",
					"KKKKYKKKK",
					"KbBBYBBbK",
					"KBBBBBBBK",
					"KbBBBBBbK",
					"KKKKKKKKK"};
		};
	}

	private static final Map<StructureType, String[]> CACHE = new HashMap<>();

	private Icons() {}

	/** (x, y)를 왼쪽 위로 아이콘을 그림 */
	public static void draw(GuiGraphicsExtractor g, StructureType type, int x, int y) {
		String[] rows = CACHE.computeIfAbsent(type, Icons::pixels);
		for (int py = 0; py < rows.length; py++) {
			String row = rows[py];
			for (int px = 0; px < row.length(); px++) {
				Integer color = PALETTE.get(row.charAt(px));
				if (color != null) {
					g.fill(x + px, y + py, x + px + 1, y + py + 1, color);
				}
			}
		}
	}

	/** (cx, cy)를 가운데로 아이콘을 그림 */
	public static void drawCentered(GuiGraphicsExtractor g, StructureType type, int cx, int cy) {
		draw(g, type, cx - SIZE / 2, cy - SIZE / 2);
	}
}
