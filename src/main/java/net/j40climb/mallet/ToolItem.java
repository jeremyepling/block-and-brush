package net.j40climb.mallet;

import com.mojang.brigadier.CommandDispatcher;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.commands.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public final class ToolItem extends Item {
    public static final String MOD_ID = "builders_workshop";
    private static final List<Tool> AVAILABLE = List.of(Tool.MALLET, Tool.BRUSH);
    private static final Map<ServerPlayer,Map<Tool,String>> MODES = new WeakHashMap<>();
    public final Tool tool;
    public final Tool.Tier tier;

    static void register(BiConsumer<String, Function<Properties, ToolItem>> registrar) {
        for (var tool : AVAILABLE) {
            for (var tier : Tool.Tier.values()) {
                String prefix = tier == Tool.Tier.BASIC ? "" : tier.name().toLowerCase(Locale.ROOT) + "_";
                registrar.accept(prefix + tool.id, properties -> new ToolItem(properties, tool, tier));
            }
        }
    }

    public ToolItem(Properties settings, Tool tool, Tool.Tier tier) {
        super(settings.stacksTo(1));
        this.tool = tool;
        this.tier = tier;
    }

    static ToolItem held(ServerPlayer player) {
        if (player.getMainHandItem().getItem() instanceof ToolItem t) return t;
        throw new IllegalStateException("Hold a Mallet or Paintbrush in your main hand");
    }

    String mode(ServerPlayer player) {
        return MODES.getOrDefault(player,Map.of()).getOrDefault(tool, tool.modes.getFirst());
    }

    static void rememberMode(ServerPlayer player, String mode) {
        MODES.computeIfAbsent(player, ignored -> new EnumMap<>(Tool.class)).put(Tool.BRUSH,mode);
    }

    private static void tell(ServerPlayer p, String text) {
        p.sendSystemMessage(Component.literal(text));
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
        if (ctx.getPlayer() instanceof ServerPlayer p) {
            String selected = mode(p);
            boolean existing = tool == Tool.BRUSH || selected.equals("break") || selected.equals("opening");
            BlockPos origin = existing ? ctx.getClickedPos() : ctx.getClickedPos().relative(ctx.getClickedFace());
            if (tool == Tool.BRUSH) {
                BrushService.click(p,origin,ctx.getClickedFace());
                return InteractionResult.SUCCESS;
            }
            String result = BuildService.perform(p,selected,origin,p.getDirection());
            if (!"OK".equals(result)) tell(p,result);
        }
        return InteractionResult.SUCCESS;
    }

    public static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = Commands.literal("mallet");
        for (String command : List.of("undo","redo")) {
            root.then(Commands.literal(command).executes(ctx -> {
                var player = ctx.getSource().getPlayerOrException();
                BrushService.clear(player);
                String result = BuildService.perform(player,command,player.blockPosition(),player.getDirection());
                tell(player,command+" · "+result);
                return "OK".equals(result) ? 1 : 0;
            }));
        }
        var mode = Commands.literal("mode");
        var choices = new LinkedHashSet<>(List.of("next"));
        for (var tool : AVAILABLE) choices.addAll(tool.modes);
        for (var choice : choices) {
            mode.then(Commands.literal(choice).executes(ctx -> {
                var player = ctx.getSource().getPlayerOrException();
                try {
                    var item = held(player);
                    String value = item.tool.select(item.mode(player), choice);
                    MODES.computeIfAbsent(player, ignored -> new EnumMap<>(Tool.class)).put(item.tool, value);
                    if (item.tool == Tool.BRUSH) BrushService.clear(player);
                    tell(player, item.tool.id + " · " + value);
                    return 1;
                } catch (IllegalStateException e) {
                    tell(player, e.getMessage());
                    return 0;
                }
            }));
        }
        root.then(mode);
        dispatcher.register(root);
    }
}
