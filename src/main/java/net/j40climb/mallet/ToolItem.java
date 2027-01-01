package net.j40climb.mallet;

import com.mojang.brigadier.CommandDispatcher;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.j40climb.mallet.brush.BrushSettings;
import net.minecraft.commands.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public final class ToolItem extends WorkshopItem {
    public static final String MOD_ID = "block_and_brush";
    private static final List<Tool> AVAILABLE = List.of(Tool.values());
    private static final Map<ServerPlayer,Map<Tool,String>> MODES = new WeakHashMap<>();
    public final Tool tool;
    public final Tool.Tier tier;

    static void register(BiConsumer<String, Function<Properties, Item>> registrar) {
        for (var tool : AVAILABLE) {
            for (var tier : Tool.Tier.values()) {
                if (tool == Tool.SKETCHBOOK && tier != Tool.Tier.BASIC) continue;
                String prefix = tier == Tool.Tier.BASIC ? "" : tier.name().toLowerCase(Locale.ROOT) + "_";
                registrar.accept(prefix + tool.id, properties -> new ToolItem(properties, tool, tier));
            }
            var tier = tool == Tool.SKETCHBOOK ? Tool.Tier.BASIC : Tool.Tier.MASTERWORK;
            registrar.accept("creative_" + tool.id, properties -> new ToolItem(properties, tool, tier, true));
        }
        CameraItems.register(registrar);
    }

    public ToolItem(Properties settings, Tool tool, Tool.Tier tier) {
        this(settings, tool, tier, false);
    }

    private ToolItem(Properties settings, Tool tool, Tool.Tier tier, boolean creativeVariant) {
        super(settings, creativeVariant);
        this.tool = tool;
        this.tier = tier;
    }

    /** Governs material exchange and edit limits only. Permissions and preview binding use the real player. */
    public static boolean creativeBuilding(ServerPlayer player) {
        return player.isCreative() || player.getMainHandItem().getItem() instanceof ToolItem item && item.creativeVariant;
    }

    static ToolItem held(ServerPlayer player) {
        if (player.getMainHandItem().getItem() instanceof ToolItem t) return t;
        throw new IllegalStateException("Hold a Block & Brush tool in your main hand");
    }

    String mode(ServerPlayer player) {
        return mode(player, null);
    }

    String mode(ServerPlayer player, BrushSettings preset) {
        return tool.mode(MODES.getOrDefault(player,Map.of()).get(tool), preset == null ? null : preset.mode());
    }

    static void rememberMode(ServerPlayer player, String mode) {
        rememberMode(player,Tool.BRUSH,mode);
    }

    static void rememberMode(ServerPlayer player, Tool tool, String mode) {
        MODES.computeIfAbsent(player, ignored -> new EnumMap<>(Tool.class)).put(tool,mode);
        if (tool.usesMalletPreview()) MalletService.reset(player);
        if (tool == Tool.SKETCHBOOK && !mode.equals("paste")) Sketchbook.cancelCut(player);
        if (tool == Tool.CHISEL) ChiselService.reset(player);
    }

    static void tick(ServerPlayer player) {
        Sketchbook.tick(player);
        BrushService.tick(player);
        MalletService.tick(player);
        ChiselService.tick(player);
    }

    static void leaveLevel(ServerPlayer player) {
        // The client invalidates previews when its level changes. Do not send
        // old-world packets during transfer or assume a player has a modded client.
        Sketchbook.clear(player);
        BrushService.leaveLevel(player);
        MalletService.leaveLevel(player);
        ChiselService.leaveLevel(player);
    }

    static void setMode(ServerPlayer player, String mode) {
        var item = held(player);
        var preset = item.tool == Tool.BRUSH ? BrushMemory.read(player.getMainHandItem()) : null;
        String value = item.tool.select(item.mode(player,preset), mode);
        rememberMode(player,item.tool,value);
        if (item.tool == Tool.BRUSH) BrushService.switchMode(player,value);
        BrushNetwork.syncMode(player);
    }

    /** Temporary tool feedback belongs above the hotbar, outside chat history. */
    public static void feedback(ServerPlayer player, String text) {
        //? if >=26.1 {
        player.sendOverlayMessage(Component.literal(text));
        //?} else {
        /*player.displayClientMessage(Component.literal(text), true);
        *///?}
    }

    // Never let ordinary mining bypass undo, validation or material accounting.
    @Override
    //? if >=26.1 {
    public boolean canDestroyBlock(net.minecraft.world.item.ItemStack stack, BlockState state, Level level,
                                   BlockPos pos, net.minecraft.world.entity.LivingEntity entity) {
    //?} else {
    /*public boolean canAttackBlock(BlockState state, Level level, BlockPos pos,
                                  net.minecraft.world.entity.player.Player player) {
    *///?}
        return false;
    }

    @Override public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getHand() != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (net.j40climb.mallet.storage.Networks.bind(ctx)) return InteractionResult.SUCCESS;
        if (ctx.getPlayer() instanceof ServerPlayer player
                && player.getEyePosition().distanceToSqr(ctx.getClickLocation()) <= ToolTarget.REACH * ToolTarget.REACH) {
            if (tool == Tool.MALLET && Tool.usesSurface(mode(player))) {
                // The vanilla use packet can hit the tuft in front of the displayed terrain.
                var hit = ToolTarget.pick(player);
                if (hit != null) activate(player,hit.getBlockPos(),hit.getDirection());
            } else activate(player,ctx.getClickedPos(),ctx.getClickedFace());
        }
        return InteractionResult.SUCCESS;
    }

    // Beyond vanilla block reach Minecraft sends ordinary item use. Resolve that ray
    // on the server instead of trusting a client block position or extending the player.
    @Override
    //? if >=26.1 {
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
    //?} else {
    /*public net.minecraft.world.InteractionResultHolder<net.minecraft.world.item.ItemStack> use(
            Level level, Player player, InteractionHand hand) {
    *///?}
        if (tool == Tool.CHISEL && hand == InteractionHand.MAIN_HAND) {
            //? if >=26.1 {
            return InteractionResult.SUCCESS;
            //?} else {
            /*return net.minecraft.world.InteractionResultHolder.success(player.getItemInHand(hand));
            *///?}
        }
        var hit = hand == InteractionHand.MAIN_HAND ? ToolTarget.pick(player) : null;
        if (hit == null) return super.use(level,player,hand);
        if (player instanceof ServerPlayer server) activate(server,hit.getBlockPos(),hit.getDirection());
        //? if >=26.1 {
        return InteractionResult.SUCCESS;
        //?} else {
        /*return net.minecraft.world.InteractionResultHolder.success(player.getItemInHand(hand));
        *///?}
    }

    private void activate(ServerPlayer player, BlockPos hit, Direction face) {
        if (!BuildService.canBuild(player)
                || !player.level().mayInteract(player,hit)) return;
        switch (tool) {
            case BRUSH -> BrushService.click(player,hit,face);
            case MALLET, SKETCHBOOK -> {
                String result = MalletService.click(player,hit,face);
                if (!"OK".equals(result)) feedback(player,result);
            }
            case CHISEL -> { /* Only the preview-bound network action can commit. */ }
        }
    }

    static int history(ServerPlayer player, String command) {
        String result = BuildService.replay(player,command.equals("redo"));
        feedback(player,command+" · "+result);
        return "OK".equals(result) ? 1 : 0;
    }

    public static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = Commands.literal("mallet");
        for (String command : List.of("undo","redo")) {
            root.then(Commands.literal(command).executes(ctx ->
                    history(ctx.getSource().getPlayerOrException(),command)));
        }
        if (net.j40climb.mallet.storage.Networks.available()) {
            root.then(Commands.literal("unlink").executes(ctx ->
                    net.j40climb.mallet.storage.Networks.unlink(ctx.getSource().getPlayerOrException())));
        }
        root.then(Commands.literal("recover").executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            try {
                boolean recovered = net.j40climb.mallet.storage.PlayerMaterials.recover(player);
                if (!recovered) feedback(player, "No Block & Brush materials to recover");
                return recovered ? 1 : 0;
            } catch (IllegalStateException e) {
                feedback(player, e.getMessage());
                return 0;
            }
        }));
        var mode = Commands.literal("mode");
        var choices = new LinkedHashSet<>(List.of("next","outline","cluster"));
        for (var tool : AVAILABLE) choices.addAll(tool.modes);
        for (var choice : choices) {
            mode.then(Commands.literal(choice).executes(ctx -> {
                var player = ctx.getSource().getPlayerOrException();
                try {
                    var item = held(player);
                    setMode(player,choice);
                    String toolName = item.tool == Tool.SKETCHBOOK ? "Sketchbook" : item.tool.id;
                    feedback(player, toolName + " · " + Tool.commandName(item.mode(player)));
                    return 1;
                } catch (IllegalStateException e) {
                    feedback(player, e.getMessage());
                    return 0;
                }
            }));
        }
        root.then(mode);
        dispatcher.register(root);
    }
}
