package dev.xray;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class ClientXray implements ClientModInitializer {
    private static final int RADIUS = 125;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private final Map<BlockPos, BlockState> originals = new HashMap<>();
    private ClientLevel level;
    private boolean enabled;
    private int ticks;

    @Override
    public void onInitializeClient() {
        KeyMapping key = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.clientxray.toggle", InputConstants.Type.KEYBOARD,
                InputConstants.KEY_J, KeyMapping.Category.MISC));

        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            if (mc.level == null || mc.player == null) {
                originals.clear();
                enabled = false;
                return;
            }
            if (level != mc.level) {
                originals.clear();
                level = mc.level;
            }
            while (key.consumeClick()) {
                enabled = !enabled;
                if (enabled) scan(mc);
                else {
                    originals.forEach(this::restore);
                    originals.clear();
                }
                mc.player.sendOverlayMessage(Component.literal(enabled ? "X-ray ON" : "X-ray OFF"));
            }
            if (!enabled) return;
            if (++ticks % 5 == 0) scan(mc);
            unfakeTarget(mc);
        });
    }

    /** Puts back the block being mined so break speed matches the server. */
    private void unfakeTarget(Minecraft mc) {
        if (mc.options.keyAttack.isDown() && mc.hitResult instanceof BlockHitResult hit) {
            BlockState real = originals.remove(hit.getBlockPos());
            if (real != null) restore(hit.getBlockPos(), real);
        }
    }

    private void restore(BlockPos pos, BlockState real) {
        // leave it alone if the server has since changed it
        if (level.getBlockState(pos).is(Blocks.GLASS)) level.setBlock(pos, real, FLAGS);
    }

    private void scan(Minecraft mc) {
        BlockPos c = mc.player.blockPosition();
        originals.entrySet().removeIf(e -> {
            BlockPos p = e.getKey();
            boolean far = Math.abs(p.getX() - c.getX()) > RADIUS
                    || Math.abs(p.getY() - c.getY()) > RADIUS
                    || Math.abs(p.getZ() - c.getZ()) > RADIUS;
            if (far) restore(p, e.getValue());
            return far;
        });
        BlockPos target = mc.options.keyAttack.isDown() && mc.hitResult instanceof BlockHitResult hit
                ? hit.getBlockPos() : null;
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-RADIUS, -RADIUS, -RADIUS),
                                                   c.offset(RADIUS, RADIUS, RADIUS))) {
            if (pos.equals(target)) continue;
            BlockState s = level.getBlockState(pos);
            if (s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER)
                    || s.is(Blocks.DIRT) || s.is(Blocks.GRAVEL)) {
                BlockPos copy = pos.immutable();
                originals.put(copy, s);
                level.setBlock(copy, Blocks.GLASS.defaultBlockState(), FLAGS);
            }
        }
    }
}
