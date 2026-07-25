package caidianqwq;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public final class Mp4VideoConverter {
	private static final int FRAMES_PER_SECOND = 20;
	private static final int MAX_FRAME_COUNT = 72_000;

	private Mp4VideoConverter() {
	}

	public static PaletteVideoData convert(Path input, ScreenResolution resolution) throws IOException {
		if (!Files.isRegularFile(input)) {
			throw new IOException("MP4 file not found.");
		}

		Process process = new ProcessBuilder(commandFor(input, resolution)).start();
		AtomicReference<byte[]> errorOutput = new AtomicReference<>(new byte[0]);
		Thread errorReader = Thread.ofVirtual().start(() -> errorOutput.set(readAll(process.getErrorStream())));
		try (InputStream videoOutput = process.getInputStream(); ByteArrayOutputStream frames = new ByteArrayOutputStream()) {
			byte[] rgbFrame = new byte[resolution.pixelCount() * 3];
			int frameCount = 0;
			while (readFrame(videoOutput, rgbFrame)) {
				if (frameCount++ >= MAX_FRAME_COUNT) {
					throw new IOException("Video exceeds the 72000-frame limit.");
				}
				for (int offset = 0; offset < rgbFrame.length; offset += 3) {
					frames.write(PaletteColorMap.nearestIndex(
						Byte.toUnsignedInt(rgbFrame[offset]),
						Byte.toUnsignedInt(rgbFrame[offset + 1]),
						Byte.toUnsignedInt(rgbFrame[offset + 2])
					));
				}
			}

			int exitCode = waitFor(process);
			join(errorReader);
			String errorMessage = new String(errorOutput.get(), StandardCharsets.UTF_8).trim();
			if (exitCode != 0) {
				throw new IOException(errorMessage.isEmpty() ? "ffmpeg failed with exit code " + exitCode + "." : errorMessage);
			}
			if (frameCount == 0) {
				throw new IOException("MP4 contains no video frames.");
			}
			return new PaletteVideoData(resolution.width(), resolution.height(), FRAMES_PER_SECOND, frameCount, frames.toByteArray());
		} finally {
			if (process.isAlive()) {
				process.destroyForcibly();
			}
		}
	}

	private static List<String> commandFor(Path input, ScreenResolution resolution) {
		String ffmpeg = System.getenv().getOrDefault("CAIDIANQWQ_FFMPEG", "ffmpeg");
		String videoFilter = "fps=" + FRAMES_PER_SECOND + ",scale=" + resolution.width() + ":" + resolution.height()
			+ ":force_original_aspect_ratio=decrease:flags=lanczos,pad=" + resolution.width() + ":" + resolution.height()
			+ ":(ow-iw)/2:(oh-ih)/2:color=black";
		return List.of(ffmpeg, "-v", "error", "-i", input.toString(), "-an", "-sn", "-vf", videoFilter, "-f", "rawvideo", "-pix_fmt", "rgb24", "-");
	}

	private static boolean readFrame(InputStream input, byte[] frame) throws IOException {
		int offset = 0;
		while (offset < frame.length) {
			int read = input.read(frame, offset, frame.length - offset);
			if (read == -1) {
				if (offset == 0) {
					return false;
				}
				throw new IOException("ffmpeg returned an incomplete video frame.");
			}
			offset += read;
		}
		return true;
	}

	private static byte[] readAll(InputStream input) {
		try (input) {
			return input.readAllBytes();
		} catch (IOException exception) {
			return new byte[0];
		}
	}

	private static int waitFor(Process process) throws IOException {
		try {
			return process.waitFor();
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IOException("MP4 conversion was interrupted.", exception);
		}
	}

	private static void join(Thread thread) throws IOException {
		try {
			thread.join();
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IOException("MP4 conversion was interrupted.", exception);
		}
	}
}
