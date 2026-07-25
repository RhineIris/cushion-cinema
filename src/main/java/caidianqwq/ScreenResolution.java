package caidianqwq;

import java.util.Arrays;
import java.util.List;

public enum ScreenResolution {
	R32X18("32x18", 32, 18, false),
	R48X27("48x27", 48, 27, false),
	R64X36("64x36", 64, 36, false),
	R80X45("80x45", 80, 45, false),
	R96X54("96x54", 96, 54, true),
	R128X72("128x72", 128, 72, true),
	R160X90("160x90", 160, 90, true),
	R192X108("192x108", 192, 108, true);

	private final String id;
	private final int width;
	private final int height;
	private final boolean dangerous;

	ScreenResolution(String id, int width, int height, boolean dangerous) {
		this.id = id;
		this.width = width;
		this.height = height;
		this.dangerous = dangerous;
	}

	public String id() {
		return id;
	}

	public int width() {
		return width;
	}

	public int height() {
		return height;
	}

	public int pixelCount() {
		return width * height;
	}

	public boolean dangerous() {
		return dangerous;
	}

	public static ScreenResolution byId(String id) {
		return Arrays.stream(values())
			.filter(resolution -> resolution.id.equals(id))
			.findFirst()
			.orElseThrow(() -> new IllegalArgumentException("Supported resolutions: " + String.join(", ", ids())));
	}

	public static ScreenResolution byDimensions(int width, int height) {
		return Arrays.stream(values())
			.filter(resolution -> resolution.width == width && resolution.height == height)
			.findFirst()
			.orElseThrow(() -> new IllegalArgumentException("Unsupported video resolution " + width + "x" + height + "."));
	}

	public static List<String> ids() {
		return Arrays.stream(values()).map(ScreenResolution::id).toList();
	}
}
