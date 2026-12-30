package gtnhqol.holoinventory.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import gtnhqol.holoinventory.HoloConfig;
import gtnhqol.holoinventory.Layout;
import gtnhqol.holoinventory.NtmCompat;
import gtnhqol.holoinventory.Packets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
//#if >=26.1.2
import net.minecraft.resources.Identifier;
//#else
import net.minecraft.resources.ResourceLocation;
//#endif
import net.minecraft.locale.Language;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
//#if >=26.1.2
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
//#else
import net.minecraft.world.entity.vehicle.AbstractMinecart;
//#endif
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** The client half: what the server sent, the key, and where each part of the hologram goes. */
public final class HoloClient {

    /** Set by the loader code before the key is registered. */
    public static KeyMapping key;
    /** Sends a request to the server, or does nothing when the server lacks the mod. Set by the loader code. */
    public static Consumer<Packets.Request> toServer = request -> {};

    private static final int MAX_CACHED = 1024;

    private static <K, V> Map<K, V> bounded() {
        // in order of last use, as the server keeps its record of what it sent
        return new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > MAX_CACHED;
            }
        };
    }

    private static final Map<BlockPos, Packets.Message> BLOCKS = bounded();
    private static final Map<Integer, Packets.Message> ENTITIES = bounded();
    private static final Map<Integer, Long> REQUESTED = bounded();
    private static Level world;
    private static boolean enabled;
    private static boolean started;
    private static boolean loggedError;

    private HoloClient() {
    }

    /** Forgets everything the server sent. */
    public static void clear() {
        BLOCKS.clear();
        ENTITIES.clear();
        REQUESTED.clear();
    }

    private static void followWorld() {
        Level now = Minecraft.getInstance().level;
        if (now != world) {
            world = now;
            clear();
        }
    }

    /** Called at the end of every client tick. */
    public static void tick() {
        followWorld();
        if (key == null) return;
        if (!started) {
            started = true;
            enabled = HoloConfig.keyMode == 1 ? HoloConfig.keyState : HoloConfig.keyMode != 2;
        }
        switch (HoloConfig.keyMode) {
            case 1 -> {
                while (key.consumeClick()) {
                    enabled = !enabled;
                    HoloConfig.keyState = enabled;
                    HoloConfig.save();
                }
            }
            case 2 -> enabled = key.isDown();
            case 3 -> enabled = !key.isDown();
            default -> enabled = true;
        }
    }

    /** A message from the server, on the game thread. */
    public static void receive(Packets.Message message) {
        followWorld();
        switch (message.kind()) {
            case Packets.BLOCK -> BLOCKS.put(message.pos(), merge(message));
            case Packets.ENTITY -> ENTITIES.put(message.entity(), message);
            case Packets.MERCHANT -> ENTITIES.put(message.entity(), message);
            case Packets.REMOVE_BLOCK -> BLOCKS.remove(message.pos());
            case Packets.REMOVE_ENTITY -> ENTITIES.remove(message.entity());
            case Packets.RENAME -> {
                HoloConfig.nameOverrides.put(message.name(), message.kindName());
                HoloConfig.save();
            }
            case Packets.RESET -> clear();
            default -> {
            }
        }
    }

    /** With enableStacking, equal stacks become one, in the order each first appears. */
    private static Packets.Message merge(Packets.Message message) {
        if (!HoloConfig.enableStacking || message.items() == null) return message;
        List<Packets.Entry> merged = new ArrayList<>();
        // grouped by item first, so a large storage does not compare every stack with every other
        Map<Object, List<Integer>> byItem = new java.util.HashMap<>();
        for (Packets.Entry e : message.items()) {
            if (e.stack().isEmpty()) continue;
            List<Integer> same = byItem.computeIfAbsent(e.stack().getItem(), item -> new ArrayList<>());
            boolean added = false;
            for (int i : same) {
                Packets.Entry other = merged.get(i);
                //#if >=1.21.1
                if (ItemStack.isSameItemSameComponents(other.stack(), e.stack())) {
                //#else
                if (ItemStack.isSameItemSameTags(other.stack(), e.stack())) {
                //#endif
                    merged.set(i, new Packets.Entry(other.stack(), other.count() + e.count()));
                    added = true;
                    break;
                }
            }
            if (!added) {
                same.add(merged.size());
                merged.add(e);
            }
        }
        return new Packets.Message(message.kind(), message.pos(), message.entity(), message.kindName(), message.name(),
                merged, message.tanks());
    }

    /** F1 hides the hologram, but not while a screen is open: GTNH drew its overlays then. */
    private static boolean hudHidden(Minecraft mc) {
        //#if >=26.2
        return mc.gui.hud.isHidden() && mc.gui.screen() == null;
        //#else
        return mc.options.hideGui && mc.screen == null;
        //#endif
    }

    /** Draws the hologram for what the player looks at, if anything. */
    public static void render(HoloDraw draw, Camera camera, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (!started || !enabled || mc.level == null || mc.player == null || mc.hitResult == null || hudHidden(mc)
                || !HoloConfig.renderThirdPerson && !mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        followWorld();
        try {
            target(draw, camera, partialTick, mc);
        } catch (RuntimeException e) {
            if (!loggedError) {
                loggedError = true;
                gtnhqol.holoinventory.HoloInventory.LOGGER.warn(
                        "Could not draw the hologram. Further errors are not logged.", e);
            }
        }
    }

    private static void target(HoloDraw draw, Camera camera, float partialTick, Minecraft mc) {
        Entity viewer = mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player;
        Vec3 eye = viewer.getEyePosition(partialTick);
        HitResult hit = mc.hitResult;
        if (hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = ((BlockHitResult) hit).getBlockPos();
            BlockEntity be = mc.level.getBlockEntity(NtmCompat.core(mc.level, pos));
            if (be == null) {
                BLOCKS.remove(pos);
                return;
            }
            String type = String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()));
            if (HoloConfig.bannedTiles.contains(type)) return;
            Packets.Message data = BLOCKS.get(pos);
            if (data == null) return;
            if (!data.kindName().equals(type)) {
                BLOCKS.remove(pos);
                return;
            }
            Vec3 anchor = new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            hologram(draw, camera, anchor, eye.distanceTo(anchor), data);
        } else if (hit.getType() == HitResult.Type.ENTITY && HoloConfig.enableEntities) {
            Entity entity = ((EntityHitResult) hit).getEntity();
            if (!(entity instanceof Container || entity instanceof Merchant)) return;
            String type = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
            if (HoloConfig.bannedEntities.contains(type)) return;
            int id = entity.getId();
            long now = mc.level.getGameTime();
            Long asked = REQUESTED.get(id);
            if (asked == null) {
                toServer.accept(new Packets.Request(id));
                REQUESTED.put(id, now);
            } else if (now > asked + 20L * HoloConfig.syncFreq || now < asked) {
                REQUESTED.remove(id); // asked again on the next frame
            }
            Packets.Message data = ENTITIES.get(id);
            if (data == null) return;
            Vec3 anchor = entity.getPosition(partialTick).add(0, anchorHeight(entity), 0);
            if (data.kind() == Packets.MERCHANT) {
                merchant(draw, camera, anchor.add(0, 2, 0), eye.distanceTo(anchor.add(0, 2, 0)), data);
            } else {
                hologram(draw, camera, anchor, eye.distanceTo(anchor), data);
            }
        }
    }

    /**
     * How far above the entity's position the hologram goes. 1.7.10 had a minecart's or boat's position at its middle,
     * and everything else's at its feet. On rails, its carts' position was half a block above the rail's block, while
     * modern carts are 0.0625 above it.
     */
    private static double anchorHeight(Entity entity) {
        if (entity instanceof AbstractMinecart) {
            BlockPos pos = entity.blockPosition(); // one above the rail on a slope
            if (entity.level().getBlockState(pos).is(BlockTags.RAILS)
                    || entity.level().getBlockState(pos.below()).is(BlockTags.RAILS)) return 0.5 - 0.0625;
        }
        return entity instanceof ContainerEntity ? entity.getBbHeight() / 2 : 0;
    }

    /** Places the hologram at the anchor, turned to face the player, {@code toward} blocks closer to them. */
    private static void face(HoloDraw draw, Camera camera, Vec3 anchor, float toward) {
        //#if >=26.1.2
        Vec3 from = camera.position();
        float yaw = camera.yRot();
        float pitch = camera.xRot();
        //#else
        Vec3 from = camera.getPosition();
        float yaw = camera.getYRot();
        float pitch = camera.getXRot();
        //#endif
        draw.face(anchor.x - from.x, anchor.y - from.y, anchor.z - from.z, Axis.YP.rotationDegrees(-yaw),
                Axis.XP.rotationDegrees(pitch));
        PoseStack pose = draw.pose();
        pose.translate(0, 0, -toward);
        float scaling = (float) Math.max(HoloConfig.renderScaling, 0.1);
        pose.scale(scaling, scaling, scaling);
    }

    private static String shownName(String name) {
        String override = HoloConfig.nameOverrides.get(name);
        if (override != null) return override;
        // 1.7.10 called both of its storage carts "Minecart". Renames stay under each cart's own key.
        if (name.equals("entity.minecraft.chest_minecart") || name.equals("entity.minecraft.hopper_minecart")) {
            name = "entity.minecraft.minecart";
        }
        return Language.getInstance().getOrDefault(name);
    }

    private static Fluid fluid(String id) {
        //#if >=26.1.2
        return BuiltInRegistries.FLUID.getValue(Identifier.parse(id));
        //#elif >=1.21.1
        return BuiltInRegistries.FLUID.get(ResourceLocation.parse(id));
        //#else
        return BuiltInRegistries.FLUID.get(new ResourceLocation(id));
        //#endif
    }

    private static void hologram(HoloDraw draw, Camera camera, Vec3 anchor, double distance, Packets.Message data) {
        if (distance < 1.5) return;
        List<Packets.Entry> found = data.items() == null ? List.of() : data.items();
        if (HoloConfig.filterItemsByNEI) found = NeiCompat.search(found);
        List<Packets.Entry> items = Layout.select(found, Packets.Entry::count, HoloConfig.mode, HoloConfig.cycle,
                Minecraft.getInstance().level.getGameTime());
        List<Packets.Tank> tanks = data.tanks();
        if (items.isEmpty() && tanks.isEmpty()) return;

        boolean largeItems = false;
        boolean largeTanks = false;
        if (HoloConfig.renderText) {
            for (Packets.Entry e : items) largeItems |= e.count() >= 1000;
            for (Packets.Tank t : tanks) largeTanks |= t.amount() >= 1000;
        }
        Layout.Group itemGroup = Layout.group(items.size(), distance, largeItems);
        Layout.Group fluidGroup = Layout.group(tanks.size(), distance, largeTanks);
        itemGroup.offset = fluidGroup.height + fluidGroup.step() * 2;

        PoseStack pose = draw.pose();
        pose.pushPose();
        face(draw, camera, anchor, 1f);
        if (HoloConfig.colorEnable) {
            List<Layout.Group> groups = new ArrayList<>(2);
            if (!items.isEmpty()) groups.add(itemGroup);
            if (!tanks.isEmpty()) groups.add(fluidGroup);
            background(draw, Layout.background(groups));
        }
        if (HoloConfig.renderName && !data.name().isEmpty()) {
            name(draw, shownName(data.name()), Layout.nameY(itemGroup, fluidGroup),
                    Math.max(itemGroup.scale, fluidGroup.scale));
        }
        for (int i = 0; i < items.size(); i++) {
            Packets.Entry e = items.get(i);
            entry(draw, itemGroup, i % itemGroup.columns, i / itemGroup.columns, e, HoloConfig.renderText);
        }
        for (int i = 0; i < tanks.size(); i++) {
            int column = i % fluidGroup.columns;
            int row = i / fluidGroup.columns;
            Fluid fluid = fluid(tanks.get(i).fluid());
            pose.pushPose();
            cell(pose, fluidGroup, column, row);
            pose.translate(0, FLAT_Y, depth(0, 1));
            pose.scale(FLAT, FLAT, FLAT);
            draw.fluid(fluid);
            pose.popPose();
            if (HoloConfig.renderText) {
                count(draw, fluidGroup, column, row, Layout.count(tanks.get(i).amount(), HoloConfig.renderSuffixDarkened)
                        + Layout.suffix("L", HoloConfig.renderSuffixDarkened));
            }
        }
        pose.popPose();
    }

    private static void merchant(HoloDraw draw, Camera camera, Vec3 anchor, double distance, Packets.Message data) {
        List<Packets.Entry> items = data.items();
        if (distance < 1 || items == null || items.size() < 3) return;
        Layout.Group group = Layout.merchant(items.size() / 3, distance);
        PoseStack pose = draw.pose();
        pose.pushPose();
        face(draw, camera, anchor, 0.25f);
        if (HoloConfig.colorEnable) background(draw, Layout.background(List.of(group)));
        if (HoloConfig.renderName) {
            name(draw, shownName(data.name()), Layout.nameY(group), group.scale);
        }
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).stack().isEmpty()) entry(draw, group, i % 3, i / 3, items.get(i), true);
        }
        pose.popPose();
    }

    private static void background(HoloDraw draw, float[] rect) {
        draw.background(rect[0], rect[1], rect[2], rect[3], HoloConfig.colorRed, HoloConfig.colorGreen,
                HoloConfig.colorBlue, HoloConfig.colorAlpha);
    }

    private static void name(HoloDraw draw, String name, float y, float groupScale) {
        PoseStack pose = draw.pose();
        pose.pushPose();
        pose.translate(0, y, 0);
        float scale = groupScale * 1.5f * 0.03f;
        pose.scale(scale, scale, scale);
        turn(pose, Axis.ZP.rotationDegrees(180));
        draw.text(name, -draw.textWidth(name) / 2f, 0);
        pose.popPose();
    }

    // the sizes of an item lying in a 1.7.10 item frame, which is what GTNH drew
    private static final float FLAT = 0.5128205f;
    private static final float FLAT_Y = 0.2f * FLAT;
    private static final float BLOCK = 0.625f;
    private static final float LAYER = 0.0625f + 0.021875f;

    /** How far forward layer {@code i} of {@code layers} sits. */
    private static float depth(int i, int layers) {
        return FLAT * (LAYER * (i + 1 - layers / 2f) - 0.03125f);
    }

    /** The pose at a cell of the grid, scaled to it and turned by the spin. */
    private static void cell(PoseStack pose, Layout.Group group, int column, int row) {
        pose.translate(group.x(column), group.y(row), 0);
        pose.scale(group.scale, group.scale, group.scale);
        float spin = HoloConfig.rotateItems
                ? (float) (360.0 * (double) (System.currentTimeMillis() & 0x3FFFL) / (double) 0x3FFFL) : 180f;
        // the fixed display transform already turns an item to face the viewer
        turn(pose, Axis.YP.rotationDegrees(spin - 180f));
    }

    private static void entry(HoloDraw draw, Layout.Group group, int column, int row, Packets.Entry e,
            boolean counted) {
        ItemStack stack = e.stack();
        if (stack.isEmpty()) return;
        long shown = HoloConfig.renderMultiple ? e.count() : 1;
        PoseStack pose = draw.pose();
        pose.pushPose();
        cell(pose, group, column, row);
        if (draw.isBlockModel(stack)) {
            pose.translate(0, 0.0625f, 0);
            Random random = new Random(187L);
            for (int k = 0; k < Layout.blockCopies(shown); k++) {
                pose.pushPose();
                if (k > 0) {
                    float x = (random.nextFloat() * 2 - 1) * 0.25f;
                    float y = (random.nextFloat() * 2 - 1) * 0.25f;
                    float z = (random.nextFloat() * 2 - 1) * 0.25f;
                    pose.translate(z, y, -x); // GTNH's offsets, in the turned frame
                }
                pose.scale(BLOCK, BLOCK, BLOCK);
                draw.item(stack);
                pose.popPose();
            }
        } else {
            int layers = Layout.flatLayers(shown);
            for (int i = 0; i < layers; i++) {
                pose.pushPose();
                pose.translate(0, FLAT_Y, depth(i, layers));
                pose.scale(FLAT, FLAT, FLAT);
                draw.item(stack);
                pose.popPose();
            }
        }
        pose.popPose();
        if (counted && !(stack.getMaxStackSize() == 1 && e.count() == 1)) {
            count(draw, group, column, row, Layout.count(e.count(), HoloConfig.renderSuffixDarkened));
        }
    }

    private static void count(HoloDraw draw, Layout.Group group, int column, int row, String text) {
        PoseStack pose = draw.pose();
        pose.pushPose();
        pose.translate(group.x(column), group.y(row), 0);
        float scale = group.scale * 0.03f;
        pose.scale(scale, scale, scale);
        turn(pose, Axis.ZP.rotationDegrees(180));
        draw.text(text, -1 - draw.textWidth(text) / 2f, 1);
        pose.popPose();
    }

    private static void turn(PoseStack pose, Quaternionf by) {
        //#if >=26.3
        pose.rotate(by);
        //#else
        pose.mulPose(by);
        //#endif
    }
}
