package dimensionalflux.common.util;

import com.mojang.brigadier.CommandDispatcher;
//? if <26.4.1 {
import com.mojang.brigadier.arguments.BoolArgumentType;
//?}
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import dimensionalflux.DimensionalConfig;
import dimensionalflux.DimensionalFlux;
import dimensionalflux.common.data.SuperAdmin;
import dimensionalflux.network.NetworkSync;

import javax.annotation.Nonnull;
import java.util.Collection;

/**
 * {@code /dimensionalflux superadmin <targets> <enable>}. An admin (level 3) may set it for anyone while the server
 * allows super admins; a moderator may set it for themselves when their level allows it. A player who has it may
 * always turn it off.
 */
public final class DimensionalCommands {

    private static final int ADMIN_LEVEL = 3;

    private DimensionalCommands() {
    }

    public static void register(@Nonnull CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(DimensionalFlux.MODID)
                .then(Commands.literal("superadmin")
                        //? if >=26.4.1 {
                        /*.requires(Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(
                                net.minecraft.server.permissions.Permissions.COMMANDS_MODERATOR)))
                        *///?} else {
                        .requires(source -> SuperAdmin.hasPermissionLevel(source.permissions(), 1))
                        //?}
                        .then(Commands.argument("targets", GameProfileArgument.gameProfile())
                                //? if >=26.4.1 {
                                /*.then(Commands.argument("enable", net.minecraft.commands.arguments.BooleanArgument.bool())
                                        .executes(context -> setSuperAdmin(context.getSource(),
                                                GameProfileArgument.getGameProfiles(context, "targets"),
                                                net.minecraft.commands.arguments.BooleanArgument.getBool(context, "enable")))))));
                                *///?} else {
                                .then(Commands.argument("enable", BoolArgumentType.bool())
                                        .executes(context -> setSuperAdmin(context.getSource(),
                                                GameProfileArgument.getGameProfiles(context, "targets"),
                                                BoolArgumentType.getBool(context, "enable")))))));
                                //?}
    }

    private static boolean maySet(CommandSourceStack source, ServerPlayer target) {
        boolean has = SuperAdmin.isSet(target);
        if ((has || DimensionalConfig.enableSuperAdmin) && SuperAdmin.hasPermissionLevel(source.permissions(), ADMIN_LEVEL)) {
            return true;
        }
        return target == source.getEntity() && (has || SuperAdmin.mayActivate(target));
    }

    /** Returns how many players changed. */
    private static int setSuperAdmin(CommandSourceStack source, Collection<NameAndId> targets, boolean enable) {
        int changed = 0;
        int offline = 0;
        int denied = 0;
        int unchanged = 0;
        for (NameAndId profile : targets) {
            ServerPlayer player = source.getServer().getPlayerList().getPlayer(profile.id());
            if (player == null) {
                offline++;
                continue;
            }
            if (!maySet(source, player)) {
                denied++;
                continue;
            }
            if (SuperAdmin.set(player, enable)) {
                NetworkSync.syncPlayerData(player);
                player.sendSystemMessage(Component.translatable(enable
                        ? "gui.dimensionalflux.superadmin.on" : "gui.dimensionalflux.superadmin.off"));
                if (source.getEntity() != player) {
                    source.sendSuccess(() -> Component.literal(player.getGameProfile().name() + ": ")
                            .append(Component.translatable(enable
                                    ? "gui.dimensionalflux.superadmin.on" : "gui.dimensionalflux.superadmin.off")), false);
                }
                changed++;
            } else {
                unchanged++;
            }
        }
        if (changed == 0) {
            if (denied > 0) {
                source.sendFailure(Component.translatable("gui.dimensionalflux.response.no_permission"));
            } else if (offline > 0) {
                source.sendFailure(Component.literal("Target player is offline."));
            } else if (unchanged > 0) {
                source.sendFailure(Component.literal("Super admin state is already " + (enable ? "enabled" : "disabled") + "."));
            }
        }
        return changed;
    }
}
