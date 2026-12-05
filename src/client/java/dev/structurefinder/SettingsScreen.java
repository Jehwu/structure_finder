package dev.structurefinder;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** 설정 화면: 내비를 마우스로 끌어서 옮기고, 버튼으로 옵션 변경 */
public class SettingsScreen extends Screen {
	/** 닫으면 돌아갈 화면 (Mod Menu에서 열었으면 모드 목록) */
	private final Screen parent;
	private boolean dragging = false;
	private int cornerIndex = 0;
	private int dragOffX, dragOffY;

	private Button radarButton;
	private Button sizeButton;
	private Button rangeButton;
	private Button alertButton;
	private Button oresButton;

	public SettingsScreen() {
		this(null);
	}

	public SettingsScreen(Screen parent) {
		super(Component.literal("구조물 탐지기 설정"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int bw = 150;
		int x = this.width / 2 - bw / 2;
		int y = this.height / 2 - 87;

		radarButton = this.addRenderableWidget(Button.builder(radarText(), b -> {
			Config.radarEnabled = !Config.radarEnabled;
			b.setMessage(radarText());
		}).pos(x, y).size(bw, 20).build());

		sizeButton = this.addRenderableWidget(Button.builder(sizeText(), b -> {
			Config.sizeIndex = (Config.sizeIndex + 1) % Config.SIZES.length;
			b.setMessage(sizeText());
		}).pos(x, y + 24).size(bw, 20).build());

		rangeButton = this.addRenderableWidget(Button.builder(rangeText(), b -> {
			Config.rangeIndex = (Config.rangeIndex + 1) % Config.RANGES.length;
			b.setMessage(rangeText());
		}).pos(x, y + 48).size(bw, 20).build());

		alertButton = this.addRenderableWidget(Button.builder(alertText(), b -> {
			Config.alertEnabled = !Config.alertEnabled;
			b.setMessage(alertText());
		}).pos(x, y + 72).size(bw, 20).build());

		this.addRenderableWidget(Button.builder(soundText(), b -> {
			Config.soundEnabled = !Config.soundEnabled;
			b.setMessage(soundText());
		}).pos(x, y + 96).size(bw, 20).build());

		oresButton = this.addRenderableWidget(Button.builder(oresText(), b -> {
			Config.oresEnabled = !Config.oresEnabled;
			b.setMessage(oresText());
		}).pos(x, y + 120).size(bw, 20).build());

		this.addRenderableWidget(Button.builder(spawnerText(), b -> {
			Config.spawnersEnabled = !Config.spawnersEnabled;
			b.setMessage(spawnerText());
		}).pos(x, y + 144).size(bw, 20).build());

		this.addRenderableWidget(Button.builder(Component.literal("내비 위치: 모서리로 옮기기"), b -> {
			// 오른쪽 위 → 왼쪽 위 → 왼쪽 아래 → 오른쪽 아래 순서로 돌아가며 이동
			int size = Config.size();
			cornerIndex = (cornerIndex + 1) % 4;
			boolean right = cornerIndex == 0 || cornerIndex == 3;
			boolean top = cornerIndex == 0 || cornerIndex == 1;
			Config.radarX = right ? this.width - size - 6 : 6;
			Config.radarY = top ? 6 : this.height - size - 50;
		}).pos(x, y + 168).size(bw, 20).build());

		this.addRenderableWidget(Button.builder(Component.literal("완료"), b -> this.onClose())
				.pos(x, y + 200).size(bw, 20).build());
	}

	private static Component radarText() {
		return onOff("내비 표시", Config.radarEnabled);
	}

	/** "이름: 켜짐(초록) / 꺼짐(빨강)" */
	private static Component onOff(String label, boolean on) {
		return Component.literal(label + ": ").append(Component.literal(on ? "켜짐" : "꺼짐")
				.withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED));
	}

	private static Component sizeText() {
		return Component.literal("내비 크기: " + Config.SIZE_NAMES[Config.sizeIndex]);
	}

	private static Component rangeText() {
		return Component.literal("내비 범위: " + Config.range() + "칸");
	}

	private static Component alertText() {
		return onOff("발견 알림", Config.alertEnabled);
	}

	private static Component soundText() {
		return onOff("발견 효과음", Config.soundEnabled);
	}

	private static Component spawnerText() {
		return onOff("스포너 표시", Config.spawnersEnabled);
	}

	private static Component oresText() {
		return onOff("광물 표시 (다이아/잔해)", Config.oresEnabled);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		// 배경(흐림)은 마크가 먼저 그려줌. 여기서 또 그리면 "Can only blur once per frame" 크래시
		// 버튼 뒤 어두운 패널
		int px = this.width / 2 - 85;
		int py = this.height / 2 - 97;
		graphics.fill(px, py, px + 170, py + 240, 0x70000000);
		super.extractRenderState(graphics, mouseX, mouseY, delta);

		graphics.centeredText(this.font, "구조물 탐지기 설정", this.width / 2, 12, 0xFFFFFFFF);
		graphics.centeredText(this.font, "내비를 마우스로 끌어서 위치를 옮기세요", this.width / 2, 26, 0xFFAAAAAA);

		int size = Config.size();
		int[] pos = StructureFinderClient.radarPos(this.width, this.height);
		StructureFinderClient.INSTANCE.renderRadar(graphics, pos[0], pos[1], size);
		// 끌 수 있는 영역 강조
		int c = dragging ? 0xFFFFFF55 : 0x80FFFFFF;
		graphics.fill(pos[0] - 2, pos[1] - 2, pos[0] + size + 2, pos[1] - 1, c);
		graphics.fill(pos[0] - 2, pos[1] + size + 1, pos[0] + size + 2, pos[1] + size + 2, c);
		graphics.fill(pos[0] - 2, pos[1] - 1, pos[0] - 1, pos[1] + size + 1, c);
		graphics.fill(pos[0] + size + 1, pos[1] - 1, pos[0] + size + 2, pos[1] + size + 1, c);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		{
			int size = Config.size();
			int[] pos = StructureFinderClient.radarPos(this.width, this.height);
			double mx = event.x();
			double my = event.y();
			if (mx >= pos[0] && mx <= pos[0] + size && my >= pos[1] && my <= pos[1] + size) {
				dragging = true;
				dragOffX = (int) mx - pos[0];
				dragOffY = (int) my - pos[1];
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging) {
			Config.radarX = (int) event.x() - dragOffX;
			Config.radarY = (int) event.y() - dragOffY;
			// 화면 밖으로 못 나가게
			int[] pos = StructureFinderClient.radarPos(this.width, this.height);
			Config.radarX = pos[0];
			Config.radarY = pos[1];
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging) {
			dragging = false;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public void onClose() {
		Config.save();
		if (parent != null) {
			this.minecraft.gui.setScreen(parent);
		} else {
			super.onClose();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
