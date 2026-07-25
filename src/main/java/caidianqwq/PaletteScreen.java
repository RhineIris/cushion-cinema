package caidianqwq;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.Cushion;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public final class PaletteScreen {
	public static final ScreenResolution DEFAULT_RESOLUTION = ScreenResolution.R64X36;
	private static final double CUSHION_BOTTOM_OFFSET = 0.76;
	private static final int[] BRIGHTNESS_LEVELS = {0, 3, 4, 7, 8, 11, 12, 15};
	private static final BlockState[] PIXEL_STATES = {
		Blocks.CONCRETE.pick(DyeColor.BLACK).defaultBlockState(),
		Blocks.MAGMA_BLOCK.defaultBlockState(),
		litCopperBulb(Blocks.COPPER_BULB.weathering().oxidized()),
		respawnAnchor(2),
		litCopperBulb(Blocks.COPPER_BULB.weathering().weathered()),
		respawnAnchor(3),
		litCopperBulb(Blocks.COPPER_BULB.weathering().exposed()),
		Blocks.SEA_LANTERN.defaultBlockState()
	};
	private static final String PALETTE_TAG = "caidianqwq_palette";
	private final ServerLevel level;
	private final BlockPos base;
	private final Direction right;
	private final Direction forward;
	private final ScreenResolution resolution;
	private final Cushion[] cushions;
	private final byte[] pixels;
	private final BlockState[] replacedStates;

	private PaletteScreen(ServerLevel level, BlockPos base, Direction right, Direction forward, ScreenResolution resolution) {
		this.level = level;
		this.base = base;
		this.right = right;
		this.forward = forward;
		this.resolution = resolution;
		this.cushions = new Cushion[resolution.pixelCount()];
		this.pixels = new byte[resolution.pixelCount()];
		this.replacedStates = new BlockState[resolution.pixelCount()];
		Arrays.fill(pixels, (byte) -1);
		spawnPixels();
	}

	public static PaletteScreen create(ServerPlayer player, ScreenResolution resolution) {
		Direction forward = player.getDirection();
		Direction right = forward.getClockWise();
		BlockPos base = player.blockPosition()
			.relative(forward, 3)
			.relative(right.getOpposite(), resolution.width() / 2)
			.below();
		clearPreviousPalette(player.level(), base, right, forward, resolution);
		return new PaletteScreen(player.level(), base, right, forward, resolution);
	}

	public void showCalibration() {
		byte[] calibration = new byte[resolution.pixelCount()];
		for (int y = 0; y < resolution.height(); y++) {
			int brightness = Math.min(y / 2, BRIGHTNESS_LEVELS.length - 1);
			for (int x = 0; x < resolution.width(); x++) {
				calibration[index(x, y)] = (byte) ((brightness << 4) | (x & 15));
			}
		}
		applyFrame(calibration, 0);
	}

	public void showCheckerboard() {
		byte[] checkerboard = new byte[resolution.pixelCount()];
		for (int y = 0; y < resolution.height(); y++) {
			for (int x = 0; x < resolution.width(); x++) {
				int brightness = (x + y) % 2 == 0 ? BRIGHTNESS_LEVELS.length - 1 : 0;
				checkerboard[index(x, y)] = (byte) ((brightness << 4) | DyeColor.RED.getId());
			}
		}
		applyFrame(checkerboard, 0);
	}

	public void applyFrame(byte[] frameData, int offset) {
		for (int pixelIndex = 0; pixelIndex < resolution.pixelCount(); pixelIndex++) {
			byte value = frameData[offset + pixelIndex];
			if (pixels[pixelIndex] == value) {
				continue;
			}

			int paletteIndex = Byte.toUnsignedInt(value);
			int colorIndex = paletteIndex & 15;
			int brightnessIndex = (paletteIndex >>> 4) & 7;
			int previousBrightness = pixels[pixelIndex] == -1 ? -1 : (Byte.toUnsignedInt(pixels[pixelIndex]) >>> 4) & 7;
			int previousColor = pixels[pixelIndex] == -1 ? -1 : Byte.toUnsignedInt(pixels[pixelIndex]) & 15;
			if (previousColor != colorIndex) {
				cushions[pixelIndex].setColor(DyeColor.byId(colorIndex));
			}

			if (previousBrightness != brightnessIndex) {
				BlockPos pixelPos = positionFor(pixelIndex);
				level.setBlock(pixelPos, PIXEL_STATES[brightnessIndex], Block.UPDATE_ALL);
			}

			pixels[pixelIndex] = value;
		}
	}

	public void clear() {
		for (int pixelIndex = 0; pixelIndex < resolution.pixelCount(); pixelIndex++) {
			if (!cushions[pixelIndex].isRemoved()) {
				cushions[pixelIndex].discard();
			}
			BlockPos pixelPos = positionFor(pixelIndex);
			if (isPixelState(level.getBlockState(pixelPos))) {
				level.setBlock(pixelPos, replacedStates[pixelIndex], Block.UPDATE_ALL);
			}
		}
	}

	public int activeCushionCount() {
		int activeCount = 0;
		for (Cushion cushion : cushions) {
			if (!cushion.isRemoved()) {
				activeCount++;
			}
		}
		return activeCount;
	}

	public ScreenResolution resolution() {
		return resolution;
	}

	public int pixelCount() {
		return resolution.pixelCount();
	}

	private void spawnPixels() {
		for (int y = 0; y < resolution.height(); y++) {
			for (int x = 0; x < resolution.width(); x++) {
				int pixelIndex = index(x, y);
				BlockPos pixelPos = positionFor(pixelIndex);
				replacedStates[pixelIndex] = level.getBlockState(pixelPos);
				level.setBlock(pixelPos, PIXEL_STATES[0], Block.UPDATE_ALL);

				Cushion cushion = new Cushion(EntityTypes.CUSHION, level);
				// Deliberately overlap the full support block while keeping the cushion
				// surface just above it; 0.76 was calibrated against the reference sample.
				cushion.setPos(pixelPos.getX() + 0.5, pixelPos.getY() + CUSHION_BOTTOM_OFFSET, pixelPos.getZ() + 0.5);
				cushion.addTag(PALETTE_TAG);
				level.addFreshEntity(cushion);
				cushions[pixelIndex] = cushion;
			}
		}
	}

	private BlockPos positionFor(int pixelIndex) {
		int x = pixelIndex % resolution.width();
		int y = pixelIndex / resolution.width();
		return base.relative(right, x).relative(forward, y);
	}

	private int index(int x, int y) {
		return y * resolution.width() + x;
	}

	private static BlockState litCopperBulb(net.minecraft.world.level.block.Block block) {
		return block.defaultBlockState()
			.setValue(CopperBulbBlock.LIT, true)
			.setValue(CopperBulbBlock.POWERED, false);
	}

	private static BlockState respawnAnchor(int charge) {
		return Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, charge);
	}

	private static boolean isPixelState(BlockState state) {
		for (BlockState pixelState : PIXEL_STATES) {
			if (state.equals(pixelState)) {
				return true;
			}
		}
		return false;
	}

	private static void clearPreviousPalette(ServerLevel level, BlockPos base, Direction right, Direction forward, ScreenResolution resolution) {
		BlockPos oppositeCorner = base.relative(right, resolution.width() - 1).relative(forward, resolution.height() - 1);
		int minX = Math.min(base.getX(), oppositeCorner.getX());
		int minY = Math.min(base.getY(), oppositeCorner.getY());
		int minZ = Math.min(base.getZ(), oppositeCorner.getZ());
		int maxX = Math.max(base.getX(), oppositeCorner.getX());
		int maxY = Math.max(base.getY(), oppositeCorner.getY());
		int maxZ = Math.max(base.getZ(), oppositeCorner.getZ());
		AABB bounds = new AABB(minX, minY, minZ, maxX + 1, maxY + 2, maxZ + 1);

		for (Entity entity : level.getEntities((Entity) null, bounds, entity -> entity.entityTags().contains(PALETTE_TAG))) {
			entity.discard();
		}
	}
}
