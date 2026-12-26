package net.j40climb.mallet;

//? if <26.1 {
/*import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

// 1.21.1 does not pass the two skip-callback flags through LevelChunk.
public record LegacyShellWrite(ServerLevel level, BlockPos pos, BlockState before, BlockState after) {
    private static final ThreadLocal<LegacyShellWrite> ACTIVE = new ThreadLocal<>();

    static boolean set(ServerLevel level, BlockPos pos, BlockState before, BlockState after, int flags) {
        var previous = ACTIVE.get();
        ACTIVE.set(new LegacyShellWrite(level, pos, before, after));
        try {
            return level.setBlock(pos, after, flags);
        } finally {
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    public static boolean matches(Level level, BlockPos pos, BlockState before, BlockState after) {
        var write = ACTIVE.get();
        return write != null && write.level == level && write.pos.equals(pos)
                && write.before == before && write.after == after;
    }
}
*///?}
