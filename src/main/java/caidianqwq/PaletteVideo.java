package caidianqwq;

public final class PaletteVideo {
	private final PaletteScreen screen;
	private final PaletteVideoData video;
	private int frameIndex;
	private int frameClock;

	public PaletteVideo(PaletteScreen screen, PaletteVideoData video) {
		this.screen = screen;
		this.video = video;
		screen.applyFrame(video.frameData(), 0);
	}

	public void tick() {
		frameClock += video.framesPerSecond();
		while (frameClock >= 20) {
			frameClock -= 20;
			frameIndex = (frameIndex + 1) % video.frameCount();
			screen.applyFrame(video.frameData(), frameIndex * screen.pixelCount());
		}
	}
}
