package caidianqwq;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CaidianQwqMod implements ModInitializer {
	public static final String MOD_ID = "caidianqwq";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static final Path VIDEO_DIRECTORY = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID).resolve("videos");
	private static final String AUTOPLAY_FILE = System.getProperty("caidianqwq.autoplay");
	private static final String CONFIRM_LITERAL = "confirm";
	private static final SuggestionProvider<CommandSourceStack> RESOLUTION_SUGGESTIONS = (context, builder) -> SharedSuggestionProvider.suggest(ScreenResolution.ids(), builder);
	private static PaletteScreen activeScreen;
	private static PaletteVideo activeVideo;
	private static boolean videoPaused;
	private static final AtomicBoolean mp4ConversionInProgress = new AtomicBoolean();
	private static boolean autoplayAttempted;
	private static int autoplayTicks;

	@Override
	public void onInitialize() {
		try {
			Files.createDirectories(VIDEO_DIRECTORY);
		} catch (IOException exception) {
			throw new IllegalStateException("Unable to create video directory " + VIDEO_DIRECTORY, exception);
		}

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
			Commands.literal("caidianpalette")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(context -> showCalibration(context.getSource()))
				.then(Commands.literal("create")
					.then(Commands.argument("resolution", StringArgumentType.word())
						.suggests(RESOLUTION_SUGGESTIONS)
						.executes(context -> showCalibration(context.getSource(), StringArgumentType.getString(context, "resolution"), false))
						.then(Commands.literal(CONFIRM_LITERAL)
							.executes(context -> showCalibration(context.getSource(), StringArgumentType.getString(context, "resolution"), true)))))
				.then(Commands.literal("checkerboard")
					.executes(context -> showCheckerboard(context.getSource(), PaletteScreen.DEFAULT_RESOLUTION))
					.then(Commands.argument("resolution", StringArgumentType.word())
						.suggests(RESOLUTION_SUGGESTIONS)
						.executes(context -> showCheckerboard(context.getSource(), StringArgumentType.getString(context, "resolution"), false))
						.then(Commands.literal(CONFIRM_LITERAL)
							.executes(context -> showCheckerboard(context.getSource(), StringArgumentType.getString(context, "resolution"), true)))))
				.then(Commands.literal("play")
					.then(Commands.argument("file", StringArgumentType.word())
						.executes(context -> playVideo(context.getSource(), StringArgumentType.getString(context, "file")))))
				.then(Commands.literal("playmp4")
					.then(Commands.argument("file", StringArgumentType.word())
						.executes(context -> playMp4(context.getSource(), StringArgumentType.getString(context, "file"), PaletteScreen.DEFAULT_RESOLUTION))
						.then(Commands.argument("resolution", StringArgumentType.word())
							.suggests(RESOLUTION_SUGGESTIONS)
							.executes(context -> playMp4(context.getSource(), StringArgumentType.getString(context, "file"), StringArgumentType.getString(context, "resolution"), false))
							.then(Commands.literal(CONFIRM_LITERAL)
								.executes(context -> playMp4(context.getSource(), StringArgumentType.getString(context, "file"), StringArgumentType.getString(context, "resolution"), true))))))
				.then(Commands.literal("stop")
					.executes(context -> stopVideo(context.getSource())))
				.then(Commands.literal("stopall")
					.executes(context -> stopVideo(context.getSource())))
				.then(Commands.literal("resume")
					.executes(context -> resumeVideo(context.getSource())))
				.then(Commands.literal("clear")
					.executes(context -> clearScreen(context.getSource())))
				.then(Commands.literal("clearall")
					.executes(context -> clearScreen(context.getSource())))
		));

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			startAutoplayWhenReady(server);
			if (activeVideo != null && !videoPaused) {
				activeVideo.tick();
			}
			if (AUTOPLAY_FILE != null && activeScreen != null && autoplayTicks++ == 200) {
				LOGGER.info("Development autoplay validation: {}/{} cushions remain after 200 ticks.", activeScreen.activeCushionCount(), activeScreen.pixelCount());
			}
		});

		LOGGER.info("CaidianQwq video mod initialized; videos are loaded from {}", VIDEO_DIRECTORY);
	}

	private static int showCalibration(CommandSourceStack source) throws CommandSyntaxException {
		return showCalibration(source, PaletteScreen.DEFAULT_RESOLUTION);
	}

	private static int showCalibration(CommandSourceStack source, String resolutionId, boolean confirmed) throws CommandSyntaxException {
		try {
			ScreenResolution resolution = ScreenResolution.byId(resolutionId);
			if (!confirmDangerousResolution(source, resolution, "/caidianpalette create " + resolutionId + " " + CONFIRM_LITERAL, confirmed)) {
				return 0;
			}
			return showCalibration(source, resolution);
		} catch (IllegalArgumentException exception) {
			source.sendFailure(Component.literal(exception.getMessage()));
			return 0;
		}
	}

	private static int showCalibration(CommandSourceStack source, ScreenResolution resolution) throws CommandSyntaxException {
		PaletteScreen screen = createScreen(source.getPlayerOrException(), resolution);
		activeVideo = null;
		screen.showCalibration();
		source.sendSuccess(() -> Component.literal("Generated a horizontal " + resolution.id() + " cushion palette."), false);
		return 1;
	}

	private static int playVideo(CommandSourceStack source, String fileName) throws CommandSyntaxException {
		Path videoPath;
		try {
			videoPath = resolveVideo(fileName);
		} catch (IllegalArgumentException exception) {
			source.sendFailure(Component.literal(exception.getMessage()));
			return 0;
		}

		try {
			PaletteVideoData video = PaletteVideoData.load(videoPath);
			ScreenResolution resolution = ScreenResolution.byDimensions(video.width(), video.height());
			activeScreen = createScreen(source.getPlayerOrException(), resolution);
			activeVideo = new PaletteVideo(activeScreen, video);
			videoPaused = false;
			source.sendSuccess(() -> Component.literal("Playing " + fileName + " in a loop."), false);
			return 1;
		} catch (IOException | IllegalArgumentException exception) {
			LOGGER.warn("Unable to load palette video {}", videoPath, exception);
			source.sendFailure(Component.literal("Unable to load video: " + exception.getMessage()));
			return 0;
		}
	}

	private static int showCheckerboard(CommandSourceStack source, String resolutionId, boolean confirmed) throws CommandSyntaxException {
		try {
			ScreenResolution resolution = ScreenResolution.byId(resolutionId);
			if (!confirmDangerousResolution(source, resolution, "/caidianpalette checkerboard " + resolutionId + " " + CONFIRM_LITERAL, confirmed)) {
				return 0;
			}
			return showCheckerboard(source, resolution);
		} catch (IllegalArgumentException exception) {
			source.sendFailure(Component.literal(exception.getMessage()));
			return 0;
		}
	}

	private static int showCheckerboard(CommandSourceStack source, ScreenResolution resolution) throws CommandSyntaxException {
		PaletteScreen screen = createScreen(source.getPlayerOrException(), resolution);
		activeVideo = null;
		screen.showCheckerboard();
		source.sendSuccess(() -> Component.literal("Generated a 15/0 red cushion checkerboard."), false);
		return 1;
	}

	private static int playMp4(CommandSourceStack source, String fileName, String resolutionId, boolean confirmed) throws CommandSyntaxException {
		try {
			ScreenResolution resolution = ScreenResolution.byId(resolutionId);
			if (!confirmDangerousResolution(source, resolution, "/caidianpalette playmp4 " + fileName + " " + resolutionId + " " + CONFIRM_LITERAL, confirmed)) {
				return 0;
			}
			return playMp4(source, fileName, resolution);
		} catch (IllegalArgumentException exception) {
			source.sendFailure(Component.literal(exception.getMessage()));
			return 0;
		}
	}

	private static int playMp4(CommandSourceStack source, String fileName, ScreenResolution resolution) throws CommandSyntaxException {
		Path videoPath;
		try {
			videoPath = resolveMp4(fileName);
		} catch (IllegalArgumentException exception) {
			source.sendFailure(Component.literal(exception.getMessage()));
			return 0;
		}

		ServerPlayer player = source.getPlayerOrException();
		if (!mp4ConversionInProgress.compareAndSet(false, true)) {
			source.sendFailure(Component.literal("An MP4 conversion is already running."));
			return 0;
		}

		source.sendSuccess(() -> Component.literal("Converting " + fileName + " to " + resolution.id() + " in the background..."), false);
		CompletableFuture
			.supplyAsync(() -> {
				try {
					return Mp4VideoConverter.convert(videoPath, resolution);
				} catch (IOException exception) {
					throw new CompletionException(exception);
				}
			})
			.whenComplete((video, throwable) -> source.getServer().execute(() -> finishMp4Playback(source, player, fileName, resolution, video, throwable)));
		return 1;
	}

	private static boolean confirmDangerousResolution(CommandSourceStack source, ScreenResolution resolution, String confirmationCommand, boolean confirmed) {
		if (!resolution.dangerous() || confirmed) {
			return true;
		}

		source.sendFailure(Component.literal("Warning: " + resolution.id() + " creates " + resolution.pixelCount()
			+ " cushion pixels and may freeze or crash the server. Repeat with: " + confirmationCommand));
		return false;
	}

	private static void finishMp4Playback(CommandSourceStack source, ServerPlayer player, String fileName, ScreenResolution resolution, PaletteVideoData video, Throwable throwable) {
		mp4ConversionInProgress.set(false);
		if (throwable != null) {
			Throwable cause = throwable.getCause() == null ? throwable : throwable.getCause();
			LOGGER.warn("Unable to convert MP4 {}", fileName, cause);
			source.sendFailure(Component.literal("MP4 conversion failed: " + cause.getMessage()));
			return;
		}
		if (!source.getServer().getPlayerList().getPlayers().contains(player)) {
			source.sendFailure(Component.literal("MP4 conversion completed after the player disconnected."));
			return;
		}

		activeScreen = createScreen(player, resolution);
		activeVideo = new PaletteVideo(activeScreen, video);
		videoPaused = false;
		source.sendSuccess(() -> Component.literal("Playing " + fileName + " in a loop."), false);
	}

	private static int stopVideo(CommandSourceStack source) {
		if (activeVideo == null) {
			source.sendFailure(Component.literal("No palette video is playing."));
			return 0;
		}

		if (videoPaused) {
			source.sendFailure(Component.literal("Palette video is already paused."));
			return 0;
		}

		videoPaused = true;
		source.sendSuccess(() -> Component.literal("Palette video paused."), false);
		return 1;
	}

	private static int resumeVideo(CommandSourceStack source) {
		if (activeVideo == null) {
			source.sendFailure(Component.literal("No palette video is loaded."));
			return 0;
		}
		if (!videoPaused) {
			source.sendFailure(Component.literal("Palette video is already playing."));
			return 0;
		}

		videoPaused = false;
		source.sendSuccess(() -> Component.literal("Palette video resumed."), false);
		return 1;
	}

	private static int clearScreen(CommandSourceStack source) {
		activeVideo = null;
		videoPaused = false;
		if (activeScreen == null) {
			source.sendFailure(Component.literal("No active palette screen to clear."));
			return 0;
		}

		activeScreen.clear();
		activeScreen = null;
		source.sendSuccess(() -> Component.literal("Palette screen cleared."), false);
		return 1;
	}

	private static PaletteScreen createScreen(ServerPlayer player, ScreenResolution resolution) {
		activeVideo = null;
		videoPaused = false;
		if (activeScreen != null) {
			activeScreen.clear();
		}
		activeScreen = PaletteScreen.create(player, resolution);
		return activeScreen;
	}

	private static void startAutoplayWhenReady(net.minecraft.server.MinecraftServer server) {
		if (AUTOPLAY_FILE == null || autoplayAttempted || server.getPlayerList().getPlayers().isEmpty()) {
			return;
		}

		autoplayAttempted = true;
		if (AUTOPLAY_FILE.endsWith(".mp4")) {
			startAutoplayMp4(server);
			return;
		}

		try {
			PaletteVideoData video = PaletteVideoData.load(resolveVideo(AUTOPLAY_FILE));
			ScreenResolution resolution = ScreenResolution.byDimensions(video.width(), video.height());
			activeScreen = createScreen(server.getPlayerList().getPlayers().getFirst(), resolution);
			activeVideo = new PaletteVideo(activeScreen, video);
			videoPaused = false;
			autoplayTicks = 0;
			LOGGER.info("Autoplaying {} for the development client test.", AUTOPLAY_FILE);
		} catch (IOException | IllegalArgumentException exception) {
			LOGGER.error("Unable to start development autoplay {}", AUTOPLAY_FILE, exception);
		}
	}

	private static void startAutoplayMp4(net.minecraft.server.MinecraftServer server) {
		final Path videoPath;
		try {
			videoPath = resolveMp4(AUTOPLAY_FILE);
		} catch (IllegalArgumentException exception) {
			LOGGER.error("Unable to start development MP4 autoplay {}", AUTOPLAY_FILE, exception);
			return;
		}

		CompletableFuture
			.supplyAsync(() -> {
				try {
					return Mp4VideoConverter.convert(videoPath, PaletteScreen.DEFAULT_RESOLUTION);
				} catch (IOException exception) {
					throw new CompletionException(exception);
				}
			})
			.whenComplete((video, throwable) -> server.execute(() -> {
				if (throwable != null) {
					LOGGER.error("Unable to convert development MP4 autoplay {}", AUTOPLAY_FILE, throwable);
					return;
				}
				if (server.getPlayerList().getPlayers().isEmpty()) {
					LOGGER.warn("Development MP4 autoplay completed after the player left.");
					return;
				}
				activeScreen = createScreen(server.getPlayerList().getPlayers().getFirst(), PaletteScreen.DEFAULT_RESOLUTION);
				activeVideo = new PaletteVideo(activeScreen, video);
				videoPaused = false;
				autoplayTicks = 0;
				LOGGER.info("Autoplaying converted MP4 {} for the development client test.", AUTOPLAY_FILE);
			}));
	}

	private static Path resolveVideo(String fileName) {
		if (!fileName.endsWith(".cqv")) {
			throw new IllegalArgumentException("Video filename must end with .cqv");
		}

		Path videoPath = VIDEO_DIRECTORY.resolve(fileName).normalize();
		if (!videoPath.startsWith(VIDEO_DIRECTORY) || !Files.isRegularFile(videoPath)) {
			throw new IllegalArgumentException("Video not found in config/caidianqwq/videos");
		}
		return videoPath;
	}

	private static Path resolveMp4(String fileName) {
		if (!fileName.endsWith(".mp4")) {
			throw new IllegalArgumentException("Video filename must end with .mp4");
		}

		Path videoPath = VIDEO_DIRECTORY.resolve(fileName).normalize();
		if (!videoPath.startsWith(VIDEO_DIRECTORY) || !Files.isRegularFile(videoPath)) {
			throw new IllegalArgumentException("MP4 not found in config/caidianqwq/videos");
		}
		return videoPath;
	}
}
