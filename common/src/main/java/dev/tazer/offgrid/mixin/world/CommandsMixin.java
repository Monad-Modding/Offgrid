package dev.tazer.offgrid.mixin.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.tazer.offgrid.world.Scope;
//? if <26.4 {
import com.mojang.brigadier.ParseResults;
//?}
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
//? if >=26.4 {
/*import net.minecraft.commands.ParseBox;
*///?}
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Commands.class)
public abstract class CommandsMixin {

    //? if >=26.4 {
    /*@WrapMethod(method = "performCommand")
    private static void offgrid$placeExactly(CommandSourceStack source, ParseBox.Result command, String text, Operation<Void> original) {
        Scope.run(Scope.EXACT, Boolean.TRUE, () -> original.call(source, command, text));
    }
    *///?} else if >=1.20.3 {
    @WrapMethod(method = "performCommand")
    private void offgrid$placeExactly(ParseResults<CommandSourceStack> command, String text, Operation<Void> original) {
        Scope.run(Scope.EXACT, Boolean.TRUE, () -> original.call(command, text));
    }
    //?} else {
    /*@WrapMethod(method = "performCommand")
    private int offgrid$placeExactly(ParseResults<CommandSourceStack> command, String text, Operation<Integer> original) {
        return Scope.with(Scope.EXACT, Boolean.TRUE, () -> original.call(command, text));
    }
    *///?}
}
