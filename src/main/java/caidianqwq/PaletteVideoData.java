package caidianqwq;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public record PaletteVideoData(int width, int height, int framesPerSecond, int frameCount, byte[] frameData) {
	private static final byte[] MAGIC = {'C', 'Q', 'V', '1'};
	private static final int MAX_FRAME_COUNT = 72_000;

	public static PaletteVideoData load(Path path) throws IOException {
		try (DataInputStream input = new DataInputStream(Files.newInputStream(path))) {
			byte[] magic = input.readNBytes(MAGIC.length);
			if (!Arrays.equals(magic, MAGIC)) {
				throw new IllegalArgumentException("Invalid CQV file header.");
			}

			int width = input.readUnsignedByte();
			int height = input.readUnsignedByte();
			int framesPerSecond = input.readUnsignedByte();
			input.readUnsignedByte();
			int frameCount = input.readInt();
			if (width <= 0 || height <= 0 || framesPerSecond <= 0 || frameCount <= 0 || frameCount > MAX_FRAME_COUNT) {
				throw new IllegalArgumentException("Invalid CQV dimensions, frame rate, or frame count.");
			}

			long expectedSize = (long) width * height * frameCount;
			if (expectedSize > Integer.MAX_VALUE) {
				throw new IllegalArgumentException("CQV file is too large.");
			}

			byte[] frameData = input.readNBytes((int) expectedSize);
			if (frameData.length != expectedSize || input.read() != -1) {
				throw new IllegalArgumentException("CQV frame data has an invalid length.");
			}
			return new PaletteVideoData(width, height, framesPerSecond, frameCount, frameData);
		}
	}
}
